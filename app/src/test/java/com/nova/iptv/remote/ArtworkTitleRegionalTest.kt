package com.nova.iptv.remote

import com.nova.iptv.core.util.ArtworkTitle
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class ArtworkTitleRegionalTest {

    @Test
    fun indianTitlesHaveSouthAsianCue() {
        assertTrue(ArtworkTitle.hasSouthAsianCue("Leo (2023) Tamil 1080p"))
        assertTrue(ArtworkTitle.hasSouthAsianCue("Jawan (2023) Hindi 1080p"))
        assertTrue(ArtworkTitle.hasSouthAsianCue("RRR (2022) Telugu HDRip"))
        assertTrue(ArtworkTitle.hasSouthAsianCue("Kantara Kannada 2160p"))
        assertTrue(ArtworkTitle.hasSouthAsianCue("Manjummel Boys Malayalam"))
        assertTrue(ArtworkTitle.hasSouthAsianCue("Generic Title", categoryHint = "Kollywood Movies"))
        assertTrue(ArtworkTitle.hasSouthAsianCue("Generic Title", categoryHint = "Bollywood"))
        assertTrue(ArtworkTitle.hasSouthAsianCue("Unknown Title", locale = Locale("en", "IN")))
        assertTrue(ArtworkTitle.hasSouthAsianCue("Unknown Title", locale = Locale("ta", "LK")))
    }

    @Test
    fun nonIndianTitlesDoNotHaveSouthAsianCue() {
        assertFalse(ArtworkTitle.hasSouthAsianCue("Inception (2010) 1080p", locale = Locale.US))
        assertFalse(ArtworkTitle.hasSouthAsianCue("Breaking Bad S01E01 720p", categoryHint = "TV Shows", locale = Locale.US))
        assertFalse(ArtworkTitle.hasSouthAsianCue("Gladiator (2000) BluRay", locale = Locale.UK))
    }

    @Test
    fun variantsIncludeTamilOnlyWhenSouthAsianCuePresent() {
        val indianVariants = ArtworkTitle.variants("Leo (2023) Tamil 1080p")
        assertTrue(indianVariants.contains("Leo"))
        assertTrue(indianVariants.any { it.equals("Leo Tamil", ignoreCase = true) })

        val nonIndianVariants = ArtworkTitle.variants("Inception (2010) 1080p")
        assertTrue(nonIndianVariants.contains("Inception"))
        assertFalse(nonIndianVariants.any { it.contains("Tamil", ignoreCase = true) })
    }
}
