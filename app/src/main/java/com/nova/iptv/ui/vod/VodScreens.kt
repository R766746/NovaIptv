package com.nova.iptv.ui.vod

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.nova.iptv.nav.TvLazyRow
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Context
import com.nova.iptv.core.util.GenreSimilarity
import com.nova.iptv.core.util.SimilarTitles
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.nova.iptv.R
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.data.player.PlayerManager
import com.nova.iptv.data.player.TrailerSource
import com.nova.iptv.core.util.ReleaseDates
import com.nova.iptv.core.util.TimeFmt
import com.nova.iptv.data.player.YoutubeTrailerPage
import com.nova.iptv.data.playlist.PlaylistRepository
import com.nova.iptv.data.playlist.XtreamUrls
import dagger.hilt.android.qualifiers.ApplicationContext
import com.nova.iptv.data.remote.ArtworkResolver
import com.nova.iptv.data.remote.XtreamApi
import com.nova.iptv.domain.model.Episode
import com.nova.iptv.domain.model.WatchHistory
import com.nova.iptv.domain.model.*
import com.nova.iptv.domain.model.VodKind
import com.nova.iptv.domain.model.PlaylistType
import com.nova.iptv.domain.model.isXtreamLike
import com.nova.iptv.domain.model.PosterSize
import com.nova.iptv.nav.PlayTarget
import com.nova.iptv.nav.dpadClickable
import com.nova.iptv.nav.focusHighlight
import com.nova.iptv.nav.TvLazyColumn
import com.nova.iptv.nav.TvLazyVerticalGrid
import com.nova.iptv.ui.components.EmptyState
import com.nova.iptv.ui.components.FocusButton
import com.nova.iptv.ui.components.GlassPanel
import com.nova.iptv.ui.components.NovaTopBar
import com.nova.iptv.ui.components.PosterCard
import com.nova.iptv.ui.theme.inkOn
import com.nova.iptv.ui.theme.LocalNovaPalette
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Titles shown under "More like this". */
private const val SIMILAR_LIMIT = 24

/** Playlist+kind pairs whose catalog genres were already fetched in this app run. */
private val genreHydrationTried: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class VodGridViewModel @Inject constructor(
    private val repo: PlaylistRepository,
    settings: SettingsRepository,
) : ViewModel() {
    private val activePlaylistId = combine(settings.settings, repo.browsingScopes()) { current, available ->
        com.nova.iptv.core.util.ActivePlaylistPolicy.resolve(current.lastPlaylistId, available.map { it.id })
    }.distinctUntilChanged()

    val movies: StateFlow<List<VodItem>> = activePlaylistId.flatMapLatest {
        repo.vod(it, VodKind.MOVIE.name)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(4_000), emptyList())

    val series: StateFlow<List<VodItem>> = activePlaylistId.flatMapLatest {
        repo.vod(it, VodKind.SERIES.name)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(4_000), emptyList())

    val clock24h = settings.settings
}

