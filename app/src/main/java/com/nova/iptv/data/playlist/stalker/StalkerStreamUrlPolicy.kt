package com.nova.iptv.data.playlist.stalker

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Validate final create_link results using the same URL parser as the HTTP stack, without DNS.
 * Reject loopback/wildcard placeholders, not legitimate private-LAN providers. This is a literal
 * host policy, not a DNS-rebinding/redirect security boundary.
 */
internal object StalkerStreamUrlPolicy {
    private val numericHostPart = Regex("(?:[0-9]+|0x[0-9a-f]+)")

    fun isValid(raw: String): Boolean {
        val url = raw.trim().toHttpUrlOrNull() ?: return false
        // HttpUrl canonicalizes bracketed/expanded IPv6, mapped IPv4 and encoded hostnames.
        val host = url.host.trimEnd('.')
        if (host.isEmpty() || host == "localhost" || host.endsWith(".localhost")) return false
        if (host == "::1" || host == "::") return false

        // Reject ambiguous numeric forms (127.1, integer/octal/hex IPv4) rather than allowing
        // platform-specific address parsing to turn a seemingly different host into loopback.
        val parts = host.split('.')
        if (parts.all(numericHostPart::matches)) {
            if (parts.size != 4 || parts.any { it.length > 1 && it.startsWith('0') }) return false
            val octets = parts.map { it.toIntOrNull() ?: return false }
            if (octets.any { it !in 0..255 }) return false
            if (octets[0] == 127 || octets.all { it == 0 }) return false
        }
        return true
    }
}
