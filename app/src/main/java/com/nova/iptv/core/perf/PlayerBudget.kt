package com.nova.iptv.core.perf

import timber.log.Timber
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Hardware decoder budget across the application.
 *
 * Cheap Android TV sticks (Amlogic S905Y2, MTK 8695, Fire TV Stick Lite) only expose two or four
 * hardware decoders total. Creating a 5th ExoPlayer silently falls back to a software decoder or
 * throws MediaCodec.CodecException, taking the whole playback session down. Every player created
 * by PlayerManager registers here and releases when torn down so we never exceed what the silicon
 * can deliver, and so transitions (Home preview -> Fullscreen, Fullscreen -> Multi-view) cannot
 * accidentally hold two full decoders at once.
 */
@Singleton
class PlayerBudget @Inject constructor() {

    enum class Mode { IDLE, PREVIEW, FULLSCREEN, FULLSCREEN_PLUS_PREVIEW, MULTIVIEW }

    private val decoderCount = AtomicInteger(0)
    @Volatile var mode: Mode = Mode.IDLE
        private set

    private var fullscreenHeld = false
    private var previewHeld = false

    val activeDecoders: Int get() = decoderCount.get()

    @Synchronized
    private fun recomputeSinglePlayerState() {
        when {
            fullscreenHeld && previewHeld -> {
                mode = Mode.FULLSCREEN_PLUS_PREVIEW
                decoderCount.set(2)
            }
            fullscreenHeld -> {
                mode = Mode.FULLSCREEN
                decoderCount.set(1)
            }
            previewHeld -> {
                mode = Mode.PREVIEW
                decoderCount.set(1)
            }
            else -> {
                mode = Mode.IDLE
                decoderCount.set(0)
            }
        }
    }

    @Synchronized
    fun acquireFullscreen(): Boolean {
        if (mode == Mode.MULTIVIEW) {
            Timber.w("PlayerBudget: refuse fullscreen while multi-view is active")
            return false
        }
        fullscreenHeld = true
        recomputeSinglePlayerState()
        return true
    }

    @Synchronized
    fun acquirePreview(): Boolean {
        if (mode == Mode.MULTIVIEW) return false
        previewHeld = true
        recomputeSinglePlayerState()
        return true
    }

    @Synchronized
    fun releasePreview() {
        if (mode == Mode.MULTIVIEW || !previewHeld) return
        previewHeld = false
        recomputeSinglePlayerState()
    }

    /**
     * Transfers the single decoder slot owned by fullscreen playback to the home preview when an
     * existing `main` player is demoted instead of rebuilt. Does not allocate a second decoder.
     */
    @Synchronized
    fun adoptPreviewFromFullscreen() {
        if (mode == Mode.MULTIVIEW) return
        fullscreenHeld = false
        previewHeld = true
        recomputeSinglePlayerState()
    }

    @Synchronized
    fun releaseFullscreen() {
        if (mode == Mode.MULTIVIEW || !fullscreenHeld) return
        fullscreenHeld = false
        recomputeSinglePlayerState()
    }

    /**
     * Reserves up to [requested] decoders for multi-view. Low-RAM hardware is capped at 4 tiles
     * even if the UI tries to open 9. Returns the number actually granted (`0` when single-player
     * fullscreen or preview decoders are still active).
     */
    @Synchronized
    fun acquireMultiView(requested: Int): Int {
        if (mode == Mode.PREVIEW || mode == Mode.FULLSCREEN || mode == Mode.FULLSCREEN_PLUS_PREVIEW) {
            Timber.w("PlayerBudget: refuse multi-view while fullscreen/preview is live")
            return 0
        }
        fullscreenHeld = false
        previewHeld = false
        val cap = if (LowRam.isLowRam) 4 else 9
        val granted = requested.coerceIn(1, cap)
        mode = Mode.MULTIVIEW
        decoderCount.set(granted)
        return granted
    }

    @Synchronized
    fun dropMultiViewTo(n: Int) {
        if (mode == Mode.MULTIVIEW) {
            decoderCount.set(n.coerceAtLeast(0))
            if (n <= 0) mode = Mode.IDLE
        }
    }

    @Synchronized
    fun releaseMultiView() {
        if (mode == Mode.MULTIVIEW) {
            fullscreenHeld = false
            previewHeld = false
            mode = Mode.IDLE
            decoderCount.set(0)
        }
    }

    @Synchronized
    fun emergencyReleaseAll() {
        fullscreenHeld = false
        previewHeld = false
        mode = Mode.IDLE
        decoderCount.set(0)
    }
}
