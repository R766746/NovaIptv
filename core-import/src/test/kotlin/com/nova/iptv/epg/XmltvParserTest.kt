package com.nova.iptv.epg

import com.nova.iptv.core.imports.XmltvParser
import com.nova.iptv.core.imports.EpgMatcher
import com.nova.iptv.core.imports.ParsedMatchResult
import com.nova.iptv.core.imports.MatchableChannel
import com.nova.iptv.core.imports.ParsedXmltvChannel
import com.nova.iptv.core.imports.EpgDateParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class XmltvParserTest {
    @Test
    fun parsesChannelsAndProgrammesWithOffsets() {
        val xml = javaClass.classLoader!!.getResourceAsStream("fixtures/sample.xmltv")!!
        val result = XmltvParser.parse(xml)
        assertEquals(2, result.channels.size)
        assertEquals(3, result.programmes.size)
        val cnn = result.channels.first { it.id == "cnn.us" }
        assertTrue(cnn.displayNames.contains("CNN HD"))

        val first = result.programmes.first { it.title == "World Briefing" }
        assertEquals("cnn.us", first.channelId)
        assertEquals(EpgDateParser.xmltvToEpoch("20240101120000 +0000"), first.startMs)
        assertEquals(3_600_000L, first.endMs - first.startMs)

        val bbc = result.programmes.first { it.title == "Outlook" }
        assertTrue(bbc.startMs > 0)
        assertEquals(3_600_000L, bbc.endMs - bbc.startMs)
    }

    @Test
    fun timeShiftApplied() {
        val xml = javaClass.classLoader!!.getResourceAsStream("fixtures/sample.xmltv")!!
        val shifted = XmltvParser.parse(xml, timeShiftHours = 2)
        val base = EpgDateParser.xmltvToEpoch("20240101120000 +0000")
        val first = shifted.programmes.first { it.title == "World Briefing" }
        assertEquals(base + 2 * 3_600_000L, first.startMs)
    }

    @Test
    fun rejectsDoctypeAndExternalEntities() {
        val xml = """<!DOCTYPE tv [<!ENTITY xxe SYSTEM "file:///etc/passwd">]><tv><channel id="x"><display-name>&xxe;</display-name></channel></tv>"""
        val result = runCatching { XmltvParser.parse(ByteArrayInputStream(xml.toByteArray())) }
        assertTrue(result.isFailure)
    }

    @Test
    fun rejectsOversizedDecompressedFeed() {
        val xml = "<tv><channel id=\"x\"><display-name>Channel</display-name></channel></tv>"
        val result = runCatching {
            XmltvParser.parse(
                ByteArrayInputStream(xml.toByteArray()),
                maxUncompressedBytes = 24,
            )
        }
        assertTrue(result.isFailure)
    }

    @Test
    fun rejectsExcessiveProgrammeCount() {
        val xml = """<tv><channel id="x"><display-name>X</display-name></channel><programme channel="x" start="20240101120000 +0000" stop="20240101130000 +0000"><title>One</title></programme><programme channel="x" start="20240101130000 +0000" stop="20240101140000 +0000"><title>Two</title></programme></tv>"""
        val result = runCatching {
            XmltvParser.parse(ByteArrayInputStream(xml.toByteArray()), maxProgrammes = 1)
        }
        assertTrue(result.isFailure)
    }

    @Test
    fun preservesProgrammeMetadataAndAllCategories() {
        val xml = """
            <tv>
              <channel id="demo"><display-name>Demo</display-name></channel>
              <programme channel="demo" start="20260902120000 +0000" stop="20260902130000 +0000">
                <title>Example Show</title>
                <sub-title>The Beginning</sub-title>
                <episode-num system="xmltv_ns">1.4.</episode-num>
                <category>Drama</category>
                <category>Mystery</category>
                <rating><value>TV-14</value></rating>
              </programme>
            </tv>
        """.trimIndent()

        val programme = XmltvParser.parse(ByteArrayInputStream(xml.toByteArray())).programmes.single()

        assertEquals("The Beginning", programme.subTitle)
        assertEquals("S02E05", programme.episode)
        assertEquals("TV-14", programme.rating)
        assertEquals(listOf("Drama", "Mystery"), programme.categories)
        assertEquals("Drama", programme.category)
    }
}

