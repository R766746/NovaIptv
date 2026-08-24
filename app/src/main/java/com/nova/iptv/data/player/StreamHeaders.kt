package com.nova.iptv.data.player

import okhttp3.Request

/**
 * Immutable per-stream HTTP headers. Never hand a live mutable map to a
 * shared OkHttp factory — preview, multi-view, and fullscreen used to race
 * one default-header map and leak Referer / User-Agent across hosts.
 */
object StreamHeaders {
    const val DEFAULT_UA = "NOVA-IPTV"

    fun snapshot(headers: Map<String, String>): Map<String, String> {
        if (headers.isEmpty()) return emptyMap()
        val out = LinkedHashMap<String, String>(headers.size)
        headers.forEach { (key, value) ->
            if (key.isNotBlank() && value.isNotBlank()) out[key] = value
        }
        return out
    }

    fun requestProperties(headers: Map<String, String>): Map<String, String> = snapshot(headers)

    fun userAgent(headers: Map<String, String>): String =
        headers["User-Agent"]?.takeIf { it.isNotBlank() } ?: DEFAULT_UA

    fun forStream(userAgent: String?, referrer: String?): Map<String, String> {
        val out = LinkedHashMap<String, String>(3)
        if (!userAgent.isNullOrBlank()) out["User-Agent"] = userAgent
        if (!referrer.isNullOrBlank()) {
            out["Referer"] = referrer
            out["Origin"] = originOf(referrer)
        }
        return snapshot(out)
    }

    fun applyTo(builder: Request.Builder, headers: Map<String, String>): Request.Builder {
        snapshot(headers).forEach { (key, value) -> builder.header(key, value) }
        if (headers.keys.none { it.equals("User-Agent", ignoreCase = true) }) {
            builder.header("User-Agent", DEFAULT_UA)
        }
        return builder
    }

    private fun originOf(referrer: String): String {
        val schemeEnd = referrer.indexOf("://")
        if (schemeEnd <= 0) return referrer
        val scheme = referrer.substring(0, schemeEnd)
        val host = referrer.substring(schemeEnd + 3)
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
        return if (host.isBlank()) referrer else "$scheme://$host"
    }
}

fun headersFor(userAgent: String?, referrer: String?): Map<String, String> =
    StreamHeaders.forStream(userAgent, referrer)
