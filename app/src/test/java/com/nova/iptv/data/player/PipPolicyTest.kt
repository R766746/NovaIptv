package com.nova.iptv.data.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PipPolicyTest {

    @Test
    fun `unknown or invalid video dimensions default to 16 by 9`() {
        assertEquals(16 to 9, PipPolicy.clampedRationalComponents(0, 0))
        assertEquals(16 to 9, PipPolicy.clampedRationalComponents(-1920, 1080))
    }

    @Test
    fun `portrait 9 by 16 and ultra-wide 32 by 9 clamp within Android PiP bounds`() {
        val (portraitNum, portraitDen) = PipPolicy.clampedRationalComponents(1080, 1920)
        val portraitRatio = portraitNum.toFloat() / portraitDen.toFloat()
        assertTrue(portraitRatio in 0.42f..2.38f)

        val (ultraNum, ultraDen) = PipPolicy.clampedRationalComponents(3840, 1080)
        val ultraRatio = ultraNum.toFloat() / ultraDen.toFloat()
        assertTrue(ultraRatio in 0.42f..2.38f)
        assertEquals(2380 to 1000, ultraNum to ultraDen)
    }

    @Test
    fun `shouldAutoEnterPip requires phone form factor, active player screen, and active playback`() {
        assertTrue(
            PipPolicy.shouldAutoEnterPip(
                supportsPip = true,
                isTv = false,
                playerScreenActive = true,
                isPlaying = true,
            ),
        )
        assertFalse(
            PipPolicy.shouldAutoEnterPip(
                supportsPip = true,
                isTv = true,
                playerScreenActive = true,
                isPlaying = true,
            ),
        )
        assertFalse(
            PipPolicy.shouldAutoEnterPip(
                supportsPip = true,
                isTv = false,
                playerScreenActive = false,
                isPlaying = true,
            ),
        )
        assertFalse(
            PipPolicy.shouldAutoEnterPip(
                supportsPip = true,
                isTv = false,
                playerScreenActive = true,
                isPlaying = false,
            ),
        )
    }
}
