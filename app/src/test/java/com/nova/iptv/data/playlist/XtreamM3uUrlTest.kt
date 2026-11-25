package com.nova.iptv.data.playlist

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Test

class XtreamM3uUrlTest {
    @Test
    fun reservedCharactersInCredentialsSurviveTheRoundTrip() {
        val url = XtreamM3uUrl.build("http://provider.example:8080", "us er+1", "a&b#c+d%e").toHttpUrl()
        assertEquals("/get.php", url.encodedPath)
        assertEquals("us er+1", url.queryParameter("username"))
        assertEquals("a&b#c+d%e", url.queryParameter("password"))
        assertEquals("m3u_plus", url.queryParameter("type"))
        assertEquals("ts", url.queryParameter("output"))
        assertEquals(null, url.fragment)
    }

    @Test
    fun plainCredentialsKeepTheUsualShape() {
        assertEquals(
            "http://provider.example/get.php?username=alice&password=secret&type=m3u_plus&output=ts",
            XtreamM3uUrl.build("http://provider.example", "alice", "secret"),
        )
    }
}
