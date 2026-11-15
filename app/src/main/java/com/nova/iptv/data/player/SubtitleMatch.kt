package com.nova.iptv.data.player

import com.nova.iptv.core.util.ArtworkTitle
import com.nova.iptv.data.remote.OsSubtitle
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

/** What is playing. Taken from the playlist item, never guessed from missing fields. */
enum class SubtitleMediaType { MOVIE, EPISODE }

/**
 * One online-subtitle lookup.
 *
 * For [SubtitleMediaType.EPISODE], [title], [year] and [tmdbId] describe the parent series.
 * [tmdbId] is a hint only: playlist TMDB ids come from the loose poster lookup and can name a
 * different film, so identity is always confirmed against the subtitle's own title/year.
 */
data class SubtitleRequest(
    val type: SubtitleMediaType,
    val title: String,
    val year: Int?,
    val tmdbId: Int?,
    val language: String,
    val season: Int? = null,
    val episode: Int? = null,
) {
    /** Error code when this request cannot be searched safely, or null when it can. */
    fun problem(): String? = when {
        SubtitleTitles.normalize(title).isBlank() -> MISSING_TITLE
        type == SubtitleMediaType.EPISODE && ((season ?: 0) <= 0 || (episode ?: 0) <= 0) -> MISSING_EPISODE_METADATA
        else -> null
    }

    companion object {
        const val MISSING_TITLE = "missing_title"
        const val MISSING_EPISODE_METADATA = "missing_episode_metadata"

        /** Parses a stored TMDB id ("", "0", "00123", "tv/123" -> 123); null when unusable. */
        fun parseTmdbId(raw: String?): Int? =
            raw?.trim()?.substringAfterLast('/')?.trimStart('0')?.toIntOrNull()?.takeIf { it > 0 }
    }
}

enum class MatchConfidence {
    /** Exact identity: eligible for automatic application. */
    HIGH,

    /** Probably right but not proven: shown for the user to choose, never auto-applied. */
    MEDIUM,

    /** Wrong or conflicting identity: hidden. */
    LOW,
}

/** One search result with the identity fields OpenSubtitles reports in `feature_details`. */
data class SubtitleCandidate(
    val fileId: Int,
    val fileName: String,
    val language: String,
    val release: String,
    val downloads: Int,
    val featureType: String,
    val title: String,
    val year: Int?,
    val tmdbId: Int?,
    val imdbId: Int?,
    val parentTitle: String,
    val parentTmdbId: Int?,
    val parentImdbId: Int?,
    val season: Int?,
    val episode: Int?,
    val fromTrusted: Boolean,
    val foreignPartsOnly: Boolean,
    val machineTranslated: Boolean,
    val aiTranslated: Boolean,
    val votes: Int,
    val ratings: Double,
) {
    companion object {
        /** Null when the result has no downloadable file. */
        fun from(item: OsSubtitle): SubtitleCandidate? {
            val attrs = item.attributes ?: return null
            val file = attrs.files.firstOrNull { (it.fileId ?: 0) > 0 } ?: return null
            val feature = attrs.featureDetails
            return SubtitleCandidate(
                fileId = file.fileId!!,
                fileName = file.fileName.orEmpty(),
                language = attrs.language.orEmpty(),
                release = attrs.release.orEmpty(),
                downloads = attrs.downloadCount ?: 0,
                featureType = feature?.featureType.asText(),
                title = feature?.title.asText(),
                year = feature?.year.asInt()?.takeIf { it > 1800 },
                tmdbId = feature?.tmdbId.asInt()?.takeIf { it > 0 },
                imdbId = feature?.imdbId.asInt()?.takeIf { it > 0 },
                parentTitle = feature?.parentTitle.asText(),
                parentTmdbId = feature?.parentTmdbId.asInt()?.takeIf { it > 0 },
                parentImdbId = feature?.parentImdbId.asInt()?.takeIf { it > 0 },
                season = feature?.seasonNumber.asInt()?.takeIf { it >= 0 },
                episode = feature?.episodeNumber.asInt()?.takeIf { it >= 0 },
                fromTrusted = attrs.fromTrusted == true,
                foreignPartsOnly = attrs.foreignPartsOnly.asBool(),
                machineTranslated = attrs.machineTranslated == true,
                aiTranslated = attrs.aiTranslated.asBool(),
                votes = attrs.votes.asInt() ?: 0,
                ratings = attrs.ratings.asDouble() ?: 0.0,
            )
        }
    }
}

data class RatedSubtitle(val candidate: SubtitleCandidate, val confidence: MatchConfidence)

/**
 * Decides whether a subtitle belongs to the movie or episode being played.
 *
 * Identity comes first: a wrong title, a different year (remake), a different season/episode, the
 * wrong media type or language rejects a result outright, however popular it is. Download count
 * only orders results that are already correct. Only [MatchConfidence.HIGH] is auto-applied.
 */
