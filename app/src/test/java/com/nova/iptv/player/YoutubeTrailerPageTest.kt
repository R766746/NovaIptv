package com.nova.iptv.player

import com.nova.iptv.data.player.YoutubeTrailerPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YoutubeTrailerPageTest {
    @Test
    fun watchUrlUsesOfficialYoutubePage() {
        assertEquals(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            YoutubeTrailerPage.watchUrl("dQw4w9WgXcQ"),
        )
        assertNull(YoutubeTrailerPage.watchUrl("https://youtube.com/watch?v=abc"))
        assertNull(YoutubeTrailerPage.watchUrl("<script>"))
    }

    @Test
    fun searchUrlCleansPlaylistJunk() {
        val url = YoutubeTrailerPage.searchUrl("Leo (2023) Tamil 1080p HEVC", 2023)
        assertTrue(url!!.startsWith("https://www.youtube.com/results?search_query="))
        assertTrue(url.contains("Leo"))
        assertTrue(url.contains("2023"))
        assertTrue(url.contains("trailer"))
        assertTrue(!url.contains("1080p"))
    }

    @Test
    fun searchUrlRejectsBlankTitle() {
        assertNull(YoutubeTrailerPage.searchUrl("   ", null))
    }
}
