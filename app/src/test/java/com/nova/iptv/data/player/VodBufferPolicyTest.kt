package com.nova.iptv.data.player

import com.nova.iptv.domain.model.BufferSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VodBufferPolicyTest {

    @Test
    fun `vod buffer loads continuously so the connection never idles`() {
        for (lowRam in listOf(true, false)) {
            for (size in BufferSize.values()) {
                val p = VodBufferPolicy.profile(size, lowRam)
                assertEquals("$size lowRam=$lowRam", p.minMs, p.maxMs)
            }
        }
    }

    @Test
    fun `default vod buffer rides out a dropped connection`() {
        // Must outlast the 15 s stream read timeout plus a reconnect.
        val p = VodBufferPolicy.profile(BufferSize.MEDIUM, lowRam = true)
        assertTrue(p.minMs >= 45_000)
    }

    @Test
    fun `low ram boxes cap the buffer by bytes`() {
        assertEquals(64 * 1024 * 1024, VodBufferPolicy.profile(BufferSize.LARGE, lowRam = true).targetBytes)
        assertTrue(
            VodBufferPolicy.profile(BufferSize.LARGE, lowRam = false).targetBytes >
                VodBufferPolicy.profile(BufferSize.LARGE, lowRam = true).targetBytes,
        )
    }

    @Test
    fun `playback starts as quickly as before`() {
        for (size in BufferSize.values()) {
            val p = VodBufferPolicy.profile(size, lowRam = true)
            assertTrue(p.playMs <= 2_500)
            assertTrue(p.rebufferMs <= 5_000)
        }
    }
}
