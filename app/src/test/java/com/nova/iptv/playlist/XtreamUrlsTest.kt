package com.nova.iptv.playlist

import com.nova.iptv.data.playlist.XtreamCreds
import com.nova.iptv.data.playlist.XtreamUrls
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class XtreamUrlsTest {
    private val creds = XtreamCreds(true, "alice", "s3cret")

    @Test
    fun storedLiveHasNoPassword() {
        val stored = XtreamUrls.liveStored("http://portal:8080", "55")
        assertEquals("http://portal:8080/live/55.ts", stored)
        assertFalse(XtreamUrls.containsSecret(stored, "s3cret"))
    }

    @Test
    fun injectRebuildsLiveAndMovie() {
        val live = XtreamUrls.inject("http://portal:8080/live/55.ts", creds)
        assertEquals("http://portal:8080/live/alice/s3cret/55.ts", live)
        val movie = XtreamUrls.inject("http://portal:8080/movie/9.mp4", creds)
        assertEquals("http://portal:8080/movie/alice/s3cret/9.mp4", movie)
    }

    @Test
    fun redactStripsLegacyRowsAndXmltv() {
        val live = XtreamUrls.redact("http://portal/live/alice/s3cret/55.ts", "alice", "s3cret")
        assertEquals("http://portal/live/55.ts", live)
        val xml = XtreamUrls.redact(
            "http://portal/xmltv.php?username=alice&password=s3cret",
            "alice",
            "s3cret",
        )
        assertEquals("http://portal/xmltv.php", xml)
        assertFalse(XtreamUrls.containsSecret(xml, "s3cret"))
    }

    @Test
    fun injectIsIdempotentOnAlreadyLiveUrls() {
        val live = "http://portal/live/alice/s3cret/55.ts"
        assertEquals(live, XtreamUrls.inject(live, creds))
    }

    @Test
    fun m3uUrlsAreLeftAlone() {
        val m3u = "http://cdn.example/token/stream.ts"
        assertEquals(m3u, XtreamUrls.inject(m3u, XtreamCreds.None))
        assertEquals(m3u, XtreamUrls.redact(m3u, "", ""))
    }

    @Test
    fun logSafeHidesSecrets() {
        val safe = XtreamUrls.logSafe("http://portal/live/alice/s3cret/55.ts")
        assertFalse(safe.contains("s3cret"))
        assertTrue(safe.contains("/live/"))
    }

    @Test
    fun injectDoesNotRewriteMultiSegmentPaths() {
        val tokenized = "http://cdn.example/live/tokenA/tokenB/index.m3u8"
        assertEquals(tokenized, XtreamUrls.inject(tokenized, creds))
    }

    @Test
    fun rebuildLiveFromPortalAndStreamId() {
        val url = XtreamUrls.rebuild("live", "http://portal:8080", creds, "55", "ts")
        assertEquals("http://portal:8080/live/alice/s3cret/55.ts", url)
    }

    @Test
    fun extractPasswordFromLegacyUrl() {
        assertEquals("s3cret", XtreamUrls.extractPassword("http://portal/live/alice/s3cret/55.ts", "alice"))
        assertEquals("", XtreamUrls.extractPassword("http://portal/live/55.ts", "alice"))
    }

    @Test
    fun credsKeepsPortalAndAcceptsFourArgs() {
        val loaded = XtreamUrls.creds("XTREAM", "alice", "s3cret", "http://portal:8080/player_api.php")
        assertTrue(loaded.xtream)
        assertEquals("http://portal:8080", loaded.portal)
        assertEquals(XtreamCreds.None, XtreamUrls.creds("M3U", "alice", "s3cret", "http://ignored"))
    }

    @Test
    fun rebuildNeedsAPortal() {
        assertEquals("", XtreamUrls.rebuild("live", "", creds, "55", "ts"))
    }

    @Test
    fun playablePrefersStoredHostOverPortal() {
        val stored = com.nova.iptv.domain.model.Channel(
            id = "c1",
            playlistId = "p1",
            number = 1,
            name = "News",
            groupName = "Live",
            streamUrl = "http://1.2.3.4:25461/live/55.ts",
            xtreamStreamId = "55",
        )
        val withPortal = creds.copy(portal = "http://dns.example:8080")
        assertEquals(
            "http://1.2.3.4:25461/live/alice/s3cret/55.ts",
            XtreamUrls.playable(stored, withPortal).streamUrl,
        )
    }

    @Test
    fun playableRebuildsWhenStoredUrlHasNoHost() {
        val stored = com.nova.iptv.domain.model.Channel(
            id = "c1",
            playlistId = "p1",
            number = 1,
            name = "News",
            groupName = "Live",
            streamUrl = "/live/55.ts",
            xtreamStreamId = "55",
        )
        val withPortal = creds.copy(portal = "http://portal:8080")
        assertEquals(
            "http://portal:8080/live/alice/s3cret/55.ts",
            XtreamUrls.playable(stored, withPortal).streamUrl,
        )
    }
}
