package com.nova.iptv.ui.player

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.Player
import com.nova.iptv.R
import com.nova.iptv.core.util.newId
import com.nova.iptv.domain.contract.PlaylistCatalog
import com.nova.iptv.domain.contract.EpgCatalog
import com.nova.iptv.domain.contract.RecordingScheduler
import com.nova.iptv.domain.contract.SettingsAccess
import com.nova.iptv.data.billing.PremiumActionGate
import com.nova.iptv.data.player.CatchupUrlBuilder
import com.nova.iptv.data.player.ExternalPlayerPolicy
import com.nova.iptv.data.player.OnlineSubtitleHit
import com.nova.iptv.data.player.OpenSubtitleRanker
import com.nova.iptv.data.player.OpenSubtitlesRepository
import com.nova.iptv.data.player.PlayerManager
import com.nova.iptv.data.player.SubtitleLangs
import com.nova.iptv.data.player.SideloadResult
import com.nova.iptv.data.player.SubtitleFailure
import com.nova.iptv.data.player.SubtitleMediaType
import com.nova.iptv.data.player.SubtitleRequest
import com.nova.iptv.data.player.SubtitleSession
import com.nova.iptv.data.player.SubtitleSessionGuard
import com.nova.iptv.core.util.ArtworkTitle
import com.nova.iptv.core.perf.ConnectionLease
import com.nova.iptv.core.perf.ConnectionSource
import com.nova.iptv.core.perf.LeaseAcquireResult
import com.nova.iptv.core.perf.ProviderConnectionCoordinator
import com.nova.iptv.data.cast.CastDevice
import com.nova.iptv.data.cast.CastLivenessPolicy
import com.nova.iptv.data.cast.CastMediaGateway
import com.nova.iptv.data.cast.CastStreamGateway
import com.nova.iptv.data.cast.CastStreamUrls
import com.nova.iptv.data.player.headersFor
import com.nova.iptv.data.player.StreamResolver
import com.nova.iptv.data.recordings.RecordingRetentionPolicy
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.VodItem
import com.nova.iptv.domain.model.PlaylistType
import com.nova.iptv.domain.model.AspectMode
import com.nova.iptv.domain.model.AppSettings
import com.nova.iptv.domain.model.Episode
import com.nova.iptv.domain.model.NowNext
import com.nova.iptv.domain.model.Recording
import com.nova.iptv.domain.model.RecordingStatus
import com.nova.iptv.domain.model.WatchHistory
import com.nova.iptv.domain.monetization.PremiumFeature
import com.nova.iptv.domain.usecase.ZapChannelUseCase
import com.nova.iptv.nav.PlayTarget
import com.nova.iptv.ui.guide.appendDigitBuffer
import com.nova.iptv.ui.mobile.parental.MobileParentalPolicy
import com.nova.iptv.ui.mobile.parental.asLockSettings
import androidx.compose.runtime.Immutable
import com.nova.iptv.domain.model.Program
import com.nova.iptv.domain.model.VirtualGroup
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

@Immutable
data class QuickGroup(
    val id: String,
    val name: String,
    val count: Int = 0,
)

enum class QuickListMode {
    CHANNELS,
    ARCHIVE,
}

@Immutable
data class QuickChannelItem(
    val channel: Channel,
    val now: Program? = null,
    val next: Program? = null,
    val hasCatchup: Boolean = channel.hasCatchup,
)

@Immutable
data class QuickListState(
    val visible: Boolean = false,
    val mode: QuickListMode = QuickListMode.CHANNELS,
    val groups: List<QuickGroup> = emptyList(),
    val selectedGroupIndex: Int = 0,
    val channels: List<QuickChannelItem> = emptyList(),
    val focusedChannelId: String? = null,
    val contextChannel: Channel? = null,
    val archiveChannel: Channel? = null,
    val archivePrograms: List<Program> = emptyList(),
    val focusedArchiveProgramId: String? = null,
    val isLoading: Boolean = false,
)

data class PlayerUiState(
    val target: PlayTarget? = null,
    val channel: Channel? = null,
    val nowNext: NowNext = NowNext(null, null),
    val overlay: Boolean = true,
    val sheet: Boolean = false,
    val error: String? = null,
    val zapDigits: String = "",
    val zapChannelName: String? = null,
    val isLive: Boolean = true,
    val isCatchup: Boolean = false,
    val clock24h: Boolean = true,
    val seekable: Boolean = false,
    val isPlaying: Boolean = false,
    val position: Long = 0,
    val duration: Long = 0,
    val bufferedPosition: Long = 0,
    val isBuffering: Boolean = false,
    val aspect: AspectMode = AspectMode.FIT,
    val subtitleSize: Int = 18,
    val hasPreviousEpisode: Boolean = false,
    val hasNextEpisode: Boolean = false,
    val nextEpisodeTitle: String = "",
    val nextEpisodeCountdown: Int? = null,
    val message: String? = null,
    val zapTransition: Long = 0,
    val quickZapVisible: Boolean = false,
    val quickZapBrowseMode: Boolean = false,
    val quickZapChannel: Channel? = null,
    val quickZapNowNext: NowNext = NowNext(null, null),
    val quickZapGroupLabel: String = "",
    val activeRecordingId: String? = null,
    val recordingActionPending: Boolean = false,
    val scrubbing: Boolean = false,
    val scrubPosition: Long = 0,
    val seekHolding: Boolean = false,
    val leaveAfterExternal: Boolean = false,
    val onlineSubtitles: List<OnlineSubtitleHit> = emptyList(),
    val onlineSubtitleLang: String = "en",
    val onlineSubtitleStatus: String = "",
    val onlineSubtitleBusy: Boolean = false,
    val multiViewReplaceSlots: List<Channel?> = emptyList(),
    val openMultiView: Boolean = false,
    val sleepTimerEndAtMs: Long = 0L,
    val sleepTimerExpired: Boolean = false,
    val previousChannelId: String = "",
    val quickList: QuickListState = QuickListState(),
    // Casting: `castSheet` is the device chooser, `casting` is what the player shows while the TV
    // plays. `castAvailable` is false on phones without a usable Cast stack, which hides the button.
    val castAvailable: Boolean = false,
    val castSheet: Boolean = false,
    val castDevices: List<CastDevice> = emptyList(),
    val casting: Boolean = false,
    val castDeviceName: String = "",
    val pinPromptChannel: Channel? = null,
    val pinPromptError: Boolean = false,
)

internal object SleepTimerPolicy {
    fun deadlineForMinutes(nowMs: Long, minutes: Int): Long? = minutes
        .takeIf { it > 0 }
        ?.let { runCatching { Math.addExact(nowMs, Math.multiplyExact(it.toLong(), 60_000L)) }.getOrNull() }

    fun deadlineForProgram(nowMs: Long, programEndMs: Long?): Long? =
        programEndMs?.takeIf { it > nowMs }
}

internal data class LastChannelHistory(val currentId: String = "", val previousId: String = "")

internal object LastChannelPolicy {
    fun previousFor(targetId: String, history: LastChannelHistory): String =
        if (history.currentId.isNotBlank() && history.currentId != targetId) history.currentId
        else history.previousId.takeIf { it != targetId }.orEmpty()

    fun advance(history: LastChannelHistory, targetId: String): LastChannelHistory = when {
        targetId.isBlank() || targetId == history.currentId -> history
        else -> LastChannelHistory(currentId = targetId, previousId = history.currentId)
    }

    /**
     * A backup stream stands in for the channel that failed: it takes that channel's place in the
     * history instead of pushing it to "previous", so Recall still goes to the channel the viewer
     * actually came from, not to the stream that just broke.
     */
    fun replaceCurrent(history: LastChannelHistory, targetId: String): LastChannelHistory = when {
        targetId.isBlank() || targetId == history.currentId -> history
        else -> LastChannelHistory(
            currentId = targetId,
            previousId = history.previousId.takeIf { it != targetId }.orEmpty(),
        )
    }
}

