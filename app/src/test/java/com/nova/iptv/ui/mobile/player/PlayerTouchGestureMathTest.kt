package com.nova.iptv.ui.mobile.player

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerTouchGestureMathTest {

    @Test
    fun `clampSeekStepSec respects configured values and clamps outliers`() {
        assertEquals(5, PlayerTouchGestureMath.clampSeekStepSec(1))
        assertEquals(15, PlayerTouchGestureMath.clampSeekStepSec(15))
        assertEquals(30, PlayerTouchGestureMath.clampSeekStepSec(30))
        assertEquals(120, PlayerTouchGestureMath.clampSeekStepSec(600))
    }

    @Test
    fun `doubleTapZone partitions backward, center, and forward touch zones`() {
        assertEquals(DoubleTapZone.BACKWARD, PlayerTouchGestureMath.doubleTapZone(100f, 1000f))
        assertEquals(DoubleTapZone.CENTER, PlayerTouchGestureMath.doubleTapZone(500f, 1000f))
        assertEquals(DoubleTapZone.FORWARD, PlayerTouchGestureMath.doubleTapZone(900f, 1000f))
    }

    @Test
    fun `classifyDragAxis locks horizontal only on seekable streams and vertical immediately past slop`() {
        // Below touch slop: no drag axis yet.
        assertEquals(
            DragAxis.NONE,
            PlayerTouchGestureMath.classifyDragAxis(dxPx = 5f, dyPx = 6f, touchSlopPx = 12f, seekable = true),
        )
        // Horizontal drag on VOD enters scrub mode.
        assertEquals(
            DragAxis.HORIZONTAL,
            PlayerTouchGestureMath.classifyDragAxis(dxPx = 48f, dyPx = 10f, touchSlopPx = 12f, seekable = true),
        )
        // Horizontal drag on live unseekable stream stays NONE rather than accidentally changing volume.
        assertEquals(
            DragAxis.NONE,
            PlayerTouchGestureMath.classifyDragAxis(dxPx = 48f, dyPx = 10f, touchSlopPx = 12f, seekable = false),
        )
        // Vertical drag on either live or VOD enters brightness/volume adjust mode.
        assertEquals(
            DragAxis.VERTICAL,
            PlayerTouchGestureMath.classifyDragAxis(dxPx = 8f, dyPx = -42f, touchSlopPx = 12f, seekable = false),
        )
    }

    @Test
    fun `computeHorizontalScrubTargetMs maps swipe fraction and clamps within stream duration`() {
        // Half-screen right swipe on a 1-hour movie sweeps +90s (half of 180s max sweep).
        assertEquals(
            150_000L,
            PlayerTouchGestureMath.computeHorizontalScrubTargetMs(
                startPositionMs = 60_000L,
                totalDxPx = 500f,
                widthPx = 1_000f,
                durationMs = 3_600_000L,
            ),
        )
        // Left swipe past 0 clamps cleanly to 0L.
        assertEquals(
            0L,
            PlayerTouchGestureMath.computeHorizontalScrubTargetMs(
                startPositionMs = 15_000L,
                totalDxPx = -800f,
                widthPx = 1_000f,
                durationMs = 3_600_000L,
            ),
        )
        // Right swipe near end clamps cleanly to durationMs.
        assertEquals(
            90_000L,
            PlayerTouchGestureMath.computeHorizontalScrubTargetMs(
                startPositionMs = 80_000L,
                totalDxPx = 900f,
                widthPx = 1_000f,
                durationMs = 90_000L,
            ),
        )
    }
}
