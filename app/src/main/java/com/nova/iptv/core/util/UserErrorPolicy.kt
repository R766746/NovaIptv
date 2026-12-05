package com.nova.iptv.core.util

import kotlinx.coroutines.CancellationException
import java.io.FileNotFoundException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/**
 * Converts failures into a small, non-sensitive vocabulary before they reach UI state.
 * Throwable messages are classification input only: they can contain credential-bearing URLs,
 * provider responses, file paths, or tokens and must never be returned to a user.
 */
enum class UserErrorKind(val code: String) {
    CANCELLED("cancelled"),
    UNKNOWN_HOST("unknown_host"),
    UNAUTHORIZED("unauthorized"),
    EMPTY_DATA("empty"),
    TLS("ssl"),
    TIMEOUT("timeout"),
    NETWORK("network"),
    FILE_ACCESS("file_access"),
    PROVIDER("provider"),
    UNKNOWN("unknown"),
}

object UserErrorPolicy {
    fun classify(error: Throwable): UserErrorKind {
        val causes = generateSequence(error as Throwable?) { it.cause }.toList()
        return when {
            causes.any { it is CancellationException } -> UserErrorKind.CANCELLED
            causes.any { it is UnknownHostException } -> UserErrorKind.UNKNOWN_HOST
            causes.any { it is SSLException } -> UserErrorKind.TLS
            causes.any { it is SocketTimeoutException } -> UserErrorKind.TIMEOUT
            causes.any { it is FileNotFoundException || it is SecurityException } -> UserErrorKind.FILE_ACCESS
            causes.any { it is ConnectException } -> UserErrorKind.NETWORK
            else -> classifyMessages(causes.mapNotNull(Throwable::message))
                .takeUnless { it == UserErrorKind.UNKNOWN }
                ?: if (causes.any { it is IOException }) UserErrorKind.NETWORK else UserErrorKind.UNKNOWN
        }
    }

    fun safeMessage(error: Throwable, fallback: String): String = safeMessage(classify(error), fallback)

    fun safeMessage(kind: UserErrorKind, fallback: String): String = when (kind) {
        UserErrorKind.CANCELLED -> "Cancelled"
        UserErrorKind.UNKNOWN_HOST -> "Could not resolve the server. Check the address and network."
        UserErrorKind.UNAUTHORIZED -> "The provider rejected the credentials."
        UserErrorKind.EMPTY_DATA -> "The provider returned no playable content."
        UserErrorKind.TLS -> "The secure connection failed. Check the provider certificate."
        UserErrorKind.TIMEOUT -> "The provider did not respond in time. Try again."
        UserErrorKind.NETWORK -> "Could not reach the provider. Check the network and try again."
        UserErrorKind.FILE_ACCESS -> "Vesper could not access the selected file."
        UserErrorKind.PROVIDER -> "The provider is temporarily unavailable. Try again."
        UserErrorKind.UNKNOWN -> fallback
    }

    private fun classifyMessages(messages: List<String>): UserErrorKind {
        val text = messages.joinToString(" ").lowercase()
        return when {
            text.contains("unknown_host") -> UserErrorKind.UNKNOWN_HOST
            text.contains("invalid credentials") ||
                Regex("""\b(?:http|response\s+code:?)\s*(401|403)\b""").containsMatchIn(text) ||
                text == "401" || text == "403" -> UserErrorKind.UNAUTHORIZED
            text.contains("ssl") || text.contains("tls") || text.contains("certificate") -> UserErrorKind.TLS
            text.contains("timed out") || text.contains("timeout") -> UserErrorKind.TIMEOUT
            text.contains("could not open file") || text.contains("cannot read file") -> UserErrorKind.FILE_ACCESS
            text == "empty" || text.contains("empty playlist") || text.contains("empty response") ->
                UserErrorKind.EMPTY_DATA
            Regex("""\b(?:http|response\s+code:?)\s*[45]\d\d\b""").containsMatchIn(text) ->
                UserErrorKind.PROVIDER
            text.contains("unable to resolve host") || text.contains("failed to connect") -> UserErrorKind.NETWORK
            else -> UserErrorKind.UNKNOWN
        }
    }
}

object CredentialRedactor {
    private val URI = Regex("""(?i)\b(?:https?|content)://[^\s\])}>\"']+""")
    private val SECRET_FIELD = Regex(
        """(?i)\b(password|passwd|pwd|username|user|mac|token|api[_-]?key|authorization|auth|signature|sig)\s*[=:]\s*[^\s,;&]+""",
    )

    // Network exceptions name the server without a scheme, so URI misses them:
    // Unable to resolve host "x", Failed to connect to x/1.2.3.4:80, CLEARTEXT communication to x,
    // Hostname x not verified.
    private val HOST_PHRASE = Regex(
        """(?i)\b(resolve host|connect to|communication to|hostname)\s+"?[^\s"]+"?""",
    )
    private val IPV4 = Regex("""\b\d{1,3}(?:\.\d{1,3}){3}(?::\d+)?\b""")

    fun redact(text: String): String = text
        .replace(URI, "<uri-redacted>")
        .replace(HOST_PHRASE) { match -> "${match.groupValues[1]} <host>" }
        .replace(IPV4, "<ip>")
        .replace(SECRET_FIELD) { match -> "${match.groupValues[1]}=***" }
}
