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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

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

    private val _casting = MutableStateFlow<CastHandoff?>(null)
    val casting: StateFlow<CastHandoff?> = _casting

    /** Null when this phone has no usable Cast support (no Play Services, no SDK init, no Wi-Fi). */
    val castContext: CastContext? by lazy {
        runCatching { CastContext.getSharedInstance(context) }
            .onFailure { Log.w(TAG, "Google Cast is unavailable on this device", it) }
            .getOrNull()
    }

    private val sessionManager: SessionManager? get() = castContext?.sessionManager

    private val listener = object : SessionManagerListener<CastSession> {
        override fun onSessionStarted(session: CastSession, sessionId: String) = Unit
        override fun onSessionStarting(session: CastSession) = Unit
        override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) = Unit
        override fun onSessionResuming(session: CastSession, sessionId: String) = Unit
        override fun onSessionResumeFailed(session: CastSession, error: Int) {
            Log.w(TAG, "cast session failed to resume: $error")
            _casting.value = null
        }
        override fun onSessionStartFailed(session: CastSession, error: Int) {
            Log.w(TAG, "cast session failed to start: $error")
            _casting.value = null
        }

        override fun onSessionEnded(session: CastSession, error: Int) {
            _casting.value = null
        }

        override fun onSessionEnding(session: CastSession) = Unit
        override fun onSessionSuspended(session: CastSession, reason: Int) = Unit
    }

    init {
        runCatching { sessionManager?.addSessionManagerListener(listener, CastSession::class.java) }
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
            if (manager.currentCastSession != null) return true
            delay(SESSION_POLL_MS)
            waited += SESSION_POLL_MS
        }
        return manager.currentCastSession != null
    }

    /** Hands the gateway URL to the receiver. */
    suspend fun load(target: CastTarget): Result<Unit> {
        val manager = sessionManager ?: return Result.failure(IllegalStateException("no_cast"))
        val session = manager.currentCastSession ?: return Result.failure(IllegalStateException("no_session"))
        val client = session.remoteMediaClient ?: return Result.failure(IllegalStateException("no_media_client"))
        val deviceName = session.castDevice?.friendlyName.orEmpty()

        val meta = MediaMetadata(MediaMetadata.MEDIA_TYPE_MOVIE)
        meta.putString(MediaMetadata.KEY_TITLE, target.title)
        val mediaInfo = MediaInfo.Builder(target.url)
            .setStreamType(if (target.live) MediaInfo.STREAM_TYPE_LIVE else MediaInfo.STREAM_TYPE_BUFFERED)
            .setContentType(target.mime)
            .setMetadata(meta)
            .build()

        return runCatching {
            val started = kotlinx.coroutines.withTimeoutOrNull(LOAD_TIMEOUT_MS) {
                kotlinx.coroutines.suspendCancellableCoroutine<Unit> { cont ->
                    val listener = object : com.google.android.gms.cast.framework.media.RemoteMediaClient.Listener {
                        override fun onStatusUpdated() {
                            val state = client.mediaStatus?.playerState
                            Log.d(TAG, "cast player state: $state")
                            when (state) {
                                com.google.android.gms.cast.MediaStatus.PLAYER_STATE_PLAYING,
                                com.google.android.gms.cast.MediaStatus.PLAYER_STATE_BUFFERING,
                                com.google.android.gms.cast.MediaStatus.PLAYER_STATE_LOADING -> {
                                    client.removeListener(this)
                                    if (cont.isActive) cont.resume(Unit) {}
                                }
                                com.google.android.gms.cast.MediaStatus.PLAYER_STATE_IDLE -> {
                                    val idleReason = client.mediaStatus?.idleReason
                                    // ERROR means the TV couldn't play it; FINISHED means user stopped it
                                    if (idleReason == com.google.android.gms.cast.MediaStatus.IDLE_REASON_ERROR) {
                                        Log.w(TAG, "cast idle ERROR after load")
                                        client.removeListener(this)
                                        if (cont.isActive) cont.cancel(Exception("idle_error"))
                                    }
                                    // FINISHED/NONE while loading = ignore, wait for next status update
                                }
                            }
                        }
                        override fun onMetadataUpdated() {}
                        override fun onQueueStatusUpdated() {}
                        override fun onPreloadStatusUpdated() {}
                        override fun onSendingRemoteMediaRequest() {}
                        override fun onAdBreakStatusUpdated() {}
                    }
                    client.addListener(listener)
                    cont.invokeOnCancellation { client.removeListener(listener) }

                    client.load(mediaInfo, MediaLoadOptions.Builder().setAutoplay(true).build())
                        .setResultCallback { result ->
                            Log.d(TAG, "cast load result statusCode=${result.status.statusCode} msg=${result.status.statusMessage}")
                            if (!result.status.isSuccess) {
                                client.removeListener(listener)
                                if (cont.isActive) cont.cancel(Exception("load_failed: ${result.status.statusMessage}"))
                            }
                            // On success, wait for the listener to confirm LOADING/BUFFERING/PLAYING
                        }
                }
            }
            // If we timed out (started==null), the request was still accepted by the SDK — treat as success.
            // This handles the case where the TV is slow to update its player state.
            Log.d(TAG, "cast load completed (timed_out=${started == null})")
            _casting.value = CastHandoff(deviceName, target.title)
        }
    }

    /** Replaces what the TV is playing, keeping the session — this is how zapping works while casting. */
    suspend fun reload(target: CastTarget): Result<Unit> = load(target)

    fun stop() {
        _casting.value = null
        runCatching { sessionManager?.endCurrentSession(true) }
    }

    /**
     * MediaRouter only surfaces devices while a discovery callback is registered, so asking for the list
     * without this returns nothing on a cold start.
     */
    private fun routes(includeAll: Boolean = false): List<CastDevice> = runCatching {
        val router = androidx.mediarouter.media.MediaRouter.getInstance(context)
        val selector = androidx.mediarouter.media.MediaRouteSelector.Builder()
            .addControlCategory(
                CastMediaControlIntent.categoryForCast(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID),
            )
            .build()
        if (!includeAll) {
            router.addCallback(selector, discoveryCallback, androidx.mediarouter.media.MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY)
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
