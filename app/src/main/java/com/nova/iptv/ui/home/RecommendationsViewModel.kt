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
import com.nova.iptv.data.remote.TmdbTrendingResult
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.Episode
import com.nova.iptv.domain.model.RecommendationChannel
import com.nova.iptv.domain.model.RecommendationGenres
import com.nova.iptv.domain.model.RecommendationSection
import com.nova.iptv.domain.model.RecommendationSource
import com.nova.iptv.domain.model.RecommendationVod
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
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

private const val RECOMMENDATIONS_TAG = "RecommendationsVM"
private const val RECOMMENDATION_CATALOG_LIMIT = 240
private const val RECOMMENDATION_CHANNEL_LIMIT = 600
private const val RECOMMENDATION_LOAD_TIMEOUT_MS = 20_000L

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
    val kind: VodKind,
    val title: String,
    val voteAverage: Double,
    val genreIds: Set<Int>,
    val posterPath: String? = null,
    val backdropPath: String? = null,
)

private data class GenreRanking(
    val index: Int,
    val genre: RecommendationGenres.GenreInfo,
    val historyAffinity: Int,
    val onlineAffinity: Int,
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
    private var trendingCacheKey = ""
    private var trendingCacheAt = 0L
    private var trendingCache: List<OnlineTrend> = emptyList()
    private val titleKeyCache = ConcurrentHashMap<String, String>()

    private fun debug(message: String) {
        if (BuildConfig.DEBUG) Log.d(RECOMMENDATIONS_TAG, message)
    }

    fun refresh(activePlaylistId: String? = null) {
        val requestedPlaylistId = activePlaylistId?.trim().orEmpty().ifBlank { null }
        debug("refresh requested playlist=${requestedPlaylistId ?: "<fallback>"}")
        // Compose can deliver the same refresh request more than once while
        // Home restores settings and playlist rows. Do not cancel the only
        // in-flight load in response to an equivalent request; doing so leaves
        // the UI permanently observing the initial loading state.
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
                // A provider can contain a very large catalog. Keep the work
                // bounded so a slow Room query or offline network cannot leave
                // the pane displaying its initial spinner forever.
                val sections = withTimeoutOrNull(RECOMMENDATION_LOAD_TIMEOUT_MS) {
                    withContext(Dispatchers.IO) {
                        generateRecommendations(activePlaylistId)
                    }
                }
                if (sections == null) {
                    debug("refresh timed out playlist=${requestedPlaylistId ?: "<fallback>"}")
                    _state.value = RecommendationsUiState(
                        sections = emptyList(),
                        isLoading = false,
                        error = "This playlist is taking too long to load. Try again.",
                    )
                } else {
                    loadedPlaylistId = requestedPlaylistId ?: loadedPlaylistId
                    debug("refresh completed playlist=${requestedPlaylistId ?: "<fallback>"} sections=${sections.size} items=${sections.sumOf { it.items.size }}")
                    _state.value = RecommendationsUiState(sections = sections, isLoading = false)
                }
            } catch (cancelled: CancellationException) {
                debug("refresh cancelled playlist=${requestedPlaylistId ?: "<fallback>"}")
                throw cancelled
            } catch (error: Exception) {
                Log.e(RECOMMENDATIONS_TAG, "refresh failed playlist=${requestedPlaylistId ?: "<fallback>"}", error)
                _state.value = RecommendationsUiState(
                    // Do not present an apparently current shelf after its
                    // provider query failed; the pane can show a focused retry.
                    sections = emptyList(),
                    isLoading = false,
                    error = "Recommendations are temporarily unavailable.",
                )
            } finally {
                if (runningPlaylistId == requestedPlaylistId) runningPlaylistId = null
            }
        }
    }

    private suspend fun generateRecommendations(activePlaylistId: String?): List<RecommendationSection> {
        // HomeViewModel passes the playlist it is actually rendering. Read the
        // non-null settings StateFlow as a fallback instead of waiting on the
        // nullable DataStore bootstrap flow; a slow/corrupt settings read must
        // not hold the For You pane on its initial spinner.
        val saved = settings.settings.value
        val requestedPlaylistId = activePlaylistId?.trim().orEmpty()
        val playlistId = requestedPlaylistId
            .ifBlank { saved.lastPlaylistId.trim() }
            .ifBlank {
                // This path is only for first-run callers that have not yet
                // selected a playlist. An explicitly supplied stale id remains
                // authoritative and is never replaced by another playlist.
                playlists.playlists().first().firstOrNull()?.id.orEmpty()
            }
        if (playlistId.isBlank()) {
            debug("no active playlist; returning empty recommendations")
            return emptyList()
        }
        debug("loading playlist=$playlistId")

        val history = playlists.historyForPlaylist(playlistId, 200)
        debug("history loaded playlist=$playlistId rows=${history.size}")
        val liveHistory = history.filter { it.kind == WatchKind.LIVE }
        val vodHistory = history.filter { it.kind == WatchKind.MOVIE || it.kind == WatchKind.SERIES }

        // A history row for a series points at an episode, while the playable
        // recommendation card must point at its parent series. Resolve those
        // references before reading the bounded provider snapshots so a watched
        // title is not lost just because it is far down a large catalog.
        val historyEpisodeIds = vodHistory
            .asSequence()
            .filter { it.kind == WatchKind.SERIES }
            .map { it.refId }
            .distinct()
            .toList()
        val historyEpisodes = playlists.episodesByIds(playlistId, historyEpisodeIds)
        debug("history references resolved playlist=$playlistId episodes=${historyEpisodes.size}")
        val historyVodIds = buildSet {
            vodHistory.forEach { add(it.refId) }
            historyEpisodes.forEach { add(it.seriesId) }
        }.toList()

        // Never materialize an entire IPTV catalog just to build a home shelf.
        // The bounded cold-start snapshots keep first render responsive; the
        // exact history references are added separately so personalization and
        // Continue Watching still work for items outside that window.
        val (providerVod, allChannels, onlineTrending) = coroutineScope {
            val movies = async {
                playlists.snapshotVodLimited(playlistId, VodKind.MOVIE.name, RECOMMENDATION_CATALOG_LIMIT)
            }
            val series = async {
                playlists.snapshotVodLimited(playlistId, VodKind.SERIES.name, RECOMMENDATION_CATALOG_LIMIT)
            }
            val watchedVod = async { playlists.snapshotVodByIds(playlistId, historyVodIds) }
            val channels = async {
                val coldStart = playlists.snapshotChannelsLimited(playlistId, RECOMMENDATION_CHANNEL_LIMIT)
                val recent = playlists.snapshotChannelsByIds(
                    playlistId,
                    liveHistory.map { it.refId }.distinct(),
                )
                (coldStart + recent).distinctBy { it.id }
            }
            val online = async {
                loadOnlineTrending(saved.tmdbKey.trim().ifBlank { BuildConfig.TMDB_API_KEY })
            }
            val catalog = (movies.await() + series.await() + watchedVod.await())
                .filter {
                    // Xtream series rows are parent containers and intentionally
                    // have no streamUrl; their episode routes make the card
                    // playable. Movies and M3U rows need a direct stream.
                    it.kind == VodKind.SERIES || it.streamUrl.isNotBlank()
                }
                .distinctBy { it.id }
            val resolvedChannels = channels.await()
            val trends = online.await()
            debug("snapshots loaded playlist=$playlistId vod=${catalog.size} channels=${resolvedChannels.size} trends=${trends.size}")
            Triple(catalog, resolvedChannels, trends)
        }
        // Only provider rows enter the result. TMDB contributes artwork and
        // ranking metadata to those playable rows; it can never create a card
        // without the provider's streamUrl and playlist ownership.
        debug("assembling recommendations playlist=$playlistId")
        val allVod = applyOnlineArtwork(providerVod, onlineTrending)
        debug("artwork/ranking metadata applied playlist=$playlistId")
        val vodById = allVod.associateBy { it.id }
        val episodeById = historyEpisodes.associateBy { it.id }
        val resolvedVodHistory = resolveVodHistory(vodHistory, vodById, episodeById)

        val channelsById = allChannels.associateBy { it.id }

        val sections = mutableListOf<RecommendationSection>()

        buildContinueWatching(resolvedVodHistory).takeIf { it.isNotEmpty() }?.let { items ->
            sections += RecommendationSection(
                title = "Continue Watching",
                subtitle = "Pick up where you left off",
                items = items,
            )
        }

        buildLiveRecommendations(liveHistory, channelsById, allChannels)
            .takeIf { it.isNotEmpty() }
            ?.let { items ->
                sections += RecommendationSection(
                    title = "Recommended Live TV",
                    subtitle = "Channels from the groups you watch most",
                    items = items,
                )
            }

        buildRecentChannels(liveHistory, channelsById)
            .takeIf { it.isNotEmpty() }
            ?.let { items ->
                sections += RecommendationSection(
                    title = "Recently Watched Live TV",
                    subtitle = "Quick access to your recent channels",
                    items = items,
                )
            }
        debug("live shelves assembled playlist=$playlistId")

        buildKindRecommendation(
            kind = VodKind.MOVIE,
            allVod = allVod,
            watchedIds = resolvedVodHistory.mapTo(mutableSetOf()) { it.vod.id },
            online = onlineTrending,
        )?.let { sections += it }
        buildKindRecommendation(
            kind = VodKind.SERIES,
            allVod = allVod,
            watchedIds = resolvedVodHistory.mapTo(mutableSetOf()) { it.vod.id },
            online = onlineTrending,
        )?.let { sections += it }
        debug("movie/series shelves assembled playlist=$playlistId")

        sections += buildGenreRecommendations(resolvedVodHistory, allVod, onlineTrending)
        debug("genre shelves assembled playlist=$playlistId count=${sections.size}")

        buildTrendingFromProvider(allVod, onlineTrending)
            .takeIf { it.isNotEmpty() }
            ?.let { items ->
                sections += RecommendationSection(
                    title = if (onlineTrending.isNotEmpty()) "Trending now" else "Popular on Your Provider",
                    subtitle = if (onlineTrending.isNotEmpty()) {
                        "TMDB trends matched to your playlist"
                    } else {
                        "Popular in your playlist"
                    },
                    items = items,
                )
            }

        debug("all recommendation shelves assembled playlist=$playlistId count=${sections.size}")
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
                )
            }

    private fun buildLiveRecommendations(
        liveHistory: List<WatchHistory>,
        channelsById: Map<String, Channel>,
        allChannels: List<Channel>,
    ): List<RecommendationChannel> {
        val groupAffinity = mutableMapOf<String, Int>()
        val channelFrequency = mutableSetOf<String>()

        liveHistory.forEach { watched ->
            channelsById[watched.refId]?.let { channel ->
                groupAffinity[channel.groupName] = groupAffinity.getOrDefault(channel.groupName, 0) + 1
                channelFrequency += channel.id
            }
        }
        if (groupAffinity.isEmpty()) {
            return allChannels
                .filter { !it.hidden && it.streamUrl.isNotBlank() }
                .sortedBy { it.number }
                .take(12)
                .map { channel ->
                    RecommendationChannel(
                        channel = channel,
                        reason = "From your playlist",
                        affinityScore = 0.0,
                    )
                }
        }

        val topGroups = groupAffinity.entries
            .sortedByDescending { it.value }
            .take(3)
            .map { it.key }
            .toSet()
        val topGroup = groupAffinity.entries.maxByOrNull { it.value }?.key.orEmpty()

        val affinityCandidates = allChannels
            .filter { it.groupName in topGroups && it.id !in channelFrequency }
            .filter { !it.hidden && it.streamUrl.isNotBlank() }
        val candidates = if (affinityCandidates.isNotEmpty()) {
            affinityCandidates
        } else {
            allChannels
                .filter { it.id !in channelFrequency && !it.hidden && it.streamUrl.isNotBlank() }
        }
        return candidates
            .sortedWith(
                compareByDescending<Channel> { groupAffinity[it.groupName] ?: 0 }
                    .thenBy { it.number },
            )
            .take(12)
            .map { channel ->
                RecommendationChannel(
                    channel = channel,
                    reason = if (channel.groupName in topGroups) "From $topGroup" else "From your playlist",
                    affinityScore = (groupAffinity[channel.groupName] ?: 0).toDouble(),
                )
            }
    }

    private fun buildRecentChannels(
        liveHistory: List<WatchHistory>,
        channelsById: Map<String, Channel>,
    ): List<RecommendationChannel> =
        liveHistory
            .distinctBy { it.refId }
            .take(8)
            .mapNotNull { channelsById[it.refId] }
            .filter { it.streamUrl.isNotBlank() && !it.hidden }
            .map { channel ->
                RecommendationChannel(
                    channel = channel,
                    reason = "Watched recently",
                    affinityScore = 1.0,
                )
            }

    private fun buildKindRecommendation(
        kind: VodKind,
        allVod: List<VodItem>,
        watchedIds: Set<String>,
        online: List<OnlineTrend>,
    ): RecommendationSection? {
        val candidates = allVod.filter { it.kind == kind }
        if (candidates.isEmpty()) return null
        val onlineTitles = online
            .filter { it.kind == kind }
            .mapTo(mutableSetOf()) { titleKey(it.title) }
        val unwatched = candidates.filterNot { it.id in watchedIds }
        val pool = if (unwatched.isNotEmpty()) unwatched else candidates
        val ranked = pool.sortedWith(
            compareByDescending<VodItem> { titleKey(it.title) in onlineTitles }
                .thenByDescending { it.localRating }
                .thenByDescending { it.rating.toDoubleOrNull() ?: 0.0 }
                .thenByDescending { it.releaseMs }
                .thenBy { it.title.lowercase() },
        ).take(12)
        val label = if (kind == VodKind.MOVIE) "Movies" else "Series"
        return RecommendationSection(
            title = "Recommended $label",
            subtitle = if (onlineTitles.isNotEmpty()) {
                "TMDB trends matched to your playlist"
            } else {
                "Picked from your playlist"
            },
            items = ranked.map { vod ->
                val onlineMatch = titleKey(vod.title) in onlineTitles
                RecommendationVod(
                    vodItem = vod,
                    reason = if (onlineMatch) "Trending on TMDB" else "Popular on your provider",
                    source = if (onlineMatch) {
                        RecommendationSource.TMDB_TRENDING
                    } else {
                        RecommendationSource.PROVIDER_CATALOG
                    },
                )
            },
        )
    }

    private fun buildGenreRecommendations(
        watched: List<ResolvedVodHistory>,
        allVod: List<VodItem>,
        online: List<OnlineTrend>,
    ): List<RecommendationSection> {
        val genreAffinity = mutableMapOf<String, Int>()
        watched.distinctBy { it.vod.id }.forEach { resolved ->
            resolved.vod.genres.forEach { genre ->
                genreAffinity[genre] = genreAffinity.getOrDefault(genre, 0) + 1
            }
        }
        val watchedIds = watched.mapTo(mutableSetOf()) { it.vod.id }

        // TMDB's genre ids are used as a second signal when provider genre
        // labels are incomplete or inconsistent. Provider labels still decide
        // which cards are eligible, so online metadata cannot leak in an
        // unplayable title.
        val rankedGenres = RecommendationGenres.CURATED_GENRES
            .mapIndexed { index, genre ->
                val historyAffinity = genreAffinityFor(genre.name, genreAffinity)
                val onlineAffinity = online.count { trend -> trend.matches(genre) }
                GenreRanking(index, genre, historyAffinity, onlineAffinity)
            }
            .sortedWith(
                compareByDescending<GenreRanking> { it.historyAffinity * 10 + it.onlineAffinity }
                    .thenBy { it.index },
            )

        return rankedGenres.mapNotNull { ranking ->
            val onlineTitles = online
                .filter { it.matches(ranking.genre) }
                .mapTo(mutableSetOf()) { titleKey(it.title) }
            val genreItems = getVodItemsForGenre(
                ranking.genre.name,
                allVod,
                watchedIds,
                onlineTitles,
            )
            if (genreItems.isEmpty()) return@mapNotNull null

            val reason = when {
                ranking.historyAffinity > 0 ->
                    "Because you watch ${ranking.genre.name.lowercase()}"
                ranking.onlineAffinity > 0 ->
                    "Trending ${ranking.genre.name.lowercase()}"
                else ->
                    "Popular ${ranking.genre.name.lowercase()}"
            }
            val source = when {
                ranking.historyAffinity > 0 -> RecommendationSource.WATCH_HISTORY
                ranking.onlineAffinity > 0 -> RecommendationSource.TMDB_GENRE
                else -> RecommendationSource.PROVIDER_CATALOG
            }
            RecommendationSection(
                title = ranking.genre.name,
                subtitle = reason,
                items = genreItems.take(12).map { vod ->
                    RecommendationVod(vodItem = vod, reason = reason, source = source)
                },
            )
        }
    }

    private fun genreAffinityFor(name: String, affinity: Map<String, Int>): Int =
        affinity.entries
            .filter { it.key.contains(name, ignoreCase = true) }
            .sumOf { it.value }

    private fun getVodItemsForGenre(
        genre: String,
        allVod: List<VodItem>,
        watchedIds: Set<String>,
        onlineTitles: Set<String>,
    ): List<VodItem> {
        val candidates = allVod.filter { vod ->
            vod.genres.any { it.contains(genre, ignoreCase = true) }
        }
        val unwatched = candidates.filterNot { it.id in watchedIds }
        val pool = if (unwatched.isNotEmpty()) unwatched else candidates
        return pool.sortedWith(
            compareByDescending<VodItem> { titleKey(it.title) in onlineTitles }
                .thenByDescending { it.localRating }
                .thenByDescending { it.rating.toDoubleOrNull() ?: 0.0 }
                .thenByDescending { it.releaseMs }
                .thenBy { it.title.lowercase() },
        ).take(50)
    }

    private fun buildTrendingFromProvider(
        allVod: List<VodItem>,
        online: List<OnlineTrend>,
    ): List<RecommendationVod> {
        val byTitleAndKind = allVod.groupBy { it.kind to titleKey(it.title) }
        val matched = online.mapNotNull { trend ->
            byTitleAndKind[trend.kind to titleKey(trend.title)]
                ?.maxByOrNull { it.rating.toDoubleOrNull() ?: 0.0 }
        }.distinctBy { it.id }

        val fallback = allVod
            .filterNot { candidate -> matched.any { it.id == candidate.id } }
            .sortedWith(
                compareByDescending<VodItem> { it.localRating }
                    .thenByDescending { it.rating.toDoubleOrNull() ?: 0.0 }
                    .thenByDescending { it.releaseMs }
                    .thenBy { it.title.lowercase() },
            )

        return (matched.map { vod ->
            RecommendationVod(
                vodItem = vod,
                reason = "Trending on TMDB",
                source = RecommendationSource.TMDB_TRENDING,
            )
        } + fallback.map { vod ->
            RecommendationVod(
                vodItem = vod,
                reason = "Popular on your provider",
                source = RecommendationSource.PROVIDER_CATALOG,
            )
        }).take(20)
    }

    private fun OnlineTrend.matches(genre: RecommendationGenres.GenreInfo): Boolean =
        genreIds.contains(
            if (kind == VodKind.MOVIE) genre.tmdbMovieId else genre.tmdbTvId,
        )

    private fun applyOnlineArtwork(
        providerVod: List<VodItem>,
        online: List<OnlineTrend>,
    ): List<VodItem> {
        if (online.isEmpty()) return providerVod
        // Index TMDB rows once. Scanning all trends for every provider row made
        // the post-query assembly disproportionately expensive on lower-power
        // Android TV devices.
        val trendsByTitle = online.associateBy { it.kind to titleKey(it.title) }
        return providerVod.map { vod ->
            val trend = trendsByTitle[vod.kind to titleKey(vod.title)]
            if (trend == null) {
                vod
            } else {
                vod.copy(
                    posterUrl = vod.posterUrl.ifBlank { tmdbImageUrl(trend.posterPath, "w500") },
                    backdropUrl = vod.backdropUrl.ifBlank { tmdbImageUrl(trend.backdropPath, "w1280") },
                    rating = vod.rating.ifBlank {
                        trend.voteAverage.takeIf { it > 0.0 }
                            ?.let { "%.1f".format(java.util.Locale.US, it) }
                            .orEmpty()
                    },
                )
            }
        }
    }

    private fun tmdbImageUrl(path: String?, size: String): String =
        path.orEmpty().trim().takeIf { it.isNotBlank() }?.let {
            "https://image.tmdb.org/t/p/$size/${it.removePrefix("/")}"
        }.orEmpty()

    private suspend fun loadOnlineTrending(apiKey: String): List<OnlineTrend> {
        if (apiKey.isBlank()) return emptyList()
        val now = System.currentTimeMillis()
        if (apiKey == trendingCacheKey && now - trendingCacheAt < 15 * 60_000L) {
            return trendingCache
        }

        val result = withTimeoutOrNull(4_500L) {
            coroutineScope {
                val movies = async {
                    try {
                        tmdb.trendingMovies(apiKey).results
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        emptyList()
                    }
                }
                val series = async {
                    try {
                        tmdb.trendingTv(apiKey).results
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        emptyList()
                    }
                }
                val movieTrends = movies.await().mapNotNull { it.toOnlineTrend(VodKind.MOVIE) }
                val seriesTrends = series.await().mapNotNull { it.toOnlineTrend(VodKind.SERIES) }
                buildList {
                    val count = maxOf(movieTrends.size, seriesTrends.size)
                    repeat(count) { index ->
                        movieTrends.getOrNull(index)?.let(::add)
                        seriesTrends.getOrNull(index)?.let(::add)
                    }
                }
            }
        }.orEmpty()

        trendingCacheKey = apiKey
        trendingCacheAt = now
        trendingCache = result
        return result
    }

    private fun TmdbTrendingResult.toOnlineTrend(kind: VodKind): OnlineTrend? =
        (title ?: name).orEmpty().trim().takeIf { it.isNotBlank() }?.let {
            OnlineTrend(
                kind = kind,
                title = it,
                voteAverage = voteAverage ?: 0.0,
                genreIds = genreIds.toSet(),
                posterPath = posterPath,
                backdropPath = backdropPath,
            )
        }

    private fun titleKey(title: String): String {
        // The same provider title is compared by several shelves and sort
        // passes. Cache the normalized value and cap malformed IPTV labels so
        // one enormous title cannot monopolize the UI refresh thread.
        val source = title.trim().take(256)
        return titleKeyCache.getOrPut(source) {
            val cleaned = ArtworkTitle.withoutLanguage(source).ifBlank { source }
            cleaned.lowercase(java.util.Locale.ROOT).filter { it.isLetterOrDigit() }
        }
    }
}
