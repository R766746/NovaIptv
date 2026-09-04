package com.nova.iptv.data.local

import com.nova.iptv.domain.model.ProviderConnectionLimits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProviderConnectionLimitsTest {
    @Test
    fun manualLimitOverridesReportedLimit() {
        val limits = ProviderConnectionLimits(
            reported = mapOf("provider" to 4),
            manual = mapOf("provider" to 2),
        )

        assertEquals(4, limits.reportedFor("provider"))
        assertEquals(2, limits.manualFor("provider"))
        assertEquals(2, limits.effectiveFor("provider"))
        assertNull(limits.effectiveFor("unknown"))
    }

    @Test
    fun reportedLimitIsAdvisoryAndNeverCapsMultiview() {
        // Panels routinely report 1 while serving several streams to one device,
        // so the reported number must never reduce the tile count on its own.
        val limits = ProviderConnectionLimits(reported = mapOf("provider" to 1))

        assertEquals(1, limits.reportedFor("provider"))
        assertNull(limits.enforcedFor("provider"))
    }

    @Test
    fun onlyAnExplicitManualLimitCapsMultiview() {
        val automatic = ProviderConnectionLimits(reported = mapOf("provider" to 4))
        val overridden = ProviderConnectionLimits(
            reported = mapOf("provider" to 4),
            manual = mapOf("provider" to 2),
        )

        assertNull(automatic.enforcedFor("provider"))
        assertEquals(2, overridden.enforcedFor("provider"))
        assertNull(overridden.enforcedFor("unknown"))
    }

    @Test
    fun multiviewOpensEveryTileTheLayoutAllowsWithoutAnOverride() {
        // Mirrors MultiViewRoute: (enforced ?: layout).coerceIn(1, layout).
        fun activeTiles(enforced: Int?, layout: Int) = (enforced ?: layout).coerceIn(1, layout)

        val reportedOne = ProviderConnectionLimits(reported = mapOf("provider" to 1))
        assertEquals(4, activeTiles(reportedOne.enforcedFor("provider"), 4))
        assertEquals(2, activeTiles(reportedOne.enforcedFor("provider"), 2))

        val capped = ProviderConnectionLimits(manual = mapOf("provider" to 2))
        assertEquals(2, activeTiles(capped.enforcedFor("provider"), 4))
    }

    @Test
    fun encodedLimitsRoundTripAndDiscardInvalidEntries() {
        val encoded = encodeProviderLimits(
            mapOf(
                "second" to 2,
                "first" to 1,
                "ignored" to 0,
                "bad\nid" to 4,
            ),
        )

        assertEquals("first\t1\nsecond\t2", encoded)
        assertEquals(mapOf("first" to 1, "second" to 2), decodeProviderLimits(encoded))
        assertEquals(emptyMap<String, Int>(), decodeProviderLimits("invalid\nzero\t0\nbad\tvalue"))
    }
}
