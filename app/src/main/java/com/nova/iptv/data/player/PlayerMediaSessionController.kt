package com.nova.iptv.data.player

import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import timber.log.Timber

/**
 * Pure policy for Picture-in-Picture aspect-ratio clamping and auto-enter eligibility.
 *
 * Android throws [IllegalArgumentException] when a PiP [android.util.Rational] falls outside
 * `0.418410..2.390000`. Clamping to `0.42..2.38` guarantees vertical 9:16 and ultra-wide 21:9
 * streams never crash `setPictureInPictureParams`.
 */
object PipPolicy {
    private const val MIN_RATIO = 0.42f
    private const val MAX_RATIO = 2.38f

    fun clampedRationalComponents(videoWidth: Int, videoHeight: Int): Pair<Int, Int> {
        if (videoWidth <= 0 || videoHeight <= 0) return 16 to 9
        val raw = videoWidth.toFloat() / videoHeight.toFloat()
        if (!raw.isFinite() || raw <= 0f) return 16 to 9
        val clamped = raw.coerceIn(MIN_RATIO, MAX_RATIO)
        return (clamped * 1000f).toInt().coerceAtLeast(1) to 1000
    }

    fun shouldAutoEnterPip(
        supportsPip: Boolean,
        isTv: Boolean,
        playerScreenActive: Boolean,
        isPlaying: Boolean,
    ): Boolean = supportsPip && !isTv && playerScreenActive && isPlaying
}

/**
 * Platform [MediaSession] bridge (Android SDK 26+) so Bluetooth headsets, Android shade /
 * lockscreen transport controls, Wear OS, and PiP stay synchronized with [PlayerManager]
 * without requiring external Maven session artifacts.
 */
class PlayerMediaSessionController(
    context: Context,
    private val playerManager: PlayerManager,
    private val seekStepMsProvider: () -> Long,
) {
    private val session: MediaSession? = runCatching {
        MediaSession(context.applicationContext ?: context, "VesperPlayerSession").apply {
            setCallback(
                object : MediaSession.Callback() {
                    override fun onPlay() {
                        playerManager.attachablePlayer()?.play()
                    }

                    override fun onPause() {
                        playerManager.attachablePlayer()?.pause()
                    }

                    override fun onStop() {
                        playerManager.attachablePlayer()?.pause()
                    }

                    override fun onSeekTo(pos: Long) {
                        playerManager.seekTo(pos)
                    }

                    override fun onFastForward() {
                        playerManager.seekBy(seekStepMsProvider())
                    }

                    override fun onRewind() {
                        playerManager.seekBy(-seekStepMsProvider())
                    }
                },
            )
        }
    }.onFailure { Timber.w(it, "Unable to initialize platform MediaSession") }.getOrNull()

    fun update(
        active: Boolean,
        playing: Boolean,
        buffering: Boolean,
        title: String,
        positionMs: Long = 0L,
    ) {
        val mediaSession = session ?: return
        runCatching {
            if (!active) {
                val idleState = PlaybackState.Builder()
                    .setActions(0L)
                    .setState(PlaybackState.STATE_NONE, 0L, 0f)
                    .build()
                mediaSession.setPlaybackState(idleState)
                mediaSession.isActive = false
                return
            }
            val actions = PlaybackState.ACTION_PLAY or
                PlaybackState.ACTION_PAUSE or
                PlaybackState.ACTION_PLAY_PAUSE or
                PlaybackState.ACTION_STOP or
                PlaybackState.ACTION_SEEK_TO or
                PlaybackState.ACTION_FAST_FORWARD or
                PlaybackState.ACTION_REWIND
            val stateCode = when {
                playing -> PlaybackState.STATE_PLAYING
                buffering -> PlaybackState.STATE_BUFFERING
                else -> PlaybackState.STATE_PAUSED
            }
            val speed = if (playing) 1f else 0f
            mediaSession.setMetadata(
                MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                    .build(),
            )
            mediaSession.setPlaybackState(
                PlaybackState.Builder()
                    .setActions(actions)
                    .setState(stateCode, positionMs.coerceAtLeast(0L), speed)
                    .build(),
            )
            mediaSession.isActive = true
        }.onFailure { Timber.w(it, "MediaSession state update failed") }
    }

    fun release() {
        runCatching {
            session?.isActive = false
            session?.release()
        }
    }
}
