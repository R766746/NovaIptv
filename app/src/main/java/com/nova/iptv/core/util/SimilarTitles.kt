package com.nova.iptv.core.util

import com.nova.iptv.domain.model.VodItem
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

/** A title recommended by an outside source (TMDB), to be found in the provider catalog. */
data class RecommendedTitle(val title: String, val originalTitle: String = "", val year: Int? = null)

/**
 * Turns outside recommendations into catalog items, and keeps "More like this" free of repeats.
 *
 * Provider catalogs list the same film many times (per language, quality and category), so a
 * film is identified by its [key] (title without language/quality tags) plus year. For each film
 * the copy in the viewer's language is preferred, then English, then the best rated.
 */
object SimilarTitles {
    private val diacritics = Regex("""\p{Mn}+""")
    private val nonAlnum = Regex("""[^\p{L}\p{Nd}]+""")
    // "[Tam, Tel, Hin, Kan, Eng]" style multi-language tags.
    private val languageList = Regex("""\[[^\]]*]""")
    private val knownLanguages = listOf(
        "english", "tamil", "telugu", "hindi", "malayalam", "kannada", "bengali", "bangla",
        "marathi", "punjabi", "gujarati", "odia", "turkish", "arabic", "korean", "japanese",
        "chinese", "spanish", "french", "german", "italian", "thai",
    )
    private val languageInTitle = Regex(
        """\((${knownLanguages.joinToString("|")})\)""",
        RegexOption.IGNORE_CASE,
    )

    /** Title identity without year, language, quality or punctuation: "john wick chapter 4". */
    fun key(rawTitle: String): String {
        val text = ArtworkTitle.withoutLanguage(languageList.replace(rawTitle, " "))
            .replace("&", " and ").replace("'", "").replace("’", "")
        val ascii = diacritics.replace(Normalizer.normalize(text, Normalizer.Form.NFD), "")
        return nonAlnum.replace(ascii.lowercase(Locale.ROOT), " ").trim()
    }

    fun yearOf(item: VodItem): Int? = item.year.takeIf { it > 1900 } ?: ArtworkTitle.yearOf(item.title)

    /**
     * Audio language of a catalog copy, lower case, or "" when unknown: "(Telugu)" in the title,
     * else a language category such as "TELUGU | 2023". "ENGLISH | HINDI DUBBED" is Hindi.
     */
    fun languageOf(item: VodItem): String {
        languageInTitle.find(item.title)?.let { return it.groupValues[1].lowercase(Locale.ROOT) }
        val category = item.genres.firstOrNull().orEmpty().lowercase(Locale.ROOT)
        if ("dubbed" in category) {
            knownLanguages.firstOrNull { "$it dubbed" in category }?.let { return it }
        }
        val head = category.substringBefore('|').trim()
        return knownLanguages.firstOrNull { head == it || head.startsWith("$it ") } ?: ""
    }

    /** Same film: same title key and, when both are known, years at most one apart. */
    fun sameFilm(a: VodItem, b: VodItem): Boolean = key(a.title) == key(b.title) && yearsAgree(yearOf(a), yearOf(b))

    /**
     * Catalog items for [recommended], in recommendation order. [candidates] is everything the
     * catalog search returned; copies of [current] are never included, each film appears once.
     */
    fun match(current: VodItem, recommended: List<RecommendedTitle>, candidates: List<VodItem>, limit: Int): List<VodItem> {
        val self = Film.of(current)
        val byKey = candidates.map(Film::of).filterNot { it.sameAs(self) }.groupBy { it.key }
        val out = ArrayList<Film>()
        for (rec in recommended) {
            val copies = listOf(rec.title, rec.originalTitle)
                .map(::key).filter(String::isNotBlank).distinct()
                .flatMap { byKey[it].orEmpty() }
                .filter { yearsAgree(rec.year, it.year) }
            val best = bestCopy(copies, self.language) ?: continue
            if (out.none { it.sameAs(best) }) out += best
            if (out.size >= limit) break
        }
        return out.map { it.item }
    }

    /**
     * One copy per film, in first-appearance order, the viewer's language preferred, with copies
     * of [current] removed. Linear: each title's key is computed once (this runs on every details
     * screen over a couple of hundred rows, on slow TV CPUs).
     */
    fun distinctFilms(current: VodItem, items: List<VodItem>): List<VodItem> {
        val self = Film.of(current)
        val films = ArrayList<MutableList<Film>>()
        val index = HashMap<String, MutableList<Int>>()
        for (item in items) {
            val film = Film.of(item)
            if (film.sameAs(self)) continue
            val slots = index.getOrPut(film.key) { ArrayList() }
            val slot = slots.firstOrNull { films[it].first().sameAs(film) }
            if (slot != null) {
                films[slot] += film
            } else {
                slots += films.size
                films += mutableListOf(film)
            }
        }
        return films.mapNotNull { bestCopy(it, self.language)?.item }
    }

    /** A catalog row with its identity computed once. */
    private class Film(val item: VodItem, val key: String, val year: Int?, val language: String) {
        fun sameAs(other: Film): Boolean = key == other.key && yearsAgree(year, other.year)

        companion object {
            fun of(item: VodItem) = Film(item, key(item.title), yearOf(item), languageOf(item))
        }
    }

    private fun bestCopy(copies: List<Film>, language: String): Film? =
        copies.maxWithOrNull(
            compareBy<Film> { language.isNotBlank() && it.language == language }
                .thenBy { it.language == "english" || it.language.isBlank() }
                .thenBy { it.item.posterUrl.isNotBlank() }
                .thenBy { it.item.rating.toFloatOrNull() ?: 0f },
        )

    private fun yearsAgree(a: Int?, b: Int?): Boolean = a == null || b == null || abs(a - b) <= 1
}
