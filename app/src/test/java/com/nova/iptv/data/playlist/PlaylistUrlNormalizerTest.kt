package com.nova.iptv.data.playlist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaylistUrlNormalizerTest {
    @Test
    fun addsHttpSchemeToHostAndPort() {
        assertEquals(
            "http://provider.example:8080/get.php",
            PlaylistUrlNormalizer.normalize("  provider.example:8080/get.php  "),
        )
    }

    @Test
    fun preservesHttpAndHttpsSchemesCaseInsensitively() {
        assertEquals(
            "https://provider.example/list.m3u?token=a%2Fb",
            PlaylistUrlNormalizer.normalize("https://provider.example/list.m3u?token=a%2Fb"),
        )
        assertEquals(
            "HTTP://provider.example/list.m3u",
            PlaylistUrlNormalizer.normalize("HTTP://provider.example/list.m3u"),
        )
    }

    @Test
    fun preservesPlaylistPathQueryAndFragment() {
        val input = "provider.example:8080/path/list.m3u?token=abc&type=m3u_plus#playlist"
        assertEquals("http://$input", PlaylistUrlNormalizer.normalize(input))
    }

    @Test
    fun normalizesXtreamEndpointToPortalRoot() {
        assertEquals(
            "http://provider.example:8080",
            PlaylistUrlNormalizer.normalizePortal("provider.example:8080/player_api.php?username=u&password=p"),
        )
    }

    @Test
    fun rejectsBlankMalformedAndUnsupportedSchemes() {
        assertNull(PlaylistUrlNormalizer.normalize("  "))
        assertNull(PlaylistUrlNormalizer.normalize("http://"))
        assertNull(PlaylistUrlNormalizer.normalize("ftp://provider.example/list.m3u"))
        assertNull(PlaylistUrlNormalizer.normalize("https://?token=missing-host"))
    }
}
