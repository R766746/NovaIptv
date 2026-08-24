package com.nova.iptv.player

import com.nova.iptv.data.player.StreamHeaders
import com.nova.iptv.data.player.headersFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamHeadersTest {
    @Test
    fun concurrentPlayersDoNotShareReferer() {
        val store = HashMap<String, Map<String, String>>()
        val incomingA = mutableMapOf("Referer" to "http://a.example/live", "User-Agent" to "Player-A")
        val incomingB = mutableMapOf("Referer" to "http://b.example/live", "User-Agent" to "Player-B")
        store["preview"] = StreamHeaders.requestProperties(incomingA)
        store["tile0"] = StreamHeaders.requestProperties(incomingB)
        incomingA["Referer"] = "http://leaked.example/"
        incomingB["User-Agent"] = "leaked"
        assertEquals("http://a.example/live", store.getValue("preview")["Referer"])
        assertEquals("http://b.example/live", store.getValue("tile0")["Referer"])
        assertEquals("Player-B", store.getValue("tile0")["User-Agent"])
        assertNotSame(store["preview"], store["tile0"])
    }

    @Test
    fun snapshotIgnoresLaterMutation() {
        val live = mutableMapOf("Referer" to "http://portal.local/")
        val frozen = StreamHeaders.snapshot(live)
        live["Referer"] = "http://other/"
        live["Origin"] = "http://injected/"
        assertEquals("http://portal.local/", frozen["Referer"])
        assertTrue(frozen["Origin"].isNullOrBlank())
    }

    @Test
    fun userAgentFallsBackWhenMissing() {
        assertEquals(StreamHeaders.DEFAULT_UA, StreamHeaders.userAgent(emptyMap()))
        assertEquals("VLC/3.0", StreamHeaders.userAgent(mapOf("User-Agent" to "VLC/3.0")))
    }

    @Test
    fun headersForBuildsIndependentMaps() {
        val a = headersFor("UA-A", "http://a.example/path")
        val b = headersFor("UA-B", "http://b.example/path")
        assertEquals("UA-A", a["User-Agent"])
        assertEquals("http://a.example/path", a["Referer"])
        assertEquals("http://a.example", a["Origin"])
        assertEquals("UA-B", b["User-Agent"])
        assertEquals("http://b.example/path", b["Referer"])
        assertNotSame(a, b)
    }
}
