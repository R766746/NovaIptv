package com.nova.iptv.data.network.mobilesetup

import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale

enum class MobileSourceType {
    M3U,
    XTREAM,
    ONE_STREAM,
    STALKER,
    SINGLE_STREAM,
}

/**
 * Pairing authorization, PIN generation, and same-origin policy for [MobileSetupServer].
 *
 * Kept pure (JVM-only) so PIN timing-safety, lockout thresholds, and origin checks can be
 * exercised directly in unit tests without binding a real device interface.
 */
internal object MobileSetupPairingPolicy {
    const val MAX_FAILED_ATTEMPTS = 5
    const val GLOBAL_MAX_FAILED_ATTEMPTS = 50
    const val CLIENT_BLOCK_DURATION_MS = 60_000L
    const val MAX_HEADER_BYTES = 8 * 1024
    const val MAX_BODY_BYTES = 64 * 1024
    const val MAX_CONCURRENT_CLIENTS = 8

    fun generateCode(random: SecureRandom = SecureRandom()): String =
        String.format(Locale.US, "%06d", random.nextInt(1_000_000))

    fun isAuthorized(expectedCode: String?, submittedCode: String?): Boolean {
        if (expectedCode.isNullOrBlank() || submittedCode.isNullOrBlank()) return false
        return MessageDigest.isEqual(
            expectedCode.toByteArray(Charsets.UTF_8),
            submittedCode.toByteArray(Charsets.UTF_8),
        )
    }

    /**
     * Enforces same-origin on browser `POST` requests so an external website tab on the same LAN
     * cannot submit playlists cross-origin. Non-CORS native requests without an `Origin` header
     * are allowed through and remain protected by the 6-digit PIN + lockout.
     */
    fun isSameOrigin(originHeader: String?, hostHeader: String?): Boolean {
        if (originHeader.isNullOrBlank()) return true
        val origin = originHeader.trim().trimEnd('/')
        if (origin.equals("null", ignoreCase = true)) return false
        val host = hostHeader?.trim()?.trimEnd('/').orEmpty()
        if (host.isBlank()) return false
        val originAuthority = when {
            origin.startsWith("http://", ignoreCase = true) -> origin.substring(7)
            origin.startsWith("https://", ignoreCase = true) -> origin.substring(8)
            else -> return false
        }
        return originAuthority.equals(host, ignoreCase = true)
    }
}

internal data class MobileSetupHttpRequest(
    val method: String,
    val path: String,
    val contentLength: Int,
    val setupCodeHeader: String?,
    val originHeader: String?,
    val hostHeader: String?,
    val bodyUtf8: String,
)

/**
 * Byte-exact HTTP/1.1 request parser for [MobileSetupServer].
 *
 * `Content-Length` counts UTF-8 **bytes**, not UTF-16 `Char`s. Reading headers and body from a
 * single [BufferedInputStream] avoids the `BufferedReader` char-count hang whenever playlist
 * names, URLs, usernames, or passwords contain multi-byte UTF-8 characters.
 */
internal object MobileSetupHttpParser {
    sealed interface ParseOutcome {
        data object EmptyOrMalformed : ParseOutcome
        data object HeadersTooLarge : ParseOutcome
        data object BodyTooLarge : ParseOutcome
        data class Valid(val request: MobileSetupHttpRequest) : ParseOutcome
    }

