package com.nova.iptv.ui.home

import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nova.iptv.BuildConfig
import com.nova.iptv.core.util.ArtworkTitle
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.data.playlist.PlaylistRepository
import com.nova.iptv.data.remote.TmdbApi
import com.nova.iptv.data.remote.TmdbTrendingResponse
import com.nova.iptv.data.remote.TmdbTrendingResult
import com.nova.iptv.domain.model.RecommendationCollection
import com.nova.iptv.domain.model.RecommendationGenres
import com.nova.iptv.domain.model.RecommendationSection
import com.nova.iptv.domain.model.RecommendationSource
import com.nova.iptv.domain.model.RecommendationVod
import com.nova.iptv.domain.model.Episode
import com.nova.iptv.domain.model.VodItem
import com.nova.iptv.domain.model.VodKind
import com.nova.iptv.domain.model.WatchHistory
import com.nova.iptv.domain.model.WatchKind
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlin.math.abs

private const val RECOMMENDATIONS_TAG = "RecommendationsVM"
private const val RECOMMENDATION_CATALOG_LIMIT = 240
private const val RECOMMENDATION_LOAD_TIMEOUT_MS = 20_000L
private const val ONLINE_CATALOG_CACHE_MS = 15 * 60_000L

@Immutable
data class RecommendationsUiState(
    val sections: List<RecommendationSection> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null,
)

private data class ResolvedVodHistory(
    val history: WatchHistory,
    val vod: VodItem,
    val episode: Episode? = null,
)

private data class OnlineTrend(
    val id: Long,
    val kind: VodKind,
    val title: String,
    val year: Int,
    val voteAverage: Double,
    val popularity: Double,
    val genreIds: Set<Int>,
    val overview: String,
    val posterPath: String? = null,
    val backdropPath: String? = null,
)

private data class ShelfSpec(
    val collection: RecommendationCollection,
    val movieGenreId: Int? = null,
    val tvGenreId: Int? = null,
)

private data class ProviderIndex(
    val byTmdbId: Map<Pair<VodKind, String>, List<VodItem>>,
    val byTitle: Map<Pair<VodKind, String>, List<VodItem>>,
)

private data class RecommendationSnapshot(
    val providerVod: List<VodItem>,
    val onlineCatalog: Map<RecommendationCollection, List<OnlineTrend>>,
)

/**
 * The For You catalog deliberately has ten generic shelves for each media
 * type.  The shelves are shared by the Movies and Series tabs, while each
 * section carries its media kind so the UI can filter without another query.
 */
private val GENERIC_SHELVES = listOf(
    ShelfSpec(RecommendationCollection.TRENDING),
    ShelfSpec(RecommendationCollection.TOP_10),
    ShelfSpec(RecommendationCollection.POPULAR),
    ShelfSpec(RecommendationCollection.NOW_PLAYING),
    ShelfSpec(RecommendationCollection.ACTION, movieGenreId = 28, tvGenreId = 10759),
    ShelfSpec(RecommendationCollection.COMEDY, movieGenreId = 35, tvGenreId = 35),
    ShelfSpec(RecommendationCollection.DRAMA, movieGenreId = 18, tvGenreId = 18),
    ShelfSpec(RecommendationCollection.THRILLER, movieGenreId = 53, tvGenreId = 9648),
    ShelfSpec(RecommendationCollection.SCI_FI, movieGenreId = 878, tvGenreId = 10765),
    ShelfSpec(RecommendationCollection.HORROR, movieGenreId = 27, tvGenreId = 9648),
)

