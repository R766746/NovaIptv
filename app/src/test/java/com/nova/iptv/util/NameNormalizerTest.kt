package com.nova.iptv.util

import com.nova.iptv.core.util.NameNormalizer
import com.nova.iptv.core.util.TimeFmt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NameNormalizerTest {
    @Test
    fun stripsQualityAndCountryBrackets() {
        assertEquals("CNN", NameNormalizer.normalize("CNN HD"))
        assertEquals("BBC WORLD", NameNormalizer.normalize("BBC World FHD [UK]"))
        assertEquals("SKY SPORTS", NameNormalizer.normalize("Sky Sports 4K HEVC"))
    }

    @Test
    fun similarNamesMatch() {
        assertTrue(NameNormalizer.similar("CNN HD", "CNN"))
        assertTrue(NameNormalizer.similar("Discovery (US)", "Discovery"))
    }
}
