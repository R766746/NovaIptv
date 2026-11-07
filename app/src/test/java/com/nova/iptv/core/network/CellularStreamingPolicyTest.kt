package com.nova.iptv.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CellularStreamingPolicyTest {

    @Test
    fun `warns only on pure cellular phone sessions before session approval`() {
        assertTrue(
            CellularStreamingPolicy.shouldWarnOnCellular(
                isTv = false,
                hasCellularTransport = true,
                hasWifiOrEthernetTransport = false,
                warnEnabled = true,
                sessionApproved = false,
            ),
        )
        // Wi-Fi active alongside cellular (multipath / VPN) does not trigger cellular warning.
        assertFalse(
            CellularStreamingPolicy.shouldWarnOnCellular(
                isTv = false,
                hasCellularTransport = true,
                hasWifiOrEthernetTransport = true,
                warnEnabled = true,
                sessionApproved = false,
            ),
        )
        // Approved session suppresses repeat warnings.
        assertFalse(
            CellularStreamingPolicy.shouldWarnOnCellular(
                isTv = false,
                hasCellularTransport = true,
                hasWifiOrEthernetTransport = false,
                warnEnabled = true,
                sessionApproved = true,
            ),
        )
        // TV devices never show mobile cellular prompt.
        assertFalse(
            CellularStreamingPolicy.shouldWarnOnCellular(
                isTv = true,
                hasCellularTransport = true,
                hasWifiOrEthernetTransport = false,
                warnEnabled = true,
                sessionApproved = false,
            ),
        )
    }

    @Test
    fun `effectiveMaxVideoBitrateBps caps cellular streams and lifts cap on Wi-Fi`() {
        assertEquals(
            2_500_000,
            CellularStreamingPolicy.effectiveMaxVideoBitrateBps(
                hasCellularTransport = true,
                hasWifiOrEthernetTransport = false,
                configuredKbps = CellularStreamingPolicy.BITRATE_DATA_SAVER_720P_KBPS,
            ),
        )
        assertNull(
            CellularStreamingPolicy.effectiveMaxVideoBitrateBps(
                hasCellularTransport = false,
                hasWifiOrEthernetTransport = true,
                configuredKbps = CellularStreamingPolicy.BITRATE_DATA_SAVER_720P_KBPS,
            ),
        )
        assertNull(
            CellularStreamingPolicy.effectiveMaxVideoBitrateBps(
                hasCellularTransport = true,
                hasWifiOrEthernetTransport = false,
                configuredKbps = CellularStreamingPolicy.BITRATE_UNLIMITED_KBPS,
            ),
        )
    }

    @Test
    fun `nextBitrateChoiceKbps cycles Unlimited to 720p to 1080p and back`() {
        val first = CellularStreamingPolicy.nextBitrateChoiceKbps(CellularStreamingPolicy.BITRATE_UNLIMITED_KBPS)
        assertEquals(CellularStreamingPolicy.BITRATE_DATA_SAVER_720P_KBPS, first)
        val second = CellularStreamingPolicy.nextBitrateChoiceKbps(first)
        assertEquals(CellularStreamingPolicy.BITRATE_BALANCED_1080P_KBPS, second)
        val third = CellularStreamingPolicy.nextBitrateChoiceKbps(second)
        assertEquals(CellularStreamingPolicy.BITRATE_UNLIMITED_KBPS, third)
    }
}