@HiltViewModel
class RecommendationsViewModel @Inject constructor(
    private val playlists: PlaylistRepository,
    private val settings: SettingsRepository,
    private val tmdb: TmdbApi,
) : ViewModel() {

    private val _state = MutableStateFlow(RecommendationsUiState())
    val state: StateFlow<RecommendationsUiState> = _state

    private var refreshJob: Job? = null
    private var runningPlaylistId: String? = null
    private var loadedPlaylistId: String? = null
    private var onlineCacheKey = ""
    private var onlineCacheAt = 0L
    private var onlineCache: Map<RecommendationCollection, List<OnlineTrend>> = emptyMap()
    private val titleKeyCache = ConcurrentHashMap<String, String>()

    private fun debug(message: String) {
        if (BuildConfig.DEBUG) Log.d(RECOMMENDATIONS_TAG, message)
    }

    fun refresh(activePlaylistId: String? = null) {
        val requestedPlaylistId = activePlaylistId?.trim().orEmpty().ifBlank { null }
        debug("refresh requested playlist=${requestedPlaylistId ?: "<fallback>"}")
        // Home can deliver the same refresh request more than once while it
        // restores settings and playlist rows. Do not cancel an equivalent
        // in-flight load or the pane can remain stuck on its first spinner.
        if (refreshJob?.isActive == true && requestedPlaylistId == runningPlaylistId) return
        refreshJob?.cancel()
        runningPlaylistId = requestedPlaylistId
        val playlistChanged = requestedPlaylistId != null && requestedPlaylistId != loadedPlaylistId
        refreshJob = viewModelScope.launch {
            debug("refresh started playlist=${requestedPlaylistId ?: "<fallback>"} changed=$playlistChanged")
            _state.value = _state.value.copy(
                sections = if (playlistChanged) emptyList() else _state.value.sections,
                isLoading = true,
                error = null,
            )
            try {
                val sections = withTimeoutOrNull(RECOMMENDATION_LOAD_TIMEOUT_MS) {
                    withContext(Dispatchers.IO) {
                        generateRecommendations(activePlaylistId) { fallback ->
                            // Publish the quick local shelves before the complete
                            // availability index or TMDB calls finish. A slow
                            // provider must never turn a usable For You pane into
                            // the timeout error screen.
                            if (fallback.isNotEmpty()) {
                                _state.value = RecommendationsUiState(
                                    sections = fallback,
                                    isLoading = true,
                                )
                            }
                        }
                    }
                }
                if (sections == null) {
                    debug("refresh timed out playlist=${requestedPlaylistId ?: "<fallback>"}")
                    if (_state.value.sections.isNotEmpty()) {
                        _state.value = _state.value.copy(isLoading = false, error = null)
                    } else {
                        _state.value = RecommendationsUiState(
                            isLoading = false,
                            error = "This catalog is taking too long to load. Try again.",
                        )
                    }
                } else {
                    loadedPlaylistId = requestedPlaylistId ?: loadedPlaylistId
                    debug(
                        "refresh completed playlist=${requestedPlaylistId ?: "<fallback>"} " +
                            "sections=${sections.size} items=${sections.sumOf { it.items.size }}",
                    )
                    _state.value = RecommendationsUiState(sections = sections, isLoading = false)
                }
            } catch (cancelled: CancellationException) {
                debug("refresh cancelled playlist=${requestedPlaylistId ?: "<fallback>"}")
                throw cancelled
            } catch (error: Exception) {
                Log.e(RECOMMENDATIONS_TAG, "refresh failed", error)
                _state.value = RecommendationsUiState(
                    isLoading = false,
                    error = "Recommendations are temporarily unavailable.",
                )
            } finally {
                if (runningPlaylistId == requestedPlaylistId) runningPlaylistId = null
            }
        }
    }

    private suspend fun generateRecommendations(
        activePlaylistId: String?,
        onFallbackReady: (List<RecommendationSection>) -> Unit,
    ): List<RecommendationSection> {
        // HomeViewModel passes the playlist it is actually rendering. Settings
        // and the first playlist remain fallbacks for first-run callers.
        val saved = settings.settings.value
        val requestedPlaylistId = activePlaylistId?.trim().orEmpty()
        val playlistId = requestedPlaylistId
            .ifBlank { saved.lastPlaylistId.trim() }
            .ifBlank { playlists.playlists().first().firstOrNull()?.id.orEmpty() }
        if (playlistId.isBlank()) {
            debug("no active playlist; returning empty recommendations")
            return emptyList()
        }
        debug("loading playlist=$playlistId")

        val history = playlists.historyForPlaylist(playlistId, 200)
        val vodHistory = history.filter { it.kind == WatchKind.MOVIE || it.kind == WatchKind.SERIES }
        val historyEpisodeIds = vodHistory
            .asSequence()
            .filter { it.kind == WatchKind.SERIES }
            .map { it.refId }
            .distinct()
            .toList()
        val historyEpisodes = playlists.episodesByIds(playlistId, historyEpisodeIds)
        val historyVodIds = buildSet {
            vodHistory.forEach { add(it.refId) }
            historyEpisodes.forEach { add(it.seriesId) }
        }.toList()
        debug("history loaded playlist=$playlistId rows=${history.size} episodeRefs=${historyEpisodes.size}")

        // Start the complete provider snapshot in parallel, but do not make
        // the first render wait for it. The quick snapshot provides immediate
        // provider-only fallback shelves; the complete snapshot later makes
        // every TMDB availability dot accurate, including titles beyond page 1.
        val snapshot = coroutineScope {
            val quickMovies = async {
                playlists.snapshotVodLimited(playlistId, VodKind.MOVIE.name, RECOMMENDATION_CATALOG_LIMIT)
            }
            val quickSeries = async {
                playlists.snapshotVodLimited(playlistId, VodKind.SERIES.name, RECOMMENDATION_CATALOG_LIMIT)
            }
            // Keep the first two queries uncontended. The complete provider
            // index starts only after the quick fallback has been published.
            val watchedVod = async { playlists.snapshotVodByIds(playlistId, historyVodIds) }
            val online = async {
                loadOnlineCatalog(saved.tmdbKey.trim().ifBlank { BuildConfig.TMDB_API_KEY })
            }

            fun playableCatalog(items: List<VodItem>): List<VodItem> = items
                .filter {
                    // Series are playable through their episode route; movies
                    // and M3U rows need a direct stream URL.
                    it.kind == VodKind.SERIES || it.streamUrl.isNotBlank()
                }
                .distinctBy { it.id }

            val watchedCatalog = watchedVod.await()
            val quickCatalog = playableCatalog(quickMovies.await() + quickSeries.await() + watchedCatalog)
            val quickFallback = buildSectionsForCatalog(
                quickCatalog,
                historyEpisodes,
                vodHistory,
                emptyMap(),
            )
            onFallbackReady(quickFallback)
            debug("quick fallback assembled playlist=$playlistId vod=${quickCatalog.size} sections=${quickFallback.size}")

            val completeMovies = async {
                playlists.snapshotVod(playlistId, VodKind.MOVIE.name)
            }
            val completeSeries = async {
                playlists.snapshotVod(playlistId, VodKind.SERIES.name)
            }

            // If TMDB wins the race before the full provider snapshot, publish
            // the online cards immediately. The final pass below corrects any
            // provisional red dots using the complete active-provider index.
            val onlineCatalog = online.await()
            if (onlineCatalog.isNotEmpty()) {
                val onlineQuick = buildSectionsForCatalog(
                    quickCatalog,
                    historyEpisodes,
                    vodHistory,
                    onlineCatalog,
                )
                onFallbackReady(onlineQuick)
            }

            val completeCatalog = playableCatalog(
                completeMovies.await() + completeSeries.await() + watchedCatalog,
            )
            RecommendationSnapshot(completeCatalog, onlineCatalog)
        }
        debug(
            "snapshots loaded playlist=$playlistId vod=${snapshot.providerVod.size} " +
                "onlineShelves=${snapshot.onlineCatalog.size}",
        )
        val sections = buildSectionsForCatalog(
            snapshot.providerVod,
            historyEpisodes,
            vodHistory,
            snapshot.onlineCatalog,
        )
        debug("movie/series shelves assembled playlist=$playlistId count=${sections.size}")
        return sections
    }

    private fun buildSectionsForCatalog(
        providerVod: List<VodItem>,
        historyEpisodes: List<Episode>,
        vodHistory: List<WatchHistory>,
        onlineCatalog: Map<RecommendationCollection, List<OnlineTrend>>,
    ): List<RecommendationSection> {
        val providerIndex = providerIndex(providerVod)
        val vodById = providerVod.associateBy { it.id }
        val episodeById = historyEpisodes.associateBy { it.id }
        val resolvedVodHistory = resolveVodHistory(vodHistory, vodById, episodeById)
        val watchedIds = resolvedVodHistory.mapTo(mutableSetOf()) { it.vod.id }

        val sections = mutableListOf<RecommendationSection>()
        buildContinueWatching(resolvedVodHistory).takeIf { it.isNotEmpty() }?.let { items ->
            sections += RecommendationSection(
                title = "Continue Watching",
                subtitle = "Pick up where you left off",
                items = items,
                collection = RecommendationCollection.CONTINUE,
            )
        }

        // TMDB rows become real recommendation cards even when there is no
        // provider match. A provider match only changes the card's availability
        // flag and makes the existing provider detail/playback route safe.
        VodKind.values().forEach { kind ->
            sections += buildGenericSections(kind, providerVod, providerIndex, onlineCatalog, watchedIds)
        }
        return sections
    }

    private fun resolveVodHistory(
        history: List<WatchHistory>,
        vodById: Map<String, VodItem>,
        episodesById: Map<String, Episode>,
    ): List<ResolvedVodHistory> {
        val resolved = mutableListOf<ResolvedVodHistory>()
        for (watched in history) {
            val direct = vodById[watched.refId]
            if (direct != null) {
                resolved += ResolvedVodHistory(watched, direct)
                continue
            }
            if (watched.kind != WatchKind.SERIES) continue
            val episode = episodesById[watched.refId]
            val series = episode?.let { vodById[it.seriesId] }
            if (series != null) resolved += ResolvedVodHistory(watched, series, episode)
        }
        return resolved
    }

    private fun buildContinueWatching(history: List<ResolvedVodHistory>): List<RecommendationVod> =
        history
            .filter { it.history.isContinueCandidate() }
            .distinctBy { it.vod.id }
            .take(10)
            .map { resolved ->
                val episode = resolved.episode
                val episodeLabel = episode?.let { "S${it.season}:E${it.episode} · " }.orEmpty()
                RecommendationVod(
                    vodItem = resolved.vod,
                    reason = "$episodeLabel" + "Resume at ${resolved.history.positionMs / 60000} min",
                    source = RecommendationSource.CONTINUE_WATCHING,
                    progress = resolved.history.fraction,
                    availableOnProvider = true,
                )
            }

    private fun buildGenericSections(
        kind: VodKind,
        providerVod: List<VodItem>,
        providerIndex: ProviderIndex,
        onlineCatalog: Map<RecommendationCollection, List<OnlineTrend>>,
        watchedIds: Set<String>,
    ): List<RecommendationSection> = GENERIC_SHELVES.mapNotNull { spec ->
        val online = onlineCatalog[spec.collection]
            .orEmpty()
            .filter { it.kind == kind }
        val items = if (online.isNotEmpty()) {
            online
                .map { trend -> trend.toRecommendationVod(spec, providerIndex) }
                .distinctBy { it.vodItem.id }
                .take(20)
        } else {
            buildProviderFallback(spec, kind, providerVod, watchedIds)
        }
        if (items.isEmpty()) return@mapNotNull null

        RecommendationSection(
            title = shelfTitle(spec.collection, kind),
            subtitle = if (online.isNotEmpty()) {
                "TMDB catalog · green dots are on your provider"
            } else {
                "Provider catalog fallback · green dots are playable"
            },
            items = items,
            kind = kind,
            collection = spec.collection,
        )
    }

    private fun buildProviderFallback(
        spec: ShelfSpec,
        kind: VodKind,
        providerVod: List<VodItem>,
        watchedIds: Set<String>,
    ): List<RecommendationVod> {
        val kindItems = providerVod.filter { it.kind == kind }
        val genreItems = if (spec.collection.isGenreCollection()) {
            kindItems.filter { it.matchesProviderGenre(spec.collection) }
        } else {
            kindItems
        }
        // IPTV playlists often omit genre metadata. Keep all ten tabs useful
        // offline by using the local ranked catalog when a genre-specific match
        // is unavailable; TMDB remains the authoritative source whenever it is
        // reachable, so this fallback is never confused with online metadata.
        val categoryItems = genreItems.ifEmpty { kindItems }
        if (categoryItems.isEmpty()) return emptyList()
        val unwatched = categoryItems.filterNot { it.id in watchedIds }
        val pool = if (unwatched.isNotEmpty()) unwatched else categoryItems
        val limit = if (spec.collection == RecommendationCollection.TOP_10) 10 else 20
        return pool
            .sortedWith(providerRanking())
            .take(limit)
            .map { vod ->
                RecommendationVod(
                    vodItem = vod,
                    reason = "From your provider",
                    source = RecommendationSource.PROVIDER_CATALOG,
                    availableOnProvider = true,
                )
            }
    }

    private fun OnlineTrend.toRecommendationVod(
        spec: ShelfSpec,
        providerIndex: ProviderIndex,
    ): RecommendationVod {
        val provider = findProviderMatch(this, providerIndex)
        val item = provider?.let { enrichProvider(it, this) } ?: externalVod(this)
        val source = if (spec.collection.isGenreCollection()) {
            RecommendationSource.TMDB_GENRE
        } else {
            RecommendationSource.TMDB_TRENDING
        }
        val reason = if (provider != null) {
            "From TMDB · available on your provider"
        } else {
            "From TMDB · not in your provider"
        }
        return RecommendationVod(
            vodItem = item,
            reason = reason,
            source = source,
            availableOnProvider = provider != null,
        )
    }

    private fun findProviderMatch(trend: OnlineTrend, index: ProviderIndex): VodItem? {
        val tmdbMatches = index.byTmdbId[trend.kind to trend.id.toString()].orEmpty()
        if (tmdbMatches.isNotEmpty()) return tmdbMatches.first()
        val titleMatches = index.byTitle[trend.kind to titleKey(trend.title)].orEmpty()
        return titleMatches.firstOrNull { candidate ->
            trend.year == 0 || candidate.year == 0 || abs(candidate.year - trend.year) <= 1
        }
    }

    private fun providerIndex(providerVod: List<VodItem>): ProviderIndex {
        val byTmdb = providerVod
            .filter { it.tmdbId.isNotBlank() }
            .groupBy { it.kind to normalizeTmdbId(it.tmdbId) }
        val byTitle = providerVod
            .filter { titleKey(it.title).isNotBlank() }
            .groupBy { it.kind to titleKey(it.title) }
        return ProviderIndex(byTmdbId = byTmdb, byTitle = byTitle)
    }

    private fun enrichProvider(provider: VodItem, trend: OnlineTrend): VodItem = provider.copy(
        posterUrl = provider.posterUrl.ifBlank { tmdbImageUrl(trend.posterPath, "w500") },
        backdropUrl = provider.backdropUrl.ifBlank { tmdbImageUrl(trend.backdropPath, "w1280") },
        description = provider.description.ifBlank { trend.overview },
        rating = provider.rating.ifBlank {
            trend.voteAverage.takeIf { it > 0.0 }
                ?.let { "%.1f".format(Locale.US, it) }
                .orEmpty()
        },
        tmdbId = provider.tmdbId.ifBlank { trend.id.toString() },
    )

    private fun externalVod(trend: OnlineTrend): VodItem = VodItem(
        id = "tmdb:${trend.kind.name.lowercase(Locale.ROOT)}:${trend.id}",
        playlistId = "",
        kind = trend.kind,
        title = trend.title,
        year = trend.year,
        rating = trend.voteAverage.takeIf { it > 0.0 }
            ?.let { "%.1f".format(Locale.US, it) }
            .orEmpty(),
        genres = trend.genreIds.mapNotNull { genreName(trend.kind, it) }.distinct(),
        posterUrl = tmdbImageUrl(trend.posterPath, "w500"),
        backdropUrl = tmdbImageUrl(trend.backdropPath, "w1280"),
        description = trend.overview,
        tmdbId = trend.id.toString(),
    )

    private fun providerRanking(): Comparator<VodItem> =
        compareByDescending<VodItem> { it.localRating }
            .thenByDescending { it.rating.toDoubleOrNull() ?: 0.0 }
            .thenByDescending { it.releaseMs }
            .thenBy { it.title.lowercase(Locale.ROOT) }

    private fun VodItem.matchesProviderGenre(collection: RecommendationCollection): Boolean {
        val aliases = when (collection) {
            RecommendationCollection.ACTION -> setOf("action")
            RecommendationCollection.COMEDY -> setOf("comedy")
            RecommendationCollection.DRAMA -> setOf("drama")
            RecommendationCollection.THRILLER -> setOf("thriller", "mystery", "crime")
            RecommendationCollection.SCI_FI -> setOf("sci-fi", "science fiction", "scifi", "fantasy")
            RecommendationCollection.HORROR -> setOf("horror", "mystery")
            else -> emptySet()
        }
        return genres.any { genre -> aliases.any { alias -> genre.contains(alias, ignoreCase = true) } }
    }

    private fun RecommendationCollection.isGenreCollection(): Boolean = when (this) {
        RecommendationCollection.ACTION,
        RecommendationCollection.COMEDY,
        RecommendationCollection.DRAMA,
        RecommendationCollection.THRILLER,
        RecommendationCollection.SCI_FI,
        RecommendationCollection.HORROR -> true
        else -> false
    }

    private fun shelfTitle(collection: RecommendationCollection, kind: VodKind): String {
        val label = if (kind == VodKind.MOVIE) "Movies" else "Series"
        return when (collection) {
            RecommendationCollection.TRENDING -> "Trending $label"
            RecommendationCollection.TOP_10 -> "Top 10 $label"
            RecommendationCollection.POPULAR -> "Popular $label"
            RecommendationCollection.NOW_PLAYING -> if (kind == VodKind.MOVIE) "Now Playing Movies" else "Airing Today Series"
            RecommendationCollection.ACTION -> "Action $label"
            RecommendationCollection.COMEDY -> "Comedy $label"
            RecommendationCollection.DRAMA -> "Drama $label"
            RecommendationCollection.THRILLER -> "Thriller $label"
            RecommendationCollection.SCI_FI -> "Sci-Fi $label"
            RecommendationCollection.HORROR -> "Horror $label"
            RecommendationCollection.CONTINUE -> "Continue Watching"
        }
    }

    private fun genreName(kind: VodKind, id: Int): String? =
        RecommendationGenres.CURATED_GENRES.firstOrNull {
            if (kind == VodKind.MOVIE) it.tmdbMovieId == id else it.tmdbTvId == id
        }?.name

    private suspend fun loadOnlineCatalog(
        apiKey: String,
    ): Map<RecommendationCollection, List<OnlineTrend>> {
        if (apiKey.isBlank()) return emptyMap()
        val now = System.currentTimeMillis()
        if (apiKey == onlineCacheKey && now - onlineCacheAt < ONLINE_CATALOG_CACHE_MS) {
            return onlineCache
        }

        val result = withTimeoutOrNull(8_000L) {
            coroutineScope {
                val movieTrending = async { fetch { tmdb.trendingMovies(apiKey) } }
                val moviePopular = async { fetch { tmdb.popularMovies(apiKey) } }
                val movieTopRated = async { fetch { tmdb.topRatedMovies(apiKey) } }
                val movieNowPlaying = async { fetch { tmdb.nowPlayingMovies(apiKey) } }
                val tvTrending = async { fetch { tmdb.trendingTv(apiKey) } }
                val tvPopular = async { fetch { tmdb.popularTv(apiKey) } }
                val tvTopRated = async { fetch { tmdb.topRatedTv(apiKey) } }
                val tvAiringToday = async { fetch { tmdb.airingTodayTv(apiKey) } }

                val genreSpecs = GENERIC_SHELVES.filter { it.collection.isGenreCollection() }
                val movieGenres = genreSpecs.associateWith { spec ->
                    async { fetch { tmdb.discoverMovies(apiKey, spec.movieGenreId!!) } }
                }
                val tvGenres = genreSpecs.associateWith { spec ->
                    async { fetch { tmdb.discoverTv(apiKey, spec.tvGenreId!!) } }
                }

                val output = linkedMapOf<RecommendationCollection, MutableList<OnlineTrend>>()
                fun add(
                    collection: RecommendationCollection,
                    kind: VodKind,
                    rows: List<TmdbTrendingResult>,
                    limit: Int = 20,
                ) {
                    val values = rows.mapNotNull { it.toOnlineTrend(kind) }
                        .distinctBy { it.id }
                        .take(limit)
                    if (values.isNotEmpty()) output.getOrPut(collection) { mutableListOf() }.addAll(values)
                }

                add(RecommendationCollection.TRENDING, VodKind.MOVIE, movieTrending.await())
                add(RecommendationCollection.TOP_10, VodKind.MOVIE, movieTopRated.await(), 10)
                add(RecommendationCollection.POPULAR, VodKind.MOVIE, moviePopular.await())
                add(RecommendationCollection.NOW_PLAYING, VodKind.MOVIE, movieNowPlaying.await())
                add(RecommendationCollection.TRENDING, VodKind.SERIES, tvTrending.await())
                add(RecommendationCollection.TOP_10, VodKind.SERIES, tvTopRated.await(), 10)
                add(RecommendationCollection.POPULAR, VodKind.SERIES, tvPopular.await())
                add(RecommendationCollection.NOW_PLAYING, VodKind.SERIES, tvAiringToday.await())
                genreSpecs.forEach { spec ->
                    add(spec.collection, VodKind.MOVIE, movieGenres.getValue(spec).await())
                    add(spec.collection, VodKind.SERIES, tvGenres.getValue(spec).await())
                }
                output.mapValues { (_, values) ->
                    values.distinctBy { it.kind to it.id }.take(20)
                }
            }
        } ?: run {
            debug("TMDB catalog timed out; using provider fallback")
            return emptyMap()
        }

        if (result.isNotEmpty()) {
            onlineCacheKey = apiKey
            onlineCacheAt = System.currentTimeMillis()
            onlineCache = result
        }
        debug("TMDB catalog loaded shelves=${result.size} keyConfigured=${apiKey.isNotBlank()}")
        return result
    }

    private suspend fun fetch(request: suspend () -> TmdbTrendingResponse): List<TmdbTrendingResult> =
        try {
            request().results
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyList()
        }

    private fun TmdbTrendingResult.toOnlineTrend(kind: VodKind): OnlineTrend? {
        val label = (title ?: name).orEmpty().trim()
        if (id <= 0L || label.isBlank()) return null
        val date = (releaseDate ?: firstAirDate).orEmpty()
        return OnlineTrend(
            id = id,
            kind = kind,
            title = label,
            year = date.take(4).toIntOrNull() ?: 0,
            voteAverage = voteAverage ?: 0.0,
            popularity = popularity ?: 0.0,
            genreIds = genreIds.toSet(),
            overview = overview.orEmpty().trim(),
            posterPath = posterPath,
            backdropPath = backdropPath,
        )
    }

    private fun tmdbImageUrl(path: String?, size: String): String =
        path.orEmpty().trim().takeIf { it.isNotBlank() }?.let {
            "https://image.tmdb.org/t/p/$size/${it.removePrefix("/")}"
        }.orEmpty()

    private fun normalizeTmdbId(value: String): String =
        value.trim().substringAfterLast(':').lowercase(Locale.ROOT)

    private fun titleKey(title: String): String {
        // The same provider title is compared by every shelf. Cache the
        // normalized value and cap malformed IPTV labels before normalization.
        val source = title.trim().take(256)
        return titleKeyCache.getOrPut(source) {
            val cleaned = ArtworkTitle.withoutLanguage(source).ifBlank { source }
            cleaned.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }
        }
    }
}