@HiltViewModel
class DetailViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val repo: PlaylistRepository,
    private val xtream: XtreamApi,
    private val artwork: ArtworkResolver,
    private val playerManager: PlayerManager,
    settings: SettingsRepository,
) : ViewModel() {
    val appSettings = settings.settings
    var item by mutableStateOf<VodItem?>(null)
    var episodes by mutableStateOf<List<Episode>>(emptyList())
    var similar by mutableStateOf<List<VodItem>>(emptyList())
    var history by mutableStateOf<Map<String, WatchHistory>>(emptyMap())
    var trailerBusy by mutableStateOf(false)
    var trailerMessage by mutableStateOf("")
    var trailerSources by mutableStateOf<List<TrailerSource>>(emptyList())
    var trailerIndex by mutableStateOf(0)
    val currentTrailer: TrailerSource? get() = trailerSources.getOrNull(trailerIndex)

    /**
     * Mobile-only: set when no in-app trailer source could be resolved, so the phone keeps the user
     * inside the app with the YouTube results page instead of launching the YouTube app.
     */
    var trailerSearchUrl by mutableStateOf<String?>(null)

    fun load(id: String) {
        viewModelScope.launch {
            val vod = repo.getVod(id) ?: return@launch
            item = vod
            episodes = repo.episodes(id).first()
            history = repo.history(500).first().associateBy { it.targetId }
            enrichFromXtream(vod)
            enrichArtwork(item ?: vod)
            val enriched = item ?: vod
            // Show the catalog-based list at once, then put TMDB's recommendations first.
            val catalogBased = repo.similarVod(enriched, SIMILAR_LIMIT)
            similar = catalogBased
            val withTmdb = recommendedFirst(enriched, catalogBased)
            similar = withTmdb
            if (
                withTmdb === catalogBased &&
                enriched.metadataGenres.isNotEmpty() &&
                catalogBased.none { GenreSimilarity.score(enriched, it, emptyMap()) > 0.0 } &&
                genreHydrationTried.add("${enriched.playlistId}:${enriched.kind}")
            ) {
                // Databases upgraded from v5 have an empty semantic-genre column; the provider's
                // list endpoint may carry genres. That downloads the whole catalog list, so it is
                // tried once per playlist and kind per app run: providers without list genres
                // (measured: 1 of 66,384 movies) would otherwise re-download it on every open.
                hydrateCatalogGenres(enriched)
                similar = repo.similarVod(enriched, SIMILAR_LIMIT)
            }
        }
    }

    /**
     * TMDB's "people who liked this also liked" titles that the catalog has, in TMDB's order and
     * the viewer's language where possible, followed by the catalog-based list. Measured for
     * John Wick: Chapter 4: 19 of TMDB's 20 recommendations were in the provider catalog. Without
     * a TMDB key, a match or a network, the catalog-based list stays as it is.
     */
    private suspend fun recommendedFirst(item: VodItem, catalogBased: List<VodItem>): List<VodItem> {
        val movie = item.kind == VodKind.MOVIE
        val recommended = artwork.recommendations(item.title, SimilarTitles.yearOf(item), movie, item.tmdbId)
            ?.takeIf { it.isNotEmpty() }
            ?: return catalogBased.also { timber.log.Timber.i("more like this: no TMDB recommendations") }
        val candidates = repo.vodByTitles(
            item.playlistId,
            item.kind.name,
            recommended.flatMap { listOf(it.title, it.originalTitle) }.filter(String::isNotBlank),
        )
        val matched = SimilarTitles.match(item, recommended, candidates, SIMILAR_LIMIT)
        timber.log.Timber.i("more like this: %d recommended, %d catalog rows, %d matched", recommended.size, candidates.size, matched.size)
        if (matched.isEmpty()) return catalogBased
        val rest = catalogBased.filterNot { c -> matched.any { SimilarTitles.sameFilm(it, c) } }
        return (matched + rest).take(SIMILAR_LIMIT)
    }

    private suspend fun enrichFromXtream(vod: VodItem) {
        if (vod.xtreamId.isBlank()) return
        val playlist = repo.getPlaylist(vod.playlistId) ?: return
        if (!playlist.type.isXtreamLike) return
        val password = repo.resolvedPassword(playlist)
        if (password.isBlank()) return
        val base = playlist.url.trimEnd('/')
        val api = "$base/player_api.php"
        runCatching {
            if (vod.kind == VodKind.MOVIE) {
                val info = xtream.vodInfo(api, playlist.username, password, vodId = vod.xtreamId).info
                    ?: return@runCatching
                val updated = vod.copy(
                    description = info.plot.orEmpty().ifBlank { vod.description },
                    cast = info.cast.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { vod.cast },
                    director = info.director.orEmpty().ifBlank { vod.director },
                    metadataGenres = GenreSimilarity.parse(info.genre).ifEmpty { vod.metadataGenres },
                    durationMin = durationMinutes(info.duration).takeIf { it > 0 } ?: vod.durationMin,
                    posterUrl = info.movie_image.orEmpty().ifBlank { vod.posterUrl },
                    backdropUrl = info.backdrop_path?.firstOrNull().orEmpty().ifBlank { vod.backdropUrl },
                    rating = info.rating.orEmpty().ifBlank { vod.rating },
                    releaseMs = ReleaseDates.first(info.releasedate, info.releaseDate).takeIf { it > 0 }
                        ?: vod.releaseMs,
                )
                repo.saveVodDetails(updated)
                item = updated
            } else {
                val result = xtream.seriesInfo(api, playlist.username, password, seriesId = vod.xtreamId)
                val info = result.info
                val updated = vod.copy(
                    description = info?.plot.orEmpty().ifBlank { vod.description },
                    cast = info?.cast.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { vod.cast },
                    director = info?.director.orEmpty().ifBlank { vod.director },
                    metadataGenres = GenreSimilarity.parse(info?.genre).ifEmpty { vod.metadataGenres },
                    posterUrl = info?.cover.orEmpty().ifBlank { vod.posterUrl },
                    backdropUrl = info?.backdrop_path?.firstOrNull().orEmpty().ifBlank { vod.backdropUrl },
                    rating = info?.rating.orEmpty().ifBlank { vod.rating },
                    releaseMs = ReleaseDates.first(info?.releasedate, info?.releaseDate, info?.year)
                        .takeIf { it > 0 } ?: vod.releaseMs,
                )
                val fetchedEpisodes = result.episodes.orEmpty().flatMap { (seasonKey, list) ->
                    list.mapIndexed { index, ep ->
                        val episodeId = ep.id.orEmpty()
                        val ext = ep.container_extension.orEmpty().ifBlank { "mp4" }
                        Episode(
                            id = "${vod.id}:episode:$episodeId",
                            seriesId = vod.id,
                            season = ep.season ?: seasonKey.toIntOrNull() ?: 0,
                            episode = ep.episodeNum ?: index + 1,
                            title = ep.title.orEmpty().ifBlank {
                                appContext.getString(R.string.episode_default_title, index + 1)
                            },
                            durationMin = durationMinutes(ep.resolvedDuration()),
                            description = ep.resolvedPlot(),
                            streamUrl = XtreamUrls.seriesStored(base, episodeId, ext),
                            airMs = ReleaseDates.parse(ep.resolvedAirDate()),
                        )
                    }
                }
                repo.saveVodDetails(updated, fetchedEpisodes)
                item = updated
                episodes = fetchedEpisodes
            }
        }
    }

    private suspend fun hydrateCatalogGenres(vod: VodItem) {
        if (vod.xtreamId.isBlank()) return
        val playlist = repo.getPlaylist(vod.playlistId) ?: return
        if (!playlist.type.isXtreamLike) return
        val password = repo.resolvedPassword(playlist)
        if (password.isBlank()) return
        val api = "${playlist.url.trimEnd('/')}/player_api.php"
        val genresById = runCatching {
            if (vod.kind == VodKind.MOVIE) {
                xtream.vodStreams(api, playlist.username, password).mapNotNull { entry ->
                    val id = entry.streamId?.toString().orEmpty()
                    val genres = GenreSimilarity.parse(entry.genre)
                    id.takeIf(String::isNotBlank)?.let { it to genres }
                }
            } else {
                xtream.series(api, playlist.username, password).mapNotNull { entry ->
                    val id = entry.seriesId?.toString().orEmpty()
                    val genres = GenreSimilarity.parse(entry.genre)
                    id.takeIf(String::isNotBlank)?.let { it to genres }
                }
            }
        }.getOrDefault(emptyList()).toMap()
        repo.updateVodMetadataGenres(vod.playlistId, vod.kind.name, genresById)
    }

    private fun durationMinutes(raw: String?): Int {
        val parts = raw.orEmpty().split(':')
        return when (parts.size) {
            3 -> (parts[0].toIntOrNull() ?: 0) * 60 + (parts[1].toIntOrNull() ?: 0)
            2 -> parts[0].toIntOrNull() ?: 0
            else -> raw.orEmpty().filter(Char::isDigit).toIntOrNull() ?: 0
        }
    }

    private suspend fun enrichArtwork(vod: VodItem) {
        if (vod.posterUrl.isNotBlank()) return
        val hit = artwork.find(vod.title, vod.year.takeIf { it > 0 }, vod.kind == VodKind.MOVIE) ?: return
        val updated = vod.copy(
            posterUrl = hit.posterUrl,
            backdropUrl = hit.backdropUrl.ifBlank { vod.backdropUrl },
            tmdbId = hit.tmdbId.ifBlank { vod.tmdbId },
            rating = vod.rating.ifBlank { hit.rating },
        )
        repo.saveVodDetails(updated, episodes)
        item = updated
    }

    fun toggleWatchlist() = viewModelScope.launch {
        val v = item ?: return@launch
        repo.setWatchlist(v.id, !v.watchlist)
        item = v.copy(watchlist = !v.watchlist)
    }

    fun rate(r: Float) = viewModelScope.launch {
        val v = item ?: return@launch
        repo.setRating(v.id, r)
        item = v.copy(localRating = r)
    }

    fun playTrailer(missingMessage: String, openedMessage: String, youtubeFailedMessage: String) {
        val v = item ?: return
        if (trailerBusy || trailerSources.isNotEmpty()) return
        viewModelScope.launch {
            trailerBusy = true
            trailerMessage = ""
            val sources = artwork.resolveTrailers(
                v.title,
                v.year.takeIf { it > 0 },
                v.kind == VodKind.MOVIE,
                v.tmdbId,
            )
            trailerBusy = false
            if (sources.isEmpty()) {
                openYoutubeFallback(
                    videoId = null,
                    title = v.title,
                    year = v.year.takeIf { it > 0 },
                    openedMessage = openedMessage,
                    failedMessage = youtubeFailedMessage.ifBlank { missingMessage },
                )
                return@launch
            }
            // Free the live-preview decoder so the trailer WebView / one-off
            // ExoPlayer is the only video pipeline.
            playerManager.releasePreview()
            trailerIndex = 0
            trailerSources = sources
        }
    }

    fun closeTrailer() {
        trailerSources = emptyList()
        trailerIndex = 0
        trailerSearchUrl = null
    }

    /**
     * Mobile trailer entry point: same resolution chain as [playTrailer], but when nothing in-app
     * can play it hands the *search results* to the caller (in-window WebView) rather than opening
     * the YouTube application. The external app stays the last resort, via [trailerFailedInWindow].
     */
    fun playTrailerInWindow() {
        val v = item ?: return
        if (trailerBusy || trailerSources.isNotEmpty() || trailerSearchUrl != null) return
        viewModelScope.launch {
            trailerBusy = true
            trailerMessage = ""
            val sources = artwork.resolveTrailers(
                v.title,
                v.year.takeIf { it > 0 },
                v.kind == VodKind.MOVIE,
                v.tmdbId,
            )
            trailerBusy = false
            // Free the live-preview decoder so the trailer WebView / one-off ExoPlayer
            // is the only video pipeline (same rule as the TV path).
            playerManager.releasePreview()
            if (sources.isEmpty()) {
                trailerSearchUrl = YoutubeTrailerPage.searchUrl(v.title, v.year.takeIf { it > 0 })
                return@launch
            }
            trailerIndex = 0
            trailerSources = sources
        }
    }

    /** Mobile: the in-window trailer/source failed — walk the chain, then fall back to YouTube. */
    fun trailerFailedInWindow() {
        if (trailerIndex < trailerSources.lastIndex) {
            trailerIndex += 1
            trailerMessage = ""
            return
        }
        val youtubeId = trailerSources.firstOrNull { it.kind == TrailerSource.Kind.YOUTUBE }?.value
        val title = item?.title.orEmpty()
        val year = item?.year?.takeIf { it > 0 }
        trailerSources = emptyList()
        trailerIndex = 0
        trailerSearchUrl = null
        openYoutubeFallback(
            videoId = youtubeId,
            title = title,
            year = year,
            openedMessage = appContext.getString(R.string.trailer_opening_youtube),
            failedMessage = appContext.getString(R.string.trailer_unavailable),
        )
    }

    fun trailerFailed(lastMessage: String, openedMessage: String, youtubeFailedMessage: String) {
        if (trailerIndex < trailerSources.lastIndex) {
            trailerIndex += 1
            trailerMessage = ""
            return
        }
        val youtubeId = trailerSources.firstOrNull { it.kind == TrailerSource.Kind.YOUTUBE }?.value
        val title = item?.title.orEmpty()
        val year = item?.year?.takeIf { it > 0 }
        trailerSources = emptyList()
        trailerIndex = 0
        openYoutubeFallback(
            videoId = youtubeId,
            title = title,
            year = year,
            openedMessage = openedMessage,
            failedMessage = youtubeFailedMessage.ifBlank { lastMessage },
        )
    }

    private fun openYoutubeFallback(
        videoId: String?,
        title: String,
        year: Int?,
        openedMessage: String,
        failedMessage: String,
    ) {
        playerManager.releasePreview()
        val opened = if (!videoId.isNullOrBlank()) {
            YoutubeTrailerPage.openWatch(appContext, videoId)
        } else {
            YoutubeTrailerPage.openSearch(appContext, title, year)
        }
        trailerMessage = if (opened) openedMessage else failedMessage
    }
}