object SubtitleMatchPolicy {

    fun rate(request: SubtitleRequest, candidates: List<SubtitleCandidate>): List<RatedSubtitle> {
        val first = candidates.distinctBy { it.fileId }.map { RatedSubtitle(it, rateOne(request, it)) }
        // A title/year match is only proof when every plausible result describes the same title.
        // Two different films (or series) behind the same name: let the user choose.
        val identities = first.filter { it.confidence != MatchConfidence.LOW }
            .map { identityKey(request.type, it.candidate) }
            .toSet()
        val ambiguous = identities.size > 1
        return first.map { rated ->
            if (ambiguous && rated.confidence == MatchConfidence.HIGH && !idConfirmed(request, rated.candidate)) {
                rated.copy(confidence = MatchConfidence.MEDIUM)
            } else {
                rated
            }
        }.sortedWith(ORDER)
    }

    /** The best automatically applicable result, or null when no result is an exact match. */
    fun autoPick(rated: List<RatedSubtitle>): RatedSubtitle? =
        rated.sortedWith(ORDER).firstOrNull { it.confidence == MatchConfidence.HIGH }

    /** Results worth showing to the user, best first; rejected ones are hidden. */
    fun manualList(rated: List<RatedSubtitle>, limit: Int = 8): List<RatedSubtitle> =
        rated.filter { it.confidence != MatchConfidence.LOW }.sortedWith(ORDER).take(limit)

    /** Keeps the better rating of a result found by more than one search. */
    fun merge(vararg lists: List<RatedSubtitle>): List<RatedSubtitle> =
        lists.flatMap { it }
            .groupBy { it.candidate.fileId }
            .map { (_, same) -> same.minBy { it.confidence.ordinal } }
            .sortedWith(ORDER)

    private fun rateOne(request: SubtitleRequest, c: SubtitleCandidate): MatchConfidence {
        if (c.machineTranslated || c.aiTranslated) return MatchConfidence.LOW
        if (!sameLanguage(request.language, c.language)) return MatchConfidence.LOW
        val confidence = when (request.type) {
            SubtitleMediaType.MOVIE -> rateMovie(request, c)
            SubtitleMediaType.EPISODE -> rateEpisode(request, c)
        }
        // "Foreign parts only" subtitles translate a few lines, which looks like a subtitle that
        // failed to load. Offer them, never auto-apply them.
        return if (c.foreignPartsOnly && confidence == MatchConfidence.HIGH) MatchConfidence.MEDIUM else confidence
    }

    private fun rateMovie(request: SubtitleRequest, c: SubtitleCandidate): MatchConfidence {
        if (isType(c, "episode") || isType(c, "tvshow")) return MatchConfidence.LOW
        if (request.year != null && c.year != null && abs(c.year - request.year) > 1) return MatchConfidence.LOW
        val titleOk = SubtitleTitles.matches(request.title, c.title)
        // OpenSubtitles often carries a longer official title ("John Wick: Chapter 4 - Hagakure")
        // than the playlist ("John Wick: Chapter 4"). Same year: probably the film, never proof.
        val sameYear = request.year != null && c.year == request.year
        val extendedOk = !titleOk && SubtitleTitles.matchesExtended(request.title, c.title)
        val idMatch = request.tmdbId != null && c.tmdbId == request.tmdbId
        return when {
            titleOk && idMatch -> MatchConfidence.HIGH
            titleOk && sameYear -> MatchConfidence.HIGH
            titleOk -> MatchConfidence.MEDIUM
            extendedOk && idMatch -> MatchConfidence.HIGH
            extendedOk && sameYear -> MatchConfidence.MEDIUM
            // The provider's title can be a local-language name for the same film; the id says so,
            // but stored ids are unreliable, so the user decides.
            idMatch -> MatchConfidence.MEDIUM
            else -> MatchConfidence.LOW
        }
    }

    private fun rateEpisode(request: SubtitleRequest, c: SubtitleCandidate): MatchConfidence {
        if (isType(c, "movie")) return MatchConfidence.LOW
        if (c.season != request.season || c.episode != request.episode) return MatchConfidence.LOW
        val titleOk = SubtitleTitles.matches(request.title, c.parentTitle)
        val idMatch = request.tmdbId != null && c.parentTmdbId == request.tmdbId
        return when {
            titleOk -> MatchConfidence.HIGH
            idMatch -> MatchConfidence.MEDIUM
            else -> MatchConfidence.LOW
        }
    }

    private fun idConfirmed(request: SubtitleRequest, c: SubtitleCandidate): Boolean = when (request.type) {
        SubtitleMediaType.MOVIE -> request.tmdbId != null && c.tmdbId == request.tmdbId
        SubtitleMediaType.EPISODE -> request.tmdbId != null && c.parentTmdbId == request.tmdbId
    }

