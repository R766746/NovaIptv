package com.nova.iptv.player

import androidx.media3.common.C
import com.nova.iptv.data.player.PreviewBufferPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewBufferPolicyTest {

    // Same numbers PlayerManager uses for the preview role: 2 s min, 5 s max, 0.5 s / 1 s to start.
    private val policy = PreviewBufferPolicy(minMs = 2_000, maxMs = 5_000, playMs = 500, rebufferMs = 1_000)

    @Test
    fun `loads below the minimum regardless of previous state`() {
        assertTrue(policy.shouldLoad(bufferedUs = 0L, wasLoading = false))
        assertTrue(policy.shouldLoad(bufferedUs = 1_999_999L, wasLoading = false))
    }

    @Test
    fun `stops at the maximum regardless of previous state`() {
        assertFalse(policy.shouldLoad(bufferedUs = 5_000_000L, wasLoading = true))
        assertFalse(policy.shouldLoad(bufferedUs = 30_000_000L, wasLoading = true))
    }

    @Test
    fun `keeps the previous state between minimum and maximum`() {
        assertTrue(policy.shouldLoad(bufferedUs = 3_000_000L, wasLoading = true))
        assertFalse(policy.shouldLoad(bufferedUs = 3_000_000L, wasLoading = false))
    }

    @Test
    fun `starts after the initial threshold and needs more after a rebuffer`() {
        assertFalse(policy.shouldStart(bufferedUs = 499_999L, rebuffering = false, targetLiveOffsetUs = C.TIME_UNSET))
        assertTrue(policy.shouldStart(bufferedUs = 500_000L, rebuffering = false, targetLiveOffsetUs = C.TIME_UNSET))
        assertFalse(policy.shouldStart(bufferedUs = 500_000L, rebuffering = true, targetLiveOffsetUs = C.TIME_UNSET))
        assertTrue(policy.shouldStart(bufferedUs = 1_000_000L, rebuffering = true, targetLiveOffsetUs = C.TIME_UNSET))
    }

    @Test
    fun `a short live offset lowers the start threshold to half the offset`() {
        assertTrue(policy.shouldStart(bufferedUs = 300_000L, rebuffering = true, targetLiveOffsetUs = 600_000L))
        assertFalse(policy.shouldStart(bufferedUs = 299_999L, rebuffering = true, targetLiveOffsetUs = 600_000L))
    }
}
