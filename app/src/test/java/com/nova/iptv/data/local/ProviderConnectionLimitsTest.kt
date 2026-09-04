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
