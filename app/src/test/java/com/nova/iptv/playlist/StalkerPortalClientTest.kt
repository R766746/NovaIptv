package com.nova.iptv.playlist

import com.nova.iptv.data.playlist.stalker.StalkerPortalClient
import com.nova.iptv.domain.model.PlaylistType
import com.nova.iptv.domain.model.isXtreamLike
import com.nova.iptv.nav.PlayTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StalkerPortalClientTest {

    @Test
    fun normalizeMac_formatsCorrectly() {
        assertEquals("00:1A:79:AA:BB:CC", StalkerPortalClient.normalizeMac("00:1a:79:aa:bb:cc"))
        assertEquals("00:1A:79:AA:BB:CC", StalkerPortalClient.normalizeMac("00-1A-79-AA-BB-CC"))
        assertEquals("00:1A:79:AA:BB:CC", StalkerPortalClient.normalizeMac("001a79aabbcc"))
        assertEquals("00:1A:79:AA:BB:CC", StalkerPortalClient.normalizeMac("00.1a.79.aa.bb.cc"))
    }

    @Test
    fun generateMagMac_hasMagPrefixAndValidFormat() {
        val mac = StalkerPortalClient.generateMagMac()
        assertTrue(mac.startsWith("00:1A:79:"))
        assertTrue(mac.matches(Regex("^00:1A:79:[0-9A-F]{2}:[0-9A-F]{2}:[0-9A-F]{2}$")))
    }

    @Test
    fun resolvePortalEndpoint_normalizesStandardUrls() {
        assertEquals(
            "http://example.com/server/load.php",
            StalkerPortalClient.resolvePortalEndpoint("http://example.com/c/"),
        )
        assertEquals(
            "http://example.com/server/load.php",
            StalkerPortalClient.resolvePortalEndpoint("http://example.com/c/index.html"),
        )
        assertEquals(
            "http://example.com:8080/server/load.php",
            StalkerPortalClient.resolvePortalEndpoint("example.com:8080"),
        )
        assertEquals(
            "http://example.com/stalker_portal/server/load.php",
            StalkerPortalClient.resolvePortalEndpoint("http://example.com/stalker_portal/server/load.php"),
        )
    }

    @Test
    fun extractStreamUrlFromCmd_stripsPrefixes() {
        assertEquals(
            "http://stream.example.com/live/123.ts",
            StalkerPortalClient.extractStreamUrlFromCmd("ffmpeg http://stream.example.com/live/123.ts"),
        )
        assertEquals(
            "http://stream.example.com/live/123.ts",
            StalkerPortalClient.extractStreamUrlFromCmd("auto http://stream.example.com/live/123.ts"),
        )
        assertEquals(
            "http://stream.example.com/live/123.ts",
            StalkerPortalClient.extractStreamUrlFromCmd("ffrt2 http://stream.example.com/live/123.ts"),
        )
        assertEquals(
            "http://stream.example.com/live/123.ts",
            StalkerPortalClient.extractStreamUrlFromCmd("http://stream.example.com/live/123.ts"),
        )
    }

    @Test
    fun resolvedStreamUrl_requiresHttpHost() {
        assertTrue(StalkerPortalClient.isValidResolvedStreamUrl("https://stream.example.com/live/123.ts"))
        assertTrue(!StalkerPortalClient.isValidResolvedStreamUrl("http://"))
        assertTrue(!StalkerPortalClient.isValidResolvedStreamUrl("http://localhost/ch/123"))
        assertTrue(!StalkerPortalClient.isValidResolvedStreamUrl("ffmpeg http://stream.example.com/live/123.ts"))
    }

    @Test
    fun playlistType_containsStalkerAndOneStream() {
        val stalker = PlaylistType.valueOf("STALKER")
        val oneStream = PlaylistType.valueOf("ONE_STREAM")
        assertNotNull(stalker)
        assertNotNull(oneStream)
    }

    @Test
    fun playlistType_xtreamLikeIncludesOneStreamOnly() {
        assertTrue(PlaylistType.XTREAM.isXtreamLike)
        assertTrue(PlaylistType.ONE_STREAM.isXtreamLike)
        assertTrue(!PlaylistType.STALKER.isXtreamLike)
    }

    @Test
    fun playTarget_streamAndLocalMediaWork() {
        val stream = PlayTarget.stream("https://example.com/live.m3u8", "Direct News")
        assertEquals("STREAM", stream.kind)
        assertEquals("https://example.com/live.m3u8", stream.url)
        assertEquals("Direct News", stream.title)

        val local = PlayTarget.localMedia("content://media/123", "Sample Video")
        assertEquals("LOCAL_MEDIA", local.kind)
        assertEquals("content://media/123", local.url)
        assertEquals("Sample Video", local.title)
    }
}
