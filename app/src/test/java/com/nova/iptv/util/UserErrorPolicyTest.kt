package com.nova.iptv.util

import com.nova.iptv.core.util.UserErrorKind
import com.nova.iptv.core.util.UserErrorPolicy
import com.nova.iptv.core.util.CredentialRedactor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException

class UserErrorPolicyTest {
    private val secretUrl =
        "https://alice:s3cret@example.test/live/55?username=alice&password=s3cret&token=abc123"

    @Test
    fun `network exception never returns its credential-bearing message`() {
        val error = IOException("Failed to connect to $secretUrl")
        val safe = UserErrorPolicy.safeMessage(error, "Operation failed")

        assertEquals(UserErrorKind.NETWORK, UserErrorPolicy.classify(error))
        assertFalse(safe.contains("alice"))
        assertFalse(safe.contains("s3cret"))
        assertFalse(safe.contains("abc123"))
        assertFalse(safe.contains("example.test"))
    }

    @Test
    fun `unknown errors use caller supplied safe fallback`() {
        val safe = UserErrorPolicy.safeMessage(
            IllegalStateException("Vendor response contained $secretUrl"),
            "Playlist update failed",
        )

        assertEquals("Playlist update failed", safe)
    }

    @Test
    fun `common provider failures have stable classifications`() {
        assertEquals(UserErrorKind.UNKNOWN_HOST, UserErrorPolicy.classify(UnknownHostException(secretUrl)))
        assertEquals(UserErrorKind.TIMEOUT, UserErrorPolicy.classify(SocketTimeoutException(secretUrl)))
        assertEquals(UserErrorKind.TLS, UserErrorPolicy.classify(SSLHandshakeException(secretUrl)))
        assertEquals(UserErrorKind.UNAUTHORIZED, UserErrorPolicy.classify(IllegalStateException("HTTP 401 $secretUrl")))
        assertEquals(
            UserErrorKind.UNAUTHORIZED,
            UserErrorPolicy.classify(IOException("Response code: 403", IOException(secretUrl))),
        )
        assertEquals(UserErrorKind.PROVIDER, UserErrorPolicy.classify(IllegalStateException("HTTP 503 $secretUrl")))
        assertEquals(UserErrorKind.PROVIDER, UserErrorPolicy.classify(IOException("Response code: 503")))
        assertEquals(UserErrorKind.EMPTY_DATA, UserErrorPolicy.classify(IllegalStateException("empty playlist")))
    }

    @Test
    fun `debug log redactor removes urls and standalone credentials`() {
        val raw = "request=$secretUrl password=other-secret token:second-secret\nstack trace remains"
        val safe = CredentialRedactor.redact(raw)

        assertFalse(safe.contains("example.test"))
        assertFalse(safe.contains("s3cret"))
        assertFalse(safe.contains("abc123"))
        assertFalse(safe.contains("other-secret"))
        assertFalse(safe.contains("second-secret"))
        assertFalse(safe.contains("alice"))
        assertTrue(safe.contains("stack trace remains"))
    }

    @Test
    fun networkErrorsLoseTheServerNameAndAddress() {
        listOf(
            "Unable to resolve host \"epg.provider.example\": No address associated with hostname",
            "Failed to connect to epg.provider.example/203.0.113.7:8080",
            "failed to connect to epg.provider.example/203.0.113.7 (port 80) from /192.168.1.20 (port 5000) after 10000ms",
            "CLEARTEXT communication to epg.provider.example not permitted by network security policy",
            "Hostname epg.provider.example not verified",
        ).forEach { raw ->
            val safe = CredentialRedactor.redact(raw)
            assertFalse(safe, safe.contains("provider.example"))
            assertFalse(safe, safe.contains("203.0.113.7"))
            assertFalse(safe, safe.contains("192.168.1.20"))
        }
    }
}
