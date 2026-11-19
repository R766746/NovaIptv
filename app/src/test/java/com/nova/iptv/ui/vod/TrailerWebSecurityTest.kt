package com.nova.iptv.ui.vod

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrailerWebSecurityTest {

    @Test
    fun allowsValidYouTubeHttpsUrls() {
        assertTrue(TrailerWebSecurity.isAllowedUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertTrue(TrailerWebSecurity.isAllowedUrl("https://youtube.com/embed/dQw4w9WgXcQ"))
        assertTrue(TrailerWebSecurity.isAllowedUrl("https://m.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertFalse(TrailerWebSecurity.shouldOverrideUrl("https://www.youtube.com/embed/dQw4w9WgXcQ"))
    }

    @Test
    fun allowsValidYouTubeNoCookieHttpsUrls() {
        assertTrue(TrailerWebSecurity.isAllowedUrl("https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ"))
        assertTrue(TrailerWebSecurity.isAllowedUrl("https://youtube-nocookie.com/embed/dQw4w9WgXcQ"))
        assertFalse(TrailerWebSecurity.shouldOverrideUrl("https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ"))
    }

    @Test
    fun allowsGoogleVideoCdnHttpsUrls() {
        assertTrue(TrailerWebSecurity.isAllowedUrl("https://googlevideo.com/videoplayback?id=123"))
        assertTrue(TrailerWebSecurity.isAllowedUrl("https://rr1---sn-4g5edn6e.googlevideo.com/videoplayback?id=123"))
        assertFalse(TrailerWebSecurity.shouldOverrideUrl("https://rr1---sn-4g5edn6e.googlevideo.com/videoplayback?id=123"))
    }

    @Test
    fun blocksInsecureHttpUrls() {
        assertFalse(TrailerWebSecurity.isAllowedUrl("http://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertFalse(TrailerWebSecurity.isAllowedUrl("http://youtube-nocookie.com/embed/dQw4w9WgXcQ"))
        assertTrue(TrailerWebSecurity.shouldOverrideUrl("http://www.youtube.com/watch?v=dQw4w9WgXcQ"))
    }

    @Test
    fun blocksFileAndContentUrls() {
        assertFalse(TrailerWebSecurity.isAllowedUrl("file:///android_asset/exploit.html"))
        assertFalse(TrailerWebSecurity.isAllowedUrl("file:///etc/hosts"))
        assertFalse(TrailerWebSecurity.isAllowedUrl("content://media/external/images/media"))
        assertTrue(TrailerWebSecurity.shouldOverrideUrl("file:///android_asset/exploit.html"))
        assertTrue(TrailerWebSecurity.shouldOverrideUrl("content://media/external/images/media"))
    }

    @Test
    fun blocksArbitraryExternalHosts() {
        assertFalse(TrailerWebSecurity.isAllowedUrl("https://evil.example.com/youtube.com"))
        assertFalse(TrailerWebSecurity.isAllowedUrl("https://notyoutube.com/"))
        assertFalse(TrailerWebSecurity.isAllowedUrl("https://fakeyoutube-nocookie.com/"))
        assertFalse(TrailerWebSecurity.isAllowedUrl("https://phishing.googlevideo.com.attacker.org/"))
        assertTrue(TrailerWebSecurity.shouldOverrideUrl("https://evil.example.com/youtube.com"))
    }

    @Test
    fun blocksJavascriptAndInvalidUrls() {
        assertFalse(TrailerWebSecurity.isAllowedUrl("javascript:alert(1)"))
        assertFalse(TrailerWebSecurity.isAllowedUrl(""))
        assertFalse(TrailerWebSecurity.isAllowedUrl(null))
        assertFalse(TrailerWebSecurity.isAllowedUrl("invalid-url-string"))
        assertTrue(TrailerWebSecurity.shouldOverrideUrl("javascript:alert(1)"))
        assertTrue(TrailerWebSecurity.shouldOverrideUrl(null))
    }
}
