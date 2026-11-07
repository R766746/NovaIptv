package com.nova.iptv.playlist

import com.nova.iptv.data.playlist.XtreamCreds
import com.nova.iptv.data.playlist.XtreamUrls
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class XtreamUrlsTest {
    @Test
    fun `portal root accepts full provider endpoint urls`() {
        assertEquals("http://provider.test:8080", XtreamUrls.portalRoot("http://provider.test:8080/player_api.php"))
        assertEquals(
            "http://provider.test:8080",
            XtreamUrls.portalRoot("http://provider.test:8080/get.php?username=user&password=secret&type=m3u_plus"),
        )
    }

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
        val safe = XtreamUrls.logSafe(
            "http://alice:s3cret@portal:8080/live/alice/s3cret/55.ts?token=abc123",
        )
        assertFalse(safe.contains("s3cret"))
        assertFalse(safe.contains("alice"))
        assertFalse(safe.contains("abc123"))
        assertEquals("portal:8080", safe)
    }

    @Test
    fun safeSourceLabelNeverShowsPathQueryOrUserInfo() {
        val safe = XtreamUrls.safeSourceLabel(
            "https://alice:s3cret@example.test/private/list.m3u?token=abc123#secret",
        )
        assertEquals("example.test", safe)
        assertFalse(safe.contains("private"))
        assertFalse(safe.contains("token"))
        assertFalse(safe.contains("alice"))
    }

    @Test
    fun safeSourceLabelDescribesLocalAndMalformedSourcesWithoutEchoingThem() {
        assertEquals("Local file", XtreamUrls.safeSourceLabel("content://private.provider/document/secret"))
        assertEquals("Source configured", XtreamUrls.safeSourceLabel("not a valid uri?password=s3cret"))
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

    @Test
    fun playableEpgUrlInjectsCredentialsWhileCanonicalEpgUrlMatchesRedactedStoredKey() {
        val playlist = com.nova.iptv.domain.model.Playlist(
            id = "pl-1",
            name = "My Xtream",
            type = com.nova.iptv.domain.model.PlaylistType.XTREAM,
            url = "http://portal.test:8080",
            username = "alice",
            epgUrl = XtreamUrls.xmltvStored("http://portal.test:8080"),
        )
        val playable = XtreamUrls.playableEpgUrl(playlist, "s3cret!@#")
        assertEquals(
            "http://portal.test:8080/xmltv.php?username=alice&password=s3cret%21%40%23",
            playable,
        )
        // Canonical storage key stays identical before/after credential injection and password rotation.
        val rotatedPlayable = XtreamUrls.playableEpgUrl(playlist, "newPass999")
        assertEquals(playlist.epgUrl, XtreamUrls.canonicalEpgUrl(playable))
        assertEquals(playlist.epgUrl, XtreamUrls.canonicalEpgUrl(rotatedPlayable))
    }
}
