package com.nova.iptv.data.cast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The gateway is only as good as its playlist rewriting, and the receiver's limits are what decide
 * whether casting works at all for a given provider. Both are pinned here.
 */
class CastStreamUrlsTest {

    @Test
    fun hlsAndProgressiveMp4AreCastableAndTransportStreamIsNot() {
        assertEquals(CastStreamUrls.HLS_MIME, CastStreamUrls.mimeFor("http://host/live/user/pass/12.m3u8"))
        assertEquals(CastStreamUrls.MP4_MIME, CastStreamUrls.mimeFor("http://host/movie/x.mp4?token=1"))
        assertEquals("", CastStreamUrls.mimeFor("http://host/live/user/pass/12.ts"))
        assertTrue(CastStreamUrls.castable("http://host/movie/x.mp4"))
        assertFalse(CastStreamUrls.castable("http://host/live/user/pass/12.ts"))
    }

    @Test
    fun aTransportStreamUrlGetsItsHlsTwin() {
        assertEquals(
            "http://host:8080/live/user/pass/12.m3u8",
            CastStreamUrls.hlsVariant("http://host:8080/live/user/pass/12.ts"),
        )
        // Provider auth can live in the query, so it is carried over untouched.
        assertEquals(
            "http://host/live/user/pass/12.m3u8?token=abc",
            CastStreamUrls.hlsVariant("http://host/live/user/pass/12.ts?token=abc"),
        )
        assertNull(CastStreamUrls.hlsVariant("http://host/live/user/pass/12.m3u8"))
        assertNull(CastStreamUrls.hlsVariant("http://host/movie/x.mp4"))
    }

    @Test
    fun playlistDetectionIsForgivingAboutLeadingWhitespace() {
        assertTrue(CastStreamUrls.isHlsPlaylist("\uFEFF#EXTM3U\n#EXT-X-VERSION:3"))
        assertTrue(CastStreamUrls.isHlsPlaylist("  #EXTM3U"))
        assertFalse(CastStreamUrls.isHlsPlaylist("<html>not a playlist</html>"))
        assertFalse(CastStreamUrls.isHlsPlaylist(""))
    }

    @Test
    fun absoluteSegmentsAreRewrittenAndTagsSurvive() {
        val body = """
            #EXTM3U
            #EXT-X-VERSION:3
            #EXTINF:6.006,
            https://cdn.example/live/seg-1.ts
        """.trimIndent()

        val rewritten = CastStreamUrls.rewritePlaylist(body, "https://cdn.example/live/index.m3u8") {
            "PROXY($it)"
        }

        assertTrue(rewritten.contains("#EXT-X-VERSION:3"))
        assertTrue(rewritten.contains("#EXTINF:6.006,"))
        assertTrue(rewritten.contains("PROXY(https://cdn.example/live/seg-1.ts)"))
    }

    @Test
    fun relativeSegmentsAreResolvedAgainstThePlaylistUrl() {
        val body = "#EXTM3U\nseg-1.ts\n/abs/seg-2.ts"

        val rewritten = CastStreamUrls.rewritePlaylist(body, "https://cdn.example:8443/live/hls/index.m3u8") {
            "PROXY($it)"
        }

        assertTrue(rewritten.contains("PROXY(https://cdn.example:8443/live/hls/seg-1.ts)"))
        assertTrue(rewritten.contains("PROXY(https://cdn.example:8443/abs/seg-2.ts)"))
    }

    @Test
    fun keyAndInitMapUrisAreRewrittenToo() {
        // Encrypted HLS fails with a 403 from the receiver if the key URI is left pointing at the
        // provider, because the key request loses the app's User-Agent.
        val body = """
            #EXTM3U
            #EXT-X-MAP:URI="init.mp4"
            #EXT-X-KEY:METHOD=AES-128,URI="https://keys.example/k1?token=x",IV=0x1
            #EXTINF:4.0,
            https://cdn.example/seg.ts
        """.trimIndent()

        val rewritten = CastStreamUrls.rewritePlaylist(body, "https://cdn.example/live/index.m3u8") {
            "PROXY($it)"
        }

        assertTrue(rewritten.contains("URI=\"PROXY(https://cdn.example/live/init.mp4)\""))
        assertTrue(rewritten.contains("URI=\"PROXY(https://keys.example/k1?token=x)\""))
        assertTrue(rewritten.contains("IV=0x1"))
        assertTrue(rewritten.contains("METHOD=AES-128"))
    }

    @Test
    fun blankLinesAndTerminatorsSurviveTheRewrite() {
        val body = "#EXTM3U\n\n#EXT-X-ENDLIST\n"

        val rewritten = CastStreamUrls.rewritePlaylist(body, "https://cdn.example/live/index.m3u8") { "PROXY($it)" }

        assertEquals("#EXTM3U\n\n#EXT-X-ENDLIST\n", rewritten)
        // Only real playlists reach this function: the gateway checks for #EXTM3U first, so a provider
        // answering with HTML is passed through as opaque bytes instead of being rewritten.
    }
}
