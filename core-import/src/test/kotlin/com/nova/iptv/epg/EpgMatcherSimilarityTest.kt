package com.nova.iptv.epg

import com.nova.iptv.core.imports.EpgMatcher
import com.nova.iptv.core.imports.MatchableChannel
import com.nova.iptv.core.imports.ParsedMatchResult
import com.nova.iptv.core.imports.ParsedXmltvChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EpgMatcherSimilarityTest {

    private data class Ch(override val id: String, override val name: String, override val epgId: String = "") : MatchableChannel

    private val guide = listOf(
        ParsedXmltvChannel(id = "skysportsfootball.uk", displayNames = listOf("Sky Sports Football"), icon = ""),
        ParsedXmltvChannel(id = "skysportsf1.uk", displayNames = listOf("Sky Sports F1"), icon = ""),
        ParsedXmltvChannel(id = "espn.us", displayNames = listOf("ESPN"), icon = ""),
        ParsedXmltvChannel(id = "espn2.us", displayNames = listOf("ESPN2"), icon = ""),
    )

    @Test
    fun similarityPassRunsOnlyAfterTheKeyPasses() {
        val results = EpgMatcher().match(
            channels = listOf(
                Ch("exact", "Sky Sports F1"),                  // normalised-name pass
                Ch("typo", "UK: Sky Sport Football 4K"),       // only the similarity pass finds it
                Ch("sibling", "ESPN 3 HEVC"),                  // must stay unmatched
            ),
            xmltv = guide,
            extraTokens = "",
        ).associateBy { it.channelId }

        assertEquals("skysportsf1.uk", results.getValue("exact").xmltvId)
        assertEquals(ParsedMatchResult.Method.NORMALIZED_NAME, results.getValue("exact").method)
        assertEquals("skysportsfootball.uk", results.getValue("typo").xmltvId)
        assertEquals(ParsedMatchResult.Method.SIMILAR_NAME, results.getValue("typo").method)
        assertNull(results["sibling"])
    }
}