    fun read(rawInput: InputStream): ParseOutcome {
        val input = if (rawInput is BufferedInputStream) rawInput else BufferedInputStream(rawInput, 4096)
        val headerBuf = ByteArrayOutputStream(512)
        var state = 0 // 0=start, 1=\r, 2=\r\n, 3=\r\n\r
        var prevWasLf = false

        while (true) {
            val b = input.read()
            if (b == -1) {
                if (headerBuf.size() == 0) return ParseOutcome.EmptyOrMalformed
                break
            }
            headerBuf.write(b)
            if (headerBuf.size() > MobileSetupPairingPolicy.MAX_HEADER_BYTES) {
                return ParseOutcome.HeadersTooLarge
            }
            state = when {
                state == 0 && b == '\r'.code -> 1
                state == 1 && b == '\n'.code -> 2
                state == 2 && b == '\r'.code -> 3
                state == 3 && b == '\n'.code -> break
                b == '\r'.code -> 1
                else -> 0
            }
            if (b == '\n'.code && prevWasLf) break
            prevWasLf = (b == '\n'.code && state == 0)
        }

        val headerText = headerBuf.toString(Charsets.ISO_8859_1.name())
        val lines = headerText.split("\r\n", "\n").filter { it.isNotEmpty() }
        if (lines.isEmpty()) return ParseOutcome.EmptyOrMalformed

        val requestParts = lines.first().trim().split(Regex("\\s+"))
        if (requestParts.size < 2) return ParseOutcome.EmptyOrMalformed
        val method = requestParts[0].uppercase(Locale.US)
        val path = requestParts[1].substringBefore("?")

        var contentLength = 0
        var hasContentLength = false
        var setupCodeHeader: String? = null
        var originHeader: String? = null
        var hostHeader: String? = null

        for (i in 1 until lines.size) {
            val line = lines[i]
            val colon = line.indexOf(':')
            if (colon <= 0) continue
            val name = line.substring(0, colon).trim().lowercase(Locale.US)
            val value = line.substring(colon + 1).trim()
            when (name) {
                "content-length" -> {
                    val parsed = value.toIntOrNull() ?: return ParseOutcome.EmptyOrMalformed
                    if (parsed < 0) return ParseOutcome.EmptyOrMalformed
                    if (parsed > MobileSetupPairingPolicy.MAX_BODY_BYTES) return ParseOutcome.BodyTooLarge
                    contentLength = parsed
                    hasContentLength = true
                }
                "x-setup-code" -> setupCodeHeader = value
                "origin" -> originHeader = value
                "host" -> hostHeader = value
            }
        }

        val bodyUtf8 = if (hasContentLength && contentLength > 0) {
            val bodyBytes = ByteArray(contentLength)
            var offset = 0
            while (offset < contentLength) {
                val read = input.read(bodyBytes, offset, contentLength - offset)
                if (read == -1) return ParseOutcome.EmptyOrMalformed
                offset += read
            }
            String(bodyBytes, Charsets.UTF_8)
        } else {
            ""
        }

        return ParseOutcome.Valid(
            MobileSetupHttpRequest(
                method = method,
                path = path,
                contentLength = contentLength,
                setupCodeHeader = setupCodeHeader,
                originHeader = originHeader,
                hostHeader = hostHeader,
                bodyUtf8 = bodyUtf8,
            ),
        )
    }
}

data class MobileSetupPayload(
    val type: MobileSourceType,
    val name: String,
    val url: String = "",
    val server: String = "",
    val username: String = "",
    val password: String = "",
    val epgUrl: String = "",
    val userAgent: String = "",
    val macAddress: String = "",
    val title: String = "",
    val code: String = "",
) {
    companion object {
        private val moshi: Moshi by lazy {
            Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
        }
        internal val mapAdapter by lazy {
            val type = Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
            moshi.adapter<Map<String, Any?>>(type)
        }

        fun fromJson(jsonStr: String): MobileSetupPayload? {
            if (jsonStr.isBlank()) return null
            return try {
                val map = mapAdapter.fromJson(jsonStr) ?: return null
                val typeRaw = (map["type"] as? String)?.trim()?.uppercase() ?: return null
                val type = when (typeRaw) {
                    "M3U" -> MobileSourceType.M3U
                    "XTREAM" -> MobileSourceType.XTREAM
                    "ONE_STREAM", "1STREAM" -> MobileSourceType.ONE_STREAM
                    "STALKER" -> MobileSourceType.STALKER
                    "SINGLE_STREAM", "STREAM" -> MobileSourceType.SINGLE_STREAM
                    else -> return null
                }

                fun getString(vararg keys: String): String {
                    for (k in keys) {
                        val v = map[k]?.toString()?.trim()
                        if (!v.isNullOrBlank()) return v
                    }
                    return ""
                }

                MobileSetupPayload(
                    type = type,
                    name = getString("name"),
                    url = getString("url"),
                    server = getString("server", "portal"),
                    username = getString("username", "user"),
                    password = getString("password", "pass"),
                    epgUrl = getString("epgUrl", "epg"),
                    userAgent = getString("userAgent", "ua"),
                    macAddress = getString("macAddress", "mac"),
                    title = getString("title"),
                    code = getString("code", "pairingCode", "pairing_code"),
                )
            } catch (_: Exception) {
                null
            }
        }
    }
}

internal data class EncryptedSetupRequest(
    val clientPublicKey: String = "",
    val sessionNonce: String = "",
    val iv: String = "",
    val ciphertext: String = "",
    val tag: String = "",
) {
    companion object {
        fun fromJson(jsonStr: String): EncryptedSetupRequest? {
            if (jsonStr.isBlank()) return null
            return try {
                val map = MobileSetupPayload.mapAdapter.fromJson(jsonStr) ?: return null
                val clientPublicKey = map["clientPublicKey"]?.toString()?.trim() ?: return null
                val sessionNonce = map["sessionNonce"]?.toString()?.trim() ?: return null
                val iv = map["iv"]?.toString()?.trim() ?: return null
                val ciphertext = map["ciphertext"]?.toString()?.trim() ?: return null
                val tag = map["tag"]?.toString()?.trim() ?: return null
                if (clientPublicKey.isEmpty() || sessionNonce.isEmpty() || iv.isEmpty() || ciphertext.isEmpty() || tag.isEmpty()) {
                    return null
                }
                EncryptedSetupRequest(
                    clientPublicKey = clientPublicKey,
                    sessionNonce = sessionNonce,
                    iv = iv,
                    ciphertext = ciphertext,
                    tag = tag,
                )
            } catch (_: Exception) {
                null
            }
        }
    }
}
