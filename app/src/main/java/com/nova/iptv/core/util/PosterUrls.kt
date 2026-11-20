package com.nova.iptv.core.util

/**
 * Picks a smaller TMDB rendition for a poster drawn [widthPx] wide.
 *
 * Provider catalogs mostly link TMDB's `w600_and_h900_bestv2` posters (34,185 of 66,504 movies on
 * the test playlist): about 130 KB each, for a card about 285 px wide on a 1080p TV. `w342` of the
 * same poster is about 52 KB. Only `image.tmdb.org/t/p/<size>/` URLs are rewritten, and only to a
 * smaller size; anything else is returned unchanged.
 */
object PosterUrls {
    private val tmdb = Regex("""^(https?://image\.tmdb\.org/t/p/)([A-Za-z0-9_]+)(/.+)$""")
    private val widths = listOf(185, 342, 500, 780)

    fun sized(url: String, widthPx: Int): String {
        if (widthPx <= 0) return url
        val match = tmdb.matchEntire(url) ?: return url
        val (prefix, size, file) = match.destructured
        val current = widthOf(size) ?: return url
        val wanted = widths.firstOrNull { it >= widthPx } ?: return url
        return if (wanted < current) "${prefix}w$wanted$file" else url
    }

    /** `original` is the largest; `w600_and_h900_bestv2` is 600 wide; unknown names are left alone. */
    private fun widthOf(size: String): Int? = when {
        size == "original" -> Int.MAX_VALUE
        size.startsWith("w") -> size.drop(1).takeWhile(Char::isDigit).toIntOrNull()
        else -> null
    }
}
