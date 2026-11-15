package com.nova.iptv.data.remote

import com.nova.iptv.BuildConfig
import com.nova.iptv.core.util.ArtworkTitle
import com.nova.iptv.core.util.RecommendedTitle
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.data.player.TrailerIds
import com.nova.iptv.data.player.TrailerSource
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import javax.inject.Inject
import javax.inject.Singleton

/** Per-request limit for the "More like this" TMDB calls (see ArtworkResolver.findTmdbId). */
private const val RECOMMENDATION_TIMEOUT_MS = 12_000L

/** Names the app to Wikimedia, as its API policy asks; no personal contact details. */
private val WIKIPEDIA_USER_AGENT = "VesperPlayer/${BuildConfig.VERSION_NAME} (Android TV media player; studio.vesper.player)"

data class ArtworkHit(
    val posterUrl: String,
    val backdropUrl: String = "",
    val rating: String = "",
    val tmdbId: String = "",
    val source: String,
)

/**
 * Poster lookup chain for titles TMDB does not know — especially Tamil /
 * other Indian-language catalogues.
 *
 * Order is deliberate:
 *  1. TMDB (en + ta, India region) — best metadata when the title exists
 *  2. iTunes India — free, no key, strong Kollywood / Tollywood cover art
 *  3. iTunes US — Hollywood fallback
 *  4. OMDb — optional user key, IMDb posters
 *  5. TVMaze — series only, free
 *  6. Wikipedia (en, then ta) — last-resort page thumbnail
 */
