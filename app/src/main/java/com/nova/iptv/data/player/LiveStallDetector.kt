package com.nova.iptv.data.player

/**
 * Detects a live player that wants to play but is stuck in STATE_BUFFERING.
 *
 * ExoPlayer only reports an error when a read fails or times out, so two stalls go unnoticed by
 * the error-driven live retry:
 *  - **Starved:** the provider keeps the socket open but sends nothing, or loading is never
 *    resumed. The buffered position stops moving for [starvedMs].
 *  - **Not rendering:** plenty of media is buffered but the renderers never become ready (seen on
 *    the Amlogic decoder after repeated surface hand-offs). Buffering with at least
 *    [renderStallBufferMs] of media for [renderStallMs] cannot be a network wait.
 *
 * Feed one sample per tick for one player; it answers true once, then starts over.
 */
internal class LiveStallDetector(
    private val starvedMs: Long = DEFAULT_STARVED_MS,
    private val renderStallMs: Long = DEFAULT_RENDER_STALL_MS,
    private val renderStallBufferMs: Long = DEFAULT_RENDER_STALL_BUFFER_MS,
) {
    private var lastBufferedPositionMs = UNSET
    private var positionUnchangedSinceMs = 0L
    private var wellBufferedSinceMs = UNSET

    fun onSample(
        nowMs: Long,
        buffering: Boolean,
        wantsToPlay: Boolean,
        bufferedPositionMs: Long,
        bufferedDurationMs: Long,
    ): Boolean {
        if (!buffering || !wantsToPlay) {
            reset()
            return false
        }
        if (bufferedDurationMs >= renderStallBufferMs) {
            if (wellBufferedSinceMs == UNSET) wellBufferedSinceMs = nowMs
            if (nowMs - wellBufferedSinceMs >= renderStallMs) {
                reset()
                return true
            }
        } else {
            wellBufferedSinceMs = UNSET
        }
        if (bufferedPositionMs != lastBufferedPositionMs) {
            lastBufferedPositionMs = bufferedPositionMs
            positionUnchangedSinceMs = nowMs
            return false
        }
        if (nowMs - positionUnchangedSinceMs >= starvedMs) {
            reset()
            return true
        }
        return false
    }

    fun reset() {
        lastBufferedPositionMs = UNSET
        positionUnchangedSinceMs = 0L
        wellBufferedSinceMs = UNSET
    }

    companion object {
        const val DEFAULT_STARVED_MS = 15_000L
        const val DEFAULT_RENDER_STALL_MS = 6_000L
        const val DEFAULT_RENDER_STALL_BUFFER_MS = 8_000L
        private const val UNSET = Long.MIN_VALUE
    }
}
