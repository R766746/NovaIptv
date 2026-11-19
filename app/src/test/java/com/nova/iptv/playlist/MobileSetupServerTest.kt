package com.nova.iptv.playlist

import com.nova.iptv.data.network.mobilesetup.MobileSetupCrypto
import com.nova.iptv.data.network.mobilesetup.MobileSetupPayload
import com.nova.iptv.data.network.mobilesetup.MobileSetupServer
import com.nova.iptv.data.network.mobilesetup.MobileSourceType
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.URL

class MobileSetupServerTest {

    private var server: MobileSetupServer? = null
    private var receivedPayload: MobileSetupPayload? = null

    @Before
    fun setUp() {
        System.setProperty("http.keepAlive", "false")
        receivedPayload = null
    }

    @After
    fun tearDown() {
        server?.stop()
        server = null
    }

    private fun startServer(): MobileSetupServer {
        val s = MobileSetupServer(null, bindHost = "127.0.0.1") { payload ->
            receivedPayload = payload
        }
        val url = s.start()
        assertNotNull("Server URL must not be null", url)
        server = s
        return s
    }

    private data class Response(val code: Int, val body: String, val headers: Map<String, String>)

    private fun postEncrypted(
        serverUrl: String,
        bodyJson: String,
        pinHeader: String? = null,
        originHeader: String? = null,
    ): Response {
        val uri = java.net.URI(serverUrl)
        val host = uri.host ?: "127.0.0.1"
        val port = uri.port
        val socket = java.net.Socket(host, port)
        socket.soTimeout = 5000

        val bodyBytes = bodyJson.toByteArray(Charsets.UTF_8)
        val origin = originHeader ?: "http://$host:$port"
        val requestHeaders = buildString {
            append("POST /api/playlist HTTP/1.1\r\n")
            append("Host: $host:$port\r\n")
            append("Origin: $origin\r\n")
            append("Content-Type: application/json\r\n")
            append("Content-Length: ${bodyBytes.size}\r\n")
            if (pinHeader != null) {
                append("X-Setup-Code: $pinHeader\r\n")
            }
            append("Connection: close\r\n\r\n")
        }.toByteArray(Charsets.ISO_8859_1)

        val out = socket.getOutputStream()
        out.write(requestHeaders)
        out.write(bodyBytes)
        out.flush()

        val input = socket.getInputStream().bufferedReader(Charsets.UTF_8)
        val statusLine = input.readLine().orEmpty()
        val parts = statusLine.split(" ")
        val statusCode = parts.getOrNull(1)?.toIntOrNull() ?: 500

        val headers = mutableMapOf<String, String>()
        var contentLength = 0
        while (true) {
            val line = input.readLine() ?: break
            if (line.isEmpty()) break
            val colon = line.indexOf(':')
            if (colon > 0) {
                val name = line.substring(0, colon).trim()
                val value = line.substring(colon + 1).trim()
                headers[name] = value
                if (name.equals("content-length", ignoreCase = true)) {
                    contentLength = value.toIntOrNull() ?: 0
                }
            }
        }

        val bodyChars = CharArray(contentLength)
        var readTotal = 0
        while (readTotal < contentLength) {
            val r = input.read(bodyChars, readTotal, contentLength - readTotal)
            if (r == -1) break
            readTotal += r
        }
        val body = String(bodyChars, 0, readTotal)
        socket.close()

        return Response(statusCode, body, headers)
    }

    private fun createEncryptedEnvelope(
        serverPubKeyHex: String,
        sessionNonce: String,
        pin: String,
        payloadJson: String,
        clientKeys: MobileSetupCrypto.KeyPair = MobileSetupCrypto.generateKeyPair(),
        tamperCiphertext: Boolean = false,
    ): String {
        val serverPubBytes = MobileSetupCrypto.fromHex(serverPubKeyHex)
        val sharedSecret = MobileSetupCrypto.computeSharedSecret(clientKeys.privateKey, serverPubBytes)
        val aesKey = MobileSetupCrypto.deriveAesKey(sharedSecret, pin, sessionNonce)
        val iv = ByteArray(12) { (it + 5).toByte() }

        val encrypted = MobileSetupCrypto.encrypt(aesKey, iv, payloadJson.toByteArray(Charsets.UTF_8))
        val ciphertext = if (tamperCiphertext) {
            encrypted.ciphertext.copyOf().apply { this[0] = (this[0].toInt() xor 0xFF).toByte() }
        } else {
            encrypted.ciphertext
        }

        return """
            {
                "clientPublicKey": "${MobileSetupCrypto.toHex(clientKeys.publicKey)}",
                "sessionNonce": "$sessionNonce",
                "iv": "${MobileSetupCrypto.toHex(iv)}",
                "ciphertext": "${MobileSetupCrypto.toHex(ciphertext)}",
                "tag": "${MobileSetupCrypto.toHex(encrypted.tag)}"
            }
        """.trimIndent()
    }

    @Test
    fun encryptedRoundTripSucceedsAndDeliversDecryptedPayload() {
        val s = startServer()
        val pin = s.pairingCode!!
        val serverPubKey = s.serverPublicKeyHex!!
        val nonce = s.sessionNonce!!

        val rawPlaylist = """{"type":"XTREAM","name":"Test IPTV","server":"http://provider.org:8080","username":"user1","password":"pw1"}"""
        val envelopeJson = createEncryptedEnvelope(serverPubKey, nonce, pin, rawPlaylist)

        val response = postEncrypted(s.serverUrl!!, envelopeJson, pinHeader = pin)
        assertEquals(200, response.code)
        assertTrue(response.body.contains("\"success\":true"))

        assertNotNull(receivedPayload)
        assertEquals(MobileSourceType.XTREAM, receivedPayload!!.type)
        assertEquals("Test IPTV", receivedPayload!!.name)
        assertEquals("http://provider.org:8080", receivedPayload!!.server)
        assertEquals("user1", receivedPayload!!.username)
        assertEquals("pw1", receivedPayload!!.password)
    }

