package com.nova.iptv.ui.playlist

import org.junit.Assert.assertEquals
import org.junit.Test

class AddPlaylistLinksTest {
    @Test
    fun keepsEveryParameterAndUsesTheFormCredentials() {
        val pasted = "http://provider.example:8080/get.php?username=old&password=old&type=m3u_plus&output=ts"
        assertEquals(
            "http://provider.example:8080/get.php?username=me&password=p%40ss+word&type=m3u_plus&output=ts",
            AddPlaylistLinks.withCredentials(pasted, "me", "p@ss word"),
        )
    }

    @Test
    fun shortAliasesAreReplacedToo() {
        assertEquals(
            "http://x.example/get.php?user=a&pass=b",
            AddPlaylistLinks.withCredentials("http://x.example/get.php?user=1&pass=2", "a", "b"),
        )
    }

    @Test
    fun aLinkWithoutAQueryIsUnchanged() {
        assertEquals("http://x.example/list.m3u", AddPlaylistLinks.withCredentials("http://x.example/list.m3u", "a", "b"))
    }
}
