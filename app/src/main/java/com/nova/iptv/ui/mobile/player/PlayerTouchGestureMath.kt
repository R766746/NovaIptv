package com.nova.iptv.ui.mobile.player

import kotlin.math.abs

internal enum class DoubleTapZone { BACKWARD, CENTER, FORWARD }

internal enum class DragAxis { NONE, HORIZONTAL, VERTICAL }

internal object PlayerTouchGestureMath {
    const val DEFAULT_ZONE_FRACTION = 0.35f
    const val MAX_HORIZONTAL_SWEEP_MS = 180_000L

    fun clampSeekStepSec(rawSec: Int): Int = rawSec.coerceIn(5, 120)

    fun doubleTapZone(
        xPx: Float,
        widthPx: Float,
        zoneFraction: Float = DEFAULT_ZONE_FRACTION,
    ): DoubleTapZone {
        if (widthPx <= 0f) return DoubleTapZone.CENTER
        val clampedZone = zoneFraction.coerceIn(0.15f, 0.45f)
        return when {
            xPx < widthPx * clampedZone -> DoubleTapZone.BACKWARD
            xPx > widthPx * (1f - clampedZone) -> DoubleTapZone.FORWARD
            else -> DoubleTapZone.CENTER
        }
    }

    fun classifyDragAxis(
        dxPx: Float,
        dyPx: Float,
        touchSlopPx: Float,
        seekable: Boolean,
    ): DragAxis {
        val absDx = abs(dxPx)
        val absDy = abs(dyPx)
        if (absDx <= touchSlopPx && absDy <= touchSlopPx) return DragAxis.NONE
        return if (absDx > absDy) {
            if (seekable) DragAxis.HORIZONTAL else DragAxis.NONE
        } else {
            DragAxis.VERTICAL
        }
    }

    fun computeHorizontalScrubTargetMs(
        startPositionMs: Long,
        totalDxPx: Float,
        widthPx: Float,
        durationMs: Long,
        maxSweepMs: Long = MAX_HORIZONTAL_SWEEP_MS,
    ): Long {
        if (durationMs <= 0L || widthPx <= 0f) return startPositionMs.coerceAtLeast(0L)
        val sweepMs = durationMs.coerceAtMost(maxSweepMs).coerceAtLeast(1_000L)
        val deltaMs = ((totalDxPx / widthPx) * sweepMs.toFloat()).toLong()
        return (startPositionMs + deltaMs).coerceIn(0L, durationMs)
    }
}
