package com.nova.iptv.player

import com.nova.iptv.data.player.AfrModePolicy
import com.nova.iptv.data.player.DisplayModeSpec
import org.junit.Assert.assertEquals
import org.junit.Test

class AfrModePolicyTest {

    private val uhd60 = DisplayModeSpec(id = 1, width = 3840, height = 2160, refreshRate = 60f)
    private val uhd5994 = DisplayModeSpec(id = 2, width = 3840, height = 2160, refreshRate = 59.94f)
    private val uhd50 = DisplayModeSpec(id = 3, width = 3840, height = 2160, refreshRate = 50f)
    private val uhd25 = DisplayModeSpec(id = 4, width = 3840, height = 2160, refreshRate = 25f)
    private val uhd24 = DisplayModeSpec(id = 5, width = 3840, height = 2160, refreshRate = 24f)
    private val fhd50 = DisplayModeSpec(id = 6, width = 1920, height = 1080, refreshRate = 50f)

    @Test
    fun `25 fps goes to 50 Hz, not the numerically nearest 24 Hz`() {
        assertEquals(3, AfrModePolicy.pick(listOf(uhd60, uhd50, uhd24), currentModeId = 1, contentFps = 25f))
    }

    @Test
    fun `the higher multiple wins when both 25 Hz and 50 Hz exist`() {
        assertEquals(3, AfrModePolicy.pick(listOf(uhd60, uhd50, uhd25), currentModeId = 1, contentFps = 25f))
    }

    @Test
    fun `stays on the current mode when it already matches`() {
        assertEquals(3, AfrModePolicy.pick(listOf(uhd60, uhd50), currentModeId = 3, contentFps = 50f))
        assertEquals(2, AfrModePolicy.pick(listOf(uhd60, uhd5994), currentModeId = 2, contentFps = 29.97f))
        assertEquals(1, AfrModePolicy.pick(listOf(uhd60, uhd50), currentModeId = 1, contentFps = 30f))
    }

    @Test
    fun `film rates match 24 Hz within tolerance`() {
        assertEquals(5, AfrModePolicy.pick(listOf(uhd60, uhd24), currentModeId = 1, contentFps = 23.976f))
    }

    @Test
    fun `never drops resolution to find a matching rate`() {
        assertEquals(
            AfrModePolicy.NO_PREFERENCE,
            AfrModePolicy.pick(listOf(uhd60, fhd50), currentModeId = 1, contentFps = 25f),
        )
    }

    @Test
    fun `no preference when nothing matches or the input is unusable`() {
        assertEquals(AfrModePolicy.NO_PREFERENCE, AfrModePolicy.pick(listOf(uhd60, uhd24), 1, 25f))
        assertEquals(AfrModePolicy.NO_PREFERENCE, AfrModePolicy.pick(listOf(uhd60, uhd50), 99, 25f))
        assertEquals(AfrModePolicy.NO_PREFERENCE, AfrModePolicy.pick(listOf(uhd60, uhd50), 1, 0f))
        assertEquals(AfrModePolicy.NO_PREFERENCE, AfrModePolicy.pick(listOf(uhd60, uhd50), 1, Float.NaN))
        assertEquals(AfrModePolicy.NO_PREFERENCE, AfrModePolicy.pick(emptyList(), 1, 25f))
    }
}
