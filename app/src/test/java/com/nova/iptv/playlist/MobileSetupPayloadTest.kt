package com.nova.iptv.playlist

import com.nova.iptv.data.network.mobilesetup.MobileSetupHttpParser
import com.nova.iptv.data.network.mobilesetup.MobileSetupPairingPolicy
import com.nova.iptv.data.network.mobilesetup.MobileSetupPayload
import com.nova.iptv.data.network.mobilesetup.MobileSourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class MobileSetupPayloadTest {

    @Test
    fun parseM3uPayload() {
        val json = """
            {
                "type": "M3U",
                "name": "Sports Channel",
                "url": "http://example.com/live.m3u8",
                "epgUrl": "http://example.com/epg.xml",
                "userAgent": "CustomAgent/1.0"
            }
        """.trimIndent()

        val payload = MobileSetupPayload.fromJson(json)
        assertNotNull(payload)
        assertEquals(MobileSourceType.M3U, payload!!.type)
        assertEquals("Sports Channel", payload.name)
        assertEquals("http://example.com/live.m3u8", payload.url)
        assertEquals("http://example.com/epg.xml", payload.epgUrl)
        assertEquals("CustomAgent/1.0", payload.userAgent)
    }

    @Test
    fun parseXtreamPayload() {
        val json = """
            {
                "type": "XTREAM",
                "name": "Xtream Service",
                "server": "http://xtream.test:8080",
                "username": "alice",
                "password": "secretpassword"
            }
        """.trimIndent()

        val payload = MobileSetupPayload.fromJson(json)
        assertNotNull(payload)
        assertEquals(MobileSourceType.XTREAM, payload!!.type)
        assertEquals("Xtream Service", payload.name)
        assertEquals("http://xtream.test:8080", payload.server)
        assertEquals("alice", payload.username)
        assertEquals("secretpassword", payload.password)
    }

    @Test
    fun parse1StreamPayload() {
        val json = """
            {
                "type": "ONE_STREAM",
                "name": "OneStream Service",
                "server": "http://1stream.test:8080",
                "username": "bob",
                "password": "bobpassword"
            }
        """.trimIndent()

        val payload = MobileSetupPayload.fromJson(json)
        assertNotNull(payload)
        assertEquals(MobileSourceType.ONE_STREAM, payload!!.type)
        assertEquals("OneStream Service", payload.name)
        assertEquals("http://1stream.test:8080", payload.server)
        assertEquals("bob", payload.username)
        assertEquals("bobpassword", payload.password)
    }

    @Test
    fun parseStalkerPayload() {
        val json = """
            {
                "type": "STALKER",
                "name": "Stalker MAG",
                "server": "http://portal.mag:88/c/",
                "macAddress": "00:1A:79:00:11:22"
            }
        """.trimIndent()

        val payload = MobileSetupPayload.fromJson(json)
        assertNotNull(payload)
        assertEquals(MobileSourceType.STALKER, payload!!.type)
        assertEquals("Stalker MAG", payload.name)
        assertEquals("http://portal.mag:88/c/", payload.server)
        assertEquals("00:1A:79:00:11:22", payload.macAddress)
    }

    @Test
    fun parseSingleStreamPayload() {
        val json = """
            {
                "type": "SINGLE_STREAM",
                "title": "NASA Live",
                "url": "https://stream.nasa.gov/live.m3u8"
            }
        """.trimIndent()

        val payload = MobileSetupPayload.fromJson(json)
        assertNotNull(payload)
        assertEquals(MobileSourceType.SINGLE_STREAM, payload!!.type)
        assertEquals("NASA Live", payload.title)
        assertEquals("https://stream.nasa.gov/live.m3u8", payload.url)
    }

    @Test
    fun parseCaseInsensitiveTypeAndWhitespace() {
        val json = """
            {
                "type": "  m3u  ",
                "name": "  Trimmed Name  ",
                "url": "  http://example.com/trimmed.m3u  "
            }
        """.trimIndent()

        val payload = MobileSetupPayload.fromJson(json)
        assertNotNull(payload)
        assertEquals(MobileSourceType.M3U, payload!!.type)
        assertEquals("Trimmed Name", payload.name)
        assertEquals("http://example.com/trimmed.m3u", payload.url)
    }

    @Test
    fun invalidPayloadReturnsNull() {
        assertNull(MobileSetupPayload.fromJson(""))
        assertNull(MobileSetupPayload.fromJson("   "))
        assertNull(MobileSetupPayload.fromJson("not json"))
        assertNull(MobileSetupPayload.fromJson("""{"foo":"bar"}"""))
        assertNull(MobileSetupPayload.fromJson("""{"type":"UNKNOWN_FORMAT"}"""))
    }

    @Test
    fun parsePairingCodeFromVariousFields() {
        val json1 = """{"type":"M3U","name":"Test","url":"http://test","code":"123456"}"""
        assertEquals("123456", MobileSetupPayload.fromJson(json1)?.code)

        val json2 = """{"type":"M3U","name":"Test","url":"http://test","pairingCode":"654321"}"""
        assertEquals("654321", MobileSetupPayload.fromJson(json2)?.code)

        val json3 = """{"type":"M3U","name":"Test","url":"http://test","pairing_code":"987654"}"""
        assertEquals("987654", MobileSetupPayload.fromJson(json3)?.code)
    }

    @Test
    fun pairingAuthorizationFailsClosed() {
        assertEquals(true, MobileSetupPairingPolicy.isAuthorized("123456", "123456"))
        assertEquals(false, MobileSetupPairingPolicy.isAuthorized("123456", "654321"))
        assertEquals(false, MobileSetupPairingPolicy.isAuthorized("123456", "12345"))
        assertEquals(false, MobileSetupPairingPolicy.isAuthorized("123456", null))
        assertEquals(false, MobileSetupPairingPolicy.isAuthorized("123456", ""))
        assertEquals(false, MobileSetupPairingPolicy.isAuthorized(null, "123456"))
        assertEquals(false, MobileSetupPairingPolicy.isAuthorized("", ""))
    }

    @Test
    fun pairingCodeGeneratorProducesSixDigits() {
        val code = MobileSetupPairingPolicy.generateCode()
        assertEquals(6, code.length)
        assertTrue(code.all(Char::isDigit))
    }

    @Test
    fun sameOriginPolicyRejectsCrossOriginAndNullOrigins() {
        assertTrue(MobileSetupPairingPolicy.isSameOrigin(null, "192.168.1.50:8080"))
        assertTrue(MobileSetupPairingPolicy.isSameOrigin("http://192.168.1.50:8080", "192.168.1.50:8080"))
        assertTrue(MobileSetupPairingPolicy.isSameOrigin("http://192.168.1.50:8080/", "192.168.1.50:8080"))
        assertFalse(MobileSetupPairingPolicy.isSameOrigin("null", "192.168.1.50:8080"))
        assertFalse(MobileSetupPairingPolicy.isSameOrigin("https://evil.example", "192.168.1.50:8080"))
        assertFalse(MobileSetupPairingPolicy.isSameOrigin("http://192.168.1.99:8080", "192.168.1.50:8080"))
    }

    @Test
    fun httpParserReadsMultibyteUtf8BodyByExactByteLengthWithoutHanging() {
        val jsonBody = """{"type":"XTREAM","name":"Café Münchner 📺","server":"http://tv.test:8080","username":"üser","password":"пароль密码","code":"042918"}"""
        val bodyBytes = jsonBody.toByteArray(Charsets.UTF_8)
        // Sanity check: UTF-8 byte count strictly exceeds UTF-16 Char count, which caused the old BufferedReader hang.
        assertTrue(bodyBytes.size > jsonBody.length)

        val rawRequest = buildString {
            append("POST /api/playlist?lang=de HTTP/1.1\r\n")
            append("Host: 192.168.1.20:8080\r\n")
            append("Origin: http://192.168.1.20:8080\r\n")
            append("Content-Type: application/json\r\n")
            append("X-Setup-Code: 042918\r\n")
            append("Content-Length: ${bodyBytes.size}\r\n\r\n")
        }.toByteArray(Charsets.ISO_8859_1) + bodyBytes

        val outcome = MobileSetupHttpParser.read(ByteArrayInputStream(rawRequest))
        assertTrue(outcome is MobileSetupHttpParser.ParseOutcome.Valid)
        val req = (outcome as MobileSetupHttpParser.ParseOutcome.Valid).request
        assertEquals("POST", req.method)
        assertEquals("/api/playlist", req.path)
        assertEquals("042918", req.setupCodeHeader)
        assertEquals("http://192.168.1.20:8080", req.originHeader)
        assertEquals("192.168.1.20:8080", req.hostHeader)

        val payload = MobileSetupPayload.fromJson(req.bodyUtf8)
        assertNotNull(payload)
        assertEquals("Café Münchner 📺", payload!!.name)
        assertEquals("üser", payload.username)
        assertEquals("пароль密码", payload.password)
        assertEquals("042918", payload.code)
    }

    @Test
    fun httpParserRejectsOversizedBodyLength() {
        val rawRequest = (
            "POST /api/playlist HTTP/1.1\r\n" +
                "Host: 192.168.1.20:8080\r\n" +
                "Content-Length: ${MobileSetupPairingPolicy.MAX_BODY_BYTES + 1}\r\n\r\n"
            ).toByteArray(Charsets.ISO_8859_1)

        val outcome = MobileSetupHttpParser.read(ByteArrayInputStream(rawRequest))
        assertEquals(MobileSetupHttpParser.ParseOutcome.BodyTooLarge, outcome)
    }
}
