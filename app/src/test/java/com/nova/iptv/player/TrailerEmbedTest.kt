package com.nova.iptv.player

import com.nova.iptv.ui.vod.TrailerEmbed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrailerEmbedTest {
    @Test
    fun acceptsTypicalYoutubeIds() {
        assertEquals("dQw4w9WgXcQ", TrailerEmbed.sanitizeVideoId("dQw4w9WgXcQ"))
        assertEquals("abc_12-XY9", TrailerEmbed.sanitizeVideoId(" abc_12-XY9 "))
    }

    @Test
    fun rejectsUnsafeIds() {
        assertNull(TrailerEmbed.sanitizeVideoId(null))
        assertNull(TrailerEmbed.sanitizeVideoId(""))
        assertNull(TrailerEmbed.sanitizeVideoId("bad id"))
        assertNull(TrailerEmbed.sanitizeVideoId("<script>"))
        assertNull(TrailerEmbed.sanitizeVideoId("https://youtube.com/watch?v=abc"))
    }

    @Test
    fun htmlOnlyContainsSanitizedId() {
        val html = TrailerEmbed.html("dQw4w9WgXcQ")
        assertTrue(html.contains("dQw4w9WgXcQ"))
        assertTrue(html.contains("onYouTubeIframeAPIReady"))
        assertTrue(html.contains("hadError"))
        assertFalse(TrailerEmbed.html("<script>").contains("<script>"))
    }

    @Test
    fun directPreviewUrlsMustBeHttps() {
        assertEquals(
            "https://a.itunes.apple.com/clip.m4v",
            TrailerEmbed.sanitizeDirectUrl("http://a.itunes.apple.com/clip.m4v"),
        )
        assertNull(TrailerEmbed.sanitizeDirectUrl("javascript:alert(1)"))
        assertNull(TrailerEmbed.sanitizeDirectUrl("https://evil.example/x<script>"))
    }
}
