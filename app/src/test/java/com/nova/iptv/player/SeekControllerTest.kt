package com.nova.iptv.player

import com.nova.iptv.ui.player.SeekController
import org.junit.Assert.assertEquals
import org.junit.Test

class SeekControllerTest {
    @Test
    fun rampGrowsFromTenSecondsToFiveMinutes() {
        assertEquals(10_000L, SeekController.stepForTick(0))
        assertEquals(10_000L, SeekController.stepForTick(7))
        assertEquals(30_000L, SeekController.stepForTick(8))
        assertEquals(60_000L, SeekController.stepForTick(20))
        assertEquals(300_000L, SeekController.stepForTick(40))
    }

    @Test
    fun clampStaysInsideDuration() {
        assertEquals(0L, SeekController.clamp(-1_000L, 60_000L))
        assertEquals(60_000L, SeekController.clamp(90_000L, 60_000L))
        assertEquals(0L, SeekController.clamp(5_000L, 0L))
        assertEquals(12_000L, SeekController.clamp(12_000L, 60_000L))
    }

    @Test
    fun fractionRoundTrip() {
        assertEquals(30_000L, SeekController.fromFraction(0.5f, 60_000L))
        assertEquals(0.25f, SeekController.fraction(15_000L, 60_000L), 0.0001f)
        assertEquals(0f, SeekController.fraction(10L, 0L), 0f)
        assertEquals(0L, SeekController.fromFraction(-1f, 60_000L))
        assertEquals(60_000L, SeekController.fromFraction(2f, 60_000L))
        val atStart = SeekController.fraction(0L, 7_200_000L)
        assertEquals(0f, atStart, 0f)
        val bothMax = SeekController.fraction(Long.MAX_VALUE, Long.MAX_VALUE)
        assertEquals(true, bothMax.isFinite())
    }

    @Test
    fun holdScrubDoesNotPassDuration() {
        var pos = 55_000L
        val duration = 60_000L
        repeat(8) { tick ->
            pos = SeekController.clamp(pos + SeekController.stepForTick(tick), duration)
        }
        assertEquals(60_000L, pos)
    }
}