    private fun identityKey(type: SubtitleMediaType, c: SubtitleCandidate): String = when (type) {
        SubtitleMediaType.MOVIE -> c.tmdbId?.let { "tmdb:$it" }
            ?: c.imdbId?.let { "imdb:$it" }
            ?: "title:${SubtitleTitles.normalize(c.title)}:${c.year ?: ""}"
        SubtitleMediaType.EPISODE -> c.parentTmdbId?.let { "tmdb:$it" }
            ?: c.parentImdbId?.let { "imdb:$it" }
            ?: "title:${SubtitleTitles.normalize(c.parentTitle)}"
    }

    private fun isType(c: SubtitleCandidate, type: String): Boolean = c.featureType.equals(type, ignoreCase = true)

    /** "pt" accepts "pt-BR" and "pt-PT"; an unlabelled result is trusted to the search filter. */
    private fun sameLanguage(wanted: String, actual: String): Boolean {
        if (actual.isBlank()) return true
        return wanted.substringBefore('-').equals(actual.substringBefore('-'), ignoreCase = true)
    }

    private val ORDER = compareBy<RatedSubtitle> { it.confidence.ordinal }
        .thenByDescending { it.candidate.fromTrusted }
        .thenByDescending { it.candidate.votes > 0 && it.candidate.ratings >= 6.0 }
        .thenByDescending { it.candidate.downloads }
        .thenBy { it.candidate.fileId }
}

/** Title normalisation shared by matching and the search query. */
object SubtitleTitles {
    // Upper-case provider codes in front of titles: "TM: Leo", "EN | Dune", "4K: Heat". Case
    // sensitive so real titles such as "Jaws: The Revenge" keep their first word.
    private val providerPrefix = Regex("""^\s*[A-Z0-9]{2,4}\s*[:|]\s*""")
    private val diacritics = Regex("""\p{Mn}+""")
    private val nonAlnum = Regex("""[^\p{L}\p{Nd}]+""")

    /** Query text for OpenSubtitles: no prefixes, quality/language tags or years. */
    fun searchQuery(raw: String): String {
        val noPrefix = providerPrefix.replace(raw, "")
        return ArtworkTitle.withoutLanguage(noPrefix).ifBlank { ArtworkTitle.clean(noPrefix) }.trim()
    }

    fun normalize(raw: String): String {
        val text = searchQuery(raw).replace("&", " and ").replace("'", "").replace("’", "")
        val ascii = diacritics.replace(Normalizer.normalize(text, Normalizer.Form.NFD), "")
        return nonAlnum.replace(ascii.lowercase(Locale.ROOT), " ").trim()
    }

    fun matches(playlistTitle: String, subtitleTitle: String): Boolean {
        val wanted = normalize(playlistTitle)
        val actual = normalize(subtitleTitle)
        return wanted.isNotBlank() && wanted == actual
    }

    // A subtitle after the main title: "Name - Subtitle", "Name – Subtitle", "Name: Subtitle".
    private val subtitleSeparator = Regex("""\s+[-–—]\s+|:\s+""")

    /**
     * One title is the other plus a trailing subtitle ("John Wick: Chapter 4" and
     * "John Wick: Chapter 4 - Hagakure"). Only whole segments after a separator may be dropped,
     * so "Alien" never matches "Aliens". Weaker than [matches]: "Alien" does match
     * "Alien: Covenant", which is why callers also require the same year.
     */
    fun matchesExtended(playlistTitle: String, subtitleTitle: String): Boolean {
        val wanted = normalize(playlistTitle)
        val actual = normalize(subtitleTitle)
        if (wanted.isBlank() || actual.isBlank() || wanted == actual) return false
        return wanted in stems(subtitleTitle) || actual in stems(playlistTitle)
    }

    /**
     * Normalized forms of [title] with one or more trailing subtitle segments removed. Works on
     * the raw title: [searchQuery] turns "-" into a space, which would hide the separator.
     */
    private fun stems(title: String): Set<String> =
        subtitleSeparator.findAll(title)
            .map { normalize(title.substring(0, it.range.first)) }
            .filter { it.isNotBlank() }
            .toSet()
}

private fun Any?.asText(): String = when (this) {
    null -> ""
    is String -> this
    else -> toString()
}

private fun Any?.asInt(): Int? = when (this) {
    is Number -> toInt()
    is String -> trim().removePrefix("tt").trimStart('0').toIntOrNull()
    else -> null
}

private fun Any?.asDouble(): Double? = when (this) {
    is Number -> toDouble()
    is String -> trim().toDoubleOrNull()
    else -> null
}

private fun Any?.asBool(): Boolean = when (this) {
    is Boolean -> this
    is Number -> toInt() != 0
    is String -> equals("true", ignoreCase = true) || this == "1"
    else -> false
}