@Singleton
class ArtworkResolver @Inject constructor(
    private val tmdb: TmdbApi,
    private val itunes: ItunesApi,
    private val tvmaze: TvMazeApi,
    private val omdb: OmdbApi,
    private val wikipedia: WikipediaApi,
    private val settings: SettingsRepository,
    private val limiter: ArtworkRateLimiter = ArtworkRateLimiter(),
) {
    suspend fun find(title: String, year: Int?, movie: Boolean): ArtworkHit? {
        // Two query variants are enough: the third is the raw provider title, which almost never
        // finds what the cleaned ones missed but costs a request at every source.
        val queries = ArtworkTitle.variants(title).take(2)
        if (queries.isEmpty()) return null
        val yr = year?.takeIf { it > 0 } ?: ArtworkTitle.yearOf(title)
        val tmdbKey = settings.settings.value.tmdbKey.trim().ifBlank { BuildConfig.TMDB_API_KEY }
        val omdbKey = settings.settings.value.omdbKey.trim()

        if (ArtworkTitle.hasSouthAsianCue(title)) {
            if (tmdbKey.isNotBlank()) {
                tmdbSearch(tmdbKey, queries, yr, movie, languages = listOf("en-US"), region = "IN")?.let { return it }
            }
            itunesSearch(queries, yr, movie, country = "in")?.let { return it }
            itunesSearch(queries, yr, movie, country = "us")?.let { return it }
            if (omdbKey.isNotBlank()) {
                omdbSearch(omdbKey, queries, yr, movie)?.let { return it }
            }
            if (!movie) tvmazeSearch(queries)?.let { return it }
            wikipediaSearch(queries, lang = "en")?.let { return it }
            wikipediaSearch(queries, lang = "ta")?.let { return it }
            return null
        } else {
            val primaryRegion = java.util.Locale.getDefault().country.uppercase().ifBlank { "US" }
            if (tmdbKey.isNotBlank()) {
                tmdbSearch(tmdbKey, queries, yr, movie, languages = listOf("en-US"), region = primaryRegion)?.let { return it }
            }
            itunesSearch(queries, yr, movie, country = "us")?.let { return it }
            if (omdbKey.isNotBlank()) {
                omdbSearch(omdbKey, queries, yr, movie)?.let { return it }
            }
            if (!movie) tvmazeSearch(queries)?.let { return it }
            wikipediaSearch(queries, lang = "en")?.let { return it }
            itunesSearch(queries, yr, movie, country = "in")?.let { return it }
            wikipediaSearch(queries, lang = "ta")?.let { return it }
            return null
        }
    }

    /**
     * In-app trailer candidates. YouTube first (full trailer), then the official
     * iTunes store preview file so WebView error 152-4 can fall through to ExoPlayer.
     */
    suspend fun resolveTrailers(title: String, year: Int?, movie: Boolean, tmdbId: String = ""): List<TrailerSource> {
        val out = LinkedHashSet<TrailerSource>()
        val queries = ArtworkTitle.variants(title)
        val yr = year?.takeIf { it > 0 } ?: ArtworkTitle.yearOf(title)
        tmdbYoutubeKeys(title, yr, movie, tmdbId).forEach { id ->
            TrailerIds.sanitizeVideoId(id)?.let {
                out += TrailerSource(TrailerSource.Kind.YOUTUBE, it, "YouTube")
            }
        }
        itunesPreviewUrl(queries, yr, movie)?.let { url ->
            TrailerIds.sanitizeDirectUrl(url)?.let {
                out += TrailerSource(TrailerSource.Kind.DIRECT, it, "Store preview")
            }
        }
        return out.toList()
    }

    /** YouTube video key for a title, or null when TMDB has no trailer. */
    private val recommendationCache = object : LinkedHashMap<String, List<RecommendedTitle>>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<RecommendedTitle>>?) = size > 64
    }

    /**
     * TMDB's recommendations for a title ("people who liked this also liked"), best first, or
     * null when TMDB has no key, cannot identify the title, or does not answer. The title is
     * looked up by name and year; a stored TMDB id is only used when the search finds nothing,
     * because stored ids come from the looser poster lookup.
     */
    suspend fun recommendations(title: String, year: Int?, movie: Boolean, storedTmdbId: String = ""): List<RecommendedTitle>? {
        val key = settings.settings.value.tmdbKey.trim().ifBlank { BuildConfig.TMDB_API_KEY }
        if (key.isBlank()) return null
        val yr = year?.takeIf { it > 0 } ?: ArtworkTitle.yearOf(title)
        val region = if (ArtworkTitle.hasSouthAsianCue(title)) "IN" else "US"
        val id = findTmdbId(key, ArtworkTitle.variants(title), yr, movie, region)
            ?: storedTmdbId.trim().substringAfterLast('/').takeIf { it.toLongOrNull()?.let { n -> n > 0 } == true }
            ?: return null
        val cacheKey = "${if (movie) "m" else "t"}:$id"
        synchronized(recommendationCache) { recommendationCache[cacheKey] }?.let { return it }
        val titles = withTimeoutOrNull(RECOMMENDATION_TIMEOUT_MS) {
            runCatching {
                val results = if (movie) tmdb.movieRecommendations(id, key).results else tmdb.tvRecommendations(id, key).results
                results.mapNotNull { r ->
                    val name = (r.title ?: r.name).orEmpty()
                    if (name.isBlank()) return@mapNotNull null
                    RecommendedTitle(
                        title = name,
                        originalTitle = (r.originalTitle ?: r.originalName).orEmpty(),
                        year = (r.releaseDate ?: r.firstAirDate)?.take(4)?.toIntOrNull(),
                    )
                }
            }.onFailure { Timber.d(it, "tmdb recommendations miss") }.getOrNull()
        } ?: return null
        synchronized(recommendationCache) { recommendationCache[cacheKey] = titles }
        return titles
    }

    /**
     * TMDB id for a title, for recommendations. Each request may take [RECOMMENDATION_TIMEOUT_MS]
     * rather than the poster lookup's 4 s: right after launch the background poster lookup also
     * talks to TMDB, and OkHttp runs at most 5 requests per host, so a request can wait in the queue.
     * Year-matched first, then any year; the first result is TMDB's best match.
     */
    private suspend fun findTmdbId(key: String, queries: List<String>, year: Int?, movie: Boolean, region: String): String? {
        for (query in queries.take(3)) {
            for (y in listOf(year, null).distinct()) {
                val id = withTimeoutOrNull(RECOMMENDATION_TIMEOUT_MS) {
                    runCatching {
                        val results = if (movie) {
                            tmdb.searchMovies(key, query, y, "en-US", region).results
                        } else {
                            tmdb.searchSeries(key, query, y, "en-US", region).results
                        }
                        results.firstOrNull()?.id?.takeIf { it > 0 }?.toString()
                    }.onFailure { Timber.d(it, "tmdb id miss") }.getOrNull()
                }
                if (id != null) return id
            }
        }
        return null
    }

    suspend fun youtubeTrailerKey(title: String, year: Int?, movie: Boolean, tmdbId: String = ""): String? =
        tmdbYoutubeKeys(title, year, movie, tmdbId).firstOrNull()

    private suspend fun tmdbYoutubeKeys(title: String, year: Int?, movie: Boolean, tmdbId: String): List<String> {
        val key = settings.settings.value.tmdbKey.trim().ifBlank { BuildConfig.TMDB_API_KEY }
        if (key.isBlank()) return emptyList()
        val id = tmdbId.ifBlank {
            tmdbSearch(key, ArtworkTitle.variants(title), year?.takeIf { it > 0 }, movie)?.tmdbId.orEmpty()
        }
        if (id.isBlank()) return emptyList()
        return withTimeoutOrNull(5_000) {
            runCatching {
                val videos = if (movie) tmdb.movieVideos(id, key).results else tmdb.tvVideos(id, key).results
                videos
                    .filter { it.site.equals("YouTube", true) && !it.key.isNullOrBlank() }
                    .sortedWith(
                        compareByDescending<TmdbVideo> { it.type.equals("Trailer", true) }
                            .thenByDescending { it.official == true },
                    )
                    .mapNotNull { TrailerIds.sanitizeVideoId(it.key) }
                    .distinct()
                    .take(3)
            }.onFailure { Timber.d(it, "tmdb trailer miss for %s", title) }.getOrDefault(emptyList())
        }.orEmpty()
    }

    private suspend fun itunesPreviewUrl(queries: List<String>, year: Int?, movie: Boolean): String? {
        val media = if (movie) "movie" else "tvShow"
        val entity = if (movie) "movie" else "tvSeason"
        for (country in listOf("in", "us")) {
            for (query in queries.take(2)) {
                val term = if (year != null) "$query $year" else query
                val url = withTimeoutOrNull(4_000) {
                    runCatching {
                        itunes.search(term, country, media, entity).results
                            .firstNotNullOfOrNull { TrailerIds.sanitizeDirectUrl(it.previewUrl) }
                    }.onFailure { Timber.d(it, "itunes preview miss for %s", term) }.getOrNull()
                }
                if (!url.isNullOrBlank()) return url
            }
        }
        return null
    }

    private suspend fun tmdbSearch(
        key: String,
        queries: List<String>,
        year: Int?,
        movie: Boolean,
        languages: List<String> = listOf("en-US", "ta-IN"),
        region: String = "IN",
    ): ArtworkHit? {
        for (query in queries.take(3)) {
            for (language in languages) {
                val hit = tmdbOnce(key, query, year, movie, language, region)
                    ?: if (year != null) tmdbOnce(key, query, null, movie, language, region) else null
                if (hit != null) return hit
            }
        }
        return null
    }

    private suspend fun tmdbOnce(
        key: String,
        query: String,
        year: Int?,
        movie: Boolean,
        language: String,
        region: String = "IN",
    ): ArtworkHit? = withTimeoutOrNull(4_000) {
        runCatching {
            val results = limiter.call(ArtworkSource.TMDB) {
                if (movie) {
                    tmdb.searchMovies(key, query, year, language, region).results
                } else {
                    tmdb.searchSeries(key, query, year, language, region).results
                }
            } ?: return@runCatching null
            val result = results.firstOrNull { !it.posterPath.isNullOrBlank() } ?: return@runCatching null
            ArtworkHit(
                // Cards are about 280 px wide on a 1080p TV: w342 is enough and loads faster than w500.
                posterUrl = "https://image.tmdb.org/t/p/w342${result.posterPath}",
                backdropUrl = result.backdropPath?.let { "https://image.tmdb.org/t/p/w1280$it" }.orEmpty(),
                rating = result.voteAverage?.takeIf { it > 0.0 }
                    ?.let { String.format(java.util.Locale.US, "%.1f", it) }
                    .orEmpty(),
                tmdbId = result.id.toString(),
                source = "tmdb",
            )
        }.onFailure { Timber.d(it, "tmdb artwork miss for %s", query) }.getOrNull()
    }

    private suspend fun itunesSearch(
        queries: List<String>,
        year: Int?,
        movie: Boolean,
        country: String,
    ): ArtworkHit? {
        val media = if (movie) "movie" else "tvShow"
        val entity = if (movie) "movie" else "tvSeason"
        for (query in queries.take(1)) {
            val term = if (year != null) "$query $year" else query
            val hit = withTimeoutOrNull(4_000) {
                runCatching {
                    val results = limiter.call(ArtworkSource.ITUNES) { itunes.search(term, country, media, entity).results }
                        ?: return@runCatching null
                    val art = results.asSequence()
                        .mapNotNull { it.hiResArtwork() }
                        .firstOrNull()
                        ?: return@runCatching null
                    ArtworkHit(posterUrl = art, source = "itunes:$country")
                }.onFailure { Timber.d(it, "itunes artwork miss for %s", term) }.getOrNull()
            }
            if (hit != null) return hit
        }
        return null
    }

    private suspend fun omdbSearch(
        key: String,
        queries: List<String>,
        year: Int?,
        movie: Boolean,
    ): ArtworkHit? {
        val type = if (movie) "movie" else "series"
        for (query in queries.take(1)) {
            val hit = withTimeoutOrNull(4_000) {
                runCatching {
                    val result = limiter.call(ArtworkSource.OMDB) { omdb.byTitle(key, query, year, type) }
                        ?: return@runCatching null
                    if (!result.isHit) return@runCatching null
                    ArtworkHit(
                        posterUrl = result.poster.orEmpty(),
                        rating = result.imdbRating?.takeIf { it != "N/A" }.orEmpty(),
                        source = "omdb",
                    )
                }.onFailure { Timber.d(it, "omdb artwork miss for %s", query) }.getOrNull()
            }
            if (hit != null) return hit
        }
        return null
    }

    private suspend fun tvmazeSearch(queries: List<String>): ArtworkHit? {
        for (query in queries.take(1)) {
            val hit = withTimeoutOrNull(4_000) {
                runCatching {
                    val show = limiter.call(ArtworkSource.TVMAZE) { tvmaze.searchShows(query) }
                        ?.firstOrNull()?.show ?: return@runCatching null
                    val art = show.image?.original.orEmpty().ifBlank { show.image?.medium.orEmpty() }
                    if (art.isBlank()) return@runCatching null
                    ArtworkHit(
                        posterUrl = art,
                        rating = show.rating?.average?.takeIf { it > 0.0 }
                            ?.let { String.format(java.util.Locale.US, "%.1f", it) }
                            .orEmpty(),
                        source = "tvmaze",
                    )
                }.onFailure { Timber.d(it, "tvmaze artwork miss for %s", query) }.getOrNull()
            }
            if (hit != null) return hit
        }
        return null
    }

    private suspend fun wikipediaSearch(queries: List<String>, lang: String): ArtworkHit? {
        for (query in queries.take(1)) {
            val encoded = URLEncoder.encode(query.replace(' ', '_'), StandardCharsets.UTF_8.name())
            val url = "https://$lang.wikipedia.org/api/rest_v1/page/summary/$encoded"
            val hit = withTimeoutOrNull(4_000) {
                runCatching {
                    val page = limiter.call(ArtworkSource.WIKIPEDIA) { wikipedia.summary(url, WIKIPEDIA_USER_AGENT) }
                        ?: return@runCatching null
                    val art = page.originalimage?.source.orEmpty().ifBlank { page.thumbnail?.source.orEmpty() }
                    if (art.isBlank()) return@runCatching null
                    ArtworkHit(posterUrl = art, source = "wikipedia:$lang")
                }.onFailure { Timber.d(it, "wiki artwork miss for %s", query) }.getOrNull()
            }
            if (hit != null) return hit
        }
        return null
    }
}

private fun ItunesResult.hiResArtwork(): String? {
    val raw = artworkUrl100.orEmpty().ifBlank { artworkUrl60.orEmpty() }
    if (raw.isBlank()) return null
    return raw
        .replace("100x100bb", "600x600bb")
        .replace("60x60bb", "600x600bb")
        .replace("100x100", "600x600")
}