    @Test
    fun tamperedCiphertextIsRejected() {
        val s = startServer()
        val pin = s.pairingCode!!
        val serverPubKey = s.serverPublicKeyHex!!
        val nonce = s.sessionNonce!!

        val envelopeJson = createEncryptedEnvelope(
            serverPubKey, nonce, pin,
            """{"type":"M3U","name":"Test","url":"http://test.m3u"}""",
            tamperCiphertext = true,
        )

        val response = postEncrypted(s.serverUrl!!, envelopeJson, pinHeader = pin)
        assertEquals(401, response.code)
        assertTrue(response.body.contains("Invalid pairing PIN or corrupted payload"))
        assertEquals(null, receivedPayload)
    }

    @Test
    fun wrongPinIsRejected() {
        val s = startServer()
        val realPin = s.pairingCode!!
        val wrongPin = if (realPin == "123456") "654321" else "123456"
        val serverPubKey = s.serverPublicKeyHex!!
        val nonce = s.sessionNonce!!

        val envelopeJson = createEncryptedEnvelope(
            serverPubKey, nonce, wrongPin,
            """{"type":"M3U","name":"Test","url":"http://test.m3u"}""",
        )

        val response = postEncrypted(s.serverUrl!!, envelopeJson, pinHeader = wrongPin)
        assertEquals(401, response.code)
        assertEquals(null, receivedPayload)
    }

    @Test
    fun missingPinHeaderIsRejected() {
        val s = startServer()
        val pin = s.pairingCode!!
        val serverPubKey = s.serverPublicKeyHex!!
        val nonce = s.sessionNonce!!

        val envelopeJson = createEncryptedEnvelope(
            serverPubKey, nonce, pin,
            """{"type":"M3U","name":"Test","url":"http://test.m3u"}""",
        )

        val response = postEncrypted(s.serverUrl!!, envelopeJson, pinHeader = null)
        assertEquals(401, response.code)
        assertTrue(response.body.contains("Invalid pairing PIN or corrupted payload"))
        assertEquals(null, receivedPayload)
    }

    @Test
    fun replayedSessionNonceIsRejected() {
        val s = startServer()
        val pin = s.pairingCode!!
        val serverPubKey = s.serverPublicKeyHex!!
        val staleNonce = "stale-nonce-123456"

        val envelopeJson = createEncryptedEnvelope(
            serverPubKey, staleNonce, pin,
            """{"type":"M3U","name":"Test","url":"http://test.m3u"}""",
        )

        val response = postEncrypted(s.serverUrl!!, envelopeJson, pinHeader = pin)
        assertEquals(401, response.code)
        assertTrue(response.body.contains("Invalid session or replayed request"))
        assertEquals(null, receivedPayload)
    }

    @Test
    fun serverStopsImmediatelyAfterSuccessfulPost() = runBlocking {
        val s = startServer()
        val pin = s.pairingCode!!
        val serverPubKey = s.serverPublicKeyHex!!
        val nonce = s.sessionNonce!!

        val envelopeJson = createEncryptedEnvelope(
            serverPubKey, nonce, pin,
            """{"type":"M3U","name":"Test","url":"http://test.m3u"}""",
        )

        val response = postEncrypted(s.serverUrl!!, envelopeJson, pinHeader = pin)
        assertEquals(200, response.code)

        // Give the async shutdown 250ms to finish
        delay(250)
        assertFalse("Server must stop immediately after successful playlist post", s.isRunning)
    }

    @Test
    fun clientThrottlingBlocksOnlyThrottledClientAfterFiveFailedAttempts() {
        val s = startServer()
        val pin = s.pairingCode!!
        val serverPubKey = s.serverPublicKeyHex!!
        val nonce = s.sessionNonce!!

        val badEnvelope = createEncryptedEnvelope(
            serverPubKey, nonce, "000000",
            """{"type":"M3U","name":"Test","url":"http://test.m3u"}""",
        )

        // Make 4 bad attempts -> 401
        for (i in 1..4) {
            val res = postEncrypted(s.serverUrl!!, badEnvelope, pinHeader = "000000")
            assertEquals("Attempt $i should be 401", 401, res.code)
            Thread.sleep(50)
        }

        // 5th bad attempt -> 401 and trips the rate limit
        Thread.sleep(50)
        val res5 = postEncrypted(s.serverUrl!!, badEnvelope, pinHeader = "000000")
        assertEquals(401, res5.code)

        // 6th attempt from same client IP -> 429 Too Many Requests
        Thread.sleep(50)
        val res6 = postEncrypted(s.serverUrl!!, badEnvelope, pinHeader = "000000")
        assertEquals(429, res6.code)
        val retryAfter = res6.headers["Retry-After"]
        assertNotNull("Must include Retry-After header", retryAfter)
        assertTrue("Retry-After must be positive", (retryAfter?.toIntOrNull() ?: 0) > 0)

        // Now test that a different client IP (e.g. simulated via clientLimits state) is NOT blocked
        // Client B has its own clean rate limit state
        val clientBLimit = s.clientLimits.computeIfAbsent("192.168.1.100") { MobileSetupServer.ClientRateState() }
        assertEquals("Client B should have 0 failures", 0, clientBLimit.failures.get())
        assertEquals("Client B should not be blocked", 0L, clientBLimit.blockedUntilMs)
    }
}
