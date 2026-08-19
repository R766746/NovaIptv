package com.nova.iptv.util

import com.nova.iptv.core.util.ArtworkTitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtworkTitleTest {
    @Test
    fun stripsQualityLanguageAndYear() {
        assertEquals("Leo", ArtworkTitle.withoutLanguage("Leo (2023) Tamil 1080p HEVC"))
        assertEquals("Jailer", ArtworkTitle.withoutLanguage("Jailer [2023] [Tamil] HQ"))
        assertEquals("Vikram", ArtworkTitle.withoutLanguage("Vikram 2022 Tamil 4K"))
    }

    @Test
    fun variantsPreferCleanThenTamil() {
        val v = ArtworkTitle.variants("Leo (2023) Tamil 1080p")
        assertTrue(v.contains("Leo"))
        assertTrue(v.any { it.contains("Tamil", ignoreCase = true) })
        assertFalse(v.any { it.contains("1080p", ignoreCase = true) })
    }

    @Test
    fun parseUnixSecondsAndIsoDate() {
        assertEquals(1_712_448_000_000L, ArtworkTitle.parseProviderTimestamp("1712448000"))
        assertEquals(1_712_448_000_000L, ArtworkTitle.parseProviderTimestamp("1712448000000"))
        assertEquals(1_709_856_000_000L, ArtworkTitle.parseProviderTimestamp("2024-03-08"))
        assertEquals(0L, ArtworkTitle.parseProviderTimestamp(""))
        assertEquals(0L, ArtworkTitle.parseProviderTimestamp("0"))
    }
}
