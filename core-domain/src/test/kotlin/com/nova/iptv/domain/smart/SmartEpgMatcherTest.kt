package com.nova.iptv.domain.smart

import com.nova.iptv.domain.smart.SmartEpgMatcher.GuideChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartEpgMatcherTest {

    private val guide = listOf(
        GuideChannel("espn.us", listOf("ESPN")),
        GuideChannel("espn2.us", listOf("ESPN2", "ESPN 2")),
        GuideChannel("skysportsfootball.uk", listOf("Sky Sports Football")),
        GuideChannel("skysportspl.uk", listOf("Sky Sports Premier League")),
        GuideChannel("bbcone.uk", listOf("BBC One")),
        GuideChannel("bbctwo.uk", listOf("BBC Two")),
        GuideChannel("cnn.us", listOf("CNN International", "CNN")),
    )
    private val index = SmartEpgMatcher.Index(guide)

    private fun match(name: String) = index.bestMatch(name)?.guideId

    @Test
    fun noiseAndRegionTagsAreIgnored() {
        assertEquals(listOf("espn", "2"), SmartEpgMatcher.channelTokens("US: ESPN 2 HEVC"))
        assertEquals(listOf("sky", "sports", "football"), SmartEpgMatcher.channelTokens("UK | Sky Sports Football FHD (backup)"))
        assertEquals(listOf("bbc", "one"), SmartEpgMatcher.channelTokens("BBC One ᴴᴰ UK"))
    }

    @Test
    fun messyPlaylistNamesFindTheirGuideChannel() {
        assertEquals("espn2.us", match("US: ESPN 2 HEVC"))
        assertEquals("espn.us", match("USA | ESPN FHD"))
        assertEquals("skysportsfootball.uk", match("UK: Sky Sport Football 4K"))
        assertEquals("bbcone.uk", match("BBC ONE HD"))
        assertEquals("cnn.us", match("CNN International RAW"))
    }

    @Test
    fun numberedSiblingsAreNeverConfused() {
        assertEquals(0.0, SmartEpgMatcher.similarity("ESPN 2", "ESPN"), 0.0)
        assertEquals("espn.us", match("ESPN"))
        assertNull("ESPN 3 has no guide entry; ESPN/ESPN2 must not be guessed", match("ESPN 3"))
    }

    @Test
    fun weakOrAmbiguousMatchesAreLeftUnmatched() {
        assertNull(match("Sky Sports"))              // two Sky Sports channels, neither clearly right
        assertNull(match("BBC"))                     // One or Two?
        assertNull(match("Discovery Science"))       // nothing similar
        assertNull(match("TV"))                      // nothing left after cleaning
    }

    @Test
    fun similarityIsHighForTyposAndPlurals() {
        assertTrue(SmartEpgMatcher.similarity("Sky Sport Football", "Sky Sports Football") >= SmartEpgMatcher.DEFAULT_THRESHOLD)
        assertTrue(SmartEpgMatcher.similarity("Nickelodeon", "Nick Jr") < SmartEpgMatcher.DEFAULT_THRESHOLD)
    }
}
