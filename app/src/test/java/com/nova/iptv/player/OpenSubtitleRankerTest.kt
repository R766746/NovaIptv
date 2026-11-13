package com.nova.iptv.player

import com.nova.iptv.data.player.MatchConfidence
import com.nova.iptv.data.player.OnlineSubtitleHit
import com.nova.iptv.data.player.OpenSubtitleRanker
import com.nova.iptv.data.player.SubtitleCandidate
import com.nova.iptv.data.player.SubtitleMatchPolicy
import com.nova.iptv.data.player.SubtitleMediaType
import com.nova.iptv.data.player.SubtitleRequest
import com.nova.iptv.data.remote.OsAttributes
import com.nova.iptv.data.remote.OsFeatureDetails
import com.nova.iptv.data.remote.OsFile
import com.nova.iptv.data.remote.OsSubtitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenSubtitleRankerTest {

    @Test
    fun `automatic pick takes only an exact match, however popular the others are`() {
        val hits = listOf(
            OnlineSubtitleHit(1, "en", "popular", 90_000, MatchConfidence.MEDIUM),
            OnlineSubtitleHit(2, "en", "exact", 10, MatchConfidence.HIGH),
        )
        assertEquals(2, OpenSubtitleRanker.pickAutomatic(hits)?.fileId)
        assertNull(OpenSubtitleRanker.pickAutomatic(hits.take(1)))
    }

    @Test
    fun `parses feature details sent as numbers or strings`() {
        // Moshi reads untyped JSON numbers as Double; ids may also arrive as strings.
        val raw = OsSubtitle(
            attributes = OsAttributes(
                language = "en",
                downloadCount = 12,
                release = "Dune.2021.1080p",
                files = listOf(OsFile(7, "Dune.2021.1080p.srt")),
                aiTranslated = false,
                foreignPartsOnly = 0.0,
                featureDetails = OsFeatureDetails(
                    featureType = "Movie",
                    title = "Dune",
                    year = 2021.0,
                    imdbId = "tt1160419",
                    tmdbId = 438631.0,
                ),
            ),
        )
        val c = SubtitleCandidate.from(raw)!!
        assertEquals(7, c.fileId)
        assertEquals(2021, c.year)
        assertEquals(438631, c.tmdbId)
        assertEquals(1160419, c.imdbId)
        assertEquals(false, c.foreignPartsOnly)
    }

    @Test
    fun `drops results without a file and hides rejected ones from the list`() {
        val raw = listOf(
            OsSubtitle(attributes = OsAttributes(language = "en", files = emptyList())),
            OsSubtitle(
                attributes = OsAttributes(
                    language = "en", machineTranslated = true, files = listOf(OsFile(1, "a.srt")),
                    featureDetails = OsFeatureDetails(featureType = "Movie", title = "Dune", year = 2021.0),
                ),
            ),
            OsSubtitle(
                attributes = OsAttributes(
                    language = "en", release = "Official", files = listOf(OsFile(7, "Official.en.srt")),
                    featureDetails = OsFeatureDetails(featureType = "Movie", title = "Dune", year = 2021.0),
                ),
            ),
        )
        val request = SubtitleRequest(SubtitleMediaType.MOVIE, "Dune", 2021, null, "en")
        val hits = OpenSubtitleRanker.toHits(SubtitleMatchPolicy.rate(request, OpenSubtitleRanker.candidates(raw)), "en")
        assertEquals(1, hits.size)
        assertEquals(7, hits.single().fileId)
        assertEquals(MatchConfidence.HIGH, hits.single().confidence)
        assertTrue(hits.single().label.contains("Official"))
    }
}
