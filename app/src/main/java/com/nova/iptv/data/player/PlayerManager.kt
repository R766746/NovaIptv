package com.nova.iptv.data.player

import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.net.ConnectivityManager
import android.net.Network
import android.os.Handler
import android.os.Looper
import android.view.Display
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import com.nova.iptv.core.network.CellularNetworkObserver
import com.nova.iptv.core.network.CellularStreamingPolicy
import com.nova.iptv.core.perf.LowRam
import com.nova.iptv.core.perf.MultiViewPlaybackPolicy
import com.nova.iptv.core.perf.PlayerBudget
import com.nova.iptv.core.util.BackupSourcePolicy
import com.nova.iptv.core.util.UserErrorKind
import com.nova.iptv.core.perf.ConnectionLease
import com.nova.iptv.core.perf.ConnectionSource
import com.nova.iptv.core.perf.LeaseAcquireResult
import com.nova.iptv.core.perf.ProviderConnectionCoordinator
import com.nova.iptv.core.util.UserErrorPolicy
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.domain.model.BufferSize
import com.nova.iptv.nav.PlayTarget
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import timber.log.Timber
import java.util.IdentityHashMap
import javax.inject.Inject
import javax.inject.Singleton

@OptIn(markerClass = [UnstableApi::class])
@Singleton
class PlayerManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val budget: PlayerBudget,
    private val okHttp: OkHttpClient,
    private val coordinator: ProviderConnectionCoordinator,
    private val streamHealth: StreamHealthMonitor = StreamHealthMonitor(),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    internal val cellularObserver = CellularNetworkObserver(context)
    private var previewLease: ConnectionLease? = null
    private var main: ExoPlayer? = null
    private var engineKind: EngineKind? = null
    private var preview: ExoPlayer? = null
    @Volatile private var previewUrl: String? = null
    @Volatile private var previewHandoff = false
    // Channel still playing in a preview that was demoted from fullscreen. The user may have
    // zapped away from the channel the host screen last previewed.
    @Volatile private var demotedChannelId: String? = null
    private var demotedPinPending = false
    private var mainListener: Player.Listener? = null
    private val subtitleAttachMutex = Mutex()
    private var attachingSubtitleItem: MediaItem? = null
    private var previewListener: Player.Listener? = null
    private var previewListenerPlayer: ExoPlayer? = null
    private val retryHandler = Handler(Looper.getMainLooper())
    // Streams get a shorter read timeout than the app's 60 s API client. A connection that went
    // silent (dropped by the provider or a router without a close) then fails in 15 s, and
    // ExoPlayer reopens it at the same byte position on its own while the buffer still plays,
    // instead of freezing the picture for most of a minute. Shares the API client's pool.
    private val streamHttp: OkHttpClient by lazy {
        okHttp.newBuilder().readTimeout(STREAM_READ_TIMEOUT_S, java.util.concurrent.TimeUnit.SECONDS).build()
    }
    // Live players that buffer forever without an error (provider keeps the socket open but sends
    // nothing, or loading never resumes) are invisible to the error-driven retry. Sampled on
    // retryHandler, i.e. the main thread, like every other player access here.
    // Keyed by player, not role: one ExoPlayer moves between main and preview on every
    // promotion/demotion, and the stall must be timed across those hand-offs.
    private val stallDetectors = IdentityHashMap<ExoPlayer, LiveStallDetector>()
    private var isWatchdogScheduled = false
    private val stallTick = object : Runnable {
        override fun run() {
            if (!StallWatchdogPolicy.shouldRun(main != null, preview != null)) {
                isWatchdogScheduled = false
                return
            }
            checkLiveStalls()
            if (StallWatchdogPolicy.shouldRun(main != null, preview != null)) {
                retryHandler.postDelayed(this, STALL_TICK_MS)
            } else {
                isWatchdogScheduled = false
            }
        }
    }

    internal fun isWatchdogRunning(): Boolean = isWatchdogScheduled

    private fun ensureStallWatchdog() {
        if (StallWatchdogPolicy.shouldRun(main != null, preview != null)) {
            if (!isWatchdogScheduled) {
                isWatchdogScheduled = true
                retryHandler.removeCallbacks(stallTick)
                retryHandler.postDelayed(stallTick, STALL_TICK_MS)
            }
        }
    }

    private fun checkStallWatchdogGated() {
        if (!StallWatchdogPolicy.shouldRun(main != null, preview != null)) {
            isWatchdogScheduled = false
            retryHandler.removeCallbacks(stallTick)
        }
    }
    private val liveRetryAttempts = IdentityHashMap<ExoPlayer, Int>()

    /** Reconnect attempts in a row on the fullscreen live stream; 0 once it plays. */
    private val _mainLiveFailures = MutableStateFlow(0)
    val mainLiveFailures: StateFlow<Int> = _mainLiveFailures
    internal val lifecyclePolicy = BackgroundPlaybackPolicy()

    val pausedByBackground: Boolean
        get() = lifecyclePolicy.pausedByBackground

    @Volatile
    var isCasting: Boolean = false

    private var isInternalLifecyclePause = false
    private val liveRetryRunnables = IdentityHashMap<ExoPlayer, Runnable>()
    private var lastKnownVodPositionMs: Long = 0L
    private var vodRetryRunnable: Runnable? = null
    private var vodWatchdogRunnable: Runnable? = null
    private var vodRetryAttempts: Int = 0
    private val multi = mutableListOf<ExoPlayer>()
    private val multiListeners = IdentityHashMap<ExoPlayer, Player.Listener>()
    private val httpByPlayer = IdentityHashMap<ExoPlayer, OkHttpDataSource.Factory>()
    // Preview players whose buffer can be widened to the Live buffer setting on promotion.
    private val promotableLoadControls = IdentityHashMap<ExoPlayer, PromotableLoadControl>()
    @Volatile private var lastHeaders: Map<String, String> = emptyMap()
    private val _previewAlive = MutableStateFlow(false)
    val previewAlive: StateFlow<Boolean> = _previewAlive

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying

    private val _target = MutableStateFlow<PlayTarget?>(null)
    val target: StateFlow<PlayTarget?> = _target

    private val _miniPlayerTarget = MutableStateFlow<PlayTarget?>(null)
    val miniPlayerTarget: StateFlow<PlayTarget?> = _miniPlayerTarget

    fun enterMiniPlayer(target: PlayTarget) {
        _miniPlayerTarget.value = target
    }

    fun exitMiniPlayer(stopPlayback: Boolean) {
        _miniPlayerTarget.value = null
        if (stopPlayback) {
            releaseMain()
        }
    }

    private val _preferredDisplayModeId = MutableStateFlow(0)
    val preferredDisplayModeId: StateFlow<Int> = _preferredDisplayModeId

    private val _completed = MutableSharedFlow<PlayTarget>(extraBufferCapacity = 1)
    val completed: SharedFlow<PlayTarget> = _completed
    private var queuedTarget: PlayTarget? = null

    /** The item [completed] last fired for, so the pause at its end and a later ENDED fire once. */
    private var completedMediaId: String? = null

    private val _isLiveSeekable = MutableStateFlow(false)
    val isLiveSeekable: StateFlow<Boolean> = _isLiveSeekable

    val currentAudioDelayMs = MutableStateFlow(0L)
    val currentSubtitleDelayMs = MutableStateFlow(0L)

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            retryHandler.post {
                val mainPlayer = main
                val previewPlayer = preview
                val isLive = _target.value?.kind.equals("LIVE", true) == true
                if (isLive && mainPlayer != null && _error.value != null && mainPlayer.playWhenReady) {
                    // Only while the viewer is still on the stream: onActivityStop() clears
                    // playWhenReady, and a reconnect must not start audio in the background.
                    Timber.i("PlayerManager: network restored — retrying live stream")
                    retry()
                } else if (previewPlayer != null && previewUrl != null &&
                    previewPlayer.playbackState == Player.STATE_IDLE
                ) {
                    // IDLE means the preview failed: either a retry is waiting out its back-off or
                    // the retries were exhausted. Re-open now that the network is back and drop
                    // the pending back-off. A preview that is buffering or deliberately paused is
                    // healthy and must not be restarted, and playWhenReady is left alone so
                    // "Autoplay preview" off stays off. This callback also fires once at
                    // registration and on every default-network change.
                    Timber.i("PlayerManager: network restored — re-opening preview stream")
                    cancelLiveRetry(previewPlayer)
                    runCatching {
                        previewPlayer.seekToDefaultPosition()
                        previewPlayer.prepare()
                    }
                }
            }
        }
    }

    init {
        scope.launch {
            combine(
                cellularObserver.isOnCellular,
                settings.settings.map { it.cellularMaxBitrateKbps }.distinctUntilChanged(),
            ) { onCellular, capKbps -> onCellular to capKbps }
                .collect { main?.let(::applyCellularBitrateCap) }
        }
        scope.launch {
            settings.settings
                .map { it.preferredAudioLanguage to it.preferredSubtitleLanguage }
                .distinctUntilChanged()
                .collect { main?.let(::applyLanguagePreferences) }
        }
        scope.launch {
            settings.settings
                .map { it.liveTunneling to it.vodTunneling }
                .distinctUntilChanged()
                .collect { main?.let { player -> applyTunneling(player, engineKind) } }
        }
        runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            cm?.registerDefaultNetworkCallback(networkCallback)
        }
        ensureStallWatchdog()
    }

    private fun checkLiveStalls() {
        val now = android.os.SystemClock.elapsedRealtime()
        val m = main?.takeIf { _target.value?.kind.equals("LIVE", true) }
        val p = preview?.takeIf { !previewHandoff }
        stallDetectors.keys.retainAll { it === m || it === p }
        if (m != null && sampleStall(stallDetectors.getOrPut(m) { LiveStallDetector() }, m, now)) {
            recoverStalledLive(m, "fullscreen")
        }
        if (p != null && p !== m &&
            sampleStall(stallDetectors.getOrPut(p) { LiveStallDetector() }, p, now)
        ) {
            recoverStalledLive(p, "preview")
        }
        if (com.nova.iptv.BuildConfig.DEBUG) runCatching { traceLiveState(m, p) }
    }

    private var lastStateSummary: String? = null

    /** Debug trace of live player state, logged only when it changes. Never includes URLs. */
    private fun traceLiveState(m: ExoPlayer?, p: ExoPlayer?) {
        fun describe(player: ExoPlayer?): String = player?.let {
            "state=${it.playbackState} pwr=${it.playWhenReady} playing=${it.isPlaying} " +
                "supp=${it.playbackSuppressionReason} loading=${it.isLoading} " +
                "buf=${it.totalBufferedDuration / 1000}s vol=${it.volume}"
        } ?: "none"
        val summary = "main[${describe(m)}] preview[${describe(p)}]"
        if (summary != lastStateSummary) {
            lastStateSummary = summary
            Timber.d("PlayerManager live: %s", summary)
        }
    }

    private fun sampleStall(detector: LiveStallDetector, player: ExoPlayer, now: Long): Boolean =
        runCatching {
            detector.onSample(
                nowMs = now,
                buffering = player.playbackState == Player.STATE_BUFFERING,
                wantsToPlay = player.playWhenReady,
                bufferedPositionMs = player.bufferedPosition,
                bufferedDurationMs = player.totalBufferedDuration,
            )
        }.getOrDefault(false)

    private fun recoverStalledLive(player: ExoPlayer, role: String) {
        // Never log the stream URL. State and buffer figures are enough to tell a provider that
        // stopped sending (isLoading=true) from a load that was never resumed (isLoading=false).
        Timber.w(
            "PlayerManager: %s live stalled (loading=%b, buffered=%d ms) — reopening",
            role,
            player.isLoading,
            player.totalBufferedDuration,
        )
        runCatching {
            // stop() closes the stuck connection; the media item and playWhenReady are kept.
            player.stop()
            player.seekToDefaultPosition()
            player.prepare()
        }.onFailure { Timber.w(it, "PlayerManager: %s stall recovery failed", role) }
    }

    fun mainPlayer(): ExoPlayer = mainPlayer(engineKind ?: EngineKind.VOD)

    private fun mainPlayer(kind: EngineKind): ExoPlayer {
        if (!budget.acquireFullscreen()) {
            // A fullscreen transition owns the decoder budget. Release all tile
            // decoders before allocating the fullscreen player.
            releaseMultiView()
            // Retried after the tiles are released; if the budget still refuses, play anyway. This
            // used to be a `check`, so a refused transition crashed the TV player outright (the
            // reported "crash when opening the full-screen player") instead of starting playback.
            if (!budget.acquireFullscreen()) {
                Timber.w("PlayerManager: decoder budget refused after releasing MultiView; continuing")
            }
        }
        val existing = main
        if (existing != null && engineKind == kind) return existing
        if (existing != null) {
            cancelLiveRetry(existing)
            existing.runCatching {
                stop()
                clearMediaItems()
                release()
            }
            forgetHttp(existing)
            main = null
            mainListener = null
        }
        engineKind = kind
        return buildPlayer(role = PlayerRole.FULLSCREEN, kind = kind).also { p ->
            main = p
            attachMainListener(p)
            ensureStallWatchdog()
        }
    }

    private fun engineKindOf(target: PlayTarget): EngineKind =
        if (target.kind.equals("LIVE", true)) EngineKind.LIVE else EngineKind.VOD

    /** Player currently decoded, without creating a new one. */
    fun attachablePlayer(): ExoPlayer? = main ?: preview

    /**
     * Returns `true` when [main] is already actively decoding [target] without error, allowing a
     * minimized mini-player -> full-screen player transition to re-attach seamlessly without
     * resetting or re-preparing the ExoPlayer pipeline.
     */
    fun isActivelyPlaying(target: PlayTarget): Boolean {
        val p = main ?: return false
        val current = _target.value ?: return false
        if (_error.value != null) return false
        if (p.playbackState == Player.STATE_IDLE || p.playbackState == Player.STATE_ENDED) return false
        if (!current.kind.equals(target.kind, ignoreCase = true) || current.id != target.id) return false
        val nextUrl = target.url.orEmpty()
        return nextUrl.isBlank() || sameStream(current.url, nextUrl)
    }

    fun play(target: PlayTarget, headers: Map<String, String>) {
        lifecyclePolicy.reset()
        cancelLiveRetry()
        _mainLiveFailures.value = 0
        cancelVodRetry()
        _error.value = null
        currentAudioDelayMs.value = 0L
        currentSubtitleDelayMs.value = 0L
        _target.value = target
        lastKnownVodPositionMs = target.resumeMs ?: 0L
        if (tryPromotePreview(target, headers)) {
            engineKind = EngineKind.LIVE
            main?.let {
                applyTunneling(it, EngineKind.LIVE)
                applyCellularBitrateCap(it)
                applyLanguagePreferences(it)
            }
            return
        }
        discardUnusedPreview()
        val kind = engineKindOf(target)
        val player = mainPlayer(kind)
        rememberHeaders(headers)
        applyPlayerHeaders(player, lastHeaders)
        applyAspect(player)
        queuedTarget = null
        val url = target.url.orEmpty()
        if (url.isBlank()) {
            _error.value = context.getString(com.nova.iptv.R.string.player_no_playable_url)
            return
        }
        runCatching {
            val item = mediaItem(
                url = url,
                title = target.title.orEmpty(),
                headers = lastHeaders,
                live = kind == EngineKind.LIVE,
                mediaId = target.id,
            )
            player.setMediaItem(item)
            completedMediaId = null
            clearTextOverrides(player)
            applyLanguagePreferences(player)
            player.pauseAtEndOfMediaItems = kind == EngineKind.VOD
            applyTunneling(player, kind)
            applyCellularBitrateCap(player)
            target.resumeMs?.takeIf { it > 0L }?.let { resume ->
                player.seekTo(resume)
            }
            player.prepare()
            player.playWhenReady = true
            applyAfr(player)
        }.onFailure {
            Timber.e(it, "play failed")
            _error.value = context.getString(com.nova.iptv.R.string.player_error)
        }
    }

    fun queuedTargetId(): String? = queuedTarget?.id

    /** Append the next series episode without touching the current decoder. */
    fun queueNext(target: PlayTarget, headers: Map<String, String> = emptyMap()) {
        val player = main ?: return
        val url = target.url.orEmpty()
        if (url.isBlank()) {
            queuedTarget = null
            return
        }
        if (queuedTarget?.id == target.id && player.hasNextMediaItem()) return
        queuedTarget = target
        val resolved = if (headers.isEmpty()) lastHeaders else StreamHeaders.snapshot(headers)
        rememberHeaders(resolved)
        applyPlayerHeaders(player, lastHeaders)
        runCatching {
            val current = player.currentMediaItemIndex.coerceAtLeast(0)
            while (player.mediaItemCount > current + 1) {
                player.removeMediaItem(player.mediaItemCount - 1)
            }
            player.addMediaItem(mediaItem(url, target.title.orEmpty(), lastHeaders, live = false, mediaId = target.id))
        }.onFailure {
            Timber.w(it, "queueNext failed")
            queuedTarget = null
        }
    }

    /** Advance to the already-queued item. Returns false if the playlist has no next row. */
    fun playQueuedNext(expectedId: String? = null): Boolean {
        val player = main ?: return false
        val next = queuedTarget ?: return false
        if (!expectedId.isNullOrBlank() && next.id != expectedId) return false
        if (!player.hasNextMediaItem()) return false
        return runCatching {
            player.seekToNextMediaItem()
            completedMediaId = null
            clearTextOverrides(player)
            player.playWhenReady = true
            _target.value = next
            true
        }.getOrDefault(false)
    }

    private fun releasePreviewLease() {
        val lease = previewLease ?: return
        previewLease = null
        scope.launch { coordinator.release(lease) }
    }

    /**
     * Home preview PlayerView should detach. Do not clearVideoSurface here —
     * ripping the surface while the decoder is live is what left fullscreen
     * with sound and a black picture.
     */
    fun beginPreviewHandoff() {
        releasePreviewLease()
        previewHandoff = preview != null
        _previewAlive.value = false
    }

    /**
     * Back from live fullscreen: keep the same decoder running in the mini
     * preview instead of stopping the stream.
     *
     * [hostAlwaysAutoplays] is true for a host whose preview always plays (Home); otherwise the
     * "Autoplay preview" setting decides, so a paused-preview host (Guide) never gets a burst of
     * audio before it binds.
     */
    fun returnLiveToPreview(hostAlwaysAutoplays: Boolean = true): Boolean {
        val p = main ?: return false
        lifecyclePolicy.reset()
        if (_target.value?.kind.equals("LIVE", true) != true) return false
        if (!settings.settings.value.preview) return false
        _mainLiveFailures.value = 0
        previewUrl = _target.value?.url ?: previewUrl
        demotedChannelId = _target.value?.let { it.channelId ?: it.id }
        demotedPinPending = demotedChannelId != null
        preview = p
        ensureStallWatchdog()
        main = null
        engineKind = null
        previewHandoff = false
        mainListener?.let { p.removeListener(it) }
        mainListener = null
        // A retry queued for the MAIN role would block the preview role from scheduling its own.
        cancelLiveRetry(p)
        cancelVodRetry()
        attachPreviewListener(p)
        applyTunneling(p, kind = null)
        p.videoChangeFrameRateStrategy = C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF
        p.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            /* handleAudioFocus = */ false,
        )
        val autoPlay = hostAlwaysAutoplays || settings.settings.value.autoplayPreview
        p.volume = if (autoPlay) 1f else 0f
        p.playWhenReady = autoPlay
        // The fullscreen session is over: clear its published state exactly as releaseMain()
        // does, so the media session, PiP policy and AFR do not keep describing it.
        _isPlaying.value = false
        _target.value = null
        _miniPlayerTarget.value = null
        _isLiveSeekable.value = false
        _preferredDisplayModeId.value = 0
        _error.value = null
        _previewAlive.value = true
        budget.adoptPreviewFromFullscreen()
        return true
    }

    private fun tryPromotePreview(target: PlayTarget, headers: Map<String, String>): Boolean {
        val p = preview ?: return false
        releasePreviewLease()
        cancelLiveRetry(p)
        detachPreviewListener(p)
        val url = target.url.orEmpty()
        if (url.isBlank() || !sameStream(previewUrl, url)) return false
        val unusedMain = main
        if (unusedMain != null && unusedMain !== p) {
            unusedMain.runCatching {
                stop()
                release()
            }
            forgetHttp(unusedMain)
            main = null
        }
        p.volume = 1f
        p.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            /* handleAudioFocus = */ true,
        )
        attachMainListener(p)
        // This player was built for the preview role: lift its 2-5 s buffer cap to the user's
        // Live buffer setting and give it the fullscreen frame-rate strategy.
        promotableLoadControls[p]?.promoted = true
        p.videoChangeFrameRateStrategy =
            if (settings.settings.value.liveAfr) C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS
            else C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF
        main = p
        preview = null
        ensureStallWatchdog()
        previewHandoff = false
        demotedChannelId = null
        demotedPinPending = false
        _previewAlive.value = false
        budget.releasePreview()
        // `acquireFullscreen` deliberately refuses while MultiView holds the decoders. That refusal
        // used to be thrown as an IllegalStateException, which took the whole TV player down with it
        // (open MultiView, then ask for a full-screen channel). By this point the preview player has
        // already been adopted as the main one, so the honest options are "keep playing" or "leave the
        // manager without a player": keep playing, and say so.
        if (!budget.acquireFullscreen()) {
            Timber.w("PlayerManager: fullscreen decoder budget refused; continuing with the promoted player")
        }
        rememberHeaders(headers)
        applyPlayerHeaders(p, lastHeaders)
        applyAspect(p)
        p.playWhenReady = true
        applyAfr(p)
        _isPlaying.value = p.isPlaying
        if (p.playbackState == Player.STATE_IDLE || p.playbackState == Player.STATE_ENDED) {
            scheduleLiveRetry(p, LivePlayerRole.MAIN)
        }
        return true
    }

    private fun discardUnusedPreview() {
        releasePreviewLease()
        previewHandoff = false
        if (preview == null) return
        val p = preview
        preview = null
        previewUrl = null
        demotedChannelId = null
        demotedPinPending = false
        _previewAlive.value = false
        cancelLiveRetry(p)
        detachPreviewListener(p)
        p?.runCatching {
            stop()
            release()
        }
        forgetHttp(p)
        budget.releasePreview()
        checkStallWatchdogGated()
    }

    private fun emitCompleted(player: ExoPlayer) {
        val target = _target.value ?: return
        val mediaId = runCatching { player.currentMediaItem?.mediaId }.getOrNull() ?: target.id
        if (mediaId == completedMediaId) return
        completedMediaId = mediaId
        _completed.tryEmit(target)
    }

    private fun attachMainListener(player: ExoPlayer) {
        mainListener?.let { existing -> player.removeListener(existing) }
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _isPlaying.value = isPlaying
                if (isPlaying && _target.value?.kind.equals("LIVE", true) == false) {
                    val pos = runCatching { player.currentPosition }.getOrNull()
                    if (pos != null && pos > 0L) {
                        lastKnownVodPositionMs = pos
                    }
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                // The subtitle listener handles the failed replacement and restores the source.
                if (isAttachingSubtitle(player)) return
                Timber.e(error, "main player error")
                val target = _target.value
                val isLive = target?.kind.equals("LIVE", true)
                if (isLive && player === main && PlaybackRetryPolicy.isDecoderStartFailure(error.errorCode)) {
                    // The box could not start a decoder: reconnecting to the same stream cannot
                    // help. Say so, and let the player try one other copy of the channel straight
                    // away (an FHD copy can decode where a 4K one cannot); a backup that starts
                    // clears this message.
                    cancelLiveRetry(player)
                    _error.value = context.getString(com.nova.iptv.R.string.player_error_decoder)
                    _mainLiveFailures.value = maxOf(_mainLiveFailures.value, BackupSourcePolicy.FAILURES_BEFORE_SWITCH)
                } else if (isLive && player === main) {
                    // IPTV servers commonly close a live connection without
                    // warning. Re-prepare the same item instead of leaving the
                    // viewer stopped after a transient network failure.
                    scheduleLiveRetry(player, LivePlayerRole.MAIN)
                } else if (!isLive && player === main && target != null && PlaybackRetryPolicy.isDecoderStartFailure(error.errorCode)) {
                    cancelVodWatchdog()
                    cancelVodRetry()
                    runCatching { player.currentPosition }.getOrNull()?.takeIf { it > 0L }?.let { lastKnownVodPositionMs = it }
                    _error.value = context.getString(com.nova.iptv.R.string.player_error_decoder)
                } else if (!isLive && player === main && target != null) {
                    cancelVodWatchdog()
                    val pos = runCatching { player.currentPosition }.getOrNull()?.takeIf { it > 0L }
                    if (pos != null) {
                        lastKnownVodPositionMs = pos
                    }
                    if (PlaybackRetryPolicy.isRetryable(error)) {
                        scheduleVodRetry(player, target)
                    } else {
                        cancelVodRetry()
                        _error.value = when (UserErrorPolicy.classify(error)) {
                            UserErrorKind.UNAUTHORIZED -> context.getString(
                                com.nova.iptv.R.string.player_error_provider_rejected,
                            )
                            else -> UserErrorPolicy.safeMessage(
                                error,
                                context.getString(com.nova.iptv.R.string.player_error),
                            )
                        }
                    }
                } else {
                    _error.value = when (UserErrorPolicy.classify(error)) {
                        UserErrorKind.UNAUTHORIZED -> context.getString(
                            com.nova.iptv.R.string.player_error_provider_rejected,
                        )
                        else -> UserErrorPolicy.safeMessage(
                            error,
                            context.getString(com.nova.iptv.R.string.player_error),
                        )
                    }
                }
            }
            override fun onTracksChanged(tracks: Tracks) {
                applyAfr(player)
            }
            override fun onRenderedFirstFrame() {
                applyAfr(player)
            }
            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                applyAfr(player)
            }
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!isInternalLifecyclePause) {
                    lifecyclePolicy.reset()
                }
                if (player === main && _target.value?.kind.equals("LIVE", true) == false) {
                    if (playWhenReady && player.playbackState == Player.STATE_BUFFERING) {
                        startVodWatchdog(player)
                    } else if (!playWhenReady) {
                        cancelVodWatchdog()
                    }
                    // VOD items pause at their end (pauseAtEndOfMediaItems) instead of rolling into
                    // the queued next episode. With a next item queued the player never reaches
                    // STATE_ENDED, so this pause is the end of the episode: without it the
                    // next-episode countdown never started whenever autoplay had queued one.
                    if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                        emitCompleted(player)
                    }
                }
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                val target = _target.value
                val isLive = target?.kind.equals("LIVE", true)
                if (playbackState == Player.STATE_READY) {
                    applyAfr(player)
                    if (isLive && player === main) {
                        livePlayerReady(player)
                        _isLiveSeekable.value = player.isCurrentMediaItemSeekable
                    } else if (!isLive && player === main) {
                        vodPlayerReady(player)
                    }
                }
                if (playbackState == Player.STATE_BUFFERING && !isLive && player === main && player.playWhenReady) {
                    startVodWatchdog(player)
                } else if (playbackState != Player.STATE_BUFFERING) {
                    cancelVodWatchdog()
                }
                if (playbackState == Player.STATE_ENDED) {
                    if (isLive && player === main) {
                        _isLiveSeekable.value = false
                        scheduleLiveRetry(player, LivePlayerRole.MAIN)
                    } else {
                        emitCompleted(player)
                    }
                }
            }
        }
        mainListener = listener
        player.addListener(listener)
    }

    private fun attachPreviewListener(player: ExoPlayer) {
        detachPreviewListener()
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                Timber.e(error, "preview player error")
                if (player === preview) scheduleLiveRetry(player, LivePlayerRole.PREVIEW)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY && player === preview) {
                    livePlayerReady(player)
                } else if (playbackState == Player.STATE_ENDED && player === preview) {
                    scheduleLiveRetry(player, LivePlayerRole.PREVIEW)
                }
            }
        }
        previewListener = listener
        previewListenerPlayer = player
        player.addListener(listener)
    }

    private fun detachPreviewListener(player: ExoPlayer? = null) {
        val attached = previewListenerPlayer
        val listener = previewListener
        if (attached != null && listener != null && (player == null || attached === player)) {
            attached.removeListener(listener)
            previewListener = null
            previewListenerPlayer = null
        }
    }

    private fun sameStream(a: String?, b: String?): Boolean {
        if (a.isNullOrBlank() || b.isNullOrBlank()) return false
        return a == b
    }

    private fun attachMultiViewListener(player: ExoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                Timber.w(error, "multi-view player error")
                if (multi.any { it === player }) scheduleLiveRetry(player, LivePlayerRole.MULTIVIEW)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY && multi.any { it === player }) {
                    livePlayerReady(player)
                } else if (playbackState == Player.STATE_ENDED && multi.any { it === player }) {
                    scheduleLiveRetry(player, LivePlayerRole.MULTIVIEW)
                }
            }
        }
        multiListeners[player] = listener
        player.addListener(listener)
    }

    private fun detachMultiViewListener(player: ExoPlayer) {
        multiListeners.remove(player)?.let(player::removeListener)
    }

    private fun scheduleLiveRetry(player: ExoPlayer, role: LivePlayerRole) {
        if (!isCurrentLivePlayer(player, role)) return
        if (liveRetryRunnables.containsKey(player)) return
        val attempt = (liveRetryAttempts[player] ?: 0) + 1
        if (attempt > 5) {
            liveRetryAttempts.remove(player)
            if (role == LivePlayerRole.MAIN) {
                _error.value = context.getString(com.nova.iptv.R.string.player_live_disconnected)
            }
            return
        }
        liveRetryAttempts[player] = attempt
        if (role == LivePlayerRole.MAIN) {
            _mainLiveFailures.value = attempt
            mainLiveChannelId()?.let(streamHealth::failed)
        }
        val waitMs = when (attempt) {
            1 -> 750L
            2 -> 1_500L
            3 -> 3_000L
            4 -> 5_000L
            else -> 10_000L
        }
        val retry = Runnable {
            liveRetryRunnables.remove(player)
            if (!isCurrentLivePlayer(player, role)) {
                liveRetryAttempts.remove(player)
                return@Runnable
            }
            runCatching {
                // Start from the provider's current live window. Retaining the
                // old position can repeatedly fail with BehindLiveWindow.
                player.seekToDefaultPosition()
                player.prepare()
                // A preview keeps the play/pause state its host chose ("Autoplay preview" off
                // means paused); only fullscreen and MultiView resume on their own.
                if (role != LivePlayerRole.PREVIEW) player.playWhenReady = true
            }.onFailure {
                Timber.w(it, "live reconnect attempt %d failed", attempt)
                scheduleLiveRetry(player, role)
            }
        }
        liveRetryRunnables[player] = retry
        retryHandler.postDelayed(retry, waitMs)
    }

    private fun livePlayerReady(player: ExoPlayer) {
        cancelLiveRetry(player)
        if (player === main) {
            _mainLiveFailures.value = 0
            mainLiveChannelId()?.let(streamHealth::started)
        }
        if (player === main && _target.value?.kind.equals("LIVE", true)) {
            _error.value = null
            _isLiveSeekable.value = player.isCurrentMediaItemSeekable
        }
    }

    /** The fullscreen live channel's id, for stream-health records (never its URL). */
    private fun mainLiveChannelId(): String? =
        _target.value?.takeIf { it.kind.equals("LIVE", true) }?.let { it.channelId ?: it.id }?.takeIf(String::isNotBlank)

    private fun isCurrentLivePlayer(player: ExoPlayer, role: LivePlayerRole): Boolean =
        when (role) {
            LivePlayerRole.MAIN -> main === player && _target.value?.kind.equals("LIVE", true)
            LivePlayerRole.PREVIEW -> preview === player
            LivePlayerRole.MULTIVIEW -> multi.any { it === player }
        }

    private fun cancelLiveRetry(player: ExoPlayer? = null) {
        if (player == null) {
            liveRetryRunnables.values.forEach { retryHandler.removeCallbacks(it) }
            liveRetryRunnables.clear()
            liveRetryAttempts.clear()
        } else {
            liveRetryRunnables.remove(player)?.let { retryHandler.removeCallbacks(it) }
            liveRetryAttempts.remove(player)
        }
    }

    private fun scheduleVodRetry(player: ExoPlayer, target: PlayTarget) {
        if (player !== main || _target.value?.id != target.id) return
        if (vodRetryRunnable != null) return
        val attempt = vodRetryAttempts + 1
        if (attempt > PlaybackRetryPolicy.MAX_ATTEMPTS) {
            cancelVodRetry()
            _error.value = context.getString(com.nova.iptv.R.string.player_error)
            return
        }
        vodRetryAttempts = attempt
        val waitMs = PlaybackRetryPolicy.backoffDelayMs(attempt)
        val pos = runCatching { player.currentPosition }.getOrNull()?.takeIf { it > 0L }
        if (pos != null) {
            lastKnownVodPositionMs = pos
        }
        val resumePos = PlaybackRetryPolicy.computeVodResumePosition(lastKnownVodPositionMs)
        val retry = Runnable {
            vodRetryRunnable = null
            if (main !== player || _target.value?.id != target.id) {
                vodRetryAttempts = 0
                return@Runnable
            }
            runCatching {
                applyPlayerHeaders(player, lastHeaders)
                val item = mediaItem(
                    url = target.url.orEmpty(),
                    title = target.title.orEmpty(),
                    headers = lastHeaders,
                    live = false,
                    mediaId = target.id,
                )
                player.setMediaItem(item)
                if (resumePos > 0L) {
                    player.seekTo(resumePos)
                }
                player.prepare()
                player.playWhenReady = true
            }.onFailure {
                Timber.w(it, "VOD reconnect attempt %d failed", attempt)
                scheduleVodRetry(player, target)
            }
        }
        vodRetryRunnable = retry
        retryHandler.postDelayed(retry, waitMs)
    }

    private fun startVodWatchdog(player: ExoPlayer) {
        if (vodWatchdogRunnable != null || isAttachingSubtitle(player)) return
        val pos = runCatching { player.currentPosition }.getOrNull()?.takeIf { it > 0L }
        if (pos != null) {
            lastKnownVodPositionMs = pos
        }
        val watchdog = Runnable {
            vodWatchdogRunnable = null
            if (player !== main || _target.value?.kind.equals("LIVE", true) == true) return@Runnable
            if (player.playbackState == Player.STATE_BUFFERING && player.playWhenReady) {
                val target = _target.value ?: return@Runnable
                val attempt = vodRetryAttempts + 1
                if (attempt > PlaybackRetryPolicy.MAX_ATTEMPTS) {
                    cancelVodRetry()
                    _error.value = context.getString(com.nova.iptv.R.string.player_error)
                    return@Runnable
                }
                vodRetryAttempts = attempt
                Timber.w("VOD buffering stall watchdog triggered (attempt %d/5)", attempt)
                val resumePos = PlaybackRetryPolicy.computeVodResumePosition(lastKnownVodPositionMs)
                runCatching {
                    applyPlayerHeaders(player, lastHeaders)
                    val item = mediaItem(
                        url = target.url.orEmpty(),
                        title = target.title.orEmpty(),
                        headers = lastHeaders,
                        live = false,
                        mediaId = target.id,
                    )
                    player.setMediaItem(item)
                    if (resumePos > 0L) {
                        player.seekTo(resumePos)
                    }
                    player.prepare()
                    player.playWhenReady = true
                }.onFailure {
                    Timber.w(it, "VOD watchdog re-prepare failed")
                    scheduleVodRetry(player, target)
                }
                startVodWatchdog(player)
            }
        }
        vodWatchdogRunnable = watchdog
        retryHandler.postDelayed(watchdog, PlaybackRetryPolicy.WATCHDOG_TIMEOUT_MS)
    }

    private fun cancelVodWatchdog() {
        vodWatchdogRunnable?.let { retryHandler.removeCallbacks(it) }
        vodWatchdogRunnable = null
    }

    private fun vodPlayerReady(player: ExoPlayer) {
        cancelVodRetry()
        if (player === main && _target.value?.kind.equals("LIVE", true) == false) {
            _error.value = null
            val pos = runCatching { player.currentPosition }.getOrNull()?.takeIf { it > 0L }
            if (pos != null) {
                lastKnownVodPositionMs = pos
            }
        }
    }

    private fun cancelVodRetry() {
        cancelVodWatchdog()
        vodRetryRunnable?.let { retryHandler.removeCallbacks(it) }
        vodRetryRunnable = null
        vodRetryAttempts = 0
    }

    fun zap(url: String, title: String, headers: Map<String, String>) {
        cancelLiveRetry()
        cancelVodRetry()
        _error.value = null
        val player = mainPlayer(EngineKind.LIVE)
        rememberHeaders(headers)
        applyPlayerHeaders(player, lastHeaders)
        val item = mediaItem(url, title, lastHeaders, live = true)
        player.setMediaItem(item)
        applyTunneling(player, EngineKind.LIVE)
        player.prepare()
        player.playWhenReady = true
    }

    fun seekTo(positionMs: Long) {
        val player = main ?: return
        runCatching {
            if (player.playbackState == Player.STATE_IDLE) return
            if (player.isCurrentMediaItemLive && !player.isCurrentMediaItemSeekable) return
            val duration = player.duration.takeUnless { it == C.TIME_UNSET || it < 0 } ?: Long.MAX_VALUE
            val target = positionMs.coerceIn(0L, duration)
            player.seekTo(target)
            if (_target.value?.kind.equals("LIVE", true) == false) {
                lastKnownVodPositionMs = target
            }
        }.onFailure { Timber.w(it, "seekTo failed") }
    }

    /** Serialises preview requests: one host's lease swap must not interleave with another's. */
    private val previewMutex = kotlinx.coroutines.sync.Mutex()

    /**
     * Starts or re-targets the shared preview decoder. Calls are serialised: a request that
     * suspends while acquiring its provider lease cannot interleave with a second request and
     * overwrite (leak) its lease or player.
     */
    suspend fun previewPlayer(
        url: String,
        headers: Map<String, String>,
        autoPlay: Boolean = settings.settings.value.autoplayPreview,
        playlistId: String? = null,
        channelId: String? = null,
        label: String? = null,
    ): ExoPlayer? = previewMutex.withLock {
        previewPlayerSerialized(url, headers, autoPlay, playlistId, channelId, label)
    }

    private suspend fun previewPlayerSerialized(
        url: String,
        headers: Map<String, String>,
        autoPlay: Boolean,
        playlistId: String?,
        channelId: String?,
        label: String?,
    ): ExoPlayer? {
        if (!settings.settings.value.preview) return null
        if (budget.mode == PlayerBudget.Mode.MULTIVIEW) return null
        // Fullscreen already owns a decoder — do not spin up a second preview
        // while the player screen is open (Home can stay composed underneath).
        if (main != null) return null
        if (previewHandoff) return preview
        val existing = preview
        // A player demoted from fullscreen is already streaming this URL, but its fullscreen
        // lease was released when the player screen closed. Re-register that live connection
        // (forced: it exists whether or not the limit allows it) so the coordinator's count
        // stays true; the same-URL branch below then keeps the decoder and honours autoPlay.
        val sameUrl = existing != null && sameStream(previewUrl, url)
        // First bind after a demotion: the host may still be asking for the channel it showed
        // before the user zapped in fullscreen. Keep the running stream for this one call so the
        // host can catch up (Home does, via demotedPreviewChannelId()) instead of reconnecting
        // to the old channel and then back again.
        val pinnedId = demotedChannelId.takeIf { demotedPinPending }
        demotedPinPending = false
        // Also covers the host asking for the pinned channel itself under a differently resolved
        // URL string: it is the same channel, so keep the connection rather than reconnect.
        val keepDemoted = existing != null && !sameUrl && pinnedId != null
        val alreadyStreaming = sameUrl || keepDemoted
        val leaseChannelId = if (keepDemoted) pinnedId else channelId
        if (!playlistId.isNullOrBlank()) {
            if (previewLease?.channelId != leaseChannelId || previewLease?.playlistId != playlistId) {
                releasePreviewLease()
                val result = coordinator.acquire(
                    playlistId = playlistId,
                    source = ConnectionSource.PREVIEW,
                    channelId = leaseChannelId.orEmpty(),
                    label = label ?: "Preview",
                    force = alreadyStreaming,
                )
                if (result is LeaseAcquireResult.Denied) {
                    releasePreview()
                    return null
                }
                if (result is LeaseAcquireResult.Granted) {
                    previewLease = result.lease
                } else if (result is LeaseAcquireResult.Warning) {
                    previewLease = result.lease
                }
            }
        }
        val demoted = existing.takeIf { keepDemoted }
        if (demoted != null) {
            // The host now asks for this very channel: remember its URL string so its later
            // requests match the same-URL branch instead of reconnecting.
            if (channelId == pinnedId) previewUrl = url
            demoted.volume = if (autoPlay) 1f else 0f
            demoted.playWhenReady = autoPlay
            _previewAlive.value = true
            return demoted
        }
        if (existing != null) {
            existing.volume = if (autoPlay) 1f else 0f
            rememberHeaders(headers)
            applyPlayerHeaders(existing, lastHeaders)
            if (previewUrl != url) {
                cancelLiveRetry(existing)
                val switched = existing.runCatching {
                    setMediaItem(mediaItem(url, "preview", lastHeaders, live = true))
                    prepare()
                }.isSuccess
                if (!switched) return existing
                previewUrl = url
                demotedChannelId = null
            } else if (existing.playbackState == Player.STATE_IDLE) {
                // A previous live request may have exhausted its retries. A
                // later preview request should be able to re-open that same URL.
                runCatching {
                    existing.seekToDefaultPosition()
                    existing.prepare()
                }
            }
            existing.playWhenReady = autoPlay
            _previewAlive.value = true
            return existing
        }
        if (!budget.acquirePreview()) {
            releasePreviewLease()
            return null
        }
        val p = buildPlayer(role = PlayerRole.PREVIEW).also {
            preview = it
            ensureStallWatchdog()
        }
        attachPreviewListener(p)
        p.volume = if (autoPlay) 1f else 0f
        rememberHeaders(headers)
        applyPlayerHeaders(p, lastHeaders)
        p.runCatching {
            setMediaItem(mediaItem(url, "preview", lastHeaders, live = true))
            prepare()
        }.onFailure {
            Timber.w(it, "preview prepare failed")
            cancelLiveRetry(p)
            detachPreviewListener(p)
            runCatching { p.release() }
            forgetHttp(p)
            preview = null
            budget.releasePreview()
            releasePreviewLease()
            return null
        }
        previewUrl = url
        p.playWhenReady = autoPlay
        _previewAlive.value = true
        return p
    }

    fun releasePreview() {
        releasePreviewLease()
        if (previewHandoff) {
            _previewAlive.value = false
            return
        }
        val dying = preview
        cancelLiveRetry(dying)
        detachPreviewListener(dying)
        dying?.runCatching {
            stop()
            release()
        }
        forgetHttp(dying)
        preview = null
        previewUrl = null
        demotedChannelId = null
        demotedPinPending = false
        _previewAlive.value = false
        budget.releasePreview()
        checkStallWatchdogGated()
    }

    fun createMultiView(count: Int): List<ExoPlayer> {
        releasePreview()
        // Multi-view owns the decoder budget. Release a fullscreen decoder first
        // so navigation from Player cannot race the new tile players.
        if (budget.mode == PlayerBudget.Mode.FULLSCREEN) releaseMain()
        val granted = budget.acquireMultiView(count)
        if (granted == 0) return emptyList()
        releaseMultiViewInternal(keepBudget = true)
        repeat(granted) {
            // Tile players must not compete for Android audio focus. Requesting
            // focus from each player pauses the previously prepared tile.
            val player = buildPlayer(
                role = PlayerRole.MULTIVIEW,
                kind = EngineKind.LIVE,
                handleAudioFocus = false,
                multiViewCount = granted,
            )
            // Prefer a rendition close to the actual tile size. Fixed-quality
            // provider URLs may exceed this, while adaptive HLS/DASH masters
            // avoid needlessly downloading and decoding four 4K renditions.
            val maxVideoSize = MultiViewPlaybackPolicy.adaptiveVideoSize(granted)
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setMaxVideoSize(maxVideoSize.width, maxVideoSize.height)
                .setMaxVideoBitrate(MultiViewPlaybackPolicy.adaptiveMaxBitrate(granted))
                .build()
            multi += player
            attachMultiViewListener(player)
        }
        return multi.toList()
    }

    fun playMultiView(
        player: ExoPlayer,
        url: String,
        title: String,
        headers: Map<String, String>,
    ) {
        cancelLiveRetry(player)
        val isolated = StreamHeaders.snapshot(headers)
        applyPlayerHeaders(player, isolated)
        player.setMediaItem(mediaItem(url, title, isolated, live = true))
        player.prepare()
        player.playWhenReady = true
    }

    fun dropMultiViewTo(n: Int) {
        while (multi.size > n) {
            val dropped = multi.removeAt(multi.lastIndex)
            cancelLiveRetry(dropped)
            detachMultiViewListener(dropped)
            runCatching { dropped.release() }
            forgetHttp(dropped)
        }
        budget.dropMultiViewTo(multi.size)
    }

    fun releaseMultiView() {
        releaseMultiViewInternal(keepBudget = false)
    }

    private fun releaseMultiViewInternal(keepBudget: Boolean) {
        multi.forEach { player ->
            cancelLiveRetry(player)
            detachMultiViewListener(player)
            runCatching { player.release() }
            forgetHttp(player)
        }
        multi.clear()
        if (!keepBudget) budget.releaseMultiView()
    }

    /**
     * Pauses or keeps the main player as the activity stops. Preview and Multi-View are released
     * by the caller (MainActivity) unless the stop is a configuration change, so a recreated
     * screen can re-adopt the running preview instead of reconnecting.
     */
    fun onActivityStop(keepPlaying: Boolean, isCasting: Boolean = this.isCasting) {
        val playWhenReady = main?.playWhenReady == true
        val decision = lifecyclePolicy.onActivityStop(keepPlaying, playWhenReady, isCasting)
        if (decision.shouldPause) {
            cancelLiveRetry(main)
            isInternalLifecyclePause = true
            try {
                main?.playWhenReady = false
            } finally {
                isInternalLifecyclePause = false
            }
        }
    }

    fun onActivityStart(inPip: Boolean = false, isCasting: Boolean = this.isCasting) {
        val hasPlayer = main != null
        val decision = lifecyclePolicy.onActivityStart(hasPlayer, inPip, isCasting)
        if (decision.shouldResume) {
            isInternalLifecyclePause = true
            try {
                main?.playWhenReady = true
            } finally {
                isInternalLifecyclePause = false
            }
        }
    }

    fun pause() {
        lifecyclePolicy.reset()
        main?.playWhenReady = false
    }

    fun resume() {
        lifecyclePolicy.reset()
        main?.playWhenReady = true
    }

    fun userPauseOrPlay(play: Boolean) {
        lifecyclePolicy.reset()
        val p = attachablePlayer() ?: return
        p.playWhenReady = play
    }

    fun releaseMain() {
        lifecyclePolicy.reset()
        val dying = main
        cancelLiveRetry(dying)
        // A failure count left from a stream that is gone would make the next player screen
        // switch to a backup source as soon as it starts observing.
        _mainLiveFailures.value = 0
        cancelVodRetry()
        dying?.runCatching {
            stop()
            clearVideoSurface()
            clearMediaItems()
            release()
        }
        forgetHttp(dying)
        main = null
        mainListener = null
        engineKind = null
        _isPlaying.value = false
        _target.value = null
        _miniPlayerTarget.value = null
        _isLiveSeekable.value = false
        _preferredDisplayModeId.value = 0
        budget.releaseFullscreen()
        checkStallWatchdogGated()
    }

    fun currentPreviewPlayer(): ExoPlayer? = preview
    fun currentMainPlayer(): ExoPlayer? = main

    /** Channel a player demoted from fullscreen is still showing, or null when there is none. */
    fun demotedPreviewChannelId(): String? = demotedChannelId.takeIf { preview != null }

    /** Frees decoder/buffer pressure immediately while navigation disposes the view. */
    fun stopMain() {
        lifecyclePolicy.reset()
        cancelLiveRetry(main)
        _mainLiveFailures.value = 0
        cancelVodRetry()
        main?.runCatching {
            playWhenReady = false
            stop()
            clearMediaItems()
        }
        _isPlaying.value = false
        _miniPlayerTarget.value = null
        checkStallWatchdogGated()
    }

    fun retry() {
        val t = _target.value ?: return
        val url = t.url.orEmpty()
        if (url.isNotBlank()) {
            val retryTarget = if (!t.kind.equals("LIVE", true)) {
                val pos = runCatching { main?.currentPosition }.getOrNull()?.takeIf { it > 0L } ?: lastKnownVodPositionMs
                val resumePos = PlaybackRetryPolicy.computeVodResumePosition(pos)
                t.copy(resumeMs = resumePos)
            } else t
            play(retryTarget, lastHeaders)
        } else {
            main?.prepare()
            main?.playWhenReady = true
        }
    }

    fun seekBy(deltaMs: Long) {
        val player = main ?: return
        runCatching {
            if (player.playbackState == Player.STATE_IDLE) return
            if (player.isCurrentMediaItemLive && !player.isCurrentMediaItemSeekable) return
            val duration = player.duration.takeUnless { it == C.TIME_UNSET || it < 0 } ?: Long.MAX_VALUE
            val target = (player.currentPosition + deltaMs).coerceIn(0L, duration)
            player.seekTo(target)
            if (_target.value?.kind.equals("LIVE", true) == false) {
                lastKnownVodPositionMs = target
            }
        }.onFailure { Timber.w(it, "seekBy failed") }
    }

    fun setAspectFit() = applyAspect(mainPlayer())

    fun applyAspect(player: ExoPlayer) {
        // Surface view scaling is applied by PlayerView / Compose wrapper using videoScalingMode.
        player.videoScalingMode = when (settings.settings.value.aspect) {
            com.nova.iptv.domain.model.AspectMode.FILL -> C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
            else -> C.VIDEO_SCALING_MODE_SCALE_TO_FIT
        }
    }

    fun currentTracks(): Tracks? = main?.currentTracks

    /** What the main player is decoding now, for the Stream info panel; null when nothing plays. */
    fun streamStats(): StreamStats? {
        val player = main ?: return null
        return runCatching {
            val video = player.videoFormat
            val audio = player.audioFormat
            StreamStats(
                width = video?.width?.takeIf { it > 0 } ?: 0,
                height = video?.height?.takeIf { it > 0 } ?: 0,
                frameRate = video?.frameRate?.takeIf { it > 0f } ?: 0f,
                videoMime = video?.sampleMimeType,
                videoCodecs = video?.codecs,
                videoBitrate = video?.let { maxOf(it.bitrate, it.averageBitrate, it.peakBitrate) } ?: 0,
                audioMime = audio?.sampleMimeType,
                audioCodecs = audio?.codecs,
                audioChannels = audio?.channelCount?.takeIf { it > 0 } ?: 0,
                audioLanguage = audio?.language,
                droppedFrames = player.videoDecoderCounters?.droppedBufferCount ?: 0,
                bufferedMs = player.totalBufferedDuration,
            )
        }.getOrNull()
    }

    fun selectAudio(groupIndex: Int, trackIndex: Int) {
        val player = main ?: return
        val groups = player.currentTracks.groups
        if (groupIndex !in groups.indices) return
        val group = groups[groupIndex]
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setOverrideForType(
                androidx.media3.common.TrackSelectionOverride(group.mediaTrackGroup, trackIndex),
            )
            .build()
    }

    fun selectSubtitle(groupIndex: Int, trackIndex: Int) {
        val player = main ?: return
        val groups = player.currentTracks.groups
        if (groupIndex !in groups.indices) return
        val group = groups[groupIndex]
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .setOverrideForType(
                androidx.media3.common.TrackSelectionOverride(group.mediaTrackGroup, trackIndex),
            )
            .build()
    }

    fun selectVideo(groupIndex: Int, trackIndex: Int) {
        val player = main ?: return
        val groups = player.currentTracks.groups
        if (groupIndex !in groups.indices) return
        val group = groups[groupIndex]
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setOverrideForType(
                androidx.media3.common.TrackSelectionOverride(group.mediaTrackGroup, trackIndex),
            )
            .build()
    }

    fun clearVideoOverride() {
        val player = main ?: return
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            .build()
    }

    fun clearSubtitle() {
        val player = main ?: return
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .build()
    }

    /** Returns true when subtitles were enabled, false when disabled, or null when unavailable. */
    fun toggleSubtitle(): Boolean? {
        val player = main ?: return null
        val groups = player.currentTracks.groups
        val selected = groups.any { group ->
            group.type == C.TRACK_TYPE_TEXT && (0 until group.length).any { tIdx ->
                group.isTrackSelected(tIdx) && !isDummySubtitle(group.getTrackFormat(tIdx))
            }
        }
        if (selected) {
            clearSubtitle()
            return false
        }
        var candidateGroup = -1
        var candidateTrack = -1
        groups.forEachIndexed { groupIndex, group ->
            if (candidateGroup < 0 && group.type == C.TRACK_TYPE_TEXT) {
                val trackIndex = (0 until group.length).firstOrNull { tIdx ->
                    group.isTrackSupported(tIdx) && !isDummySubtitle(group.getTrackFormat(tIdx))
                }
                if (trackIndex != null) {
                    candidateGroup = groupIndex
                    candidateTrack = trackIndex
                }
            }
        }
        if (candidateGroup < 0) return null
        selectSubtitle(candidateGroup, candidateTrack)
        return true
    }

    /**
     * Attaches a downloaded subtitle to the playing item and waits until the player confirms the
     * track is selected and the replacement is ready to play.
     *
     * Only attaches while the item is still [expectedMediaId]: a download that finishes after the
     * user moved to another movie or episode must never attach there. If the replacement cannot
     * be confirmed, restore the previous source and subtitle selection for that item.
     */
    suspend fun attachSideloadedSubtitle(
        uri: android.net.Uri,
        language: String,
        label: String,
        expectedMediaId: String,
        timeoutMs: Long = SIDELOAD_CONFIRM_TIMEOUT_MS,
    ): SideloadResult = withContext(Dispatchers.Main.immediate) {
        subtitleAttachMutex.withLock {
            attachSubtitleToCurrentItem(uri, language, label, expectedMediaId, timeoutMs)
        }
    }

    private fun isAttachingSubtitle(player: ExoPlayer): Boolean =
        player === main && attachingSubtitleItem?.let { it == player.currentMediaItem } == true

    private suspend fun attachSubtitleToCurrentItem(
        uri: android.net.Uri,
        language: String,
        label: String,
        expectedMediaId: String,
        timeoutMs: Long,
    ): SideloadResult {
        val player = main ?: return SideloadResult.NO_PLAYER
        val original = player.currentMediaItem ?: return SideloadResult.NO_PLAYER
        if (!SideloadTarget.matches(original.mediaId, expectedMediaId)) {
            Timber.w("sideload subtitle skipped: playback moved to another item")
            return SideloadResult.WRONG_ITEM
        }
        // The cached file's extension reflects its validated content (.srt, .vtt or .ass).
        val mime = SubtitleFormat.forExtension(uri.lastPathSegment.orEmpty().substringAfterLast('.', ""))
            ?.mimeType
            ?: MimeTypes.APPLICATION_SUBRIP
        val trackId = "${SubtitleTrackMatcher.ID_PREFIX}${System.nanoTime()}"
        val config = MediaItem.SubtitleConfiguration.Builder(uri)
            .setId(trackId)
            .setMimeType(mime)
            .setLanguage(language)
            .setLabel(label)
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
            .build()
        val replacement = original.buildUpon().setSubtitleConfigurations(listOf(config)).build()
        val previousSelection = player.trackSelectionParameters
        val outcome = CompletableDeferred<SideloadResult>()
        var selectionForced = false
        fun evaluate(tracks: Tracks) {
            if (outcome.isCompleted) return
            if (!isAttachingSubtitle(player)) return
            val match = SubtitleTrackMatcher.find(textTracks(tracks), trackId, label, language) ?: return
            when {
                !match.supported -> outcome.complete(SideloadResult.UNSUPPORTED)
                match.selected -> if (player.playbackState == Player.STATE_READY) {
                    outcome.complete(SideloadResult.ATTACHED)
                }
                !selectionForced -> {
                    // Another text track (e.g. an embedded one) won the default selection.
                    selectionForced = true
                    runCatching {
                        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                            .setOverrideForType(
                                androidx.media3.common.TrackSelectionOverride(
                                    tracks.groups[match.groupIndex].mediaTrackGroup,
                                    match.trackIndex,
                                ),
                            )
                            .build()
                    }
                }
            }
        }
        val listener = object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) = evaluate(tracks)

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) evaluate(player.currentTracks)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (mediaItem != replacement) outcome.complete(SideloadResult.WRONG_ITEM)
            }

            override fun onPlayerError(error: PlaybackException) {
                if (isAttachingSubtitle(player)) {
                    Timber.w("sideload subtitle playback error: %s", error.errorCodeName)
                    outcome.complete(SideloadResult.ERROR)
                }
            }
        }
        cancelVodRetry()
        attachingSubtitleItem = replacement
        player.addListener(listener)
        try {
            val result = awaitSubtitleAttachment(outcome, timeoutMs, restoreIfCurrent = {
                if (isAttachingSubtitle(player)) {
                    // Recovery for the restored item belongs to the normal playback listener.
                    attachingSubtitleItem = null
                    runCatching {
                        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, C.TRACK_TYPE_TEXT in previousSelection.disabledTrackTypes)
                            .setPreferredTextLanguages(*previousSelection.preferredTextLanguages.toTypedArray())
                            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                            .apply {
                                previousSelection.overrides.values.filter { it.type == C.TRACK_TYPE_TEXT }
                                    .forEach { addOverride(it) }
                            }
                            .build()
                        reloadCurrentItem(player, original)
                    }.onFailure {
                        Timber.w("sideload subtitle restore failed: %s", it.javaClass.simpleName)
                        _error.value = context.getString(com.nova.iptv.R.string.player_error)
                    }
                }
            }) {
                runCatching {
                    reloadCurrentItem(player, replacement)
                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                        .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                        .setPreferredTextLanguage(language)
                        .build()
                    evaluate(player.currentTracks)
                }.onFailure {
                    Timber.w("sideload subtitle failed: %s", it.javaClass.simpleName)
                    outcome.complete(SideloadResult.ERROR)
                }
            }
            if (result != SideloadResult.ATTACHED) Timber.w("sideload subtitle not confirmed: %s", result)
            return result
        } finally {
            attachingSubtitleItem = null
            player.removeListener(listener)
            if (player === main && engineKind == EngineKind.VOD &&
                player.playbackState == Player.STATE_BUFFERING && player.playWhenReady
            ) {
                startVodWatchdog(player)
            }
        }
    }

    /**
     * Replaces the playing item with [item] and reloads it at the current position, keeping the
     * rest of the playlist (e.g. a queued next episode).
     *
     * replaceMediaItem() cannot add a subtitle: ProgressiveMediaSource.canUpdateMediaItem() only
     * compares the URI, cache key and image duration (MergingMediaSource asks its first child), so
     * the player updates the item in place and the new subtitle source is never created.
     * setMediaItems() builds new sources, which costs a short rebuffer but actually loads it.
     */
    private fun reloadCurrentItem(player: ExoPlayer, item: MediaItem) {
        val index = player.currentMediaItemIndex
        val position = player.currentPosition
        val items = List(player.mediaItemCount) { i -> if (i == index) item else player.getMediaItemAt(i) }
        player.setMediaItems(items, index, position)
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
    }

    /**
     * A text-track choice belongs to the item it was made on (e.g. a side-loaded subtitle forced
     * on): never carry it into the next movie or episode.
     */
    private fun clearTextOverrides(player: ExoPlayer) {
        runCatching {
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .build()
        }
    }

    /** Text tracks of [tracks], excluding the placeholder subtitle every item is prepared with. */
    private fun textTracks(tracks: Tracks): List<TextTrackInfo> = buildList {
        tracks.groups.forEachIndexed { groupIndex, group ->
            if (group.type != C.TRACK_TYPE_TEXT) return@forEachIndexed
            for (trackIndex in 0 until group.length) {
                val format = group.getTrackFormat(trackIndex)
                if (isDummySubtitle(format)) continue
                add(
                    TextTrackInfo(
                        groupIndex = groupIndex,
                        trackIndex = trackIndex,
                        id = format.id,
                        label = format.label,
                        language = format.language,
                        supported = group.isTrackSupported(trackIndex),
                        selected = group.isTrackSelected(trackIndex),
                    ),
                )
            }
        }
    }

    fun openExternal(url: String, packageName: String?): Boolean {
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(android.net.Uri.parse(url), "video/*")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (!packageName.isNullOrBlank()) setPackage(packageName)
            }
            context.startActivity(intent)
            true
        }.onFailure {
            // Do not log the stream URL: Xtream credentials may be embedded in it.
            Timber.e(it, "external player launch failed package=%s", packageName ?: "chooser")
        }.getOrDefault(false)
    }

    private fun buildPlayer(
        role: PlayerRole,
        kind: EngineKind = EngineKind.VOD,
        handleAudioFocus: Boolean = true,
        multiViewCount: Int = 0,
    ): ExoPlayer {
        val s = settings.settings.value
        val buffer = when {
            role != PlayerRole.FULLSCREEN -> BufferSize.SMALL
            kind == EngineKind.LIVE -> s.liveBufferSize
            else -> s.bufferSize
        }
        val (min, max, play, rebuffer) = loadControlFor(
            size = buffer,
            role = role,
            live = kind == EngineKind.LIVE,
            multiViewCount = multiViewCount,
        )
        val loadControlBuilder = DefaultLoadControl.Builder()
            .setBufferDurationsMs(min, max, play, rebuffer)
        if (role == PlayerRole.FULLSCREEN && kind == EngineKind.VOD) {
            // See VodBufferPolicy: keep the connection busy, bound memory by bytes.
            loadControlBuilder
                .setTargetBufferBytes(VodBufferPolicy.profile(buffer, LowRam.isLowRam).targetBytes)
                .setPrioritizeTimeOverSizeThresholds(false)
        } else if (role == PlayerRole.MULTIVIEW || role == PlayerRole.FULLSCREEN) {
            // Do not let a byte-count shortcut leave high-bitrate tiles with
            // less than the requested time cushion.
            loadControlBuilder.setPrioritizeTimeOverSizeThresholds(true)
        }
        // A preview can be adopted as the fullscreen player, and a LoadControl cannot be swapped
        // after build. Give previews the fullscreen live thresholds up front, capped to the small
        // preview cushion until tryPromotePreview() lifts the cap.
        val promotable = if (role == PlayerRole.PREVIEW) {
            val (fullMin, fullMax, fullPlay, fullRebuffer) = loadControlFor(
                size = s.liveBufferSize,
                role = PlayerRole.FULLSCREEN,
                live = true,
                multiViewCount = 0,
            )
            PromotableLoadControl(
                full = DefaultLoadControl.Builder()
                    .setBufferDurationsMs(fullMin, fullMax, fullPlay, fullRebuffer)
                    .setPrioritizeTimeOverSizeThresholds(true)
                    .build(),
                preview = PreviewBufferPolicy(minMs = min, maxMs = max, playMs = play, rebufferMs = rebuffer),
            )
        } else {
            null
        }
        val loadControl: LoadControl = promotable ?: loadControlBuilder.build()
        val http = OkHttpDataSource.Factory(streamHttp).setUserAgent(StreamHeaders.DEFAULT_UA)
        // Recordings use file:// or content:// URIs, while provider streams use HTTP.
        // Each player owns a factory so default UA/Referer cannot leak across tiles.
        val finalDataSourceFactory = DefaultDataSource.Factory(context, http)

        val extractorsFactory = DefaultExtractorsFactory()
            .setTsExtractorFlags(
                DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
                DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS,
            )
        val baseMediaSourceFactory = DefaultMediaSourceFactory(context, extractorsFactory)
            .setDataSourceFactory(finalDataSourceFactory)
        val syncMediaSourceFactory = object : androidx.media3.exoplayer.source.MediaSource.Factory by baseMediaSourceFactory {
            override fun createMediaSource(mediaItem: androidx.media3.common.MediaItem): androidx.media3.exoplayer.source.MediaSource {
                val upstream = baseMediaSourceFactory.createMediaSource(mediaItem)
                return SyncMediaSource(
                    upstream = upstream,
                    audioDelayProvider = { currentAudioDelayMs.value },
                    subtitleDelayProvider = { currentSubtitleDelayMs.value }
                )
            }
        }
        val afrOn = when {
            role != PlayerRole.FULLSCREEN -> false
            kind == EngineKind.LIVE -> s.liveAfr
            else -> s.afr
        }
        val builder = ExoPlayer.Builder(context, SurfaceSafeRenderersFactory(context))
            .setLoadControl(loadControl)
            .setMediaSourceFactory(syncMediaSourceFactory)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                handleAudioFocus,
            )
            .setHandleAudioBecomingNoisy(true)
            .setSeekBackIncrementMs(s.seekStepSec * 1000L)
            .setSeekForwardIncrementMs(s.seekStepSec * 1000L)
        return builder.build()
            .also { player ->
                synchronized(httpByPlayer) { httpByPlayer[player] = http }
                if (promotable != null) promotableLoadControls[player] = promotable
                // Media3 1.5: playlist preload is a player property, not a Builder method.
                if (role == PlayerRole.FULLSCREEN && kind == EngineKind.VOD) {
                    player.preloadConfiguration = ExoPlayer.PreloadConfiguration(5_000_000L)
                }
                player.videoChangeFrameRateStrategy =
                    if (afrOn) C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS
                    else C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF
                player.volume = 1f
            }
    }

    private fun mediaItem(
        url: String,
        title: String,
        headers: Map<String, String>,
        live: Boolean = false,
        mediaId: String = "",
    ): MediaItem {
        val mime = when {
            url.contains(".mpd", true) -> MimeTypes.APPLICATION_MPD
            url.contains(".m3u8", true) -> MimeTypes.APPLICATION_M3U8
            url.substringBefore('?').endsWith(".ts", true) -> MimeTypes.VIDEO_MP2T
            else -> null
        }
        val request = MediaItem.RequestMetadata.Builder()
            .setMediaUri(android.net.Uri.parse(url))
            .build()
        val builder = MediaItem.Builder()
            .setUri(url)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(title).build())
            .setRequestMetadata(request)
        if (!live && !title.equals("preview", true)) {
            // Pre-seed a silent dummy subtitle so VOD starts with a MergingMediaSource (the subtitle
            // menu filters it out). Note it does NOT let replaceMediaItem() hot-swap a real
            // subtitle in: that only updates the item in place, so attachSideloadedSubtitle()
            // reloads the item instead (see reloadCurrentItem). URI must use "asset:///" scheme
            // (resolved by DefaultDataSource → AssetDataSource); "file:///android_asset/" is not resolvable.
            builder.setSubtitleConfigurations(listOf(
                MediaItem.SubtitleConfiguration.Builder(android.net.Uri.parse(DUMMY_SUBTITLE_URI))
                    .setId(DUMMY_SUBTITLE_URI)
                    .setMimeType(MimeTypes.APPLICATION_SUBRIP)
                    .setLanguage("und")
                    .setLabel("None")
                    .build()
            ))
        }
        if (mediaId.isNotBlank()) builder.setMediaId(mediaId)
        if (mime != null) builder.setMimeType(mime)
        // Headers live on the per-player OkHttp factory, not on MediaItem.
        if (live) {
            val offset = settings.settings.value.liveTargetOffsetMs
            if (offset > 0) {
                builder.setLiveConfiguration(
                    MediaItem.LiveConfiguration.Builder()
                        .setTargetOffsetMs(offset.toLong())
                        .build(),
                )
            }
        }
        return builder.build()
    }

    private fun applyTunneling(player: ExoPlayer, kind: EngineKind?) {
        val enabled = when (kind) {
            EngineKind.LIVE -> settings.settings.value.liveTunneling
            EngineKind.VOD -> settings.settings.value.vodTunneling
            null -> false
        }
        runCatching {
            // Media3 1.5: setTunnelingEnabled lives on DefaultTrackSelector.Parameters.Builder,
            // not TrackSelectionParameters.Builder. Preview / multi-view pass kind = null.
            val current = player.trackSelectionParameters
            val next = if (current is DefaultTrackSelector.Parameters) {
                current.buildUpon().setTunnelingEnabled(enabled).build()
            } else {
                DefaultTrackSelector.Parameters.Builder()
                    .setTunnelingEnabled(enabled)
                    .build()
            }
            player.trackSelectionParameters = next
        }.onFailure { Timber.w(it, "tunneling apply failed") }
    }

    /**
     * Preferred audio and built-in subtitle languages from Settings. A track picked by hand in the
     * player is an override and still wins for that item. With no subtitle language set, the text
     * renderer is left as it is, so subtitles stay off unless the stream marks a track as forced.
     */
    private fun applyLanguagePreferences(player: ExoPlayer) {
        val s = settings.settings.value
        runCatching {
            val builder = player.trackSelectionParameters.buildUpon()
                .setPreferredAudioLanguage(s.preferredAudioLanguage.ifBlank { null })
                .setPreferredTextLanguage(s.preferredSubtitleLanguage.ifBlank { null })
            if (s.preferredSubtitleLanguage.isNotBlank()) builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            player.trackSelectionParameters = builder.build()
        }
    }

    private fun applyCellularBitrateCap(player: ExoPlayer) {
        val onCellular = cellularObserver.isOnCellular.value
        val capBps = CellularStreamingPolicy.effectiveMaxVideoBitrateBps(
            hasCellularTransport = onCellular,
            hasWifiOrEthernetTransport = !onCellular,
            configuredKbps = settings.settings.value.cellularMaxBitrateKbps,
        )
        runCatching {
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setMaxVideoBitrate(capBps ?: Int.MAX_VALUE)
                .build()
        }.onFailure { Timber.w(it, "cellular bitrate cap apply failed") }
    }

    private fun rememberHeaders(headers: Map<String, String>) {
        lastHeaders = StreamHeaders.snapshot(headers)
        if (lastHeaders.isNotEmpty()) Timber.d("stream headers: %s", lastHeaders.keys)
    }

    private fun applyPlayerHeaders(player: ExoPlayer, headers: Map<String, String>) {
        val factory = synchronized(httpByPlayer) { httpByPlayer[player] } ?: return
        val props = StreamHeaders.requestProperties(headers)
        factory.setUserAgent(StreamHeaders.userAgent(props))
        factory.setDefaultRequestProperties(props)
    }

    private fun forgetHttp(player: ExoPlayer?) {
        if (player == null) return
        synchronized(httpByPlayer) { httpByPlayer.remove(player) }
        promotableLoadControls.remove(player)
    }

    private fun videoFrameRate(player: ExoPlayer): Float {
        val direct = player.videoFormat?.frameRate ?: -1f
        if (direct > 0f) return direct
        for (group in player.currentTracks.groups) {
            if (group.type != C.TRACK_TYPE_VIDEO) continue
            for (i in 0 until group.length) {
                if (group.isTrackSelected(i)) {
                    val rate = group.getTrackFormat(i).frameRate
                    if (rate > 0f) return rate
                }
            }
        }
        return -1f
    }

    fun reapplyAfr() {
        main?.let { applyAfr(it) }
    }

    private fun applyAfr(player: ExoPlayer) {
        val target = _target.value
        val live = target?.kind.equals("LIVE", true) == true
        val s = settings.settings.value
        val enabled = if (live) s.liveAfr else s.afr
        val rate = videoFrameRate(player)
        if (!enabled) {
            _preferredDisplayModeId.value = 0
            return
        }
        if (rate <= 0f) return
        runCatching {
            val dm = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
            val display = dm.getDisplay(Display.DEFAULT_DISPLAY) ?: return
            val modes = display.supportedModes.map {
                DisplayModeSpec(it.modeId, it.physicalWidth, it.physicalHeight, it.refreshRate)
            }
            val modeId = AfrModePolicy.pick(modes, display.mode.modeId, rate)
            Timber.d("AFR prefer mode %d for %.2f fps", modeId, rate)
            _preferredDisplayModeId.value = modeId
        }.onFailure {
            Timber.w(it, "AFR display mode resolution failed")
        }
    }

    private fun loadControlFor(
        size: BufferSize,
        role: PlayerRole,
        live: Boolean,
        multiViewCount: Int,
    ): Quad {
        if (role == PlayerRole.PREVIEW) return Quad(2_000, 5_000, 500, 1_000)
        if (role == PlayerRole.MULTIVIEW) {
            // Four independent 4K buffers can exhaust a 2 GB TV. This is a
            // larger network cushion than preview without the 20-60 second
            // memory cost of four fullscreen live profiles.
            val profile = MultiViewPlaybackPolicy.bufferProfile(multiViewCount)
            return Quad(profile.minMs, profile.maxMs, profile.playMs, profile.rebufferMs)
        }
        if (!live) {
            val vod = VodBufferPolicy.profile(size, LowRam.isLowRam)
            return Quad(vod.minMs, vod.maxMs, vod.playMs, vod.rebufferMs)
        }
        if (LowRam.isLowRam) {
            // Do not give live TV on small boxes only a 2–5 second cushion: one short Wi-Fi dip
            // would stop it.
            return when (size) {
                BufferSize.NONE -> Quad(4_000, 10_000, 1_000, 2_000)
                BufferSize.SMALL -> Quad(8_000, 20_000, 1_500, 3_000)
                BufferSize.MEDIUM -> Quad(12_000, 30_000, 2_000, 4_000)
                BufferSize.LARGE -> Quad(20_000, 45_000, 2_500, 5_000)
            }
        }
        return when (size) {
            BufferSize.NONE -> Quad(800, 3_000, 350, 800)
            BufferSize.SMALL -> Quad(5_000, 15_000, 1_000, 2_000)
            BufferSize.MEDIUM -> Quad(15_000, 30_000, 1_500, 3_000)
            BufferSize.LARGE -> Quad(30_000, 60_000, 2_500, 5_000)
        }
    }

    private data class Quad(val min: Int, val max: Int, val play: Int, val rebuffer: Int)

    private enum class PlayerRole { FULLSCREEN, PREVIEW, MULTIVIEW }
    private enum class LivePlayerRole { MAIN, PREVIEW, MULTIVIEW }
    private enum class EngineKind { LIVE, VOD }

    companion object {
        private const val STALL_TICK_MS = 3_000L
        private const val STREAM_READ_TIMEOUT_S = 15L
        // A selected subtitle can still be waiting for the video to buffer after the reload.
        private const val SIDELOAD_CONFIRM_TIMEOUT_MS = PlaybackRetryPolicy.WATCHDOG_TIMEOUT_MS
        const val DUMMY_SUBTITLE_URI = "asset:///dummy.srt"

        fun isDummySubtitle(id: String?, label: String?, language: String?): Boolean {
            if (id != null && (id.contains("dummy.srt", ignoreCase = true) || id.contains(DUMMY_SUBTITLE_URI, ignoreCase = true))) {
                return true
            }
            return label == "None" && language == "und"
        }

        fun isDummySubtitle(format: androidx.media3.common.Format): Boolean =
            isDummySubtitle(format.id, format.label, format.language)
    }
}
