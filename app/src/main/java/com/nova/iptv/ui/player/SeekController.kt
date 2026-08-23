package com.nova.iptv.ui.player

/**
 * Pure seek/scrub math. Hold-to-fast-forward ramps the ghost thumb;
 * [PlayerViewModel] commits the position only on key-up / drag-end.
 */
object SeekController {
    const val HOLD_MS = 350L
    const val TICK_MS = 200L

    fun stepForTick(tickIndex: Int): Long = when {
        tickIndex < 8 -> 10_000L
        tickIndex < 20 -> 30_000L
        tickIndex < 40 -> 60_000L
        else -> 300_000L
    }

    fun clamp(positionMs: Long, durationMs: Long): Long {
        val duration = durationMs.coerceAtLeast(0L)
        return positionMs.coerceIn(0L, duration)
    }

    fun fromFraction(fraction: Float, durationMs: Long): Long {
        val duration = durationMs.coerceAtLeast(0L)
        return (fraction.coerceIn(0f, 1f) * duration).toLong()
    }

    fun fraction(positionMs: Long, durationMs: Long): Float {
        if (durationMs <= 0L) return 0f
        val value = positionMs.toFloat() / durationMs.toFloat()
        return if (value.isFinite()) value.coerceIn(0f, 1f) else 0f
    }
}