class EpgMatcherTest {
    @Test
    fun exactIdThenNormalizedName() {
        data class TestChannel(override val id: String, override val name: String, override val epgId: String) : MatchableChannel
        val channels = listOf(
            TestChannel("c1", "CNN HD", "cnn.us"),
            TestChannel("c2", "BBC World FHD [UK]", ""),
        )
        val xml = listOf(
            ParsedXmltvChannel("cnn.us", listOf("CNN"), ""),
            ParsedXmltvChannel("bbc.uk", listOf("BBC World"), ""),
        )
        val matcher = EpgMatcher()
        val matches = matcher.match(channels, xml, "HD,FHD,4K")
        assertEquals(2, matches.size)
        assertEquals(ParsedMatchResult.Method.EXACT_ID, matches.first { it.channelId == "c1" }.method)
        assertEquals("bbc.uk", matches.first { it.channelId == "c2" }.xmltvId)
        assertEquals(ParsedMatchResult.Method.NORMALIZED_NAME, matches.first { it.channelId == "c2" }.method)
    }

    @Test
    fun distinguishes4kAndHdWhenXmltvProvidesSeparateFeedsWhileStillFallingBack() {
        data class TestChannel(override val id: String, override val name: String, override val epgId: String) : MatchableChannel
        val xml = listOf(
            ParsedXmltvChannel("sky.hd", listOf("Sky Sports HD"), ""),
            ParsedXmltvChannel("sky.4k", listOf("Sky Sports 4K"), ""),
            ParsedXmltvChannel("bbc1.uk", listOf("BBC One"), ""),
        )
        val channels = listOf(
            TestChannel("ch-4k", "Sky Sports 4K", ""),
            TestChannel("ch-4k-hevc", "[VIP] Sky Sports 4K HEVC 50FPS", ""),
            TestChannel("ch-hd", "Sky Sports HD", ""),
            TestChannel("ch-bbc", "BBC One FHD [Backup]", ""),
        )

        val matches = EpgMatcher().match(
            channels = channels,
            xmltv = xml,
            extraTokens = "HD,FHD,4K,UHD,HEVC,50FPS,60FPS,H265,H264",
        ).associateBy { it.channelId }

        assertEquals("sky.4k", matches.getValue("ch-4k").xmltvId)
        assertEquals("sky.4k", matches.getValue("ch-4k-hevc").xmltvId)
        assertEquals("sky.hd", matches.getValue("ch-hd").xmltvId)
        assertEquals("bbc1.uk", matches.getValue("ch-bbc").xmltvId)
    }

    @Test
    fun compactNameMatchesPrefixesPunctuationAndXmltvIds() {
        data class TestChannel(override val id: String, override val name: String, override val epgId: String) : MatchableChannel
        val xml = listOf(
            ParsedXmltvChannel("SkySportsF1.uk", listOf("Sky Sports F1"), ""),
            ParsedXmltvChannel("bbcone.uk", emptyList(), ""),
            ParsedXmltvChannel("at.and.t", listOf("A&E"), ""),
        )
        val channels = listOf(
            TestChannel("prefixed", "UK | SKY SPORTS F1 ᴴᴰ", ""),
            TestChannel("spacing", "US: SkySports F1.", ""),
            TestChannel("from-id", "BBC One", ""),
            TestChannel("ampersand", "AFR: A and E", ""),
        )

        val matches = EpgMatcher().match(channels, xml, "HD,FHD,4K").associateBy { it.channelId }

        assertEquals("SkySportsF1.uk", matches.getValue("prefixed").xmltvId)
        assertEquals("SkySportsF1.uk", matches.getValue("spacing").xmltvId)
        assertEquals("bbcone.uk", matches.getValue("from-id").xmltvId)
        assertEquals("at.and.t", matches.getValue("ampersand").xmltvId)
    }

    @Test
    fun compactNameNeverPicksBetweenTwoGuideChannelsThatLookTheSame() {
        data class TestChannel(override val id: String, override val name: String, override val epgId: String) : MatchableChannel
        val xml = listOf(
            ParsedXmltvChannel("star.plus.in", listOf("Star+ Plus"), ""),
            ParsedXmltvChannel("starplus.us", listOf("Star Plus Plus"), ""),
        )
        val channels = listOf(TestChannel("c", "IN: STAR PLUS PLUS", ""))

        val matches = EpgMatcher().match(channels, xml, "HD")

        // Both compact to STARPLUSPLUS; the name pass may still match exactly, but never via a guess.
        assertTrue(matches.none { it.method == ParsedMatchResult.Method.COMPACT_NAME })
    }

    @Test
    fun shortCompactKeysDoNotMatch() {
        data class TestChannel(override val id: String, override val name: String, override val epgId: String) : MatchableChannel
        val xml = listOf(ParsedXmltvChannel("e1.uk", listOf("E!"), ""))
        val channels = listOf(TestChannel("c", "US: E1", ""))

        assertTrue(EpgMatcher().match(channels, xml, "HD").isEmpty())
    }
}
