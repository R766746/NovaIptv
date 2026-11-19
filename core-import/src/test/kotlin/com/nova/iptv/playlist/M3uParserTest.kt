package com.nova.iptv.playlist

import com.nova.iptv.core.imports.M3uParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class M3uParserTest {

    private fun load(name: String): String =
        javaClass.classLoader!!.getResourceAsStream("fixtures/$name")!!.bufferedReader().readText()

    @Test
    fun mixedQuotesAndCatchup() {
        val parsed = M3uParser.parseString(load("mixed_quotes.m3u"), "p1")
        assertEquals(4, parsed.channels.size)
        assertEquals("http://epg.example/xmltv.xml", parsed.headerEpgUrl)
        assertEquals("NOVATest/1.0", parsed.headerUserAgent)

        val cnn = parsed.channels[0]
        assertEquals("CNN HD", cnn.name)
        assertEquals("cnn.us", cnn.epgId)
        assertEquals(101, cnn.number)
        assertEquals("News", cnn.groupName)
        assertTrue(cnn.catchup)
        assertEquals(7, cnn.catchupDays)

        val bbc = parsed.channels[1]
        assertEquals("BBC World", bbc.name)
        assertEquals("bbc.uk", bbc.epgId)

        val fox = parsed.channels[2]
        assertEquals("Fox News", fox.name)
        assertEquals(103, fox.number)

        val espn = parsed.channels[3]
        assertEquals("VLC/3.0", espn.userAgent)
        assertEquals("http://portal.example/", espn.referrer)
    }

    @Test
    fun noAttributesUsesNameAfterComma() {
        val parsed = M3uParser.parseString(load("no_attributes.m3u"), "p2")
        assertEquals(2, parsed.channels.size)
        assertEquals("Plain Channel", parsed.channels[0].name)
        assertEquals("Another", parsed.channels[1].name)
        assertEquals("General", parsed.channels[1].groupName)
    }

    @Test
    fun vodDetectedByDurationGroupAndPath() {
        val parsed = M3uParser.parseString(load("vod_mixed.m3u"), "p3")
        assertEquals(2, parsed.channels.size) // live one + cartoon
        assertEquals(3, parsed.vod.size) // movie duration, series group, /movie/ path
        assertTrue(parsed.vod.any { it.title.contains("Example Movie") })
        assertTrue(parsed.vod.any { it.kind.name == "SERIES" })
        assertFalse(parsed.channels.any { it.streamUrl.contains("/movie/") })
    }

    @Test
    fun extInfParserHandlesUnquotedAndSingleQuoted() {
        val a = M3uParser.parseExtInf("#EXTINF:-1 tvg-id=foo group-title=Bar,Name Here")
        assertEquals("Name Here", a.name)
        assertEquals("foo", a.attrs["tvg-id"])
        assertEquals("Bar", a.attrs["group-title"])
        assertEquals(-1.0, a.duration, 0.0)

        val b = M3uParser.parseExtInf("#EXTINF:3600 tvg-id='x' group-title=\"Movies\",Film")
        assertEquals(3600.0, b.duration, 0.0)
        assertEquals("x", b.attrs["tvg-id"])
        assertEquals("Movies", b.attrs["group-title"])
        assertEquals("Film", b.name)
    }

    @Test
    fun isVodRules() {
        val live = M3uParser.parseExtInf("#EXTINF:-1 group-title=\"News\",N")
        assertFalse(M3uParser.isVod(live, "http://x/live/1.ts"))
        val movieGroupLive = M3uParser.parseExtInf("#EXTINF:-1 group-title=\"VOD Movies\",M")
        assertFalse(M3uParser.isVod(movieGroupLive, "http://x/1.ts"))
        val explicitVod = M3uParser.parseExtInf("#EXTINF:-1 type=\"vod\" group-title=\"Movies\",M")
        assertTrue(M3uParser.isVod(explicitVod, "http://x/1.ts"))
        val path = M3uParser.parseExtInf("#EXTINF:-1 group-title=\"X\",M")
        assertTrue(M3uParser.isVod(path, "http://portal/movie/1.mp4"))
        val timed = M3uParser.parseExtInf("#EXTINF:120 group-title=\"X\",M")
        assertTrue(M3uParser.isVod(timed, "http://x/1.ts"))
    }
    @Test
    fun headerFallbackInheritance() {
        val m3u = """
            #EXTM3U http-referrer="http://global-referrer.com/" user-agent="GlobalUA/1.0"
            #EXTINF:-1,Channel 1 (No item tags)
            http://stream1.com/
            #EXTINF:-1 http-referrer="http://local-referrer.com/",Channel 2 (Local override)
            http://stream2.com/
        """.trimIndent()
        val parsed = M3uParser.parseString(m3u, "p1")
        assertEquals("http://global-referrer.com/", parsed.headerReferrer)
        assertEquals("GlobalUA/1.0", parsed.headerUserAgent)
        
        val ch1 = parsed.channels[0]
        assertEquals("http://global-referrer.com/", ch1.referrer)
        assertEquals("GlobalUA/1.0", ch1.userAgent)
        
        val ch2 = parsed.channels[1]
        assertEquals("http://local-referrer.com/", ch2.referrer)
        assertEquals("GlobalUA/1.0", ch2.userAgent)
    }

    @Test
    fun utf8BomHandlingInM3uStream() {
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        val content = """
            #EXTM3U url-tvg="http://epg.example/guide.xml" user-agent="CustomPlayer/2.0" http-referrer="http://origin.example/"
            #EXTINF:-1 tvg-id="ch1" tvg-name="Channel One" group-title="Entertainment",Channel One HD
            http://stream.example/live/ch1.m3u8
            #EXTINF:-1 tvg-id="ch2" tvg-name="Channel Two" group-title="Sports",Channel Two HD
            http://stream.example/live/ch2.m3u8
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val fullBytes = bom + content
        val parsed = java.io.ByteArrayInputStream(fullBytes).use {
            M3uParser.parse(it, "bom_test")
        }

        assertEquals("http://epg.example/guide.xml", parsed.headerEpgUrl)
        assertEquals("CustomPlayer/2.0", parsed.headerUserAgent)
        assertEquals("http://origin.example/", parsed.headerReferrer)
        assertEquals(2, parsed.channels.size)

        val ch1 = parsed.channels[0]
        assertEquals("Channel One HD", ch1.name)
        assertEquals("ch1", ch1.epgId)
        assertEquals("Entertainment", ch1.groupName)
        assertEquals("http://stream.example/live/ch1.m3u8", ch1.streamUrl)

        val ch2 = parsed.channels[1]
        assertEquals("Channel Two HD", ch2.name)
        assertEquals("ch2", ch2.epgId)
        assertEquals("Sports", ch2.groupName)
        assertEquals("http://stream.example/live/ch2.m3u8", ch2.streamUrl)
    }
}
