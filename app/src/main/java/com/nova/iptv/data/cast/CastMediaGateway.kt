package com.nova.iptv.data.cast

import android.content.Context
import android.util.Log
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadOptions
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManager
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.tasks.Tasks
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** A Cast device on the current network. */
data class CastDevice(val id: String, val name: String)

/** What the player shows while the TV is playing: which title, on which device. */
data class CastHandoff(val deviceName: String, val title: String)

/**
 * The Google Cast side of casting: which devices exist, which one is selected, and the media load that
 * starts playback on it.
 *
 * The sender uses the **Default Media Receiver**, which needs no registration in the Cast Developer
 * Console — the app ships no receiver of its own. The receiver still fetches the URL itself, so what
 * gets loaded is the gateway's LAN URL, never the provider URL.
 *
 * Everything here is defensive by design: a missing Play Services install or a device without Cast
 * support must simply leave `castingAvailable` false instead of failing the player.
 */
@Singleton
class CastMediaGateway @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    data class CastTarget(val url: String, val mime: String, val live: Boolean, val title: String)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var discoveryRegistered = false
    private val _casting = MutableStateFlow<CastHandoff?>(null)
    val casting: StateFlow<CastHandoff?> = _casting

    /** Null when this phone has no usable Cast support (no Play Services, no SDK init, no Wi-Fi). */
    val castContext: CastContext? by lazy {
        runCatching { CastContext.getSharedInstance(context) }
            .onFailure { Log.w(TAG, "Google Cast is unavailable on this device", it) }
            .getOrNull()
    }

    private val sessionManager: SessionManager? get() = castContext?.sessionManager

    private val mediaListener = object : com.google.android.gms.cast.framework.media.RemoteMediaClient.Listener {
        override fun onStatusUpdated() {
            val client = sessionManager?.currentCastSession?.remoteMediaClient ?: return
            val state = client.mediaStatus?.playerState
            val reason = client.mediaStatus?.idleReason
            Log.d(TAG, "mediaListener: onStatusUpdated state=$state reason=$reason")
            if (state == com.google.android.gms.cast.MediaStatus.PLAYER_STATE_IDLE) {
                // If the TV stops playing (user pressed back/stop, or it finished, or errored),
                // we treat the cast session as effectively over for our app's purposes.
                if (reason == com.google.android.gms.cast.MediaStatus.IDLE_REASON_FINISHED ||
                    reason == com.google.android.gms.cast.MediaStatus.IDLE_REASON_CANCELED ||
                    reason == com.google.android.gms.cast.MediaStatus.IDLE_REASON_ERROR) {
                    Log.d(TAG, "cast media idle (reason=$reason), stopping session")
                    stop()
                }
            }
        }
        override fun onMetadataUpdated() {}
        override fun onQueueStatusUpdated() {}
        override fun onPreloadStatusUpdated() {}
        override fun onSendingRemoteMediaRequest() {}
        override fun onAdBreakStatusUpdated() {}
    }

    private val listener = object : SessionManagerListener<CastSession> {
        override fun onSessionStarted(session: CastSession, sessionId: String) {
            Log.d(TAG, "listener: onSessionStarted")
        }
        override fun onSessionStarting(session: CastSession) {
            Log.d(TAG, "listener: onSessionStarting")
        }
        override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) {
            Log.d(TAG, "listener: onSessionResumed")
        }
        override fun onSessionResuming(session: CastSession, sessionId: String) {
            Log.d(TAG, "listener: onSessionResuming")
        }
        override fun onSessionResumeFailed(session: CastSession, error: Int) {
            Log.w(TAG, "listener: onSessionResumeFailed error=$error")
            _casting.value = null
        }
        override fun onSessionStartFailed(session: CastSession, error: Int) {
            Log.w(TAG, "listener: onSessionStartFailed error=$error")
            _casting.value = null
        }

        override fun onSessionEnded(session: CastSession, error: Int) {
            Log.d(TAG, "listener: onSessionEnded error=$error")
            session.remoteMediaClient?.removeListener(mediaListener)
            _casting.value = null
            unregisterDiscovery()
        }

        override fun onSessionEnding(session: CastSession) {
            Log.d(TAG, "listener: onSessionEnding")
        }
        override fun onSessionSuspended(session: CastSession, reason: Int) {
            Log.d(TAG, "listener: onSessionSuspended reason=$reason")
            session.remoteMediaClient?.removeListener(mediaListener)
            _casting.value = null
        }
    }

    init {
        val success = runCatching {
            val sm = sessionManager
            if (sm != null) {
                sm.addSessionManagerListener(listener, CastSession::class.java)
                Log.d(TAG, "Successfully registered SessionManagerListener")
            } else {
                Log.w(TAG, "Failed to register SessionManagerListener: sessionManager is null")
            }
        }.isSuccess
        if (!success) Log.e(TAG, "Exception thrown while registering SessionManagerListener")

        // Ghost Session Watchdog:
        // When a user presses "Back" or "Home" on a Google TV, the TV OS often instantly freezes 
        // the backgrounded receiver app. It doesn't send PLAYER_STATE_IDLE and it doesn't end the 
        // Cast session cleanly, leaving the phone stuck thinking it's still casting.
        // We run a continuous watchdog that pings the TV's media receiver. If the TV fails to 
        // respond to status requests, we know the receiver app was killed/frozen and we sever the connection.
        scope.launch {
            _casting
                .map { it != null }
                .distinctUntilChanged()
                .collectLatest { active ->
                    if (active) {
                        while (true) {
                            delay(3000L)
                            val client = sessionManager?.currentCastSession?.remoteMediaClient
                            if (_casting.value != null && client != null) {
                                val result = runCatching {
                                    suspendCancellableCoroutine { cont ->
                                        client.requestStatus().setResultCallback { res ->
                                            if (cont.isActive) cont.resume(res) {}
                                        }
                                    }
                                }.getOrNull()

                                if (result == null || !result.status.isSuccess) {
                                    Log.w(TAG, "Watchdog: TV media receiver failed to respond to status ping! Disconnecting ghost session.")
                                    stop()
                                }
                            }
                        }
                    }
                }
        }
    }

    fun available(): Boolean = sessionManager != null

    /** Devices as the MediaRouter sees them right now. Pair this with a discovery callback. */
    fun devices(): List<CastDevice> = routes()

    fun select(device: CastDevice): Boolean {
        return runCatching {
            val router = androidx.mediarouter.media.MediaRouter.getInstance(context)
            val route = router.routes.firstOrNull { it.id == device.id } ?: return false
            router.selectRoute(route)
            true
        }.getOrDefault(false)
    }

    fun activeDeviceName(): String? = runCatching {
        sessionManager?.currentCastSession?.castDevice?.friendlyName
    }.getOrNull()

    /** Waits out the route selection → session start handshake, which is not instant. */
    suspend fun awaitSession(timeoutMs: Long = SESSION_TIMEOUT_MS): Boolean {
        val manager = sessionManager ?: return false
        var waited = 0L
        while (waited < timeoutMs) {
            val session = manager.currentCastSession
            if (session?.remoteMediaClient != null) {
                // If we had to poll for the session, the TV just launched the receiver app.
                // The Cast SDK marks it connected, but the TV's media element often needs another
                // moment to stabilize before it can accept a load() command without erroring out.
                if (waited > 0L) {
                    delay(1500L)
                }
                return true
            }
            delay(SESSION_POLL_MS)
            waited += SESSION_POLL_MS
        }
        return false
    }

    /**
     * Returns the TV's current playback position in ms, so the phone can resume from there
     * when casting ends. Zero if the session/client is unavailable.
     */
    fun approximatePositionMs(): Long = runCatching {
        sessionManager?.currentCastSession?.remoteMediaClient?.approximateStreamPosition ?: 0L
    }.getOrDefault(0L)

    /** Hands the gateway URL to the receiver. */
    suspend fun load(target: CastTarget): Result<Unit> {
        val manager = sessionManager ?: return Result.failure(IllegalStateException("no_cast"))
        val session = manager.currentCastSession ?: return Result.failure(IllegalStateException("no_session"))
        val client = session.remoteMediaClient ?: return Result.failure(IllegalStateException("no_media_client"))
        val deviceName = session.castDevice?.friendlyName.orEmpty()

        // Ensure our persistent listener is attached to catch TV-side cancellations.
        client.removeListener(mediaListener)
        client.addListener(mediaListener)

        val meta = MediaMetadata(MediaMetadata.MEDIA_TYPE_MOVIE)
        meta.putString(MediaMetadata.KEY_TITLE, target.title)
        val mediaInfo = MediaInfo.Builder(target.url)
            .setStreamType(if (target.live) MediaInfo.STREAM_TYPE_LIVE else MediaInfo.STREAM_TYPE_BUFFERED)
            .setContentType(target.mime)
            .setMetadata(meta)
            .build()

        // Fire the load request and wait only for the SDK to confirm it accepted the command.
        // We do NOT wait for the TV's player state to change — that can take several seconds and
        // causes the double-tap UX issue. The cast icon turns on immediately on SDK acceptance.
        // If the TV ultimately can't play the stream, the session will end and _casting → null.
        return kotlinx.coroutines.suspendCancellableCoroutine { cont ->
            client.load(mediaInfo, MediaLoadOptions.Builder().setAutoplay(true).build())
                .setResultCallback { result ->
                    Log.d(TAG, "cast load result statusCode=${result.status.statusCode} msg=${result.status.statusMessage}")
                    if (cont.isActive) {
                        if (result.status.isSuccess) {
                            _casting.value = CastHandoff(deviceName, target.title)
                            cont.resume(Result.success(Unit)) {}
                        } else {
                            cont.resume(Result.failure(Exception("load_failed: ${result.status.statusMessage}"))) {}
                        }
                    }
                }
        }
    }

    /** Replaces what the TV is playing, keeping the session — this is how zapping works while casting. */
    suspend fun reload(target: CastTarget): Result<Unit> = load(target)

    fun stop() {
        _casting.value = null
        unregisterDiscovery()
        runCatching { sessionManager?.endCurrentSession(true) }
    }

    private fun unregisterDiscovery() {
        if (discoveryRegistered) {
            runCatching {
                val router = androidx.mediarouter.media.MediaRouter.getInstance(context)
                router.removeCallback(discoveryCallback)
            }
            discoveryRegistered = false
        }
    }

    /**
     * MediaRouter only surfaces devices while a discovery callback is registered, so asking for the list
     * without this returns nothing on a cold start.
     */
    private fun routes(includeAll: Boolean = false): List<CastDevice> = runCatching {
        val router = androidx.mediarouter.media.MediaRouter.getInstance(context)
        val selector = androidx.mediarouter.media.MediaRouteSelector.Builder()
            .addControlCategory(
                // Must match the receiver the load targets, or discovery finds no devices.
                CastMediaControlIntent.categoryForCast(CastReceiverConfig.appId(context)),
            )
            .build()
        if (!includeAll && !discoveryRegistered) {
            router.addCallback(selector, discoveryCallback, androidx.mediarouter.media.MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY)
            discoveryRegistered = true
        }
        router.routes
            .filter { it.matchesSelector(selector) }
            .map { CastDevice(id = it.id, name = it.name) }
            .distinctBy { it.id }
    }.getOrDefault(emptyList())

    private val discoveryCallback = object : androidx.mediarouter.media.MediaRouter.Callback() {}

    private companion object {
        const val TAG = "CastMediaGateway"
        const val SESSION_TIMEOUT_MS = 8_000L
        const val SESSION_POLL_MS = 200L
        const val LOAD_TIMEOUT_MS = 12_000L  // max wait for TV to enter LOADING/BUFFERING/PLAYING
    }
}