@HiltViewModel
class PlayerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    val playerManager: PlayerManager,
    private val playlists: PlaylistCatalog,
    private val epg: EpgCatalog,
    val settings: SettingsAccess,
    private val zapUseCase: ZapChannelUseCase,
    private val catchupBuilder: CatchupUrlBuilder,
    private val recordings: RecordingScheduler,
    private val premiumActionGate: PremiumActionGate,
    private val openSubtitles: OpenSubtitlesRepository,
    private val streamResolver: StreamResolver,
    private val providerCoordinator: ProviderConnectionCoordinator,
    private val castMedia: CastMediaGateway,
    private val castStreams: CastStreamGateway,
    private val backupChannels: com.nova.iptv.data.playlist.BackupChannelFinder,
) : ViewModel() {

    private val _state = MutableStateFlow(PlayerUiState())

    /** How often the cast liveness monitor asks the relay whether the TV is still fetching. */
    private val castPollMs = 5_000L
    val state: StateFlow<PlayerUiState> = _state
    private var currentPlaybackLease: ConnectionLease? = null
    private var hideJob: Job? = null
    private var zapJob: Job? = null
    private var messageJob: Job? = null
    private var positionJob: Job? = null
    private var channelZapJob: Job? = null
    private var quickZapJob: Job? = null
    // Online-subtitle search/download for the current playback. Every playback change starts a
    // new session (cancelling this job), and results are only used while their session is current.
    private val subtitleSessions = SubtitleSessionGuard()
    private var subtitleJob: Job? = null
    private var quickListJob: Job? = null
    private var quickListAutoHideJob: Job? = null
    private var bindJob: Job? = null
    private var retryJob: Job? = null
    /** Bumped on every bind so a Retry lookup that finishes late cannot act on a newer target. */
    private var bindGeneration = 0L

    // Backup source switching for a failing live channel. The chain (channels already tried and
    // how many switches) lasts until the viewer picks a channel themselves.
    private val backupTried = mutableSetOf<String>()
    private var backupSwitches = 0
    private var bindingBackup = false

    /** The live target the viewer chose; Retry goes back to it after an automatic backup switch. */
    private var chosenTarget: PlayTarget? = null
    private var backupJob: Job? = null
    /** Channel already looked up without finding a backup, so later reconnect failures skip the scan. */
    private var noBackupForChannelId: String? = null
    private var zapCursorChannel: Channel? = null
    private var pendingZapDelta = 0
    private var episodeQueue: List<Episode> = emptyList()
    private var episodeIndex: Int = -1
    private var autoNextJob: Job? = null
    private var recordingSnapshot: List<Recording> = emptyList()
    private var scrubJob: Job? = null
    private var pendingSeekDirection: Int = 0
    private var scrubTicks: Int = 0
    private var sleepTimerJob: Job? = null
    private var persistJob: Job? = null
    private var pendingPinAction: (() -> Unit)? = null
    private val unlockedChannels = mutableSetOf<String>()
    private val unlockedVod = mutableSetOf<String>()

    fun isChannelLocked(channel: Channel): Boolean {
        if (channel.id in unlockedChannels) return false
        return MobileParentalPolicy.isLocked(channel, settings.settings.value.asLockSettings())
    }

    fun isVodLocked(vod: VodItem): Boolean {
        if (vod.id in unlockedVod) return false
        return MobileParentalPolicy.isVodLocked(vod, settings.settings.value.asLockSettings())
    }

    suspend fun isEpisodeLocked(targetId: String): Boolean {
        if (targetId in unlockedVod) return false
        val lock = settings.settings.value.asLockSettings()
        val directVod = playlists.getVod(targetId)
        if (directVod != null) {
            return if (directVod.id in unlockedVod) false else MobileParentalPolicy.isVodLocked(directVod, lock)
        }
        val ep = playlists.getEpisode(targetId)
        val series = ep?.let { playlists.getVod(it.seriesId) }
        return if (series != null && series.id in unlockedVod) false
        else series != null && MobileParentalPolicy.isVodLocked(series, lock)
    }

    fun gateVod(vodId: String, title: String? = null, onAllowed: () -> Unit) {
        playerManager.attachablePlayer()?.pause()
        pendingPinAction = {
            unlockedVod.add(vodId)
            onAllowed()
        }
        val sentinel = Channel(
            id = vodId,
            playlistId = "",
            number = 0,
            name = title ?: "Locked Content",
            groupName = "",
            logoUrl = "",
            streamUrl = "",
            epgId = "",
        )
        _state.value = _state.value.copy(
            pinPromptChannel = sentinel,
            pinPromptError = false,
            overlay = true,
        )
    }

    fun gateChannel(channel: Channel, onAllowed: () -> Unit) {
        if (isChannelLocked(channel)) {
            playerManager.attachablePlayer()?.pause()
            pendingPinAction = onAllowed
            _state.value = _state.value.copy(
                pinPromptChannel = channel,
                pinPromptError = false,
                overlay = true,
            )
        } else {
            onAllowed()
        }
    }

    fun submitPin(pin: String) {
        viewModelScope.launch {
            if (settings.verifyPin(pin)) {
                val ch = _state.value.pinPromptChannel
                if (ch != null) {
                    unlockedChannels.add(ch.id)
                    unlockedVod.add(ch.id)
                }
                val action = pendingPinAction
                pendingPinAction = null
                _state.value = _state.value.copy(
                    pinPromptChannel = null,
                    pinPromptError = false,
                )
                action?.invoke()
            } else {
                _state.value = _state.value.copy(pinPromptError = true)
            }
        }
    }

    fun dismissPin() {
        pendingPinAction = null
        _state.value = _state.value.copy(
            pinPromptChannel = null,
            pinPromptError = false,
        )
    }

    init {
        viewModelScope.launch {
            playerManager.mainLiveFailures.collect { failures ->
                if (failures >= com.nova.iptv.core.util.BackupSourcePolicy.FAILURES_BEFORE_SWITCH) switchToBackupSource()
            }
        }
        viewModelScope.launch {
            settings.settings
                .map { Triple(it.parentalEnabled, it.parentalPinHash, it.lockedGroups) }
                .distinctUntilChanged()
                .collect {
                    unlockedChannels.clear()
                    unlockedVod.clear()
                }
        }
        viewModelScope.launch {
            settings.settings
                .map { it.quickZapBrowseMode }
                .distinctUntilChanged()
                .collect { browseMode ->
                    _state.value = _state.value.copy(quickZapBrowseMode = browseMode)
                }
        }
        viewModelScope.launch {
            playerManager.error.collect { err ->
                _state.value = _state.value.copy(error = err)
            }
        }
        viewModelScope.launch {
            playerManager.isPlaying.collect { playing ->
                _state.value = _state.value.copy(isPlaying = playing)
            }
        }
        viewModelScope.launch {
            playerManager.completed.collect { target ->
                if (target.kind.equals("RECORDING", true)) {
                    val recording = recordings.get(target.id)
                    if (
                        RecordingRetentionPolicy.shouldDeleteAfterPlayback(
                            recording = recording,
                            enabled = settings.settings.value.recDeleteWatched,
                        )
                    ) {
                        recordings.delete(target.id)
                    }
                } else if (target.kind.equals("SERIES", true) && settings.settings.value.autoPlayNextEpisode) {
                    startNextEpisodeCountdown()
                }
            }
        }
        viewModelScope.launch {
            recordings.observe().collect { items ->
                recordingSnapshot = items
                refreshRecordingState()
            }
        }
        viewModelScope.launch {
            // Mirror ExoPlayer's live seekable window into state.seekable so
            // ensureSeekableDuration() and executeAction(SEEK_BACKWARD/FORWARD) unblock
            // when the DVR buffer / EVENT playlist is available.
            playerManager.isLiveSeekable.collect { liveSeekable ->
                if (_state.value.isLive) {
                    _state.value = _state.value.copy(seekable = liveSeekable)
                }
            }
        }
    }

    fun bind(target: PlayTarget, fromZap: Boolean = false) {
        val isBackupSwitch = bindingBackup
        if (!isBackupSwitch) {
            backupJob?.cancel()
            backupTried.clear()
            backupSwitches = 0
            noBackupForChannelId = null
        }
        bindingBackup = false
        if (!isBackupSwitch) chosenTarget = target
        bindGeneration++
        retryJob?.cancel()
        autoNextJob?.cancel()
        scrubJob?.cancel()
        pendingSeekDirection = 0
        bindJob?.cancel()
        // Mark the new target and invalidate the old duration before the
        // database/provider lookup. A held remote key must not seek the old
        // movie while the new player is still preparing.
        val targetIsLive = target.kind.equals("LIVE", true)
        playerManager.currentAudioDelayMs.value = 0L
        playerManager.currentSubtitleDelayMs.value = 0L
        startSubtitleSession(target)
        _state.value = _state.value.copy(
            target = target,
            isLive = targetIsLive,
            isCatchup = target.kind.equals("CATCHUP", true),
            seekable = if (targetIsLive) playerManager.isLiveSeekable.value else true,
            position = 0L,
            duration = 0L,
            bufferedPosition = 0L,
            isBuffering = false,
            error = null,
            scrubbing = false,
            scrubPosition = 0L,
            seekHolding = false,
        )
        bindJob = viewModelScope.launch {
            val s = settings.settings.value
            var url = target.url
            var channel: Channel? = null
            if (!target.channelId.isNullOrBlank()) {
                channel = playlists.getChannel(target.channelId)
                if (!target.kind.equals("MOVIE", true) && !target.kind.equals("SERIES", true) && !target.kind.equals("CATCHUP", true)) {
                    url = channel?.streamUrl?.takeIf { it.isNotBlank() } ?: url
                }
            }
            if (channel != null && isChannelLocked(channel)) {
                gateChannel(channel) {
                    bind(target, fromZap)
                }
                return@launch
            }
            // A finished recording plays a local file, but it is still that channel's content:
            // the parental lock applies to it from every entry point (Home, Recordings, phone).
            if (target.kind.equals("RECORDING", true)) {
                val recordedChannel = recordings.get(target.id)?.channelId
                    ?.takeIf { it.isNotBlank() }
                    ?.let { playlists.getChannel(it) }
                if (recordedChannel != null && isChannelLocked(recordedChannel)) {
                    gateChannel(recordedChannel) {
                        bind(target, fromZap)
                    }
                    return@launch
                }
            }
            var resolvedEpisode: Episode? = null
            when {
                target.kind.equals("MOVIE", true) -> {
                    val vod = playlists.getVod(target.id)
                    val lock = settings.settings.value.asLockSettings()
                    if (MobileParentalPolicy.shouldGatePlayback(vod, target.id, unlockedVod, lock)) {
                        gateVod(target.id, vod?.title) {
                            bind(target, fromZap)
                        }
                        return@launch
                    }
                    url = vod?.streamUrl?.takeIf { it.isNotBlank() } ?: url
                }
                target.kind.equals("SERIES", true) -> {
                    val firstEpisodeOf: suspend (String) -> Episode? = { seriesId ->
                        runCatching { playlists.episodes(seriesId).firstOrNull()?.firstOrNull() }.getOrNull()
                    }
                    val lookup = SeriesTargetResolver.lookup(
                        targetId = target.id,
                        getVod = { playlists.getVod(it) },
                        getEpisode = { playlists.getEpisode(it) },
                        firstEpisodeOf = firstEpisodeOf,
                    )
                    val series = lookup.directSeries ?: lookup.episode?.let { playlists.getVod(it.seriesId) }
                    val lock = settings.settings.value.asLockSettings()
                    if (MobileParentalPolicy.shouldGatePlayback(series, target.id, unlockedVod, lock)) {
                        gateVod(target.id, series?.title) {
                            series?.let { unlockedVod.add(it.id) }
                            bind(target, fromZap)
                        }
                        return@launch
                    }
                    // After the gate: a series-id target plays the series' first episode.
                    val ep = SeriesTargetResolver.episodeToPlay(lookup, target.id, firstEpisodeOf)
                    resolvedEpisode = ep
                    url = ep?.streamUrl?.takeIf { it.isNotBlank() } ?: url
                }
            }
            if (target.kind.equals("SERIES", true)) {
                val episode = resolvedEpisode
                if (episode != null) {
                    episodeQueue = runCatching { playlists.episodes(episode.seriesId).first() }.getOrDefault(emptyList())
                    episodeIndex = episodeQueue.indexOfFirst { it.id == episode.id }
                } else {
                    episodeQueue = emptyList()
                    episodeIndex = -1
                }
            } else {
                episodeQueue = emptyList()
                episodeIndex = -1
            }
            if (target.kind.equals("CATCHUP", true)) {
                val catchupUrl = if (channel != null && target.startMs != null) {
                    val program = epg.programById(target.id) ?: Program(
                        id = target.id,
                        channelId = channel.id,
                        title = target.title.orEmpty(),
                        startMs = target.startMs ?: 0L,
                        endMs = target.endMs ?: 0L,
                    )
                    val pl = playlists.getPlaylist(channel.playlistId)
                    val resolved = pl?.copy(resolvedPassword = playlists.resolvedPassword(pl))
                    catchupBuilder.build(channel, program, resolved)
                } else null
                if (catchupUrl.isNullOrBlank()) {
                    playerManager.stopMain()
                    _state.value = _state.value.copy(
                        target = target.copy(url = null),
                        channel = channel,
                        error = context.getString(R.string.player_archive_unavailable),
                        isBuffering = false,
                    )
                    return@launch
                }
                url = catchupUrl
            }
            if ((target.kind.equals("RECORDING", true) ||
                    target.kind.equals("STREAM", true) ||
                    target.kind.equals("LOCAL_MEDIA", true)) && url.isNullOrBlank()) {
                url = target.url
            }
            val nn = channel?.let { epg.nowAndNext(it.id) } ?: NowNext(null, null)
            if (!fromZap || zapCursorChannel == null) zapCursorChannel = channel
            val playlistId = channel?.playlistId
                ?: when {
                    target.kind.equals("MOVIE", true) -> playlists.getVod(target.id)?.playlistId
                    target.kind.equals("SERIES", true) -> playlists.getEpisode(target.id)
                        ?.let { playlists.getVod(it.seriesId)?.playlistId }
                    else -> null
                }
                .orEmpty()
            val playlist = playlists.getPlaylist(playlistId)
            if (channel != null && playlist?.type == PlaylistType.STALKER) {
                val cmd = channel.streamUrl.orEmpty()
                if (cmd.isNotBlank()) {
                    url = try {
                        streamResolver.resolveStalkerUrl(playlist, cmd)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        Timber.w(failure, "Stalker playback URL resolution failed")
                        streamResolver.invalidateStalkerCaches(playlist)
                        _state.value = _state.value.copy(
                            error = context.getString(R.string.player_error_stalker_resolution),
                            isBuffering = false,
                        )
                        return@launch
                    }
                }
            }
            val resolvedTitle = target.title?.takeIf { it.isNotBlank() } ?: channel?.name ?: playlists.getVod(target.id)?.title
            val play = target.copy(url = url, title = resolvedTitle)
            if (ExternalPlayerPolicy.shouldHandOff(play.kind, s.externalPlayerVodOnly) && !url.isNullOrBlank()) {
                val opened = playerManager.openExternal(url, s.externalPlayerPackage.ifBlank { null })
                if (opened) {
                    _state.value = _state.value.copy(target = play, leaveAfterExternal = true)
                    return@launch
                }
            }
            val headers = headersFor(
                channel?.userAgent?.ifBlank { null } ?: playlist?.userAgent,
                channel?.referrer?.ifBlank { null } ?: playlist?.referrer,
            )
            // Kept for casting: the receiver cannot send these headers itself, so the gateway does.
            castStreamUrl = url.orEmpty()
            castHeaders = headers
            val savedHistory = LastChannelHistory(s.lastChannelId, s.previousChannelId)
            val lastChannelHistory = if (isBackupSwitch && channel != null) {
                LastChannelPolicy.replaceCurrent(savedHistory, channel.id)
            } else {
                savedHistory
            }
            val previousChannelId = if (play.kind.equals("LIVE", true) && channel != null) {
                LastChannelPolicy.previousFor(channel.id, lastChannelHistory)
            } else ""
            _state.value = _state.value.copy(
                target = play,
                channel = channel,
                nowNext = nn,
                overlay = play.kind.equals("LIVE", true) && !fromZap,
                quickZapVisible = fromZap,
                quickZapBrowseMode = s.quickZapBrowseMode,
                quickZapChannel = channel,
                quickZapNowNext = nn,
                quickZapGroupLabel = channel?.groupName.orEmpty(),
                isLive = play.kind.equals("LIVE", true),
                isCatchup = play.kind.equals("CATCHUP", true),
                clock24h = s.clock24h,
                seekable = if (play.kind.equals("LIVE", true)) playerManager.isLiveSeekable.value else true,
                aspect = s.aspect,
                subtitleSize = s.subtitleSize,
                hasPreviousEpisode = episodeIndex > 0,
                hasNextEpisode = episodeIndex >= 0 && episodeIndex < episodeQueue.lastIndex,
                nextEpisodeTitle = episodeQueue.getOrNull(episodeIndex + 1)?.title.orEmpty(),
                nextEpisodeCountdown = null,
                activeRecordingId = activeRecordingFor(channel, nn.now)?.id,
                error = null,
                scrubbing = false,
                scrubPosition = 0L,
                seekHolding = false,
                leaveAfterExternal = false,
                onlineSubtitles = emptyList(),
                onlineSubtitleLang = s.subtitleLanguage.ifBlank { "en" },
                onlineSubtitleStatus = "",
                onlineSubtitleBusy = false,
                previousChannelId = previousChannelId,
            )
            restoreSleepTimer(s.sleepTimerEndAtMs)
            currentPlaybackLease?.let { lease ->
                val toRelease = lease
                currentPlaybackLease = null
                viewModelScope.launch { providerCoordinator.release(toRelease) }
            }
            if (url.isNullOrBlank()) {
                _state.value = _state.value.copy(error = context.getString(R.string.player_no_playable_url))
            } else {
                val leaseResult = providerCoordinator.acquire(
                    playlistId = playlistId,
                    source = ConnectionSource.FULLSCREEN_PLAYBACK,
                    channelId = channel?.id.orEmpty(),
                    label = channel?.name ?: play.title.orEmpty(),
                )
                when (leaseResult) {
                    is LeaseAcquireResult.Granted -> {
                        currentPlaybackLease = leaseResult.lease
                    }
                    is LeaseAcquireResult.Warning -> {
                        currentPlaybackLease = leaseResult.lease
                        showTemporaryMessage(
                            context.getString(
                                R.string.player_warning_provider_limit,
                                leaseResult.activeCount,
                                leaseResult.limit,
                            ),
                        )
                    }
                    is LeaseAcquireResult.Denied -> {
                        _state.value = _state.value.copy(
                            error = context.getString(
                                R.string.player_error_provider_limit,
                                leaseResult.activeCount,
                                leaseResult.limit,
                            ),
                            isBuffering = false,
                        )
                        return@launch
                    }
                }
                if (castMedia.casting.value != null) {
                    // A zap while casting is a request to change what the TV plays, not to start
                    // playing on the phone. The provider lease above stays held by the phone for that.
                    viewModelScope.launch {
                        val baseline = castStreams.loadBaseline()
                        if (sendToReceiver(castStreamUrl, resolvedTitle.orEmpty())) watchCastLiveness(baseline)
                    }
                } else if (!fromZap && playerManager.isActivelyPlaying(play)) {
                    // Re-attaching to the running player (e.g. expanding the phone mini-player):
                    // keep its position; the target's resume point is from when it first opened.
                    playerManager.attachablePlayer()?.playWhenReady = true
                    playerManager.reapplyAfr()
                } else {
                    playerManager.play(play, headers)
                    // Apply a saved resume point before the first frame: ExoPlayer
                    // holds the seek while preparing and starts at that position.
                    play.resumeMs?.takeIf { it > 0L }?.let { resume ->
                        runCatching { playerManager.seekTo(resume) }
                    }
                }
                startPositionUpdates()
                queueFollowingEpisode()
                if (s.openSubtitlesAuto && (play.kind.equals("MOVIE", true) || play.kind.equals("SERIES", true))) {
                    downloadBestOnlineSubtitle(requestPremium = false)
                }
            }
            channel?.let { playedChannel ->
                settings.update { current ->
                    val saved = LastChannelHistory(current.lastChannelId, current.previousChannelId)
                    val history = if (isBackupSwitch) {
                        LastChannelPolicy.replaceCurrent(saved, playedChannel.id)
                    } else {
                        LastChannelPolicy.advance(saved, playedChannel.id)
                    }
                    current.copy(
                        lastChannelId = history.currentId,
                        previousChannelId = history.previousId,
                    )
                }
            }
            if (fromZap) scheduleQuickZapHide()
            else if (play.kind.equals("LIVE", true)) bumpOverlay()
            // Live/catch-up only. Writing a zero-progress VOD row here used to
            // wipe a real Continue Watching position every time the player opened.
            // An automatic backup switch is not the viewer's choice: it stays out of the history
            // (Continue Watching filled up with every copy the player tried).
            if (!isBackupSwitch && (play.kind.equals("LIVE", true) || play.kind.equals("CATCHUP", true))) {
                playlists.recordWatch(
                    WatchHistory(
                        id = newId(),
                        kind = play.watchKind,
                        targetId = channel?.id ?: play.id,
                        title = play.title ?: channel?.name.orEmpty(),
                        subtitle = nn.now?.title.orEmpty(),
                        watchedAt = System.currentTimeMillis(),
                        positionMs = 0L,
                        durationMs = 0L,
                    ),
                )
            }
        }
    }

    fun bumpOverlay() {
        quickZapJob?.cancel()
        _state.value = _state.value.copy(overlay = true, quickZapVisible = false)
        hideJob?.cancel()
        hideJob = viewModelScope.launch {
            delay(settings.settings.value.overlayTimeoutSec * 1000L)
            if (!_state.value.sheet && !_state.value.scrubbing && !_state.value.seekHolding) {
                _state.value = _state.value.copy(overlay = false)
            }
        }
    }

    fun toggleSheet() {
        val open = !_state.value.sheet
        if (open) {
            _state.value = _state.value.copy(sheet = true, overlay = true)
        } else {
            _state.value = _state.value.copy(sheet = false, overlay = false)
            hideJob?.cancel()
        }
    }

    fun addCurrentChannelToMultiView() {
        val channel = _state.value.channel ?: return
        if (!_state.value.isLive) return
        viewModelScope.launch {
            val current = settings.settings.value
            val ids = current.multiViewIds(channel.playlistId).toMutableList()
            if (channel.id in ids) {
                _state.value = _state.value.copy(sheet = false, openMultiView = true)
                return@launch
            }
            val emptyIndex = ids.indexOfFirst(String::isBlank)
            if (emptyIndex >= 0) {
                ids[emptyIndex] = channel.id
                persistMultiView(channel.playlistId, ids)
                _state.value = _state.value.copy(sheet = false, openMultiView = true)
            } else {
                val slots = ids.map { id -> playlists.getChannel(id) }
                _state.value = _state.value.copy(sheet = false, multiViewReplaceSlots = slots)
            }
        }
    }

    fun replaceMultiViewSlot(index: Int) {
        val channel = _state.value.channel ?: return
        if (index !in 0..3 || !_state.value.isLive) return
        viewModelScope.launch {
            val ids = settings.settings.value.multiViewIds(channel.playlistId).toMutableList()
            ids[index] = channel.id
            persistMultiView(channel.playlistId, ids)
            _state.value = _state.value.copy(
                multiViewReplaceSlots = emptyList(),
                openMultiView = true,
            )
        }
    }

    fun dismissMultiViewReplacement() {
        _state.value = _state.value.copy(multiViewReplaceSlots = emptyList())
    }

    fun consumeMultiViewNavigation() {
        _state.value = _state.value.copy(openMultiView = false)
    }

    private suspend fun persistMultiView(playlistId: String, ids: List<String>) {
        settings.update { current ->
            current.copy(
                multiViewPlaylistId = playlistId,
                multiViewChannel1Id = ids.getOrElse(0) { "" },
                multiViewChannel2Id = ids.getOrElse(1) { "" },
                multiViewChannel3Id = ids.getOrElse(2) { "" },
                multiViewChannel4Id = ids.getOrElse(3) { "" },
                multiViewLayout = if (ids.count(String::isNotBlank) > 2) 4 else 2,
            )
        }
    }

    fun zap(delta: Int) {
        pendingZapDelta += delta
        cancelZapDigits()
        channelZapJob?.cancel()
        channelZapJob = viewModelScope.launch {
            // Collect remote key-repeat into one category-relative jump. This
            // avoids preparing and tearing down a decoder for every repeat event.
            delay(100)
            val jump = pendingZapDelta
            pendingZapDelta = 0
            val browseMode = settings.settings.value.quickZapBrowseMode
            val current = (if (browseMode && _state.value.quickZapVisible) _state.value.quickZapChannel else null)
                ?: zapCursorChannel
                ?: _state.value.channel
                ?: return@launch
            val activeGroupLabel = _state.value.quickZapGroupLabel
            val groupId = when {
                browseMode && _state.value.quickZapVisible && activeGroupLabel.isNotBlank() -> "g:$activeGroupLabel"
                else -> _state.value.target?.groupId
            }
            val next = zapUseCase.next(current.playlistId, current.id, jump, groupId) ?: return@launch
            if (browseMode) {
                val previewNn = epg.nowAndNext(next.id)
                _state.value = _state.value.copy(
                    overlay = false,
                    quickZapVisible = true,
                    quickZapBrowseMode = true,
                    quickZapChannel = next,
                    quickZapNowNext = previewNn,
                    quickZapGroupLabel = next.groupName,
                )
                scheduleQuickZapHide(4_500L)
            } else {
                gateChannel(next) {
                    zapCursorChannel = next
                    _state.value = _state.value.copy(zapTransition = System.nanoTime())
                    bind(PlayTarget.live(next.id, next.name, next.number, next.streamUrl, groupId), fromZap = true)
                    scheduleQuickZapHide(3_000L)
                }
            }
        }
    }

    private class QuickZapChannelCache(
        val playlistId: String,
        val loadedAtNanos: Long,
        val channels: List<Channel>,
    )

    private var quickZapChannelCache: QuickZapChannelCache? = null

    /**
     * Whole-playlist channel list for group stepping. A held Left/Right key used to reload every
     * channel from Room on each repeat; a short-lived cache covers a burst of presses and still
     * picks up edits made elsewhere soon after. Hidden/locked filtering stays with the caller so
     * a parental change applies immediately.
     */
    private suspend fun quickZapChannels(playlistId: String): List<Channel> {
        val now = System.nanoTime()
        quickZapChannelCache
            ?.takeIf { it.playlistId == playlistId && now - it.loadedAtNanos < QUICK_ZAP_CACHE_NANOS }
            ?.let { return it.channels }
        val loaded = try {
            playlists.channels(playlistId).first()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            emptyList()
        }
        if (loaded.isNotEmpty()) quickZapChannelCache = QuickZapChannelCache(playlistId, now, loaded)
        return loaded
    }

    fun stepQuickZapGroup(delta: Int) {
        if (!_state.value.isLive) return
        val baseChannel = _state.value.quickZapChannel ?: _state.value.channel ?: return
        viewModelScope.launch {
            val lock = settings.settings.value.asLockSettings()
            val all = quickZapChannels(baseChannel.playlistId)
                .filter { !it.hidden && !MobileParentalPolicy.isLocked(it, lock) }
            if (all.isEmpty()) return@launch
            val groups = all.map { it.groupName }.distinct()
            if (groups.isEmpty()) return@launch
            val currentGroup = _state.value.quickZapGroupLabel.ifBlank { baseChannel.groupName }
            val currentIdx = groups.indexOf(currentGroup).coerceAtLeast(0)
            val nextIdx = QuickZapEpgMath.stepGroupIndex(currentIdx, delta, groups.size)
            val nextGroup = groups[nextIdx]
            val firstInGroup = all.firstOrNull { it.groupName == nextGroup } ?: return@launch
            val previewNn = epg.nowAndNext(firstInGroup.id)
            _state.value = _state.value.copy(
                overlay = false,
                quickZapVisible = true,
                quickZapChannel = firstInGroup,
                quickZapNowNext = previewNn,
                quickZapGroupLabel = nextGroup,
            )
            scheduleQuickZapHide(4_500L)
        }
    }

    fun commitQuickZapPreview() {
        val candidate = _state.value.quickZapChannel ?: return
        quickZapJob?.cancel()
        if (_state.value.channel?.id == candidate.id) {
            _state.value = _state.value.copy(quickZapVisible = false)
            return
        }
        val groupId = candidate.groupName.takeIf { it.isNotBlank() }?.let { "g:$it" }
        gateChannel(candidate) {
            zapCursorChannel = candidate
            _state.value = _state.value.copy(quickZapVisible = false, zapTransition = System.nanoTime())
            bind(PlayTarget.live(candidate.id, candidate.name, candidate.number, candidate.streamUrl, groupId), fromZap = true)
        }
    }

    fun dismissQuickZap() {
        quickZapJob?.cancel()
        _state.value = _state.value.copy(
            quickZapVisible = false,
            quickZapChannel = _state.value.channel,
            quickZapNowNext = _state.value.nowNext,
            quickZapGroupLabel = _state.value.channel?.groupName.orEmpty(),
        )
    }

    fun toggleQuickZapBrowseMode() {
        viewModelScope.launch {
            settings.update { current -> current.copy(quickZapBrowseMode = !current.quickZapBrowseMode) }
        }
    }

    private fun scheduleQuickZapHide(delayMs: Long = 2_500L) {
        quickZapJob?.cancel()
        quickZapJob = viewModelScope.launch {
            delay(delayMs)
            _state.value = _state.value.copy(quickZapVisible = false)
        }
    }

    fun hideOverlay() {
        hideJob?.cancel()
        _state.value = _state.value.copy(overlay = false)
    }

    fun togglePlayback() {
        val player = playerManager.attachablePlayer() ?: return
        val willPlay = !player.isPlaying
        playerManager.userPauseOrPlay(willPlay)
        bumpOverlay()
    }

    fun setSleepTimerMinutes(minutes: Int) {
        val deadline = SleepTimerPolicy.deadlineForMinutes(System.currentTimeMillis(), minutes) ?: return
        scheduleSleepTimer(deadline, persist = true)
    }

    fun setSleepTimerEndOfProgram() {
        val deadline = SleepTimerPolicy.deadlineForProgram(
            System.currentTimeMillis(),
            _state.value.nowNext.now?.endMs,
        ) ?: return
        scheduleSleepTimer(deadline, persist = true)
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        _state.value = _state.value.copy(sleepTimerEndAtMs = 0L, sleepTimerExpired = false)
        viewModelScope.launch { settings.update { it.copy(sleepTimerEndAtMs = 0L) } }
    }

    fun consumeSleepTimerExpiration() {
        _state.value = _state.value.copy(sleepTimerExpired = false)
    }

    private fun restoreSleepTimer(deadline: Long) {
        if (deadline <= 0L) return
        if (deadline <= System.currentTimeMillis()) {
            viewModelScope.launch { settings.update { it.copy(sleepTimerEndAtMs = 0L) } }
            return
        }
        scheduleSleepTimer(deadline, persist = false)
    }

    private fun scheduleSleepTimer(deadline: Long, persist: Boolean) {
        sleepTimerJob?.cancel()
        val remaining = (deadline - System.currentTimeMillis()).coerceAtLeast(0L)
        if (remaining == 0L) return
        _state.value = _state.value.copy(
            sleepTimerEndAtMs = deadline,
            sleepTimerExpired = false,
            sheet = false,
        )
        if (persist) {
            viewModelScope.launch { settings.update { it.copy(sleepTimerEndAtMs = deadline) } }
        }
        sleepTimerJob = viewModelScope.launch {
            delay(remaining)
            try {
                settings.update { it.copy(sleepTimerEndAtMs = 0L) }
            } finally {
                // A slow or failed DataStore write must never leave playback
                // running after the user-requested deadline.
                persistWatchProgress()
                playerManager.stopMain()
                _state.value = _state.value.copy(
                    sleepTimerEndAtMs = 0L,
                    sleepTimerExpired = true,
                    sheet = false,
                    overlay = false,
                )
            }
        }
    }

    fun playLastChannel() {
        val previousId = _state.value.previousChannelId.takeIf(String::isNotBlank) ?: return
        viewModelScope.launch {
            val previous = playlists.getChannel(previousId)
            if (previous == null || previous.hidden) {
                    showTemporaryMessage(context.getString(R.string.player_previous_channel_unavailable))
                return@launch
            }
            pendingZapDelta = 0
            channelZapJob?.cancel()
            gateChannel(previous) {
                zapCursorChannel = previous
                _state.value = _state.value.copy(zapTransition = System.nanoTime(), sheet = false)
                bind(PlayTarget.live(previous.id, previous.name, previous.number, previous.streamUrl), fromZap = true)
            }
        }
    }

    fun openQuickChannelList() {
        if (!_state.value.isLive) return
        val currentChannel = _state.value.channel ?: return

        hideJob?.cancel()
        quickZapJob?.cancel()
        _state.value = _state.value.copy(
            overlay = false,
            sheet = false,
            quickZapVisible = false,
            quickList = _state.value.quickList.copy(
                visible = true,
                focusedChannelId = currentChannel.id,
                contextChannel = null,
                isLoading = true,
            ),
        )
        bumpQuickListAutoHide()
        loadQuickListGroupsAndChannels(currentChannel)
    }

    fun closeQuickChannelList() {
        quickListAutoHideJob?.cancel()
        quickListJob?.cancel()
        _state.value = _state.value.copy(
            quickList = _state.value.quickList.copy(
                visible = false,
                mode = QuickListMode.CHANNELS,
                contextChannel = null,
                archiveChannel = null,
                archivePrograms = emptyList(),
                focusedArchiveProgramId = null,
            ),
        )
    }

    fun toggleQuickChannelList() {
        if (_state.value.quickList.visible) closeQuickChannelList() else openQuickChannelList()
    }

    fun bumpQuickListAutoHide() {
        quickListAutoHideJob?.cancel()
        quickListAutoHideJob = viewModelScope.launch {
            delay(20_000L)
            if (_state.value.quickList.contextChannel == null) {
                closeQuickChannelList()
            }
        }
    }

    private fun loadQuickListGroupsAndChannels(initialChannel: Channel) {
        quickListJob?.cancel()
        quickListJob = viewModelScope.launch {
            val playlistId = initialChannel.playlistId
            val lock = settings.settings.value.asLockSettings()
            val catalogGroups = runCatching { playlists.channelGroups(playlistId).first() }
                .getOrDefault(emptyList())
                .let { raw ->
                    if (!lock.parentalEnabled) raw
                    else raw.filterNot { it.name in lock.lockedGroups && !it.name.equals(initialChannel.groupName, ignoreCase = false) }
                }
            val virtualGroups = runCatching { playlists.virtualGroups().first() }.getOrDefault(emptyList())

            val groups = buildList {
                add(QuickGroup("all", context.getString(R.string.group_all_channels)))
                add(QuickGroup("favorites", context.getString(R.string.group_favorites)))
                add(QuickGroup("recent", context.getString(R.string.group_recent)))
                virtualGroups.forEach { add(QuickGroup("v:${it.id}", it.name, it.channelCount)) }
                catalogGroups.forEach { add(QuickGroup("g:${it.name}", it.name, it.count)) }
            }

            val initialGroupIndex = when {
                initialChannel.favorite -> 1
                initialChannel.groupName.isNotBlank() -> {
                    val idx = groups.indexOfFirst { it.name.equals(initialChannel.groupName, ignoreCase = true) }
                    if (idx >= 0) idx else 0
                }
                else -> 0
            }

            _state.value = _state.value.copy(
                quickList = _state.value.quickList.copy(
                    groups = groups,
                    selectedGroupIndex = initialGroupIndex,
                ),
            )

            observeActiveGroupChannels(playlistId, groups[initialGroupIndex].id, initialChannel.id)
        }
    }

    fun switchQuickListGroup(delta: Int) {
        bumpQuickListAutoHide()
        val q = _state.value.quickList
        if (q.groups.isEmpty()) return
        val newIndex = (q.selectedGroupIndex + delta).mod(q.groups.size)
        val newGroup = q.groups[newIndex]

        _state.value = _state.value.copy(
            quickList = q.copy(
                selectedGroupIndex = newIndex,
                channels = emptyList(),
                focusedChannelId = null,
                isLoading = true,
            ),
        )
        val playlistId = _state.value.channel?.playlistId ?: return
        observeActiveGroupChannels(playlistId, newGroup.id, null)
    }

    fun selectQuickListGroup(groupIndex: Int) {
        bumpQuickListAutoHide()
        val q = _state.value.quickList
        if (groupIndex !in q.groups.indices || groupIndex == q.selectedGroupIndex) return
        val newGroup = q.groups[groupIndex]

        _state.value = _state.value.copy(
            quickList = q.copy(
                selectedGroupIndex = groupIndex,
                channels = emptyList(),
                focusedChannelId = null,
                isLoading = true,
            ),
        )
        val playlistId = _state.value.channel?.playlistId ?: return
        observeActiveGroupChannels(playlistId, newGroup.id, null)
    }

    private fun observeActiveGroupChannels(
        playlistId: String,
        groupId: String,
        initialFocusedChannelId: String?,
    ) {
        quickListJob?.cancel()
        quickListJob = viewModelScope.launch {
            val channelsFlow = when {
                groupId == "all" -> playlists.channels(playlistId)
                groupId == "favorites" -> playlists.favorites(playlistId)
                groupId == "recent" -> playlists.recentChannels(playlistId)
                groupId.startsWith("v:") -> playlists.virtualGroupChannels(groupId.removePrefix("v:"))
                groupId.startsWith("g:") -> playlists.channelsByGroup(playlistId, groupId.removePrefix("g:"))
                else -> playlists.channels(playlistId)
            }

            val nowMs = System.currentTimeMillis()
            val groupParam = if (groupId.startsWith("g:")) groupId.removePrefix("g:") else ""
            val favoritesOnly = groupId == "favorites"

            val programsFlow = epg.observeGuideWindow(
                playlistId = playlistId,
                group = groupParam,
                favoritesOnly = favoritesOnly,
                fromMs = nowMs - 15 * 60 * 1000L,
                toMs = nowMs + 4 * 60 * 60 * 1000L,
            )

            combine(channelsFlow, programsFlow, settings.settings) { rawChannels, rawPrograms, currentSettings ->
                val lock = currentSettings.asLockSettings()
                val activePlayingId = _state.value.channel?.id
                val programsByChannel = rawPrograms.groupBy { it.channelId }
                val clock = System.currentTimeMillis()

                rawChannels
                    .filter { ch ->
                        !ch.hidden && (ch.id == activePlayingId || !MobileParentalPolicy.isLocked(ch, lock))
                    }
                    .map { ch ->
                        val channelPrograms = programsByChannel[ch.id].orEmpty()
                        val nowProgram = channelPrograms.firstOrNull { it.isNow(clock) }
                        val nextProgram = channelPrograms.firstOrNull { it.startMs >= (nowProgram?.endMs ?: clock) }
                        QuickChannelItem(ch, nowProgram, nextProgram)
                    }
            }.collect { items ->
                val currentFocused = _state.value.quickList.focusedChannelId
                val newFocused = when {
                    initialFocusedChannelId != null && items.any { it.channel.id == initialFocusedChannelId } -> initialFocusedChannelId
                    currentFocused != null && items.any { it.channel.id == currentFocused } -> currentFocused
                    else -> items.firstOrNull()?.channel?.id
                }
                _state.value = _state.value.copy(
                    quickList = _state.value.quickList.copy(
                        channels = items,
                        focusedChannelId = newFocused,
                        isLoading = false,
                    ),
                )
            }
        }
    }

    fun zapToQuickChannel(channel: Channel) {
        bumpQuickListAutoHide()
        channelZapJob?.cancel()
        pendingZapDelta = 0
        cancelZapDigits()
        if (_state.value.channel?.id == channel.id) return

        val currentGroup = _state.value.quickList.groups.getOrNull(_state.value.quickList.selectedGroupIndex)?.id
        gateChannel(channel) {
            zapCursorChannel = channel
            _state.value = _state.value.copy(
                zapTransition = System.nanoTime(),
                quickList = _state.value.quickList.copy(focusedChannelId = channel.id),
            )
            bind(
                PlayTarget.live(channel.id, channel.name, channel.number, channel.streamUrl, currentGroup),
                fromZap = true,
            )
        }
    }

    fun onQuickChannelFocused(channelId: String) {
        bumpQuickListAutoHide()
        if (_state.value.quickList.focusedChannelId != channelId) {
            _state.value = _state.value.copy(
                quickList = _state.value.quickList.copy(focusedChannelId = channelId),
            )
        }
    }

    fun openQuickListContext(channel: Channel) {
        quickListAutoHideJob?.cancel()
        _state.value = _state.value.copy(
            quickList = _state.value.quickList.copy(contextChannel = channel),
        )
    }

    fun dismissQuickListContext() {
        _state.value = _state.value.copy(
            quickList = _state.value.quickList.copy(contextChannel = null),
        )
        bumpQuickListAutoHide()
    }

    fun openChannelArchive(channel: Channel) {
        if (!channel.hasCatchup) return
        bumpQuickListAutoHide()
        _state.value = _state.value.copy(
            quickList = _state.value.quickList.copy(
                mode = QuickListMode.ARCHIVE,
                archiveChannel = channel,
                archivePrograms = emptyList(),
                focusedArchiveProgramId = null,
                isLoading = true,
                contextChannel = null,
            ),
        )
        viewModelScope.launch {
            val nowMs = System.currentTimeMillis()
            val days = channel.catchupWindowDays
            val fromMs = nowMs - days * 24L * 60L * 60L * 1000L
            val past = epg.programsFor(channel.id, fromMs, nowMs)
                .filter { it.startMs < nowMs }
                .sortedByDescending { it.startMs }
            _state.value = _state.value.copy(
                quickList = _state.value.quickList.copy(
                    archivePrograms = past,
                    focusedArchiveProgramId = past.firstOrNull()?.id,
                    isLoading = false,
                ),
            )
        }
    }

    fun closeChannelArchive() {
        bumpQuickListAutoHide()
        val q = _state.value.quickList
        _state.value = _state.value.copy(
            quickList = q.copy(
                mode = QuickListMode.CHANNELS,
                archiveChannel = null,
                archivePrograms = emptyList(),
                focusedArchiveProgramId = null,
                isLoading = false,
            ),
        )
    }

    fun onArchiveProgramFocused(programId: String) {
        bumpQuickListAutoHide()
        if (_state.value.quickList.focusedArchiveProgramId != programId) {
            _state.value = _state.value.copy(
                quickList = _state.value.quickList.copy(focusedArchiveProgramId = programId),
            )
        }
    }

    fun playCatchup(channel: Channel, program: Program) {
        if (!premiumActionGate.allow(PremiumFeature.CATCH_UP)) return
        closeQuickChannelList()
        gateChannel(channel) {
            val target = PlayTarget.catchup(
                channelId = channel.id,
                programId = program.id,
                start = program.startMs,
                end = program.endMs,
                title = program.title,
                url = null,
            )
            bind(target, fromZap = true)
        }
    }

    fun toggleFavorite(channelId: String) {
        viewModelScope.launch {
            playlists.toggleFavorite(channelId)
        }
    }

    fun hideChannel(channelId: String, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            playlists.hideChannel(channelId)
            onComplete()
        }
    }

    fun seek(deltaMs: Long, revealControls: Boolean = false) {
        if (_state.value.seekable) {
            runCatching { playerManager.seekBy(deltaMs) }
            showTemporaryMessage(if (deltaMs < 0) "−${-deltaMs / 1000}s" else "+${deltaMs / 1000}s")
        }
        if (revealControls) bumpOverlay()
    }

    /**
     * D-pad / FF key: tap skips, hold ramps a ghost thumb and seeks on release.
     * Returns true when the event was consumed.
     */
    fun onSeekKey(down: Boolean, forward: Boolean): Boolean {
        // A remote may send a long repeat before ExoPlayer publishes a VOD
        // duration. Consume the key but never enter the scrub coroutine with an
        // unset duration; that path caused TV-specific crashes while loading.
        val current = _state.value
        if (current.target == null || (current.seekable && current.duration <= 0L)) {
            pendingSeekDirection = 0
            scrubJob?.cancel()
            if (current.scrubbing || current.seekHolding) {
                _state.value = current.copy(scrubbing = false, seekHolding = false)
            }
            return true
        }
        return runCatching { handleSeekKey(down, forward) }.getOrDefault(true)
    }

    private fun handleSeekKey(down: Boolean, forward: Boolean): Boolean {
        if (!ensureSeekableDuration()) return true
        val dir = if (forward) 1 else -1
        if (down) {
            if (pendingSeekDirection == dir) return true
            if (pendingSeekDirection != 0 && _state.value.scrubbing) commitScrub()
            pendingSeekDirection = dir
            hideJob?.cancel()
            _state.value = _state.value.copy(seekHolding = true)
            scrubJob?.cancel()
            scrubJob = viewModelScope.launch {
                delay(SeekController.HOLD_MS)
                if (pendingSeekDirection != dir) return@launch
                beginScrub(dir)
                while (pendingSeekDirection == dir) {
                    delay(SeekController.TICK_MS)
                    if (pendingSeekDirection == dir) tickScrub(dir)
                }
            }
            return true
        }
        if (pendingSeekDirection == 0) return true
        val wasScrub = _state.value.scrubbing
        pendingSeekDirection = 0
        scrubJob?.cancel()
        _state.value = _state.value.copy(seekHolding = false)
        if (wasScrub) {
            commitScrub()
        } else {
            val step = settings.settings.value.seekStepSec * 1000L
            seek(if (forward) step else -step)
        }
        return true
    }

    private fun ensureSeekableDuration(): Boolean {
        if (!_state.value.seekable) return false
        if (_state.value.duration > 0L) return true
        val player = playerManager.attachablePlayer() ?: return false
        val snapshot = runCatching {
            val duration = player.duration.takeUnless { it == C.TIME_UNSET || it < 0 } ?: return@runCatching null
            if (duration <= 0L) return@runCatching null
            duration to player.currentPosition.coerceAtLeast(0L)
        }.getOrNull() ?: return false
        _state.value = _state.value.copy(duration = snapshot.first, position = snapshot.second)
        return true
    }

    fun skipOnce(forward: Boolean) {
        val step = settings.settings.value.seekStepSec * 1000L
        seek(if (forward) step else -step, revealControls = _state.value.overlay)
    }

    fun setScrubFraction(fraction: Float) {
        if (!_state.value.seekable || _state.value.duration <= 0L) return
        pendingSeekDirection = 0
        scrubJob?.cancel()
        hideJob?.cancel()
        val pos = SeekController.fromFraction(fraction, _state.value.duration)
        _state.value = _state.value.copy(
            scrubbing = true,
            seekHolding = false,
            scrubPosition = pos,
        )
    }

    fun commitScrub() {
        val s = _state.value
        if (s.scrubbing) {
            runCatching { playerManager.seekTo(s.scrubPosition) }
        }
        pendingSeekDirection = 0
        scrubJob?.cancel()
        val keepOverlay = s.overlay
        _state.value = _state.value.copy(scrubbing = false, seekHolding = false)
        // Hold-to-scrub must not pop the full control overlay (Netflix HUD only).
        if (keepOverlay) bumpOverlay()
    }

    fun cancelScrub() {
        pendingSeekDirection = 0
        scrubJob?.cancel()
        if (_state.value.scrubbing || _state.value.seekHolding) {
            _state.value = _state.value.copy(scrubbing = false, seekHolding = false)
        }
    }

    private fun beginScrub(direction: Int) {
        val s = _state.value
        if (!s.seekable || s.duration <= 0L) return
        hideJob?.cancel()
        // One state write: opening the full overlay mid-hold used to crash
        // Compose (0-width seek bar + focus steal while Right is still down).
        val first = SeekController.clamp(
            s.position + direction * SeekController.stepForTick(0),
            s.duration,
        )
        scrubTicks = 1
        _state.value = s.copy(
            scrubbing = true,
            seekHolding = true,
            scrubPosition = first,
        )
    }

    private fun tickScrub(direction: Int) {
        val s = _state.value
        if (!s.scrubbing) return
        val next = SeekController.clamp(
            s.scrubPosition + direction * SeekController.stepForTick(scrubTicks),
            s.duration,
        )
        scrubTicks++
        _state.value = s.copy(scrubPosition = next)
    }

    fun previous() {
        if (_state.value.isLive) zap(-1)
        else if (episodeIndex > 0) playEpisodeAt(episodeIndex - 1)
        else runCatching { playerManager.seekTo(0L) }
        bumpOverlay()
    }

    fun next() {
        if (_state.value.isLive) zap(1)
        else if (episodeIndex in 0 until episodeQueue.lastIndex) playEpisodeAt(episodeIndex + 1)
        bumpOverlay()
    }

    fun cancelAutoNext() {
        autoNextJob?.cancel()
        _state.value = _state.value.copy(nextEpisodeCountdown = null)
        bumpOverlay()
    }

    fun playNextNow() {
        autoNextJob?.cancel()
        _state.value = _state.value.copy(nextEpisodeCountdown = null)
        if (episodeIndex in 0 until episodeQueue.lastIndex) playEpisodeAt(episodeIndex + 1)
    }

    private fun playEpisodeAt(index: Int) {
        val episode = episodeQueue.getOrNull(index) ?: return
        persistWatchProgress()
        if (playerManager.playQueuedNext(episode.id)) {
            episodeIndex = index
            val play = PlayTarget.episode(episode.id, episode.title, episode.streamUrl)
            // The previous episode's search results must not be reused for this one.
            startSubtitleSession(play)
            _state.value = _state.value.copy(
                target = play,
                hasPreviousEpisode = index > 0,
                hasNextEpisode = index < episodeQueue.lastIndex,
                nextEpisodeTitle = episodeQueue.getOrNull(index + 1)?.title.orEmpty(),
                nextEpisodeCountdown = null,
                overlay = false,
                scrubbing = false,
                seekHolding = false,
            )
            queueFollowingEpisode()
            if (settings.settings.value.openSubtitlesAuto) downloadBestOnlineSubtitle(requestPremium = false)
            return
        }
        bind(PlayTarget.episode(episode.id, episode.title, episode.streamUrl))
    }

    private fun queueFollowingEpisode() {
        if (!settings.settings.value.autoPlayNextEpisode) return
        val next = episodeQueue.getOrNull(episodeIndex + 1) ?: return
        val url = next.streamUrl.trim()
        if (url.isBlank()) return
        playerManager.queueNext(PlayTarget.episode(next.id, next.title, url))
    }

    private fun startNextEpisodeCountdown() {
        if (episodeIndex !in 0 until episodeQueue.lastIndex) return
        autoNextJob?.cancel()
        autoNextJob = viewModelScope.launch {
            for (seconds in 10 downTo 1) {
                _state.value = _state.value.copy(nextEpisodeCountdown = seconds, overlay = true)
                delay(1_000)
            }
            _state.value = _state.value.copy(nextEpisodeCountdown = null)
            playEpisodeAt(episodeIndex + 1)
        }
    }

    fun cycleAspect() {
        val current = _state.value.aspect
        val next = AspectMode.entries[(current.ordinal + 1) % AspectMode.entries.size]
        _state.value = _state.value.copy(aspect = next)
        viewModelScope.launch { settings.update { it.copy(aspect = next) } }
        playerManager.attachablePlayer()?.let { playerManager.applyAspect(it) }
        bumpOverlay()
    }

    fun toggleSubtitles() {
        val message = when (playerManager.toggleSubtitle()) {
            true -> context.getString(R.string.player_subtitles_on)
            false -> context.getString(R.string.player_subtitles_off)
            null -> context.getString(R.string.player_subtitles_unavailable)
        }
        showTemporaryMessage(message)
    }

    fun prepareForPictureInPicture() {
        hideJob?.cancel()
        _state.value = _state.value.copy(
            overlay = false,
            sheet = false,
            message = null,
            quickZapVisible = false,
            multiViewReplaceSlots = emptyList(),
        )
    }

    fun showPictureInPictureUnavailable(message: String) {
        showTemporaryMessage(message)
    }

    fun showTimeshiftUnavailable(message: String) {
        showTemporaryMessage(message)
    }

    fun startOver(unavailableMessage: String) = viewModelScope.launch {
        if (!premiumActionGate.allow(PremiumFeature.TIMESHIFT)) return@launch
        val channel = _state.value.channel ?: return@launch showTemporaryMessage(unavailableMessage)
        val program = _state.value.nowNext.now ?: return@launch showTemporaryMessage(unavailableMessage)
        val playlist = playlists.getPlaylist(channel.playlistId)
        val resolved = playlist?.copy(resolvedPassword = playlists.resolvedPassword(playlist))
        val url = catchupBuilder.build(channel, program, resolved, allowInProgress = true)
            ?: return@launch showTemporaryMessage(unavailableMessage)
        bind(
            PlayTarget.catchup(
                channelId = channel.id,
                programId = program.id,
                start = program.startMs,
                end = program.endMs,
                title = program.title,
                url = url,
            ),
        )
    }

    /** Headers of the stream currently on screen, so the receiver's copy is fetched the same way. */
    private var castStreamUrl: String = ""
    private var castHeaders: Map<String, String> = emptyMap()
    private var castMonitorJob: Job? = null

    /**
     * True when the last session ended because the TV stopped answering rather than because the
     * viewer asked it to. The teardown collector owns the on-screen message, so the reason has to
     * survive until it runs - otherwise the watcher's 'lost the TV' message is overwritten by the
     * generic one a few milliseconds later.
     */
    private var castConnectionLost = false

    init {
        // The button only makes sense where the SDK is present and the phone has a LAN address the TV
        // can reach; everything else would just fail after the tap.
        _state.value = _state.value.copy(castAvailable = castMedia.available() && castStreams.canServe())
        viewModelScope.launch {
            var wasCasting = false
            castMedia.casting.collect { handoff ->
                val nowCasting = handoff != null
                playerManager.isCasting = nowCasting
                // Snapshot the TV's position BEFORE the session disappears so we can resume from there.
                if (wasCasting && !nowCasting) {
                    castMonitorJob?.cancel()
                    castMonitorJob = null
                    val posMs = castMedia.approximatePositionMs()
                    castStreams.stop()
                    val lost = castConnectionLost
                    castConnectionLost = false
                    val target = _state.value.target
                    val url = castStreamUrl.ifBlank { target?.url.orEmpty() }
                    if (url.isNotBlank() && target != null) {
                        // Play target carries a resumeMs field — rebuild it with the captured position
                        val resumeTarget = if (posMs > 0L) target.copy(resumeMs = posMs) else target
                        playerManager.play(resumeTarget, castHeaders)
                        showTemporaryMessage(
                            context.getString(
                                if (lost) R.string.mobile_cast_lost else R.string.mobile_cast_stopped,
                            ),
                        )
                    }
                }
                _state.value = _state.value.copy(
                    casting = nowCasting,
                    castDeviceName = handoff?.deviceName.orEmpty(),
                )
                wasCasting = nowCasting
            }
        }
    }

    fun openCastSheet() {
        if (!castMedia.available()) {
            showTemporaryMessage(context.getString(R.string.mobile_cast_unavailable))
            return
        }
        // A failed tap is always explained, never silent.
        if (!castStreams.canServe()) {
            showTemporaryMessage(context.getString(R.string.mobile_cast_needs_wifi))
            return
        }
        _state.value = _state.value.copy(castSheet = true, castDevices = castMedia.devices())
    }

    fun refreshCastDevices() {
        _state.value = _state.value.copy(castDevices = castMedia.devices())
    }

    /** The list grows as discovery finds devices; the sheet asks again while it is open. */
    fun closeCastSheet() {
        _state.value = _state.value.copy(castSheet = false)
    }

    fun castTo(device: CastDevice) {
        val target = _state.value.target ?: return
        val url = castStreamUrl.ifBlank { target.url.orEmpty() }
        val title = target.title.orEmpty()
        _state.value = _state.value.copy(castSheet = false)
        if (url.isBlank()) {
            showTemporaryMessage(context.getString(R.string.mobile_cast_failed_load))
            return
        }
        viewModelScope.launch {
            if (!castMedia.select(device)) {
                showTemporaryMessage(context.getString(R.string.mobile_cast_failed_device))
                return@launch
            }
            if (!castMedia.awaitSession()) {
                showTemporaryMessage(context.getString(R.string.mobile_cast_failed_session))
                return@launch
            }
            val baseline = castStreams.loadBaseline()
            if (sendToReceiver(url, title).not()) {
                showTemporaryMessage(context.getString(R.string.mobile_cast_failed_load))
                return@launch
            }
            // The TV owns playback now: stop the phone's decoder so the account is not holding two
            // connections for one viewer.
            playerManager.stopMain()
            playerManager.releasePreview()
            watchCastLiveness(baseline)
            showTemporaryMessage(context.getString(R.string.mobile_cast_started, device.name))
        }
    }

    fun stopCasting() {
        castMonitorJob?.cancel()
        castMonitorJob = null
        castConnectionLost = false
        castMedia.stop()
        castStreams.stop()
        _state.value = _state.value.copy(casting = false, castDeviceName = "")
        showTemporaryMessage(context.getString(R.string.mobile_cast_stopped))
    }

    /**
     * Publishes [url] through the LAN gateway and loads it on the receiver. Raw transport streams are
     * swapped for their HLS twin first — the receiver cannot decode MPEG-TS, and IPTV providers serve
     * both shapes for the same channel.
     */
    private suspend fun sendToReceiver(url: String, title: String): Boolean {
        // A session that has stopped fetching is dead even though the SDK still reports it; loading
        // into it is exactly how a new title ended up playing audio from a backgrounded TV.
        if (castMedia.casting.value != null && CastLivenessPolicy.sessionStale(castStreams.idleMs())) {
            Timber.w(
                "cast: refusing to load - session idle %d ms, past the %d ms stale limit",
                castStreams.idleMs(),
                CastLivenessPolicy.STALE_SESSION_MS,
            )
            castConnectionLost = true
            castMedia.stop()
            return false
        }
        val playable = if (CastStreamUrls.castable(url)) url else CastStreamUrls.hlsVariant(url)
        if (playable == null) {
            showTemporaryMessage(context.getString(R.string.mobile_cast_not_supported))
            return false
        }
        val local = castStreams.share(playable, castHeaders, title) ?: run {
            showTemporaryMessage(context.getString(R.string.mobile_cast_needs_wifi))
            return false
        }
        return castMedia.load(
            CastMediaGateway.CastTarget(
                url = local,
                mime = CastStreamUrls.mimeFor(playable),
                live = _state.value.isLive || _state.value.isCatchup,
                title = title.ifBlank { context.getString(R.string.app_name) },
            ),
        ).isSuccess
    }

    /**
     * The ghost-session fix. Teardown used to depend on the Cast SDK telling us the TV stopped, which a
     * backgrounded Google TV receiver never does — and the SDK hides its own status-ping timeouts, so
     * even that fallback stayed silent. Segment requests do not lie: they arrive at our own gateway, so
     * "nothing fetched for long enough" is playback having stopped, whatever the SDK believes.
     *
     * Two shapes are handled: a load the receiver never started fetching (the handoff that used to send
     * a few seconds of audio to a frozen TV), and a stream that fetched and then went quiet (cancel,
     * background, or a long pause). Either way the existing teardown path takes over: the session ends,
     * the relay stops, and the phone resumes from the TV's last position.
     */
    private fun watchCastLiveness(baseline: CastLivenessPolicy.LoadBaseline) {
        castMonitorJob?.cancel()
        val startedAt = System.currentTimeMillis()
        // Seed lastActivity with the load clock so START_GRACE runs from acceptance, not from a
        // leftover progressive-stream stamp that may still sit on the gateway.
        castMonitorJob = viewModelScope.launch {
            var confirmed = false
            var lastActivityMs = startedAt
            var lastSeen = baseline.requestCount
            while (castMedia.casting.value != null) {
                delay(castPollMs)
                val now = System.currentTimeMillis()
                val count = castStreams.requestCount()
                val activeMs = castStreams.lastActivityAtMs()
                val activityGen = castStreams.lastActivityGeneration()
                val fresh = CastLivenessPolicy.isFreshActivity(activityGen, baseline.serveGeneration)
                if (fresh && (count > lastSeen || activeMs > lastActivityMs)) {
                    lastSeen = maxOf(lastSeen, count)
                    lastActivityMs = maxOf(lastActivityMs, activeMs, now)
                    confirmed = true
                    continue
                }
                when (CastLivenessPolicy.verdict(startedAt, lastActivityMs, confirmed, now)) {
                    CastLivenessPolicy.Verdict.ALIVE -> Unit
                    CastLivenessPolicy.Verdict.NEVER_STARTED -> {
                        Timber.w(
                            "cast: receiver never fetched the stream (%d ms since load, %d request(s) " +
                                "total, gen %d→%d); ending the session",
                            now - startedAt,
                            count,
                            baseline.serveGeneration,
                            activityGen,
                        )
                        castConnectionLost = true
                        castMedia.stop()
                        return@launch
                    }
                    CastLivenessPolicy.Verdict.WENT_SILENT -> {
                        Timber.w(
                            "cast: receiver stopped fetching (%d ms silent, %d request(s) served); " +
                                "ending the session",
                            now - lastActivityMs,
                            count,
                        )
                        castConnectionLost = false
                        castMedia.stop()
                        return@launch
                    }
                }
            }
        }
    }

    /**
     * The live stream failed and its reconnects are failing too: play the same channel from another
     * source ([com.nova.iptv.core.util.BackupSourcePolicy]). Locked channels and casting are left alone.
     */
    private fun switchToBackupSource() {
        if (backupJob?.isActive == true) return
        val current = _state.value
        val channel = current.channel ?: return
        if (!current.isLive || current.isCatchup) return
        if (!settings.settings.value.liveAutoBackup) return
        if (backupSwitches >= com.nova.iptv.core.util.BackupSourcePolicy.MAX_SWITCHES) return
        if (castMedia.casting.value != null || noBackupForChannelId == channel.id) return
        backupJob = viewModelScope.launch {
            val nextId = runCatching { backupChannels.find(channel.id, backupTried + channel.id) }
                .onFailure { if (it is CancellationException) throw it }
                .getOrNull()
            val next = nextId?.let { playlists.getChannel(it) }
            if (_state.value.channel?.id != channel.id) return@launch
            if (next == null || isChannelLocked(next)) {
                noBackupForChannelId = channel.id
                return@launch
            }
            backupTried += channel.id
            backupTried += next.id
            backupSwitches++
            val source = playlists.getPlaylist(next.playlistId)?.name.orEmpty().ifBlank { next.groupName }
            val groupId = _state.value.target?.groupId?.takeIf { next.playlistId == channel.playlistId }
            bindingBackup = true
            bind(PlayTarget.live(next.id, next.name, next.number, next.streamUrl, groupId))
            showTemporaryMessage(context.getString(R.string.player_backup_switched, next.name, source))
        }
    }

    private fun showTemporaryMessage(message: String) {
        messageJob?.cancel()
        _state.value = _state.value.copy(message = message)
        messageJob = viewModelScope.launch {
            delay(3_000)
            _state.value = _state.value.copy(message = null)
        }
    }

    private fun releaseCurrentLease() {
        val lease = currentPlaybackLease ?: return
        currentPlaybackLease = null
        @OptIn(kotlinx.coroutines.DelicateCoroutinesApi::class)
        kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.IO + kotlinx.coroutines.NonCancellable) {
            providerCoordinator.release(lease)
        }
    }

    fun onLeavePlayer() {
        // A bind still resolving (slow provider/DB lookup) must not start playback after the
        // viewer has left the player screen.
        bindJob?.cancel()
        bindJob = null
        retryJob?.cancel()
        retryJob = null
        persistWatchProgress()
        releaseCurrentLease()
        cancelZapDigits()
        positionJob?.cancel()
        positionJob = null
        hideJob?.cancel()
        scrubJob?.cancel()
        quickListJob?.cancel()
        quickListAutoHideJob?.cancel()
        pendingSeekDirection = 0
    }

    private fun startPositionUpdates() {
        positionJob?.cancel()
        positionJob = viewModelScope.launch {
            var tick = 0
            while (true) {
                val player = playerManager.attachablePlayer() ?: break
                val duration = runCatching {
                    player.duration.takeUnless { it == C.TIME_UNSET || it < 0 } ?: 0L
                }.getOrNull() ?: break
                val position = runCatching { player.currentPosition.coerceAtLeast(0L) }.getOrNull() ?: break
                val buffered = runCatching { player.bufferedPosition.coerceAtLeast(0L) }.getOrDefault(0L)
                val buffering = runCatching { player.playbackState == Player.STATE_BUFFERING }.getOrDefault(false)
                _state.value = _state.value.copy(
                    position = position,
                    duration = duration,
                    bufferedPosition = buffered,
                    isBuffering = buffering,
                )
                // Persist progress for seekable VOD/series every ~5 s so the
                // detail screen can offer Resume and posters show real progress.
                if (tick % 10 == 9) persistWatchProgress()
                tick++
                delay(500)
            }
        }
    }

    private fun persistWatchProgress() {
        val play = _state.value.target ?: return
        val seekableKind = play.kind.equals("MOVIE", true) || play.kind.equals("SERIES", true)
        if (!seekableKind) return
        val player = playerManager.attachablePlayer() ?: return
        val duration = runCatching {
            player.duration.takeUnless { it == C.TIME_UNSET || it < 0 }
        }.getOrNull() ?: return
        val position = runCatching { player.currentPosition.coerceIn(0L, duration) }.getOrNull() ?: return
        if (duration <= 0L || position <= 0L) return
        persistJob?.cancel()
        persistJob = viewModelScope.launch {
            val episode = if (play.kind.equals("SERIES", true)) playlists.getEpisode(play.id) else null
            val vod = when {
                play.kind.equals("MOVIE", true) -> playlists.getVod(play.id)
                episode != null -> playlists.getVod(episode.seriesId)
                else -> playlists.getVod(play.id)
            }
            playlists.recordWatch(
                WatchHistory(
                    id = newId(),
                    kind = play.watchKind,
                    targetId = play.id,
                    title = vod?.title?.ifBlank { play.title.orEmpty() } ?: play.title.orEmpty(),
                    subtitle = episode?.let { "S${it.season}:E${it.episode}" }.orEmpty(),
                    positionMs = position,
                    durationMs = duration,
                    watchedAt = System.currentTimeMillis(),
                    posterUrl = vod?.posterUrl.orEmpty(),
                ),
            )
        }
    }

    fun digit(d: Int) {
        if (!_state.value.isLive) return
        channelZapJob?.cancel()
        pendingZapDelta = 0
        val next = appendDigitBuffer(_state.value.zapDigits, d, maxDigits = 4)
        val pid = _state.value.channel?.playlistId ?: settings.settings.value.lastPlaylistId
        val num = next.toIntOrNull()
        _state.value = _state.value.copy(zapDigits = next, zapChannelName = null)
        zapJob?.cancel()
        zapJob = viewModelScope.launch {
            if (num != null) {
                val candidate = zapUseCase.byNumber(pid, num)
                if (candidate != null && _state.value.zapDigits == next) {
                    _state.value = _state.value.copy(zapChannelName = candidate.name)
                }
            }
            delay(NumericChannelJumpPolicy.AUTO_COMMIT_DELAY_MS)
            val finalNum = _state.value.zapDigits.toIntOrNull() ?: return@launch
            val ch = zapUseCase.byNumber(pid, finalNum)
            _state.value = _state.value.copy(zapDigits = "", zapChannelName = null)
            if (ch != null) {
                gateChannel(ch) {
                    bind(PlayTarget.live(ch.id, ch.name, ch.number, ch.streamUrl))
                }
            } else {
                showTemporaryMessage(context.getString(R.string.player_channel_not_found))
            }
        }
    }

    fun commitZapDigitsNow() {
        if (!_state.value.isLive) return
        channelZapJob?.cancel()
        pendingZapDelta = 0
        zapJob?.cancel()
        zapJob = viewModelScope.launch {
            val pid = _state.value.channel?.playlistId ?: settings.settings.value.lastPlaylistId
            val finalNum = _state.value.zapDigits.toIntOrNull() ?: return@launch
            val ch = zapUseCase.byNumber(pid, finalNum)
            _state.value = _state.value.copy(zapDigits = "", zapChannelName = null)
            if (ch != null) {
                gateChannel(ch) {
                    bind(PlayTarget.live(ch.id, ch.name, ch.number, ch.streamUrl))
                }
            } else {
                showTemporaryMessage(context.getString(R.string.player_channel_not_found))
            }
        }
    }

    fun cancelZapDigits() {
        zapJob?.cancel()
        _state.value = _state.value.copy(zapDigits = "", zapChannelName = null)
    }

    fun toggleFavorite() = viewModelScope.launch {
        val channel = _state.value.channel ?: return@launch
        playlists.toggleFavorite(channel.id)
        // The playing channel is a copy taken when it started; keep its flag in step so the
        // player's favourite button shows what was just saved.
        val current = _state.value
        if (current.channel?.id == channel.id) {
            _state.value = current.copy(channel = current.channel.copy(favorite = !channel.favorite))
        }
    }

    fun hideCurrentChannel(onDone: () -> Unit = {}) = viewModelScope.launch {
        val ch = _state.value.channel ?: return@launch
        playlists.hideChannel(ch.id)
        quickZapChannelCache = null
        zap(1)
        onDone()
    }

    val virtualGroups: StateFlow<List<VirtualGroup>> = playlists.virtualGroups()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun channelVirtualGroupIds(channelId: String): Flow<List<String>> =
        playlists.channelVirtualGroupIds(channelId)

    fun setCustomChannelNumber(channelId: String, number: Int?) = viewModelScope.launch {
        playlists.setChannelNumber(channelId, number)
    }

    fun toggleChannelInVirtualGroup(groupId: String, channelId: String, playlistId: String, isMember: Boolean) = viewModelScope.launch {
        if (isMember) {
            playlists.addChannelToVirtualGroup(groupId, channelId, playlistId)
        } else {
            playlists.removeChannelFromVirtualGroup(groupId, channelId)
        }
    }

    fun createVirtualGroup(name: String, channelId: String, playlistId: String) = viewModelScope.launch {
        val groupId = playlists.createVirtualGroup(name)
        playlists.addChannelToVirtualGroup(groupId, channelId, playlistId)
    }

    /**
     * Retries the target the user asked for. The source is looked up from that target's channel,
     * never from `state.channel`, which is empty when the first open failed and still holds the
     * previous channel when a switch failed.
     */
    fun retry() {
        // After an automatic backup switch failed too, Retry means the channel the viewer picked.
        val chosen = chosenTarget
        val current = _state.value.target
        if (backupSwitches > 0 && chosen != null && current != null && chosen != current) {
            bind(chosen, fromZap = false)
            return
        }
        val requestedTarget = _state.value.target ?: run {
            playerManager.retry()
            return
        }
        val requestedGeneration = bindGeneration
        retryJob?.cancel()
        retryJob = viewModelScope.launch {
            val action = PlayerRetryPolicy.select(
                targetChannelId = requestedTarget.channelId,
                playlistForChannel = { channelId ->
                    playlists.getChannel(channelId)?.let { playlists.getPlaylist(it.playlistId) }
                },
                isCurrent = {
                    bindGeneration == requestedGeneration && _state.value.target == requestedTarget
                },
            )
            when (action) {
                is PlayerRetryAction.RebindStalker -> {
                    streamResolver.invalidateStalkerCaches(action.playlist)
                    bind(requestedTarget, fromZap = false)
                }
                PlayerRetryAction.RetryPlayer -> playerManager.retry()
                PlayerRetryAction.Unavailable -> _state.value = _state.value.copy(
                    error = context.getString(R.string.player_no_playable_url),
                    isBuffering = false,
                )
                PlayerRetryAction.Ignore -> Unit
            }
        }
    }


    fun cycleOnlineSubtitleLang() {
        val next = SubtitleLangs.next(_state.value.onlineSubtitleLang)
        // Results for the previous language are no longer wanted.
        _state.value.target?.let(::startSubtitleSession)
        _state.value = _state.value.copy(onlineSubtitleLang = next, onlineSubtitles = emptyList())
        viewModelScope.launch { settings.update { it.copy(subtitleLanguage = next) } }
    }

    /**
     * Starts a new online-subtitle session for [target]: cancels search/download work for the
     * previous playback and clears its results, so nothing found for one movie or episode can be
     * shown for, or attached to, another.
     */
    private fun startSubtitleSession(target: PlayTarget) {
        subtitleJob?.cancel()
        subtitleJob = null
        subtitleSessions.begin(target.id)
        _state.value = _state.value.copy(
            onlineSubtitles = emptyList(),
            onlineSubtitleBusy = false,
            onlineSubtitleStatus = "",
        )
    }

    /** Runs [block] as this playback's subtitle job, replacing any job still running for it. */
    private fun launchSubtitleJob(block: suspend (SubtitleSession) -> Unit) {
        val session = subtitleSessions.current()
        if (!subtitleSessions.isCurrent(session)) return
        subtitleJob?.cancel()
        subtitleJob = viewModelScope.launch { block(session) }
    }

    fun searchOnlineSubtitles() {
        if (!premiumActionGate.allow(PremiumFeature.ADVANCED_VOD)) return
        launchSubtitleJob { session -> searchOnlineSubtitlesNow(session) }
    }

    private suspend fun searchOnlineSubtitlesNow(session: SubtitleSession): List<OnlineSubtitleHit> {
        val play = _state.value.target ?: return emptyList()
        if (play.id != session.mediaId || !subtitleSessions.isCurrent(session)) return emptyList()
        if (!play.kind.equals("MOVIE", true) && !play.kind.equals("SERIES", true)) return emptyList()
        _state.value = _state.value.copy(
            onlineSubtitleBusy = true,
            onlineSubtitleStatus = context.getString(R.string.player_subtitles_searching),
        )
        val request = subtitleRequest(play, _state.value.onlineSubtitleLang)
        val result = openSubtitles.search(request)
        // Playback moved on while searching: these results belong to another item.
        if (!subtitleSessions.isCurrent(session)) return emptyList()
        return result.fold(
            onSuccess = { hits ->
                _state.value = _state.value.copy(
                    onlineSubtitles = hits,
                    onlineSubtitleBusy = false,
                    onlineSubtitleStatus = if (hits.isEmpty()) {
                        context.getString(R.string.player_subtitles_none_found)
                    } else {
                        context.getString(R.string.player_subtitles_found, hits.size)
                    },
                )
                hits
            },
            onFailure = {
                _state.value = _state.value.copy(
                    onlineSubtitleBusy = false,
                    onlineSubtitleStatus = subtitleFailureMessage(it, R.string.player_subtitles_search_failed),
                )
                emptyList()
            },
        )
    }

    /** Tells the user what actually went wrong, so a used-up quota is not reported as "failed". */
    private fun subtitleFailureMessage(error: Throwable, fallback: Int): String {
        val reason = (error as? SubtitleFailure)?.reason
        val res = when {
            reason == SubtitleFailure.Reason.MISSING_KEY -> R.string.player_subtitles_missing_key
            error.message == SubtitleRequest.MISSING_EPISODE_METADATA || error.message == SubtitleRequest.MISSING_TITLE ->
                R.string.player_subtitles_missing_episode_info
            reason == SubtitleFailure.Reason.QUOTA -> R.string.player_subtitles_quota
            reason == SubtitleFailure.Reason.RATE_LIMITED -> R.string.player_subtitles_rate_limited
            reason == SubtitleFailure.Reason.NETWORK -> R.string.player_subtitles_network
            reason == SubtitleFailure.Reason.AUTH -> R.string.player_subtitles_auth
            reason == SubtitleFailure.Reason.NOT_FOUND -> R.string.player_subtitles_gone
            reason == SubtitleFailure.Reason.INVALID_CONTENT -> R.string.player_subtitles_invalid
            else -> fallback
        }
        return context.getString(res)
    }

    fun downloadBestOnlineSubtitle(requestPremium: Boolean = true) {
        val permitted = if (requestPremium) {
            premiumActionGate.allow(PremiumFeature.ADVANCED_VOD)
        } else {
            premiumActionGate.hasAccess(PremiumFeature.ADVANCED_VOD)
        }
        if (!permitted) return
        launchSubtitleJob { session ->
            // Results already listed belong to this session (a playback change clears them).
            val hits = _state.value.onlineSubtitles.ifEmpty { searchOnlineSubtitlesNow(session) }
            if (!subtitleSessions.isCurrent(session)) return@launchSubtitleJob
            val hit = OpenSubtitleRanker.pickAutomatic(hits)
            if (hit == null) {
                // Nothing proven to belong to this title: never guess. The list stays for the
                // user to choose from.
                if (hits.isNotEmpty()) {
                    _state.value = _state.value.copy(
                        onlineSubtitleStatus = context.getString(R.string.player_subtitles_no_exact_match, hits.size),
                    )
                }
                return@launchSubtitleJob
            }
            applyOnlineSubtitleNow(hit, session)
        }
    }

    fun applyOnlineSubtitle(hit: OnlineSubtitleHit) {
        if (!premiumActionGate.allow(PremiumFeature.ADVANCED_VOD)) return
        launchSubtitleJob { session -> applyOnlineSubtitleNow(hit, session) }
    }

    private suspend fun applyOnlineSubtitleNow(hit: OnlineSubtitleHit, session: SubtitleSession) {
        if (!subtitleSessions.isCurrent(session)) return
        _state.value = _state.value.copy(
            onlineSubtitleBusy = true,
            onlineSubtitleStatus = context.getString(R.string.player_subtitles_downloading),
        )
        val downloaded = openSubtitles.download(hit)
        // Playback moved on while downloading: never attach to (or report on) another item.
        if (!subtitleSessions.isCurrent(session)) return
        val file = downloaded.getOrElse { error ->
            _state.value = _state.value.copy(
                onlineSubtitleBusy = false,
                onlineSubtitleStatus = subtitleFailureMessage(error, R.string.player_subtitles_download_failed),
            )
            return
        }
        // Success is only reported once the player confirms the track loaded and is selected.
        val attached = playerManager.attachSideloadedSubtitle(
            android.net.Uri.fromFile(file),
            hit.language,
            hit.label,
            expectedMediaId = session.mediaId,
        )
        if (!subtitleSessions.isCurrent(session)) return
        val language = SubtitleLangs.label(hit.language)
        _state.value = _state.value.copy(
            onlineSubtitleBusy = false,
            onlineSubtitleStatus = when (attached) {
                SideloadResult.ATTACHED -> context.getString(R.string.player_subtitles_active_language, language)
                SideloadResult.UNSUPPORTED -> context.getString(R.string.player_subtitles_unsupported)
                SideloadResult.NOT_LOADED -> context.getString(R.string.player_subtitles_not_loaded)
                else -> context.getString(R.string.player_subtitles_apply_failed)
            },
        )
        if (attached == SideloadResult.ATTACHED) {
            showTemporaryMessage(context.getString(R.string.player_subtitles_language, language))
        }
    }

    /**
     * What to search for. The media type comes from the playing item: an episode whose series or
     * season/episode cannot be found stays an EPISODE request with missing fields (which fails
     * safely) rather than being searched as a movie under the episode's title.
     */
    private suspend fun subtitleRequest(play: PlayTarget, language: String): SubtitleRequest {
        return if (play.kind.equals("SERIES", true)) {
            val episode = playlists.getEpisode(play.id)
            val series = episode?.let { playlists.getVod(it.seriesId) }
            val seriesTitle = series?.title.orEmpty()
            SubtitleRequest(
                type = SubtitleMediaType.EPISODE,
                title = seriesTitle,
                year = series?.year?.takeIf { it > 0 } ?: ArtworkTitle.yearOf(seriesTitle),
                tmdbId = SubtitleRequest.parseTmdbId(series?.tmdbId),
                language = language,
                season = episode?.season?.takeIf { series != null },
                episode = episode?.episode?.takeIf { series != null },
            )
        } else {
            val vod = playlists.getVod(play.id)
            val title = vod?.title.orEmpty().ifBlank { play.title.orEmpty() }
            SubtitleRequest(
                type = SubtitleMediaType.MOVIE,
                title = title,
                year = vod?.year?.takeIf { it > 0 } ?: ArtworkTitle.yearOf(title),
                tmdbId = SubtitleRequest.parseTmdbId(vod?.tmdbId),
                language = language,
            )
        }
    }

    fun startRecording() = viewModelScope.launch {
        if (!premiumActionGate.allow(PremiumFeature.SCHEDULED_RECORDING)) return@launch
        val current = _state.value
        if (current.recordingActionPending || !current.isLive) return@launch
        val channel = current.channel ?: return@launch
        val program = current.nowNext.now
            ?: return@launch showTemporaryMessage(context.getString(R.string.player_no_programme_available))

        _state.value = current.copy(recordingActionPending = true)
        try {
            val active = recordings.activeFor(channel.id, program.id)
            if (active != null) {
                _state.value = _state.value.copy(activeRecordingId = active.id)
                showTemporaryMessage(context.getString(R.string.player_already_recording))
            } else {
                recordings.schedule(program, channel.id, program.title)
                    .onSuccess { recording ->
                        _state.value = _state.value.copy(activeRecordingId = recording.id)
                        val exactAccess = recordings.hasExactAlarmAccess()
                        showTemporaryMessage(
                            if (exactAccess) {
                                context.getString(R.string.player_recording_scheduled)
                            } else {
                                context.getString(com.nova.iptv.R.string.rec_schedule_best_effort)
                            },
                        )
                        if (!exactAccess && android.os.Build.VERSION.SDK_INT >= 31) {
                            val intent = android.content.Intent(
                                android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                android.net.Uri.parse("package:${context.packageName}"),
                            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            runCatching { context.startActivity(intent) }
                        }
                    }
                    .onFailure {
                        showTemporaryMessage(
                            when (it.message) {
                                "no_space" -> context.getString(R.string.rec_no_space)
                                "busy" -> context.getString(R.string.rec_busy)
                                else -> context.getString(R.string.player_recording_start_failed)
                            },
                        )
                    }
            }
        } finally {
            _state.value = _state.value.copy(recordingActionPending = false)
        }
    }

    fun stopRecording() = viewModelScope.launch {
        val current = _state.value
        if (current.recordingActionPending || !current.isLive) return@launch
        val channel = current.channel ?: return@launch
        val program = current.nowNext.now ?: return@launch
        _state.value = current.copy(recordingActionPending = true)
        try {
            val active = recordings.activeFor(channel.id, program.id) ?: return@launch
            recordings.stop(active.id)
            _state.value = _state.value.copy(activeRecordingId = null)
            showTemporaryMessage(context.getString(R.string.player_recording_stopped))
        } finally {
            _state.value = _state.value.copy(recordingActionPending = false)
        }
    }

    private fun activeRecordingFor(channel: Channel?, program: com.nova.iptv.domain.model.Program?): Recording? {
        if (channel == null || program == null) return null
        return recordingSnapshot.firstOrNull {
            it.channelId == channel.id &&
                it.programId == program.id &&
                (it.status == RecordingStatus.SCHEDULED || it.status == RecordingStatus.RECORDING)
        }
    }

    private fun refreshRecordingState() {
        val current = _state.value
        val activeId = activeRecordingFor(current.channel, current.nowNext.now)?.id
        if (activeId != current.activeRecordingId) {
            _state.value = current.copy(activeRecordingId = activeId)
        }
    }

    override fun onCleared() {
        super.onCleared()
        cancelZapDigits()
        channelZapJob?.cancel()
        releaseCurrentLease()
    }
}

private const val QUICK_ZAP_CACHE_NANOS = 30_000_000_000L

private fun AppSettings.multiViewIds(playlistId: String): List<String> {
    if (multiViewPlaylistId != playlistId) return List(4) { "" }
    return listOf(
        multiViewChannel1Id,
        multiViewChannel2Id,
        multiViewChannel3Id,
        multiViewChannel4Id,
    )
}
