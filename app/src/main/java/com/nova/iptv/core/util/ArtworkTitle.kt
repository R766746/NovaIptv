package com.nova.iptv.core.util

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Cleans IPTV titles for artwork lookup and parses provider "added" timestamps.
 *
 * Playlists routinely append quality, language, and release tags
 * (`Leo (2023) Tamil 1080p HEVC`). Those suffixes make TMDB miss; stripping
 * them and offering a few regional variants is the difference between a
 * poster and a blank card for Kollywood / other regional catalogues.
 */
object ArtworkTitle {
    private val brackets = Regex("""[\[(].*?[\])]""")
    private val yearParen = Regex("""\((?:19|20)\d{2}\)""")
    private val yearToken = Regex("""\b(?:19|20)\d{2}\b""")
    private val extraSpace = Regex("""\s{2,}""")
    private val quality = Regex(
        """\b(?:2160p|1080p|720p|480p|360p|4k|8k|uhd|hdr10\+?|hdr|sdr|hevc|x26[45]|h\.?26[45]|avc|web-?dl|web-?rip|blu-?ray|br-?rip|dvd-?rip|hd-?rip|cam-?rip|hdrip|dts(?:-hd)?|aac2?|ac3|eac3|truehd|atmos|multi|dual|audio|subs?|subbed|dubbed|remastered|unrated|extended|nordic|multisub|hq|lq|cam|ts|tc|s\d{1,2}\s?e\d{1,3}|season\s+\d+)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val languageTag = Regex(
        """\b(?:tamil|hindi|telugu|malayalam|kannada|marathi|bengali|punjabi|gujarati|english|korean|japanese|chinese|thai|spanish|french|german|italian|arabic|turkish)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val southAsianRegex = Regex(
        """\b(?:tamil|hindi|telugu|malayalam|kannada|marathi|bengali|punjabi|gujarati|odia|kollywood|tollywood|bollywood|india)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val southAsianLangs = setOf("ta", "hi", "te", "ml", "kn", "bn", "mr", "pa", "gu", "or")

    fun hasSouthAsianCue(
        raw: String,
        categoryHint: String = "",
        locale: Locale = Locale.getDefault(),
    ): Boolean {
        if (southAsianRegex.containsMatchIn(raw) || southAsianRegex.containsMatchIn(categoryHint)) return true
        if (locale.country.equals("IN", ignoreCase = true)) return true
        if (locale.language.lowercase(Locale.ROOT) in southAsianLangs) return true
        return false
    }

    fun clean(raw: String): String {
        var t = raw
        t = yearParen.replace(t, " ")
        t = brackets.replace(t, " ")
        t = quality.replace(t, " ")
        t = t.replace(Regex("""[-_|./]+"""), " ")
        return extraSpace.replace(t, " ").trim().trim('-', '.', ':', '|', ' ')
    }

    /** Title with language tags and bare years removed — better for TMDB / Wikipedia. */
    fun withoutLanguage(raw: String): String {
        var t = languageTag.replace(clean(raw), " ")
        t = yearToken.replace(t, " ")
        return extraSpace.replace(t, " ").trim()
    }

    /**
     * Ordered unique queries to try against artwork providers.
     * Keeps a `Tamil` variant because iTunes India often indexes Kollywood
     * under that suffix when the English title alone is ambiguous.
     */
    fun variants(raw: String, categoryHint: String = ""): List<String> {
        val cleaned = clean(raw)
        val noLang = withoutLanguage(raw)
        val out = LinkedHashSet<String>(4)
        if (noLang.isNotBlank()) out += noLang
        if (cleaned.isNotBlank()) out += cleaned
        if (hasSouthAsianCue(raw, categoryHint) && noLang.isNotBlank() && !noLang.contains("tamil", true)) {
            out += "$noLang Tamil"
        }
        // Never send 1080p/HEVC/… to TMDB. The raw playlist title is only a
        // fallback when it has no quality tags left to strip.
        raw.trim().takeIf { it.isNotBlank() && it != cleaned && !quality.containsMatchIn(it) }?.let { out += it }
        return out.filter { it.length >= 2 }
    }

    fun yearOf(raw: String): Int? =
        yearToken.find(raw)?.value?.toIntOrNull()?.takeIf { it in 1900..2100 }

    /**
     * Xtream `added` / `last_modified` is usually unix seconds, sometimes
     * milliseconds, sometimes `yyyy-MM-dd`. Returns 0 when unknown.
     */
    fun parseProviderTimestamp(raw: String?): Long {
        val v = raw?.trim().orEmpty()
        if (v.isEmpty() || v == "0") return 0L
        v.toLongOrNull()?.let { n ->
            return when {
                n > 10_000_000_000L -> n
                n > 1_000_000_000L -> n * 1000L
                else -> 0L
            }
        }
        val date = v.take(10)
        return runCatching {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
                isLenient = false
            }.parse(date)?.time ?: 0L
        }.getOrDefault(0L)
    }
}
