package com.nova.iptv.domain.smart

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

enum class SearchKind { LIVE, MOVIE, SERIES }

enum class TimeIntent { NOW, TONIGHT }

/**
 * What a search box entry asks for.
 *
 * [isNaturalLanguage] is false for a plain title or channel query ("breaking bad", "bbc one"):
 * those must be searched exactly as before. It is true only when the interpreter recognised
 * something beyond keywords: a kind ("movies"), a time ("right now"), a decade ("90s"), a genre
 * ("sci-fi") or a filler phrase ("show me").
 */
data class SearchIntent(
    val raw: String,
    val keywordQuery: String,
    val kindFilter: SearchKind? = null,
    val timeIntent: TimeIntent? = null,
    val yearRange: IntRange? = null,
    /** Canonical genre names ("sci-fi", "football"); see [SmartSearchInterpreter.genreAliases]. */
    val genreTokens: Set<String> = emptySet(),
    val isNaturalLanguage: Boolean = false,
) {
    /** The guide window this query refers to, or null when it has no time intent. */
    fun timeWindow(nowMs: Long, zone: ZoneId): LongRange? = when (timeIntent) {
        null -> null
        TimeIntent.NOW -> nowMs..nowMs
        TimeIntent.TONIGHT -> {
            val today: LocalDate = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
            val eveningStart = today.atTime(LocalTime.of(18, 0)).atZone(zone).toInstant().toEpochMilli()
            val nightEnd = today.plusDays(1).atTime(LocalTime.of(2, 0)).atZone(zone).toInstant().toEpochMilli()
            // After midnight "tonight" still means the rest of this night.
            val end = if (nowMs >= nightEnd) nowMs + 4 * 3_600_000L else nightEnd
            maxOf(nowMs, eveningStart)..end
        }
    }
}

/**
 * Turns everyday phrases into a structured [SearchIntent], on the device and without any model:
 * "live football right now", "90s sci-fi movies", "kids shows tonight", "find me comedy series".
 *
 * Deliberately conservative: words it does not recognise stay in [SearchIntent.keywordQuery], and
 * a bare four-digit number only becomes a year filter next to another hint ("movies 2015"), so
 * titles such as "1917" or "2012" are still searched as titles.
 */
object SmartSearchInterpreter {

    /** Canonical genre → words that ask for it and words it is matched against in catalogue data. */
    val genreAliases: Map<String, Set<String>> = linkedMapOf(
        "sci-fi" to setOf("sci-fi", "scifi", "sci fi", "science fiction", "sf"),
        "football" to setOf("football", "soccer", "premier league", "la liga", "champions league"),
        "sports" to setOf("sport", "sports"),
        "cricket" to setOf("cricket"),
        "kids" to setOf("kids", "kid", "children", "childrens", "cartoon", "cartoons", "family", "animation"),
        "comedy" to setOf("comedy", "comedies", "funny", "sitcom"),
        "horror" to setOf("horror", "scary"),
        "action" to setOf("action"),
        "thriller" to setOf("thriller", "thrillers"),
        "drama" to setOf("drama", "dramas"),
        "romance" to setOf("romance", "romantic"),
        "documentary" to setOf("documentary", "documentaries", "docs", "docuseries"),
        "news" to setOf("news"),
        "music" to setOf("music", "musical", "concert"),
        "crime" to setOf("crime"),
        "fantasy" to setOf("fantasy"),
        "anime" to setOf("anime"),
        "western" to setOf("western", "westerns"),
        "war" to setOf("war"),
        "mystery" to setOf("mystery"),
        "adventure" to setOf("adventure"),
        "reality" to setOf("reality"),
    )

    private val KIND_WORDS = mapOf(
        "live" to SearchKind.LIVE, "channel" to SearchKind.LIVE, "channels" to SearchKind.LIVE,
        "tv" to SearchKind.LIVE,
        "movie" to SearchKind.MOVIE, "movies" to SearchKind.MOVIE, "film" to SearchKind.MOVIE,
        "films" to SearchKind.MOVIE,
        "series" to SearchKind.SERIES, "show" to SearchKind.SERIES, "shows" to SearchKind.SERIES,
        "season" to SearchKind.SERIES, "seasons" to SearchKind.SERIES, "episodes" to SearchKind.SERIES,
    )

    // Longest phrases first so "right now" wins over "now".
    private val TIME_PHRASES: List<Pair<String, TimeIntent>> = listOf(
        "on right now" to TimeIntent.NOW, "right now" to TimeIntent.NOW, "on now" to TimeIntent.NOW,
        "live now" to TimeIntent.NOW, "currently" to TimeIntent.NOW, "now" to TimeIntent.NOW,
        "later tonight" to TimeIntent.TONIGHT, "this evening" to TimeIntent.TONIGHT,
        "tonight" to TimeIntent.TONIGHT,
    )

    private val FILLER_PHRASES = listOf(
        "i want to watch", "i want", "show me", "find me", "looking for", "search for", "play me",
        "can you find",
    )
    private val FILLER_WORDS = setOf(
        "find", "search", "play", "watch", "some", "any", "good", "best", "top", "please",
        "from", "the", "on", "in", "me", "a", "an", "of", "for", "with", "about", "to", "is",
        "what", "whats", "s", "something", "anything",
    )

