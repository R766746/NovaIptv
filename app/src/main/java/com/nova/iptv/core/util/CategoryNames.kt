package com.nova.iptv.core.util

import java.util.Locale

/**
 * Normalizes provider category names for display purposes only.
 *
 * This formatting is purely visual and must NEVER be used for database storage,
 * group identifiers, or selection matching: underlying provider category identities
 * remain raw to avoid breaking playlist group mapping or database lookups.
 */
object CategoryNames {

    private val KEEP_UPPER = setOf(
        "USA", "UK", "EU", "UAE", "BBC", "CNN", "HBO", "ESPN", "NFL", "NBA",
        "NHL", "MLB", "MLS", "UFC", "WWE", "MTV", "AMC", "TNT", "TBS", "ABC",
        "NBC", "CBS", "FOX", "CW", "EPL", "F1", "PPV", "VOD", "IPTV", "EPG",
        "DVR", "HD", "FHD", "UHD", "SD", "TV", "VIP", "XXX", "4K", "8K", "24/7"
    )

    private val SMALL_WORDS = setOf(
        "and", "of", "the", "for", "with", "a", "an", "&"
    )

    private val WHITESPACE_REGEX = Regex("\\s+")

    fun display(raw: String, normalize: Boolean): String =
        if (normalize) normalized(raw) else raw

    fun normalized(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""

        val tokens = trimmed.split(WHITESPACE_REGEX)
        return tokens.mapIndexed { index, token ->
            formatToken(token, isFirstToken = index == 0)
        }.joinToString(" ")
    }

    private fun formatToken(token: String, isFirstToken: Boolean): String {
        if (token.uppercase(Locale.ROOT) in KEEP_UPPER) {
            return token.uppercase(Locale.ROOT)
        }
        if (!token.contains('-') && !token.contains('/')) {
            return formatPart(token, isFirstToken)
        }

        val sb = StringBuilder()
        val currentPart = StringBuilder()
        var partIndex = 0

        fun flushPart() {
            if (currentPart.isNotEmpty()) {
                val isFirst = if (partIndex == 0) isFirstToken else false
                sb.append(formatPart(currentPart.toString(), isFirst))
                currentPart.clear()
                partIndex++
            }
        }

        for (c in token) {
            if (c == '-' || c == '/') {
                flushPart()
                sb.append(c)
            } else {
                currentPart.append(c)
            }
        }
        flushPart()
        return sb.toString()
    }

    private fun formatPart(part: String, isFirst: Boolean): String {
        if (part.isEmpty()) return ""

        // 1. If token uppercase form is in KEEP_UPPER, return uppercase.
        val upper = part.uppercase(Locale.ROOT)
        if (upper in KEEP_UPPER) {
            return upper
        }

        // 2. If token contains a digit, return uppercase ("4k" -> "4K").
        if (part.any { it.isDigit() }) {
            return upper
        }

        // 3. If lowercase form is a small word (and/of/the/for/with/a/an/&) and it is
        // NOT the first token, return lowercase. (This check MUST come before the
        // short-acronym rule, or "OF" stays upper.)
        val lower = part.lowercase(Locale.ROOT)
        if (!isFirst && lower in SMALL_WORDS) {
            return lower
        }

        // 4. If the token's letters are <= 2 chars and all uppercase, return
        // uppercase (unknown short acronyms).
        val letters = part.filter { it.isLetter() }
        if (letters.isNotEmpty() && letters.length <= 2 && letters.all { it.isUpperCase() }) {
            return upper
        }

        // 5. If the token already has BOTH upper and lower letters, return it
        // unchanged (authored mixed case: "BeIN", "eSports", "SkyShowtime").
        if (part.any { it.isUpperCase() } && part.any { it.isLowerCase() }) {
            return part
        }

        // 6. Otherwise title-case: lowercase the token, uppercase its first char.
        return lower.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
    }
}
