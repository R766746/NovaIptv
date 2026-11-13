package com.nova.iptv.player

import com.nova.iptv.data.player.LiveStallDetector
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveStallDetectorTest {

    private fun detector() = LiveStallDetector(starvedMs = 15_000L, renderStallMs = 6_000L, renderStallBufferMs = 8_000L)

    private fun LiveStallDetector.sample(
        now: Long,
        position: Long,
        buffered: Long = 1_000L,
        buffering: Boolean = true,
        wantsToPlay: Boolean = true,
    ) = onSample(now, buffering, wantsToPlay, position, buffered)

    @Test
    fun `starved - no buffering progress for the window is a stall`() {
        val d = detector()
        assertFalse(d.sample(0L, position = 1_000L))
        assertFalse(d.sample(10_000L, position = 1_000L))
        assertTrue(d.sample(15_000L, position = 1_000L))
    }

    @Test
    fun `starved - progress restarts the window`() {
        val d = detector()
        d.sample(0L, position = 1_000L)
        assertFalse(d.sample(12_000L, position = 1_500L))
        assertFalse(d.sample(26_000L, position = 1_500L))
        assertTrue(d.sample(27_000L, position = 1_500L))
    }

    @Test
    fun `not rendering - buffering with a large buffer is a stall even while loading continues`() {
        val d = detector()
        assertFalse(d.sample(0L, position = 24_000L, buffered = 24_000L))
        assertFalse(d.sample(3_000L, position = 27_000L, buffered = 27_000L))
        assertTrue(d.sample(6_000L, position = 33_000L, buffered = 33_000L))
    }

    @Test
    fun `a small buffer while loading progresses is a normal network wait`() {
        val d = detector()
        var position = 0L
        for (t in 0L..60_000L step 3_000L) {
            position += 500L
            assertFalse(d.sample(t, position = position, buffered = 2_000L))
        }
    }

    @Test
    fun `a paused or playing player is never a stall`() {
        val d = detector()
        assertFalse(d.sample(0L, position = 1_000L, buffered = 30_000L, wantsToPlay = false))
        assertFalse(d.sample(60_000L, position = 1_000L, buffered = 30_000L, wantsToPlay = false))
        assertFalse(d.sample(61_000L, position = 1_000L, buffered = 30_000L, buffering = false))
        assertFalse(d.sample(120_000L, position = 1_000L, buffered = 30_000L, buffering = false))
    }

    @Test
    fun `leaving the buffering state resets both windows`() {
        val d = detector()
        d.sample(0L, position = 1_000L, buffered = 10_000L)
        d.sample(5_000L, position = 1_000L, buffered = 10_000L, buffering = false)
        assertFalse(d.sample(6_000L, position = 1_000L, buffered = 10_000L))
        assertTrue(d.sample(12_000L, position = 1_000L, buffered = 10_000L))
    }

    @Test
    fun `reports once and then starts a new window`() {
        val d = detector()
        d.sample(0L, position = 1_000L)
        assertTrue(d.sample(15_000L, position = 1_000L))
        assertFalse(d.sample(16_000L, position = 1_000L))
    }
}