    private val DECADE = Regex("""^(?:'|19|20)?(\d)0'?s$""")
    private val DECADE_WORDS = mapOf(
        "sixties" to 1960, "seventies" to 1970, "eighties" to 1980, "nineties" to 1990,
    )
    private val YEAR = Regex("""^(19|20)\d{2}$""")

    /**
     * @param scope the tab the search box belongs to (Live TV, Movies or Series), or null for the
     * cross-catalogue search. A scoped search always keeps its own kind: "90s comedy" in Movies is a
     * movie filter, a kind word naming the tab ("movies" in Movies) is filler, and a time ("tonight")
     * only applies to Live TV.
     */
    fun interpret(raw: String, currentYear: Int = 2026, scope: SearchKind? = null): SearchIntent {
        var text = " " + TextSimilarity.normalize(raw.replace("sci-fi", "scifi", ignoreCase = true)) + " "
        if (text.isBlank()) return SearchIntent(raw = raw, keywordQuery = "")
        var signals = 0

        var time: TimeIntent? = null
        var timeSignals = 0
        for ((phrase, intent) in TIME_PHRASES) {
            val needle = " $phrase "
            if (needle in text) {
                time = time ?: intent
                text = text.replace(needle, " ")
                timeSignals++
            }
        }
        // Movies and Series have no guide: "comedy tonight" there is just "comedy", and "tonight"
        // alone is a title search.
        if (time != null && scope != null && scope != SearchKind.LIVE) {
            time = null
            timeSignals = 0
        }
        signals += timeSignals

        for (phrase in FILLER_PHRASES) {
            val needle = " $phrase "
            if (needle in text) {
                text = text.replace(needle, " ")
                signals++
            }
        }

        val genres = LinkedHashSet<String>()
        // Multi-word aliases first ("science fiction", "premier league").
        for ((canonical, aliases) in genreAliases) {
            for (alias in aliases.filter { ' ' in it }) {
                val needle = " ${TextSimilarity.normalize(alias)} "
                if (needle in text) {
                    genres += canonical
                    text = text.replace(needle, " ")
                }
            }
        }

        var kind: SearchKind? = null
        var year: IntRange? = null
        val keywords = ArrayList<String>()
        // Filler words are dropped only when something else marks the query as a sentence:
        // "the office" stays a title search, "the best 90s movies" does not.
        val fillers = ArrayList<String>()
        val pendingYears = ArrayList<Int>()
        for (word in text.split(' ').filter(String::isNotBlank)) {
            val genre = genreAliases.entries.firstOrNull { (_, aliases) -> word in aliases }?.key
            val decade = DECADE.matchEntire(word)
            when {
                genre != null -> genres += genre
                word in KIND_WORDS && scope != null -> {
                    // Inside a tab the kind is fixed; naming it is not a hint on its own.
                    fillers += word
                    keywords += word
                }
                word in KIND_WORDS -> kind = kind ?: KIND_WORDS.getValue(word)
                decade != null -> {
                    val digit = decade.groupValues[1].toInt()
                    val start = if (word.startsWith("20") || (digit <= 2 && !word.startsWith("19"))) 2000 + digit * 10 else 1900 + digit * 10
                    year = start..start + 9
                }
                word in DECADE_WORDS -> DECADE_WORDS.getValue(word).let { year = it..it + 9 }
                YEAR.matches(word) && word.toInt() <= currentYear + 1 -> pendingYears += word.toInt()
                word in FILLER_WORDS -> {
                    fillers += word
                    keywords += word
                }
                else -> keywords += word
            }
        }

        if (genres.isNotEmpty()) signals++
        if (kind != null) signals++
        if (year != null) signals++
        // A lone year is a title ("1917"); next to another hint it is a filter ("movies 2015").
        if (pendingYears.isNotEmpty()) {
            if (signals > 0 && year == null) {
                year = pendingYears.first()..pendingYears.first()
                signals++
            } else {
                keywords.addAll(0, pendingYears.map(Int::toString))
            }
        }
        if (scope != null) {
            kind = scope
        } else {
            // "kids shows tonight": a time only makes sense for the guide.
            if (time != null && kind == SearchKind.SERIES) kind = SearchKind.LIVE
            if (time != null && kind == null) kind = SearchKind.LIVE
        }

        val natural = signals > 0 || time != null
        if (!natural) return SearchIntent(raw = raw, keywordQuery = raw.trim(), kindFilter = scope)
        val fillerSet = fillers.toHashSet()
        return SearchIntent(
            raw = raw,
            keywordQuery = keywords.filterNot { it in fillerSet }.joinToString(" "),
            kindFilter = kind,
            timeIntent = time,
            yearRange = year,
            genreTokens = genres,
            isNaturalLanguage = true,
        )
    }

    /** True when any of [labels] (genres, guide categories, a title) matches [genre]. */
    fun matchesGenre(genre: String, labels: Iterable<String>): Boolean {
        val aliases = genreAliases[genre].orEmpty() + genre
        val normalizedAliases = aliases.map(TextSimilarity::normalize).filter(String::isNotBlank)
        return labels.any { label ->
            val padded = " " + TextSimilarity.normalize(label.replace("sci-fi", "scifi", ignoreCase = true)) + " "
            normalizedAliases.any { alias -> " $alias " in padded || " ${alias.replace(" ", "")} " in padded }
        }
    }
}
