package com.nova.iptv.core.perf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiViewPlaybackPolicyTest {
    @Test
    fun fourPlayersUseBoundedBufferAndTileResolution() {
        assertEquals(
            MultiViewPlaybackPolicy.BufferProfile(6_000, 14_000, 2_000, 4_000),
            MultiViewPlaybackPolicy.bufferProfile(4),
        )
        assertEquals(
            MultiViewPlaybackPolicy.VideoSize(960, 540),
            MultiViewPlaybackPolicy.adaptiveVideoSize(4),
        )
        assertEquals(3_500_000, MultiViewPlaybackPolicy.adaptiveMaxBitrate(4))
    }

    @Test
    fun twoPlayersCanUseLargerBufferAndRendition() {
        assertEquals(
            MultiViewPlaybackPolicy.BufferProfile(8_000, 20_000, 2_000, 4_000),
            MultiViewPlaybackPolicy.bufferProfile(2),
        )
        assertEquals(
            MultiViewPlaybackPolicy.VideoSize(1280, 720),
            MultiViewPlaybackPolicy.adaptiveVideoSize(2),
        )
        assertEquals(6_000_000, MultiViewPlaybackPolicy.adaptiveMaxBitrate(2))
    }

    @Test
    fun fallbackRequiresAStalledMajorityOfFour() {
        assertTrue(MultiViewPlaybackPolicy.shouldFallbackToTwo(4, 3))
        assertFalse(MultiViewPlaybackPolicy.shouldFallbackToTwo(4, 2))
        assertFalse(MultiViewPlaybackPolicy.shouldFallbackToTwo(3, 3))
    }
}
