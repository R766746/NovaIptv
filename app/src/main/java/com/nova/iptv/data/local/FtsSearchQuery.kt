package com.nova.iptv.data.local

import java.util.Locale

/** Builds a safe FTS prefix query from user-entered catalog text. */
internal object FtsSearchQuery {
    private val tokenPattern = Regex("[\\p{L}\\p{N}\\p{M}]+")

    fun prefix(raw: String, maxTokens: Int = 8): String =
        tokenPattern.findAll(raw.trim())
            .map { it.value.lowercase(Locale.ROOT) }
            .take(maxTokens.coerceAtLeast(1))
            .joinToString(" ") { "$it*" }
}