@Composable
fun MoviesRoute(onDetail: (String) -> Unit, onBack: () -> Unit, vm: VodGridViewModel = hiltViewModel()) {
    val items by vm.movies.collectAsStateWithLifecycle()
    val settings by vm.clock24h.collectAsStateWithLifecycle()
    VodGridScreen(stringResource(R.string.cat_movies), stringResource(R.string.empty_movies), items, settings.clock24h, settings.posterSize, onDetail, onBack)
}

@Composable
fun SeriesRoute(onDetail: (String) -> Unit, onBack: () -> Unit, vm: VodGridViewModel = hiltViewModel()) {
    val items by vm.series.collectAsStateWithLifecycle()
    val settings by vm.clock24h.collectAsStateWithLifecycle()
    VodGridScreen(stringResource(R.string.cat_series), stringResource(R.string.empty_series), items, settings.clock24h, settings.posterSize, onDetail, onBack)
}

@Composable
fun VodGridScreen(
    title: String,
    emptyMessage: String,
    items: List<VodItem>,
    clock24h: Boolean,
    posterSize: PosterSize,
    onDetail: (String) -> Unit,
    onBack: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    val posterWidth = when (posterSize) {
        PosterSize.SMALL -> 112.dp
        PosterSize.MEDIUM -> 132.dp
        PosterSize.LARGE -> 156.dp
    }
    var focused by remember { mutableStateOf<VodItem?>(null) }
    val fade by animateFloatAsState(if (focused?.backdropUrl.isNullOrBlank()) 0f else 1f, label = "bd")
    Box(Modifier.fillMaxSize().background(colors.background)) {
        focused?.backdropUrl?.takeIf { it.isNotBlank() }?.let { url ->
            AsyncImage(url, null, Modifier.fillMaxSize().alpha(0.22f * fade), contentScale = ContentScale.Crop)
        }
        Column {
            NovaTopBar(clock24h)
            Text(title, color = colors.onBackground, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 28.dp, vertical = 8.dp))
            if (items.isEmpty()) {
                EmptyState(
                    emptyMessage,
                    stringResource(R.string.empty_vod_hint),
                    actionLabel = stringResource(R.string.cd_back),
                    onAction = onBack,
                )
            } else {
                TvLazyVerticalGrid(
                    columns = GridCells.Adaptive(posterWidth),
                    modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
                    contentPadding = PaddingValues(12.dp),
                ) {
                    items(items.size, key = { items[it].id }, contentType = { "poster" }) { idx ->
                        val item = items[idx]
                        PosterCard(
                            title = item.title,
                            year = item.year,
                            posterUrl = item.posterUrl,
                            posterKey = item.id,
                            rating = item.rating,
                            progress = 0f,
                            onClick = { onDetail(item.id) },
                            modifier = Modifier.padding(6.dp),
                            posterWidth = posterWidth,
                            dateLabel = item.dateLabel(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DetailRoute(
    kind: String,
    id: String,
    onPlay: (PlayTarget) -> Unit,
    onOpen: (String, String) -> Unit,
    onBack: () -> Unit,
    vm: DetailViewModel = hiltViewModel(),
) {
    androidx.compose.runtime.LaunchedEffect(id) { vm.load(id) }
    val item = vm.item
    val colors = LocalNovaPalette.current
    val playFocus = remember { FocusRequester() }
    val trailerMissing = stringResource(R.string.trailer_missing)
    val trailerFailed = stringResource(R.string.trailer_failed)
    val trailerOpeningYoutube = stringResource(R.string.trailer_opening_youtube)
    val trailerYoutubeUnavailable = stringResource(R.string.trailer_unavailable)
    val appSettings by vm.appSettings.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize().background(colors.background)) {
        if (item?.backdropUrl?.isNotBlank() == true) {
            AsyncImage(item.backdropUrl, null, Modifier.fillMaxSize().alpha(0.22f), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, colors.background))))
        }
        if (item == null) {
            EmptyState(stringResource(R.string.loading), "")
            return
        }
        val history = vm.history

        // ---- Resume detection -------------------------------------------------
        // A title is resumable when it was watched somewhere between 2% and 96%
        // and has a real saved position. Finished items show Play again.
        val resumeMovie = if (item.kind == VodKind.MOVIE) {
            history[item.id]?.takeIf { it.positionMs > 10_000L && it.fraction < 0.96f }
        } else null
        val resumeEpisode = if (item.kind == VodKind.SERIES) {
            // 1) The most recently partially watched episode (has a saved position).
            vm.episodes
                .mapNotNull { ep -> history[ep.id]?.takeIf { it.positionMs > 10_000L && it.fraction < 0.96f }?.let { ep to it } }
                .maxByOrNull { it.second.watchedAt }
                ?.first
                // 2) Otherwise the episode after the last one watched.
                ?: vm.episodes
                    .mapNotNull { ep -> history[ep.id]?.let { ep to it } }
                    .maxByOrNull { it.second.watchedAt }
                    ?.first
                    ?.let { lastWatched -> vm.episodes.getOrNull(vm.episodes.indexOf(lastWatched) + 1) }
        } else null
        // Only a partial episode carries a resume position; a fresh episode starts at 0.
        val resumeEpisodePos = resumeEpisode?.let { history[it.id] }
            ?.takeIf { it.positionMs > 10_000L && it.fraction < 0.96f }
            ?.positionMs

        // Focus the primary button. Watch history usually arrives just after the item, turning
        // "Play" into "Resume" + "Play from start"; the focused Play button then left the screen
        // and focus fell to "Trailer". Keying on the button kind moves focus to the new primary.
        val hasResume = resumeMovie != null || resumeEpisode != null
        LaunchedEffect(item.id, hasResume) {
            androidx.compose.runtime.withFrameNanos { }
            runCatching { playFocus.requestFocus() }
        }

        Column(Modifier.fillMaxSize().padding(horizontal = 28.dp)) {
            // The page content is inset by 28dp; the bar spans the full width like on every other
            // screen, so the logo and clock line up with Home and Settings.
            NovaTopBar(
                appSettings.clock24h,
                modifier = Modifier.layout { measurable, constraints ->
                    val bleed = 28.dp.roundToPx()
                    val width = constraints.maxWidth + bleed * 2
                    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
                    layout(constraints.maxWidth, placeable.height) { placeable.place(-bleed, 0) }
                },
            )
            val seriesMode = item.kind == VodKind.SERIES && vm.episodes.isNotEmpty()
            Row(Modifier.padding(vertical = if (seriesMode) 6.dp else 10.dp)) {
                PosterCard(
                    item.title,
                    item.year,
                    item.posterUrl,
                    item.rating,
                    resumeMovie?.fraction ?: 0f,
                    onClick = {},
                    focusable = false,
                    posterWidth = if (seriesMode) 92.dp else 140.dp,
                    dateLabel = item.dateLabel(),
                    posterKey = item.id,
                    showCaption = false,
                )
                Spacer(Modifier.width(20.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        item.title,
                        color = colors.onBackground,
                        fontSize = if (seriesMode) 24.sp else 28.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        listOfNotNull(
                            item.dateLabel().ifBlank { null },
                            com.nova.iptv.core.util.RatingFormat.label(item.rating).ifEmpty { null }
                                ?.let { stringResource(R.string.rating_badge, it) },
                            item.durationMin.takeIf { it > 0 }?.let { "$it min" },
                            item.director.takeIf { it.isNotBlank() },
                        ).joinToString("  ·  "),
                        color = colors.muted,
                        fontSize = 13.sp,
                    )
                    if (item.cast.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(item.cast.joinToString(", "), color = colors.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (item.description.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            item.description,
                            color = colors.onBackground,
                            fontSize = 13.sp,
                            maxLines = if (seriesMode) 2 else 8,
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = 18.sp,
                        )
                    }
                    Spacer(Modifier.height(if (seriesMode) 10.dp else 16.dp))
                    Row {
                        when {
                            resumeMovie != null -> {
                                FocusButton(
                                    label = stringResource(R.string.resume),
                                    modifier = Modifier.focusRequester(playFocus),
                                    onClick = { onPlay(PlayTarget.vod(item.id, item.title, item.streamUrl, resumeMs = resumeMovie.positionMs)) },
                                )
                                Spacer(Modifier.width(8.dp))
                                FocusButton(
                                    label = stringResource(R.string.play_from_start),
                                    onClick = { onPlay(PlayTarget.vod(item.id, item.title, item.streamUrl)) },
                                )
                            }
                            resumeEpisode != null -> {
                                FocusButton(
                                    label = stringResource(R.string.resume),
                                    modifier = Modifier.focusRequester(playFocus),
                                    onClick = {
                                        onPlay(
                                            PlayTarget.episode(
                                                resumeEpisode.id,
                                                resumeEpisode.title,
                                                resumeEpisode.streamUrl,
                                                resumeMs = resumeEpisodePos,
                                            ),
                                        )
                                    },
                                )
                                Spacer(Modifier.width(8.dp))
                                FocusButton(
                                    label = stringResource(R.string.play_from_start),
                                    onClick = {
                                        vm.episodes.firstOrNull()?.let { first ->
                                            onPlay(PlayTarget.episode(first.id, first.title, first.streamUrl))
                                        }
                                    },
                                )
                            }
                            else -> FocusButton(label = stringResource(R.string.play), modifier = Modifier.focusRequester(playFocus), onClick = {
                                if (item.kind == VodKind.SERIES) {
                                    vm.episodes.firstOrNull()?.let { first ->
                                        onPlay(PlayTarget.episode(first.id, first.title, first.streamUrl))
                                    }
                                } else {
                                    onPlay(PlayTarget.vod(item.id, item.title, item.streamUrl))
                                }
                            })
                        }
                        Spacer(Modifier.width(8.dp))
                        FocusButton(
                            label = if (vm.trailerBusy) "…" else stringResource(R.string.trailer),
                            onClick = { vm.playTrailer(trailerMissing, trailerOpeningYoutube, trailerYoutubeUnavailable) },
                        )
                        Spacer(Modifier.width(8.dp))
                        FocusButton(label = if (item.watchlist) stringResource(R.string.watchlist_added) else stringResource(R.string.watchlist), onClick = vm::toggleWatchlist)
                        Spacer(Modifier.width(8.dp))
                        FocusButton(label = stringResource(R.string.rate), onClick = { vm.rate(4f) })
                    }
                    if (vm.trailerMessage.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(vm.trailerMessage, color = colors.muted, fontSize = 12.sp)
                    }
                }
            }

            if (item.kind == VodKind.SERIES && vm.episodes.isNotEmpty()) {
                val nowMs = System.currentTimeMillis()
                val upcoming = vm.episodes.filter { it.airMs > nowMs }.minByOrNull { it.airMs }
                if (upcoming != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(
                            R.string.next_episode_on,
                            upcoming.season,
                            upcoming.episode,
                            TimeFmt.day(upcoming.airMs),
                        ),
                        color = colors.accent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                SeriesEpisodeBrowser(
                    episodes = vm.episodes,
                    history = history,
                    resumeSeason = resumeEpisode?.season,
                    seriesDescription = item.description,
                    onPlay = onPlay,
                    modifier = Modifier.weight(1f),
                )
            } else if (vm.similar.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.more_like_this), color = colors.onBackground, fontSize = 16.sp)
                Spacer(Modifier.height(10.dp))
                // One row of whole posters with the title printed on each: the old two-row grid
                // was shorter than a poster, so posters were cropped and their captions cut off.
                val similarRow = androidx.compose.foundation.lazy.rememberLazyListState()
                // TMDB's matches arrive after the catalog-based list and go in front of it. A keyed
                // lazy row keeps its first visible item in place when items are inserted before
                // it, which left the new matches scrolled off to the left; start from the front.
                LaunchedEffect(vm.similar.firstOrNull()?.id) { similarRow.scrollToItem(0) }
                androidx.compose.foundation.lazy.LazyRow(
                    state = similarRow,
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(end = 28.dp, bottom = 8.dp),
                ) {
                    items(vm.similar.size, key = { vm.similar[it].id }, contentType = { "poster" }) { index ->
                        val s = vm.similar[index]
                        PosterCard(
                            title = s.title,
                            year = s.year,
                            posterUrl = s.posterUrl,
                            posterKey = s.id,
                            rating = s.rating,
                            progress = history[s.id]?.fraction ?: 0f,
                            onClick = { onOpen(kind, s.id) },
                            posterWidth = 118.dp,
                            dateLabel = s.dateLabel(),
                            titleOnPoster = true,
                        )
                    }
                }
            }
        }
        vm.currentTrailer?.let { source ->
            androidx.compose.runtime.key(source.kind, source.value) {
                TrailerOverlay(
                    source = source,
                    onClose = vm::closeTrailer,
                    onFailed = { vm.trailerFailed(trailerFailed, trailerOpeningYoutube, trailerYoutubeUnavailable) },
                )
            }
        }
    }
}

/**
 * Season chips + episode list + a description panel that follows focus.
 * Artwork stays on the series header so the right pane can show the plot.
 */
@Composable
private fun SeriesEpisodeBrowser(
    episodes: List<Episode>,
    history: Map<String, WatchHistory>,
    resumeSeason: Int?,
    seriesDescription: String,
    onPlay: (PlayTarget) -> Unit,
    modifier: Modifier = Modifier,
) {
    val seasons = remember(episodes) { episodes.map { it.season }.distinct().sorted() }
    var selectedSeason by rememberSaveable { mutableStateOf(seasons.firstOrNull() ?: 1) }
    var focusedEpisode by remember { mutableStateOf<Episode?>(null) }
    var seasonAutoSet by remember { mutableStateOf(false) }
    // Jump once to the season containing the last partially watched episode.
    LaunchedEffect(resumeSeason, seasons) {
        if (!seasonAutoSet) {
            resumeSeason?.takeIf { it in seasons }?.let { selectedSeason = it }
            if (resumeSeason != null) seasonAutoSet = true
        }
    }
    val seasonEpisodes = remember(episodes, selectedSeason) { episodes.filter { it.season == selectedSeason } }

    Column(modifier.fillMaxHeight()) {
        Spacer(Modifier.height(4.dp))
        TvLazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(end = 12.dp),
        ) {
            items(seasons, key = { it }, contentType = { "season" }) { s ->
                SeasonChip(
                    label = stringResource(R.string.season, s),
                    selected = s == selectedSeason,
                    onClick = {
                        selectedSeason = s
                        focusedEpisode = null
                    },
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.weight(1f)) {
            TvLazyColumn(
                modifier = Modifier.weight(0.56f),
                contentPadding = PaddingValues(bottom = 20.dp),
            ) {
                items(seasonEpisodes, key = { it.id }, contentType = { "episode" }) { ep ->
                    EpisodeRow(
                        episode = ep,
                        state = history[ep.id],
                        selected = (focusedEpisode ?: seasonEpisodes.firstOrNull())?.id == ep.id,
                        onClick = {
                            val resume = history[ep.id]
                                ?.takeIf { it.positionMs > 10_000L && it.fraction < 0.96f }
                                ?.positionMs
                            onPlay(PlayTarget.episode(ep.id, ep.title, ep.streamUrl, resumeMs = resume))
                        },
                        modifier = Modifier.onFocusChanged { if (it.isFocused) focusedEpisode = ep },
                    )
                }
            }
            val currentEpisode = focusedEpisode ?: seasonEpisodes.firstOrNull()
            if (currentEpisode != null) {
                EpisodeInfoPanel(
                    episode = currentEpisode,
                    seriesDescription = seriesDescription,
                    modifier = Modifier.weight(0.44f),
                )
            } else {
                Spacer(Modifier.weight(0.44f))
            }
        }
    }
}

@Composable
private fun SeasonChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalNovaPalette.current
    var focused by remember { mutableStateOf(false) }
    val onTint = inkOn(colors.accent)
    Row(
        modifier
            .focusHighlight(
                focusedScale = 1.02f,
                cornerRadius = 0.dp,
                tint = colors.accent,
                unfocusedTint = if (selected) colors.accent.copy(alpha = 0.26f) else colors.surface2.copy(alpha = 0.5f),
                showBorder = false,
            )
            .clip(RoundedCornerShape(0.dp))
            .dpadClickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = if (focused) onTint else if (selected) colors.onBackground else colors.muted,
            fontSize = 13.sp,
            fontWeight = if (selected || focused) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
private fun EpisodeRow(
    episode: Episode,
    state: WatchHistory?,
    selected: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalNovaPalette.current
    var focused by remember { mutableStateOf(false) }
    val fraction = state?.fraction ?: 0f
    val watched = fraction >= 0.97f
    val partial = !watched && (state?.positionMs ?: 0L) > 10_000L
    Column(
        modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .onFocusChanged { focused = it.isFocused }
            .focusHighlight(
                focusedScale = 1.0f,
                cornerRadius = 0.dp,
                tint = colors.accent.copy(alpha = 0.16f),
                unfocusedTint = if (selected) colors.accent.copy(alpha = 0.08f) else colors.surface2.copy(alpha = 0.30f),
            )
            .clip(RoundedCornerShape(0.dp))
            .dpadClickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.episode_n, episode.episode, episode.title),
                color = if (focused) colors.onBackground else colors.onBackground.copy(alpha = 0.9f),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (episode.airMs > 0L) {
                Spacer(Modifier.width(8.dp))
                Text(
                    if (episode.airMs > System.currentTimeMillis()) {
                        stringResource(R.string.episode_upcoming, TimeFmt.day(episode.airMs))
                    } else {
                        TimeFmt.day(episode.airMs)
                    },
                    color = if (episode.airMs > System.currentTimeMillis()) colors.accent else colors.muted,
                    fontSize = 11.sp,
                    maxLines = 1,
                )
            } else if (episode.durationMin > 0) {
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.runtime_min, episode.durationMin), color = colors.muted, fontSize = 11.sp)
            }
            when {
                watched -> {
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.watched_badge), color = colors.muted, fontSize = 11.sp)
                }
                partial -> {
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.resume), color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        if (episode.description.isNotBlank()) {
            Spacer(Modifier.height(3.dp))
            Text(
                episode.description,
                color = colors.muted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (partial) {
            Spacer(Modifier.height(5.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(colors.surface2),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(fraction)
                        .height(3.dp)
                        .background(colors.accent),
                )
            }
        }
    }
}

@Composable
private fun EpisodeInfoPanel(
    episode: Episode,
    seriesDescription: String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalNovaPalette.current
    val episodePlot = episode.description.trim()
    GlassPanel(modifier.fillMaxHeight().padding(vertical = 2.dp)) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Text(
                stringResource(R.string.season, episode.season) + "  ·  E${episode.episode.toString().padStart(2, '0')}",
                color = colors.accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.6.sp,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                episode.title,
                color = colors.onBackground,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (episode.airMs > 0L) {
                Spacer(Modifier.height(4.dp))
                Text(
                    if (episode.airMs > System.currentTimeMillis()) {
                        stringResource(R.string.episode_upcoming, TimeFmt.day(episode.airMs))
                    } else {
                        TimeFmt.day(episode.airMs)
                    },
                    color = if (episode.airMs > System.currentTimeMillis()) colors.accent else colors.muted,
                    fontSize = 12.sp,
                )
            }
            if (episode.durationMin > 0) {
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.runtime_min, episode.durationMin), color = colors.muted, fontSize = 12.sp)
            }
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(colors.accent.copy(alpha = 0.35f)),
            )
            Spacer(Modifier.height(10.dp))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                if (episodePlot.isNotBlank()) {
                    Text(
                        episodePlot,
                        color = colors.onBackground.copy(alpha = 0.90f),
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                    )
                } else {
                    Text(
                        stringResource(R.string.episode_no_description),
                        color = colors.muted,
                        fontSize = 13.sp,
                    )
                    if (seriesDescription.isNotBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            stringResource(R.string.series_overview_label),
                            color = colors.muted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.6.sp,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            seriesDescription,
                            color = colors.onBackground.copy(alpha = 0.62f),
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.episode_play_hint), color = colors.muted, fontSize = 11.sp)
        }
    }
}




