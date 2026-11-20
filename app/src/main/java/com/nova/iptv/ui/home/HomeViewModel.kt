package com.nova.iptv.ui.home

import kotlinx.coroutines.flow.flow
import com.nova.iptv.domain.smart.TonightPick
import com.nova.iptv.domain.smart.TonightCurator
import com.nova.iptv.domain.smart.liveChannelId
import com.nova.iptv.domain.smart.TimeIntent
import com.nova.iptv.domain.smart.SearchIntent
import com.nova.iptv.domain.smart.SearchKind
import com.nova.iptv.domain.model.StartupMode
import com.nova.iptv.domain.usecase.SearchCatalogUseCase
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.catch
import android.content.Context

import androidx.lifecycle.ViewModel
import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import com.nova.iptv.R
import com.nova.iptv.core.util.GroupOrder
import com.nova.iptv.core.util.CategoryNames
import com.nova.iptv.core.util.ActivePlaylistPolicy
import com.nova.iptv.domain.contract.PlaylistCatalog
import com.nova.iptv.domain.contract.EpgCatalog
import com.nova.iptv.domain.contract.RecordingScheduler
import com.nova.iptv.domain.contract.SettingsAccess
import com.nova.iptv.data.billing.PremiumActionGate
import com.nova.iptv.data.epg.XtreamEpgTime
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.data.playlist.PlaylistRepository
import com.nova.iptv.data.recordings.RecordingRepository
import com.nova.iptv.data.recordings.ReminderRepository
import com.nova.iptv.data.player.TrailerSource
import com.nova.iptv.data.player.YoutubeTrailerPage
import com.nova.iptv.data.remote.ArtworkResolver
import com.nova.iptv.data.remote.XtreamApi
import com.nova.iptv.domain.model.AppSettings
import com.nova.iptv.domain.model.CatalogGroup
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.CatalogSort
import com.nova.iptv.domain.model.HomeCategory
import com.nova.iptv.domain.model.NowNext
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.Program
import com.nova.iptv.domain.model.RecordingStatus
import com.nova.iptv.domain.model.PlaylistType
import com.nova.iptv.domain.model.isXtreamLike
import com.nova.iptv.domain.model.VirtualGroup
import com.nova.iptv.domain.model.VodItem
import com.nova.iptv.domain.model.VodKind
import com.nova.iptv.domain.model.WatchKind
import com.nova.iptv.domain.model.WatchHistory
import com.nova.iptv.domain.model.fraction
import com.nova.iptv.domain.smart.HomeRowFilter
import com.nova.iptv.domain.smart.NewEpisodeDetector
import com.nova.iptv.domain.smart.NewEpisodePick
import com.nova.iptv.domain.smart.NewFromProvider
import com.nova.iptv.domain.model.isContinueCandidate
import com.nova.iptv.domain.monetization.PremiumFeature
import com.nova.iptv.ui.mobile.parental.MobileParentalPolicy
import com.nova.iptv.ui.mobile.parental.asLockSettings
import com.nova.iptv.ui.mobile.parental.asParentalGate
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.SharingCommand
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import com.nova.iptv.core.util.isTvDevice
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import androidx.paging.PagingData
import androidx.paging.cachedIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import javax.inject.Inject

@Immutable
data class GroupItem(val id: String, val label: String, val count: Int, val pinned: Boolean = false)

/** Rows the phone Home Recordings rail shows at most — one screen of cards. */
private const val RECORDINGS_RAIL_LIMIT = 10

private data class RecordingActivity(
    val programIds: Set<String> = emptySet(),
    val recordingNow: Boolean = false,
    val upcoming: List<HomeRecording> = emptyList(),
)

/**
 * One row of the phone Home "Recordings" rail: what is recording now, or what is scheduled next.
 * The recording entity carries no artwork, so the card is text — title plus status.
 */
data class HomeRecording(
    val id: String,
    val title: String,
    val channelId: String,
    val startMs: Long,
    val endMs: Long,
    val recording: Boolean,
    val completed: Boolean = false,
    val fileUri: String? = null,
)

data class HomeUiState(
    val settings: AppSettings = AppSettings(),
    val playlists: List<Playlist> = emptyList(),
    val playlistId: String = "",
    val category: HomeCategory = HomeCategory.LIVE,
    val groupId: String = "all",
    val groups: List<GroupItem> = emptyList(),
    val nowNext: Map<String, NowNext> = emptyMap(),
    val history: List<WatchHistory> = emptyList(),
    val focusedChannelId: String? = null,
    val previewChannel: Channel? = null,
    val activeRecordingProgramIds: Set<String> = emptySet(),
    val recordingInProgress: Boolean = false,
    val firstRun: Boolean = false,
    val isLoading: Boolean = false,
    /**
     * Phone Home spotlight slides (continue watching → live → new title). Always empty for the TV
     * home, which renders its own panes and never reads this.
     */
    val heroSlides: List<HomeHeroSlide> = emptyList(),
    /** Personalised VOD rail; null when the library or the history cannot support one. */
    val becauseYouWatched: BecauseYouWatched? = null,
    /**
     * "Tonight" picks from the viewer's own history and the guide; parental-filtered. Empty hides
     * the rail. Holds more than one row's worth ([TONIGHT_ROW]) so the Live TV / Movies / Series
     * filter still has picks of each type; the mixed row shows the first [TONIGHT_ROW].
     */
    val tonight: List<TonightPick> = emptyList(),
    /** The episode after the last one this viewer finished, or null. */
    val upNext: UpNext? = null,
    /**
     * Rails whose data has been requested. A rail that is not in here is still a placeholder strip on
     * the screen — which is what keeps its own gate reachable, because an item that is never composed
     * never reports itself visible.
     */
    val openRails: Set<HomeRail> = emptySet(),
    /** Genre the rotating movie rail shows today, or null when the library has no genres. */
    val genreMovieRail: String? = null,
    /** Genre the rotating series rail shows today, or null. */
    val genreSeriesRail: String? = null,
    /** Recording and scheduled rows for the Recordings rail; empty when nothing is recording. */
    val recordings: List<HomeRecording> = emptyList(),
)

/** One card of the TV Home "Continue Watching" row. */
sealed interface TvContinueItem {
    val history: WatchHistory

    /** A film or episode in progress. */
    data class Title(override val history: WatchHistory) : TvContinueItem

    /** A live channel watched recently. */
    data class Live(val channel: Channel, override val history: WatchHistory) : TvContinueItem
}

/** What the TV Home tab shows besides Tonight. Empty lists hide their rows. */
@Immutable
data class TvHomeData(
    /** The mixed Continue Watching row (titles plus a few live channels), newest first. */
    val continueItems: List<TvContinueItem> = emptyList(),
    /** Continue Watching per type for the row filter, each up to a full row, newest first. */
    val continueByType: Map<HomeRowFilter, List<TvContinueItem>> = emptyMap(),
    val watchlist: List<VodItem> = emptyList(),
) {
    fun continueFor(filter: HomeRowFilter): List<TvContinueItem> =
        if (filter == HomeRowFilter.ALL) continueItems else continueByType[filter].orEmpty()
}

/** The two discovery rows on both Home screens, built from local data only. Empty lists hide them. */
@Immutable
data class HomeDiscovery(
    val newEpisodes: List<NewEpisodePick> = emptyList(),
    val newFromProvider: List<VodItem> = emptyList(),
)

/** Every TV Home row under one top-bar filter. Empty lists hide their rows. */
@Immutable
data class FilteredHome(
    val continueItems: List<TvContinueItem>,
    val tonight: List<TonightPick>,
    val newEpisodes: List<NewEpisodePick>,
    val watchlist: List<VodItem>,
    val newFromProvider: List<VodItem>,
) {
    val isEmpty: Boolean
        get() = continueItems.isEmpty() && tonight.isEmpty() && newEpisodes.isEmpty() &&
            watchlist.isEmpty() && newFromProvider.isEmpty()

    companion object {
        /**
         * Applies the Live / Movies / Shows filter to all rows together. Rows that cannot hold the
         * type come back empty (Watchlist and New from Provider under Live, New Episodes under Live
         * or Movies); the rest keep only that type, from lists the view model sized per type.
         */
        fun of(filter: HomeRowFilter, tonight: List<TonightPick>, home: TvHomeData, discovery: HomeDiscovery) = FilteredHome(
            continueItems = home.continueFor(filter),
            tonight = tonightRow(tonight, filter),
            newEpisodes = if (filter.includesSeries) discovery.newEpisodes else emptyList(),
            watchlist = home.watchlist.filter { filter.matches(it.kind) },
            newFromProvider = discovery.newFromProvider.filter { filter.matches(it.kind) },
        )
    }
}

/** Tonight's row for [filter]: the first [TONIGHT_ROW] picks of that type. */
fun tonightRow(picks: List<TonightPick>, filter: HomeRowFilter): List<TonightPick> =
    HomeRowFilter.apply(picks, filter, TONIGHT_ROW) { matches(it) }

/**
 * A "Because you watched …" rail. The seed title travels with the items so the row can state its
 * reason instead of appearing as an unexplained list.
 */
data class BecauseYouWatched(
    val seedTitle: String,
    val items: List<VodItem>,
)

/** Which action the Home hero's primary button performs. */
enum class HomeHeroKind { RESUME, LIVE, FEATURED }

/**
 * One Home spotlight slide. The phone hero used to be `movies[0]` — the first row of the provider
 * ordering — which is the same title for every viewer and vanishes while movies load. A slide is
 * resolved from what the viewer actually did: the title they stopped in, the channel they last
 * watched, then a new well-rated title. TV Home does not use this.
 */
data class HomeHeroSlide(
    val id: String,
    val kind: HomeHeroKind,
    val title: String,
    val subtitle: String,
    val imageUrl: String,
    val badge: String = "",
    val progress: Float? = null,
    val vod: VodItem? = null,
    val channel: Channel? = null,
    val history: WatchHistory? = null,
)

/**
 * The spotlight trailer, as the Home screen needs it: either an in-app source is playing, or there is
 * none and the YouTube results page is shown in the same window (which carries its own explicit
 * "Open in YouTube" button). Nothing here ever launches the external app by itself.
 */
data class HeroTrailerUi(
    val visible: Boolean = false,
    val busy: Boolean = false,
    val title: String = "",
    val year: Int? = null,
    val sources: List<TrailerSource> = emptyList(),
    val index: Int = 0,
    /** Set once every in-app source has failed, or when none was found. */
    val searchUrl: String? = null,
) {
    val source: TrailerSource? get() = sources.getOrNull(index)
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val playlists: PlaylistRepository,
    private val epg: EpgCatalog,
    private val settingsRepo: SettingsAccess,
    private val recordings: RecordingRepository,
    private val reminders: ReminderRepository,
    private val premiumActionGate: PremiumActionGate,
    private val xtreamApi: XtreamApi,
    private val streamResolver: com.nova.iptv.data.player.StreamResolver,
    private val artwork: ArtworkResolver,
    private val search: SearchCatalogUseCase,
    private val seriesUpdates: com.nova.iptv.data.playlist.SeriesUpdateStore,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private val category = MutableStateFlow(HomeCategory.LIVE)
    private val groupId = MutableStateFlow("all")

    /**
     * On TV one view model serves the Live, Movies and Series tabs, so each catalog keeps its own
     * folder. With one shared folder, opening a movie folder also restarted the series and channel
     * lists with that folder (three catalog queries per click; on a 66,504-movie playlist the Onn
     * spent seconds on them). A phone screen has its own view model per tab, so there all three
     * follow [groupId] exactly as before.
     */
    private val perCategoryGroups = isTvDevice(context)
    private val movieGroupId = MutableStateFlow("all")
    private val seriesGroupId = MutableStateFlow("all")
    private val liveGroupId = MutableStateFlow("all")

    /** Closed while Home is behind another screen: see [PagingInvalidationGate]. */
    private val catalogGate = com.nova.iptv.data.playlist.PagingInvalidationGate()

    /** Home is (not) on screen: catalog changes made meanwhile reach the grids only when it is back. */
    fun setCatalogVisible(visible: Boolean) = catalogGate.setOpen(visible)
    private val playlistId = MutableStateFlow("")
    private val focused = MutableStateFlow<String?>(null)
    private val previewChannel = MutableStateFlow<Channel?>(null)
    private val nowNext = MutableStateFlow<Map<String, NowNext>>(emptyMap())
    private val isLoading = MutableStateFlow(true)
    private val heroSlides = MutableStateFlow<List<HomeHeroSlide>>(emptyList())
    private val becauseYouWatched = MutableStateFlow<BecauseYouWatched?>(null)
    private val tonight = MutableStateFlow<List<TonightPick>>(emptyList())
    private var tonightJob: Job? = null
    private val upNext = MutableStateFlow<UpNext?>(null)
    private var focusedEpgJob: Job? = null
    private var railEpgJob: Job? = null
    private var heroJob: Job? = null
    private var becauseJob: Job? = null
    private var upNextJob: Job? = null
    private var personalisedRailsRequested = false
    private val openRails = MutableStateFlow<Set<HomeRail>>(emptySet())
    private val shortEpgAttemptedAt = HashMap<String, Long>()
    private val shortEpgLock = Any()
    private val shortEpgPermits = Semaphore(4)

    private val liveGroupCounts = playlistId.flatMapLatest(playlists::channelGroups)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val liveChannelCount = playlistId.flatMapLatest(playlists::channelCount)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    private val liveFavoriteCount = playlistId.flatMapLatest(playlists::favoriteCount)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    private val liveRecentCount = playlistId.flatMapLatest(playlists::recentChannelCount)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    private val cachedHistory = playlists.history(250)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val parentalHistory = combine(cachedHistory, settingsRepo.settings) { history, s ->
        history to s.asLockSettings()
    }.map { (history, lock) ->
        MobileParentalPolicy.filterHistorySuspend(history, lock) { item -> resolveVodFor(item) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val recordingActivity = recordings.observe()
        .map { rows ->
            // One pass for the three things the phone Home needs from these rows: which programmes are
            // spoken for, whether anything is recording right now, and what to show in the rail.
            val active = rows.filter {
                it.status == RecordingStatus.SCHEDULED || it.status == RecordingStatus.RECORDING
            }
            val railItems = rows.filter {
                it.status == RecordingStatus.RECORDING ||
                it.status == RecordingStatus.SCHEDULED ||
                it.status == RecordingStatus.COMPLETED
            }
            RecordingActivity(
                programIds = active.map { it.programId }.toSet(),
                recordingNow = active.any { it.status == RecordingStatus.RECORDING },
                upcoming = railItems
                    .sortedWith(
                        compareByDescending<com.nova.iptv.domain.model.Recording> { it.status == RecordingStatus.RECORDING }
                            .thenByDescending { it.status == RecordingStatus.COMPLETED }
                            .thenBy { it.startMs }
                    )
                    .take(RECORDINGS_RAIL_LIMIT)
                    .map { row ->
                        HomeRecording(
                            id = row.id,
                            title = row.title,
                            channelId = row.channelId,
                            startMs = row.startMs,
                            endMs = row.endMs,
                            recording = row.status == RecordingStatus.RECORDING,
                            completed = row.status == RecordingStatus.COMPLETED,
                            fileUri = row.fileUri,
                        )
                    },
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecordingActivity())
    private val movieQuery = MutableStateFlow("")
    private val movieSort = MutableStateFlow(CatalogSort.PROVIDER)
    private val movieGroups = playlistId.flatMapLatest { playlists.vodGroups(it, VodKind.MOVIE.name) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val movieWatchlistCount = playlistId.flatMapLatest { playlists.watchlistCount(it, VodKind.MOVIE.name) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    private val movieCount = playlistId.flatMapLatest { playlists.vodCount(it, VodKind.MOVIE.name) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    private val seriesQuery = MutableStateFlow("")
    private val seriesSort = MutableStateFlow(CatalogSort.PROVIDER)
    private val seriesGroups = playlistId.flatMapLatest { playlists.vodGroups(it, VodKind.SERIES.name) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val seriesWatchlistCount = playlistId.flatMapLatest { playlists.watchlistCount(it, VodKind.SERIES.name) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    private val seriesCount = playlistId.flatMapLatest { playlists.vodCount(it, VodKind.SERIES.name) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    private val liveQuery = MutableStateFlow("")
    private val liveSort = MutableStateFlow(CatalogSort.PROVIDER)

    val moviesPaging = combine(playlistId, movieGroupId, movieQuery, movieSort) { pid, gid, query, sort ->
        MoviePageRequest(pid, gid, query, sort)
    }.flatMapLatest { request ->
        smartCategoryPaging(request, SearchKind.MOVIE, resolve = { playlists.getVod(it) }) {
            playlists.pagedVod(
                playlistId = request.playlistId,
                kind = VodKind.MOVIE.name,
                genre = request.groupId.removePrefix("genre:").takeIf { request.groupId.startsWith("genre:") },
                continueWatching = request.groupId == "continue",
                watchlist = request.groupId == "watchlist",
                query = request.query,
                sort = request.sort,
                stablePositions = true,
                invalidationGate = catalogGate,
            )
        }
    }.cachedIn(viewModelScope)

    val seriesPaging = combine(playlistId, seriesGroupId, seriesQuery, seriesSort) { pid, gid, query, sort ->
        MoviePageRequest(pid, gid, query, sort)
    }.flatMapLatest { request ->
        smartCategoryPaging(request, SearchKind.SERIES, resolve = { playlists.getVod(it) }) {
            playlists.pagedVod(
                playlistId = request.playlistId,
                kind = VodKind.SERIES.name,
                genre = request.groupId.removePrefix("genre:").takeIf { request.groupId.startsWith("genre:") },
                continueWatching = request.groupId == "continue",
                watchlist = request.groupId == "watchlist",
                query = request.query,
                sort = request.sort,
                stablePositions = true,
                invalidationGate = catalogGate,
            )
        }
    }.cachedIn(viewModelScope)

    val livePaging = combine(playlistId, liveGroupId, liveQuery, liveSort) { pid, gid, query, sort ->
        MoviePageRequest(pid, gid, query, sort)
    }
        .flatMapLatest { request ->
            smartCategoryPaging(request, SearchKind.LIVE, resolve = { playlists.getChannel(it) }) {
                playlists.pagedChannels(request.playlistId, request.groupId, request.query, request.sort)
            }
        }
        .cachedIn(viewModelScope)

    /**
     * The search box in the top bar of Live TV, Movies and Series. A plain title keeps the tab's own
     * paged folder search; a phrase ("90s comedy", "live sports") or a misspelling with few exact
     * matches is answered by [SearchCatalogUseCase.categoryHits] for this tab, on the device and
     * parental-filtered.
     */
    private fun <T : Any> smartCategoryPaging(
        request: MoviePageRequest,
        scope: SearchKind,
        resolve: suspend (String) -> T?,
        normal: () -> Flow<PagingData<T>>,
    ): Flow<PagingData<T>> {
        if (request.query.isBlank() || request.playlistId.isBlank()) return normal()
        return flow {
            val hits = try {
                search.categoryHits(request.playlistId, request.query, scope)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (hits == null) {
                emitAll(normal())
            } else {
                emit(PagingData.from(withContext(Dispatchers.IO) { hits.mapNotNull { resolve(it.id) } }))
            }
        }
    }

    /**
     * Phone Home rails. They deliberately ignore the catalog group filter: `groupId` belongs to the
     * Live / Movies / Series tabs, and Home no longer renders a group picker, so inheriting that
     * selection would filter the rails invisibly. Each tab owns its own ViewModel instance, so these
     * are not extra shared work — they are the same queries without the group clause.
     */
    private val homeMoviesRail = combine(playlistId, movieQuery, movieSort) { pid, query, sort ->
        MoviePageRequest(pid, "all", query, sort)
    }.flatMapLatest { request ->
        playlists.pagedVod(
            playlistId = request.playlistId,
            kind = VodKind.MOVIE.name,
            genre = null,
            continueWatching = false,
            watchlist = false,
            query = request.query,
            sort = request.sort,
        )
    }

    val homeMoviesPaging = gatedRail(HomeRail.MOVIES, homeMoviesRail)

    private val homeSeriesRail = combine(playlistId, seriesQuery, seriesSort) { pid, query, sort ->
        MoviePageRequest(pid, "all", query, sort)
    }.flatMapLatest { request ->
        playlists.pagedVod(
            playlistId = request.playlistId,
            kind = VodKind.SERIES.name,
            genre = null,
            continueWatching = false,
            watchlist = false,
            query = request.query,
            sort = request.sort,
        )
    }

    val homeSeriesPaging = gatedRail(HomeRail.SERIES, homeSeriesRail)

    /**
     * "My List": one paged list across movies **and** series. Gated on the watchlist counts, so an
     * empty list costs one aggregate count instead of a catalog query (and the rail hides itself).
     */
    private val hasAnyWatchlist = combine(movieWatchlistCount, seriesWatchlistCount) { movies, series ->
        movies > 0 || series > 0
    }

    private val homeWatchlistRail = combine(playlistId, hasAnyWatchlist, movieQuery) { pid, hasItems, query ->
        Triple(pid, hasItems, query)
    }.flatMapLatest { (pid, hasItems, query) ->
        if (!hasItems || pid.isBlank()) flowOf(PagingData.empty())
        else playlists.pagedWatchlist(playlistId = pid, query = query, sort = CatalogSort.TITLE)
    }

    val homeWatchlistPaging = gatedRail(HomeRail.MY_LIST, homeWatchlistRail)

    private val homeLiveRail = combine(playlistId, liveQuery, liveSort) { pid, query, sort ->
        MoviePageRequest(pid, "all", query, sort)
    }.flatMapLatest { request ->
        playlists.pagedChannels(request.playlistId, request.groupId, request.query, request.sort)
    }

    val homeLivePaging = gatedRail(HomeRail.LIVE, homeLiveRail)

    /**
     * The rotating genre rails. The pick is per calendar day (see [GenreRailPolicy]) and is read
     * straight off the group census the browser already keeps, so a rail always names a genre the
     * provider carries enough of to fill.
     */
    private val genreMoviePick = movieGroups
        .map { groups -> GenreRailPolicy.pick(groups, GenreRailPolicy.dayIndex(System.currentTimeMillis())) }
        .distinctUntilChanged()
    private val genreSeriesPick = seriesGroups
        .map { groups -> GenreRailPolicy.pick(groups, GenreRailPolicy.dayIndex(System.currentTimeMillis())) }
        .distinctUntilChanged()
    private val genrePicks = combine(genreMoviePick, genreSeriesPick) { movie, series -> movie to series }

    private val homeGenreMovieRail = combine(playlistId, genreMoviePick, movieQuery) { pid, genre, query ->
        Triple(pid, genre, query)
    }.flatMapLatest { (pid, genre, query) ->
        if (genre == null || pid.isBlank()) flowOf(PagingData.empty())
        else playlists.pagedVod(
            playlistId = pid,
            kind = VodKind.MOVIE.name,
            genre = genre,
            continueWatching = false,
            watchlist = false,
            query = query,
            sort = CatalogSort.PROVIDER,
        )
    }

    val homeGenreMoviePaging = gatedRail(HomeRail.GENRE_MOVIES, homeGenreMovieRail)

    private val homeGenreSeriesRail = combine(playlistId, genreSeriesPick, seriesQuery) { pid, genre, query ->
        Triple(pid, genre, query)
    }.flatMapLatest { (pid, genre, query) ->
        if (genre == null || pid.isBlank()) flowOf(PagingData.empty())
        else playlists.pagedVod(
            playlistId = pid,
            kind = VodKind.SERIES.name,
            genre = genre,
            continueWatching = false,
            watchlist = false,
            query = query,
            sort = CatalogSort.PROVIDER,
        )
    }

    val homeGenreSeriesPaging = gatedRail(HomeRail.GENRE_SERIES, homeGenreSeriesRail)

    val liveGroupsFlow = combine(
        combine(liveGroupCounts, liveChannelCount, liveFavoriteCount, liveRecentCount) { groups, all, favs, recent ->
            Triple(groups, Triple(all, favs, recent), Unit)
        },
        settingsRepo.settings,
        playlistId,
    ) { counts, settings, pid ->
        withContext(Dispatchers.Default) {
            val groups = counts.first
            val (all, favs, recent) = counts.second
            val pinnedIds = GroupOrder.pinnedNames(settings.groupOrderJson, GroupOrder.KIND_LIVE, pid).toSet()

            val built = buildList {
                add(GroupItem("favorites", context.getString(R.string.group_favorites), favs))
                add(GroupItem("all", context.getString(R.string.group_all_channels), all))
                add(GroupItem("recent", context.getString(R.string.group_recent), recent))
                groups.forEach { group ->
                    val id = "g:${group.name}"
                    add(GroupItem(id, CategoryNames.display(group.name, settings.normalizeCategoryNames), group.count, pinned = id in pinnedIds))
                }
            }
            GroupOrder.apply(
                built,
                GroupOrder.names(settings.groupOrderJson, GroupOrder.KIND_LIVE, pid),
                pinnedIds,
            ) { it.id }
        }
    }

    val movieGroupsFlow = combine(
        combine(movieGroups, cachedHistory, movieWatchlistCount) { m, h, w -> Triple(m, h, w) },
        settingsRepo.settings,
        playlistId,
        movieCount
    ) { triple, settings, pid, movieTotal ->
        withContext(Dispatchers.Default) {
            val (movies, hist, watchlistCount) = triple
            val kind = VodKind.MOVIE.name
            val continueItem = GroupItem("continue", context.getString(R.string.group_continue), hist.count { it.kind.name == kind })
            val pinnedIds = GroupOrder.pinnedNames(settings.groupOrderJson, GroupOrder.KIND_MOVIES, pid).toSet()
            val built = buildList {
                add(GroupItem("all", context.getString(R.string.group_all), movieTotal))
                add(GroupItem("watchlist", context.getString(R.string.watchlist), watchlistCount))
                movies.forEach {
                    val id = "genre:${it.name}"
                    add(GroupItem(id, CategoryNames.display(it.name, settings.normalizeCategoryNames), it.count, pinned = id in pinnedIds))
                }
            }
            val sorted = GroupOrder.apply(built, GroupOrder.names(settings.groupOrderJson, GroupOrder.KIND_MOVIES, pid), pinnedIds) { it.id }
            listOf(continueItem) + sorted
        }
    }

    val seriesGroupsFlow = combine(
        combine(seriesGroups, cachedHistory, seriesWatchlistCount) { s, h, w -> Triple(s, h, w) },
        settingsRepo.settings,
        playlistId,
        seriesCount
    ) { triple, settings, pid, seriesTotal ->
        withContext(Dispatchers.Default) {
            val (series, hist, watchlistCount) = triple
            val kind = VodKind.SERIES.name
            val continueItem = GroupItem("continue", context.getString(R.string.group_continue), hist.count { it.kind.name == kind })
            val pinnedIds = GroupOrder.pinnedNames(settings.groupOrderJson, GroupOrder.KIND_SERIES, pid).toSet()
            val built = buildList {
                add(GroupItem("all", context.getString(R.string.group_all), seriesTotal))
                add(GroupItem("watchlist", context.getString(R.string.watchlist), watchlistCount))
                series.forEach {
                    val id = "genre:${it.name}"
                    add(GroupItem(id, CategoryNames.display(it.name, settings.normalizeCategoryNames), it.count, pinned = id in pinnedIds))
                }
            }
            val sorted = GroupOrder.apply(built, GroupOrder.names(settings.groupOrderJson, GroupOrder.KIND_SERIES, pid), pinnedIds) { it.id }
            listOf(continueItem) + sorted
        }
    }

    private val watchlistCounts = combine(movieWatchlistCount, seriesWatchlistCount, ::Pair)
    private val vodGroups = combine(
        combine(category, movieGroups, seriesGroups, cachedHistory, watchlistCounts) { cat, movies, series, hist, watchlist ->
            VodGroupSnapshot(cat, movies, series, hist, watchlist)
        },
        settingsRepo.settings,
        playlistId,
        movieCount,
        seriesCount,
    ) { snap, settings, pid, movieTotal, seriesTotal ->
        if (snap.cat != HomeCategory.MOVIES && snap.cat != HomeCategory.SERIES) return@combine emptyList<GroupItem>()
        withContext(Dispatchers.Default) {
            val kind = if (snap.cat == HomeCategory.MOVIES) VodKind.MOVIE.name else VodKind.SERIES.name
            val continueItem = GroupItem("continue", context.getString(R.string.group_continue), snap.hist.count { it.kind.name == kind })
            if (snap.cat == HomeCategory.MOVIES) {
                val pinnedIds = GroupOrder.pinnedNames(
                    settings.groupOrderJson,
                    GroupOrder.KIND_MOVIES,
                    pid,
                ).toSet()
                val built = buildList {
                    // Total from vodCount, not the sum of folders: titles with a
                    // blank category were missing from "All" but still shown.
                    add(GroupItem("all", context.getString(R.string.group_all), movieTotal))
                    add(GroupItem("watchlist", context.getString(R.string.watchlist), snap.watchlist.first))
                    snap.movies.forEach {
                        val id = "genre:${it.name}"
                        add(GroupItem(id, CategoryNames.display(it.name, settings.normalizeCategoryNames), it.count, pinned = id in pinnedIds))
                    }
                }
                val sorted = GroupOrder.apply(
                    built,
                    GroupOrder.names(settings.groupOrderJson, GroupOrder.KIND_MOVIES, pid),
                    pinnedIds,
                ) { it.id }
                return@withContext listOf(continueItem) + sorted
            }
            val pinnedIds = GroupOrder.pinnedNames(
                settings.groupOrderJson,
                GroupOrder.KIND_SERIES,
                pid,
            ).toSet()
            val built = buildList {
                add(GroupItem("all", context.getString(R.string.group_all), seriesTotal))
                add(GroupItem("watchlist", context.getString(R.string.watchlist), snap.watchlist.second))
                snap.series.forEach {
                    val id = "genre:${it.name}"
                    add(GroupItem(id, CategoryNames.display(it.name, settings.normalizeCategoryNames), it.count, pinned = id in pinnedIds))
                }
            }
            val sorted = GroupOrder.apply(
                built,
                GroupOrder.names(settings.groupOrderJson, GroupOrder.KIND_SERIES, pid),
                pinnedIds,
            ) { it.id }
            listOf(continueItem) + sorted
        }
    }

    // Null until the first real group list arrives. An emptyList() placeholder here made Home show
    // "No channels in this group yet / Add a playlist" for the seconds a large catalogue takes to
    // group after launch, because isLoading clears as soon as the playlist id resolves.
    // Built lists always contain the fixed entries (Favorites/All/Recent, Continue/All/Watchlist),
    // so an empty list for these categories means "not computed for this category yet" — e.g.
    // vodGroups still holding its LIVE result right after the remembered category is restored.
    private val groupsFlow: StateFlow<List<GroupItem>?> = combine(category, liveGroupsFlow, vodGroups) { cat, live, vod ->
        when (cat) {
            HomeCategory.LIVE -> live.takeIf { it.isNotEmpty() }
            HomeCategory.MOVIES, HomeCategory.SERIES -> vod.takeIf { it.isNotEmpty() }
            else -> emptyList()
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val state: SubscribedStateFlow<HomeUiState> = DelegatingStateFlow(
        state = MutableStateFlow(HomeUiState()),
        upstream = combine(
            combine(settingsRepo.settings, playlists.playlists(), category, groupId, playlistId) { a, b, c, d, e -> listOf(a, b, c, d, e) },
            combine(
                combine(nowNext, parentalHistory, heroSlides, becauseYouWatched) { a, b, c, d -> listOf(a, b, c, d) },
                combine(focused, previewChannel, recordingActivity, upNext, openRails) { e, f, g, h, i ->
                    listOf(e, f, g, h, i)
                }
            ) { s2a, s2b -> s2a + s2b },
            combine(groupsFlow, isLoading, genrePicks, tonight) { groups, loading, picks, t -> Triple(groups, loading, picks to t) },
        ) { s1, s2, s3 ->
            val settings = s1[0] as AppSettings
            val configuredPlaylists = s1[1] as List<Playlist>
            val pls = configuredPlaylists.filter(Playlist::enabled)
            val cat = s1[2] as HomeCategory
            val gid = s1[3] as String
            val pid = s1[4] as String
            
            val nn = s2[0] as Map<String, NowNext>
            val hist = s2[1] as List<WatchHistory>
            val hero = s2[2] as List<HomeHeroSlide>
            val because = s2[3] as BecauseYouWatched?
            val foc = s2[4] as String?
            val preview = s2[5] as Channel?
            val recordingActivity = s2[6] as RecordingActivity
            val upNext = s2[7] as UpNext?
            val rails = s2[8] as Set<HomeRail>
            
            val groups = s3.first.orEmpty()
            // Still loading while a playlist is selected but its groups have not arrived yet.
            val loading = s3.second || (s3.first == null && pid.isNotBlank())
            val genreRailPicks = s3.third.first
            val tonightPicks = s3.third.second

            HomeUiState(
                settings = settings,
                playlists = pls,
                playlistId = pid,
                category = cat,
                groupId = gid,
                groups = groups,
                nowNext = nn,
                history = hist,
                focusedChannelId = foc,
                previewChannel = preview,
                activeRecordingProgramIds = recordingActivity.programIds,
                recordingInProgress = recordingActivity.recordingNow,
                firstRun = configuredPlaylists.isEmpty() && !loading,
                isLoading = loading,
                heroSlides = hero,
                becauseYouWatched = because,
                tonight = tonightPicks,
                upNext = upNext,
                openRails = rails,
                genreMovieRail = genreRailPicks.first,
                genreSeriesRail = genreRailPicks.second,
                recordings = recordingActivity.upcoming,
            )
        },
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
    )

    interface SubscribedStateFlow<out T> : StateFlow<T> {
        val subscriptionCount: StateFlow<Int>
    }

    private class DelegatingStateFlow<T>(
        private val state: MutableStateFlow<T>,
        upstream: Flow<T>,
        scope: kotlinx.coroutines.CoroutineScope,
        started: SharingStarted,
    ) : SubscribedStateFlow<T>, StateFlow<T> by state {
        override val subscriptionCount: StateFlow<Int> get() = state.subscriptionCount

        init {
            scope.launch {
                started.command(state.subscriptionCount)
                    .distinctUntilChanged()
                    .collectLatest { command ->
                        if (command == SharingCommand.START) {
                            upstream.collect { state.value = it }
                        }
                    }
            }
        }
    }

    init {
        observeTonight()
    }

    init {
        // Restore durable browser state, then continuously reconcile the active
        // playlist. Settings can change while this ViewModel is alive and a
        // deleted playlist must never leave Paging attached to a stale ID.
        viewModelScope.launch {
            // `settings` starts with AppSettings() while DataStore is loading;
            // restoring from that placeholder resets durable browser choices.
            val s = settingsRepo.loadedSettings.filterNotNull().first()
            playlistId.value = s.lastPlaylistId
            movieSort.value = s.movieSort
            seriesSort.value = s.seriesSort
            liveSort.value = s.liveSort
            category.value = when (s.startupMode) {
                // "Home" opens the Home tab; "Live TV" opens the channel list.
                StartupMode.HOME -> HomeCategory.HOME
                StartupMode.LIVE_TV -> HomeCategory.LIVE
                else -> s.lastCategory.takeIf {
                    it in listOf(HomeCategory.HOME, HomeCategory.LIVE, HomeCategory.MOVIES, HomeCategory.SERIES)
                } ?: category.value
            }
            setGroup(s.lastGroup.ifBlank { "all" })

            combine(
                settingsRepo.loadedSettings.filterNotNull(),
                playlists.browsingScopes(),
            ) { current, available ->
                current.lastPlaylistId to available.map { it.id }
            }
                .distinctUntilChanged()
                .collect { (preferredId, availableIds) ->
                    val resolvedId = ActivePlaylistPolicy.resolve(preferredId, availableIds)
                    val previousId = playlistId.value
                    if (previousId != resolvedId) {
                        playlistId.value = resolvedId
                        nowNext.value = emptyMap()
                        focused.value = null
                        previewChannel.value = null
                        if (previousId.isNotBlank()) setGroup("all", allCatalogs = true)
                        refreshNowNext()
                    }
                    if (resolvedId.isNotBlank() && preferredId != resolvedId) {
                        settingsRepo.update { current ->
                            current.copy(lastPlaylistId = resolvedId, lastChannelId = "", lastGroup = "all")
                        }
                    }
                    isLoading.value = false
                }
            }

        // A remembered folder that this section does not have (an id saved from another section,
        // or a folder the provider removed) left no folder selected: no "All · n / total" label,
        // and Left could not open the folder list. Fall back to All once the list has settled;
        // the delay lets a category switch finish before the folders are compared.
        // Only while Home is on screen, so the folder lists are not kept computing behind the player.
        viewModelScope.launch {
            state.subscriptionCount
                .map { it > 0 }
                .distinctUntilChanged()
                .collectLatest { active ->
                    if (!active) return@collectLatest
                    combine(category, groupsFlow, groupId) { cat, groups, gid -> Triple(cat, groups, gid) }
                        .distinctUntilChanged()
                        .collectLatest { (cat, groups, gid) ->
                            if (cat !in listOf(HomeCategory.LIVE, HomeCategory.MOVIES, HomeCategory.SERIES)) return@collectLatest
                            if (groups.isNullOrEmpty() || gid.startsWith("genre:")) return@collectLatest
                            if (groups.any { it.id == gid }) return@collectLatest
                            delay(2_000)
                            if (category.value == cat && groupId.value == gid && groupsFlow.value?.none { it.id == gid } == true) {
                                setGroup("all")
                                settingsRepo.update { it.copy(lastGroup = "all") }
                            }
                        }
                }
        }

        viewModelScope.launch {
            state.subscriptionCount
                .map { it > 0 }
                .distinctUntilChanged()
                .collectLatest { active ->
                    if (active) {
                        while (true) {
                            delay(30_000)
                            refreshNowNext()
                        }
                    }
                }
        }

    }

    /**
     * Opens the rails the list has scrolled near. The caller passes the `LazyColumn` item keys it can
     * see; opening latches, so scrolling back up never re-fetches a page that is already there.
     */
    fun requestRails(visibleKeys: Collection<String>) {
        if (visibleKeys.isEmpty()) return
        val open = RailVisibilityPolicy.openUpTo(visibleKeys)
        if (open.isNotEmpty() && !openRails.value.containsAll(open)) {
            openRails.value = openRails.value + open
        }
    }

    private val heroTrailerState = MutableStateFlow(HeroTrailerUi())

    /** Mobile spotlight trailer. Exposed on its own so the shared Home state stays untouched. */
    val heroTrailer: StateFlow<HeroTrailerUi> get() = heroTrailerState

    /**
     * Resolves the trailer for a spotlight title and plays it in-app. Off unless the viewer turned
     * the setting on; the first source is played, and when there is none the YouTube results page is
     * shown in the same window instead of handing the viewer to another app.
     */
    fun playHeroTrailer(slide: HomeHeroSlide) {
        val vod = slide.vod ?: return
        if (!settingsRepo.settings.value.heroTrailers) return
        if (!HeroTrailerPolicy.eligible(slide)) return
        val current = heroTrailerState.value
        if (current.busy || current.visible) return
        viewModelScope.launch {
            heroTrailerState.value = HeroTrailerUi(
                visible = true,
                busy = true,
                title = vod.title,
                year = vod.year.takeIf { it > 0 },
            )
            val year = vod.year.takeIf { it > 0 }
            val sources = runCatching {
                artwork.resolveTrailers(
                    title = vod.title,
                    year = year,
                    movie = vod.kind == VodKind.MOVIE,
                    tmdbId = vod.tmdbId,
                )
            }.getOrDefault(emptyList())
            heroTrailerState.value = HeroTrailerUi(
                visible = true,
                busy = false,
                title = vod.title,
                year = year,
                sources = sources,
                searchUrl = if (sources.isEmpty()) YoutubeTrailerPage.searchUrl(vod.title, year) else null,
            )
        }
    }

    /** The in-window trailer failed: walk the resolved sources, then show the results page. */
    fun heroTrailerFailed() {
        val current = heroTrailerState.value
        if (current.index < current.sources.lastIndex) {
            heroTrailerState.value = current.copy(index = current.index + 1)
            return
        }
        heroTrailerState.value = current.copy(
            sources = emptyList(),
            index = 0,
            searchUrl = YoutubeTrailerPage.searchUrl(current.title, current.year),
        )
    }

    fun closeHeroTrailer() {
        heroTrailerState.value = HeroTrailerUi()
    }

    /**
     * Defers a rail's collection until [requestRails] opens it. `PagingData` is cold: while the gate
     * is shut the pager is never subscribed, so a rail below the fold costs one empty emission
     * instead of a catalog query — which is the whole point of the performance budget in D.8.
     */
    private fun <T : Any> gatedRail(rail: HomeRail, source: Flow<PagingData<T>>): Flow<PagingData<T>> =
        openRails
            .map { rail in it }
            .distinctUntilChanged()
            .flatMapLatest { open -> if (open) source else flowOf(PagingData.empty()) }
            .cachedIn(viewModelScope)

    /**
     * Starts the phone Home spotlight and the personalised rails.
     *
     * These are demand-driven on purpose: TV Home shares this ViewModel but never reads
     * [HomeUiState.heroSlides] or [HomeUiState.becauseYouWatched], and resolving them costs a VOD
     * catalog query plus a genre census, so TV pays nothing. Safe to call on every screen entry —
     * repeated calls only recompute from the existing signature.
     */
    fun requestPersonalisedRails() {
        if (!personalisedRailsRequested) {
            personalisedRailsRequested = true
            observeHeroSlides()
        }
        recomputeHeroSlides()
        recomputeBecauseYouWatched()
        recomputeUpNext()
    }

    /**
     * Drops one Continue Watching row. Nothing else has to be refreshed by hand: the history flow is
     * already collected into [cachedHistory], and the rails recompute off its count/newest-progress
     * signature, so the card, the spotlight and Up next all move together.
     */
    fun removeFromContinue(entry: WatchHistory) {
        viewModelScope.launch { playlists.removeHistory(entry.id) }
    }

    /**
     * Rebuilds the phone Home spotlight when the active playlist changes, a new title becomes the
     * most recent history entry, or that entry's progress crosses another percent.
     *
     * The progress term matters: finishing an episode updates the row it already has, so a signature
     * made only of "how many rows / which row is first" would never see the change and the Up-next
     * rail would stay empty until something unrelated moved. One percent is coarse enough that
     * playback ticks do not rebuild the rails on every position update.
     */
    private fun observeHeroSlides() {
        viewModelScope.launch {
            combine(playlistId, parentalHistory, settingsRepo.settings) { pid, history, s ->
                val lock = s.asLockSettings()
                val newest = history.firstOrNull {
                    it.kind == WatchKind.MOVIE || it.kind == WatchKind.SERIES
                }
                val signature = "$pid:${lock.parentalEnabled}:${lock.lockedGroups.hashCode()}:${history.size}:${newest?.id.orEmpty()}:${((newest?.fraction ?: 0f) * 100).toInt()}"
                Triple(pid, history, signature)
            }
                .distinctUntilChangedBy { it.third }
                .collect { (_, history, _) ->
                    recomputeHeroSlides(history)
                    recomputeBecauseYouWatched(history)
                    recomputeUpNext(history)
                }
        }
    }

    private fun recomputeHeroSlides(history: List<WatchHistory> = cachedHistory.value) {
        heroJob?.cancel()
        heroJob = viewModelScope.launch {
            val pid = playlistId.value
            if (pid.isBlank()) {
                heroSlides.value = emptyList()
                return@launch
            }
            val lock = settingsRepo.settings.value.asLockSettings()
            val slides = buildList {
                val resume = history.firstOrNull {
                    (it.kind == WatchKind.MOVIE || it.kind == WatchKind.SERIES) && it.isContinueCandidate() &&
                        (!lock.parentalEnabled || resolveVodFor(it)?.let { vod -> !MobileParentalPolicy.isVodLocked(vod, lock) } ?: true)
                }
                if (resume != null) {
                    add(
                        HomeHeroSlide(
                            id = "resume:${resume.id}",
                            kind = HomeHeroKind.RESUME,
                            title = resume.title,
                            subtitle = resumeSubtitle(resume),
                            imageUrl = resume.posterUrl,
                            badge = context.getString(R.string.mobile_home_hero_resume_badge),
                            progress = resume.fraction,
                            history = resume,
                        ),
                    )
                }
                val liveChannel = history
                    .firstOrNull { it.kind == WatchKind.LIVE && it.liveChannelId().isNotBlank() }
                    ?.let { playlists.getChannel(it.liveChannelId()) }
                    ?.takeIf { !lock.parentalEnabled || !MobileParentalPolicy.isLocked(it, lock) }
                if (liveChannel != null) {
                    val now = epg.nowAndNext(liveChannel.id, System.currentTimeMillis())
                    nowNext.value = nowNext.value + (liveChannel.id to now)
                    add(
                        HomeHeroSlide(
                            id = "live:${liveChannel.id}",
                            kind = HomeHeroKind.LIVE,
                            title = liveChannel.name,
                            subtitle = now.now?.title.orEmpty(),
                            imageUrl = liveChannel.logoUrl,
                            badge = context.getString(R.string.live_pill),
                            channel = liveChannel,
                        ),
                    )
                }
                playlists.heroVod(pid, VodKind.MOVIE.name)
                    ?.takeIf { !lock.parentalEnabled || !MobileParentalPolicy.isVodLocked(it, lock) }
                    ?.let { vod ->
                        add(
                            HomeHeroSlide(
                                id = "featured:${vod.id}",
                                kind = HomeHeroKind.FEATURED,
                                title = vod.title,
                                subtitle = featuredSubtitle(vod),
                                imageUrl = vod.backdropUrl.ifEmpty { vod.posterUrl },
                                badge = context.getString(R.string.mobile_home_hero_new_badge),
                                vod = vod,
                            ),
                        )
                    }
            }
            heroSlides.value = slides
        }
    }

    /**
     * Rebuilds "Tonight" when the playlist, the parental settings, the favourites or the shape of
     * the history change, and every [TONIGHT_REFRESH_MS] as the evening moves on. Playback progress
     * ticks do not trigger it (the signature ignores positions).
     */
    private fun observeTonight() {
        viewModelScope.launch {
            val ticker = flow {
                while (true) {
                    emit(Unit)
                    delay(TONIGHT_REFRESH_MS)
                }
            }
            // Saving a title or a favourite changes the picks too, not only new history.
            val saved = combine(watchlistCounts, liveFavoriteCount) { counts, favorites ->
                listOf(counts.first, counts.second, favorites).joinToString(":")
            }
            combine(playlistId, parentalHistory, settingsRepo.settings, saved, ticker) { pid, history, s, savedSig, _ ->
                val lock = s.asLockSettings()
                val signature = "$pid:${lock.parentalEnabled}:${lock.lockedGroups.hashCode()}:" + savedSig + ":" +
                    history.take(TONIGHT_HISTORY).joinToString(",") { it.id }
                Triple(pid, history, signature + ":" + System.currentTimeMillis() / TONIGHT_REFRESH_MS)
            }
                .distinctUntilChangedBy { it.third }
                .collectLatest { (pid, history, _) -> recomputeTonight(pid, history) }
        }
    }

    /**
     * On-device "Tonight" picks ([TonightCurator]): the guide for the viewer's favourite and recently
     * watched channels, plus titles similar to what they finish, ranked by their own history. Every
     * candidate passes [MobileParentalPolicy] first, so locked channels, groups and genres never
     * appear while parental controls are on. Nothing leaves the device and nothing is logged.
     */
    private suspend fun recomputeTonight(pid: String, history: List<WatchHistory>) {
        if (pid.isBlank()) {
            tonight.value = emptyList()
            return
        }
        val picks = runCatching {
            withContext(Dispatchers.IO) {
                val lock = settingsRepo.settings.value.asLockSettings()
                val now = System.currentTimeMillis()
                val windowEnd = SearchIntent(raw = "", keywordQuery = "", timeIntent = TimeIntent.TONIGHT)
                    .timeWindow(now, java.time.ZoneId.systemDefault())!!.last
                val favorites = playlists.favorites(pid).first().take(TONIGHT_CHANNELS)
                val watched = history.asSequence()
                    .filter { it.kind == WatchKind.LIVE }
                    .map { it.liveChannelId() }
                    .filter(String::isNotBlank)
                    .distinct()
                    .take(TONIGHT_CHANNELS)
                    .toList()
                    .mapNotNull { playlists.getChannel(it) }
                val channels = (favorites + watched).distinctBy { it.id }.take(TONIGHT_CHANNELS)
                val programs = channels.flatMap { ch -> epg.programsFor(ch.id, now, windowEnd).map { ch to it } }
                // No guide for these channels: the curator falls back to the channels themselves,
                // plus a few from the channel groups this viewer watches most.
                val groupChannels = if (programs.isNotEmpty()) emptyList() else {
                    watched.groupingBy { it.groupName }.eachCount().entries
                        .sortedByDescending { it.value }
                        .take(TONIGHT_GROUPS)
                        .flatMap { (group, _) ->
                            playlists.channelsByGroup(pid, group).first().filterNot { it.hidden }.take(TONIGHT_PER_GROUP)
                        }
                }
                val watchlist = loadWatchlist(pid, lock, TONIGHT_WATCHLIST)
                val historyVod = history.asSequence()
                    .filter { it.kind == WatchKind.MOVIE || it.kind == WatchKind.SERIES }
                    .take(TONIGHT_HISTORY)
                    .toList()
                    .mapNotNull { h -> resolveVodFor(h)?.let { h.targetId to it } }
                    .toMap()
                val vodCandidates = historyVod.values.distinctBy { it.id }.take(TONIGHT_SEEDS)
                    .flatMap { playlists.similarVod(it, TONIGHT_SIMILAR) }
                val gate = lock.asParentalGate()
                TonightCurator.curate(
                    TonightCurator.Input(
                        nowMs = now,
                        windowEndMs = windowEnd,
                        programs = programs,
                        vodCandidates = vodCandidates,
                        history = history,
                        historyVod = historyVod,
                        parental = gate,
                        channels = channels + groupChannels,
                        watchlist = watchlist,
                        limit = TONIGHT_POOL,
                    ),
                )
            }
        }.getOrElse { if (it is kotlinx.coroutines.CancellationException) throw it else emptyList() }
        tonight.value = picks
    }

    /** Saved titles, newest first as stored, without anything parental controls lock. */
    private suspend fun loadWatchlist(
        pid: String,
        lock: com.nova.iptv.ui.mobile.parental.LockSettings,
        limit: Int,
    ): List<VodItem> =
        playlists.watchlistIds(pid).asSequence().take(limit * 2).toList()
            .mapNotNull { playlists.getVod(it) }
            .filterNot { MobileParentalPolicy.isVodLocked(it, lock) }
            .take(limit)

    /**
     * Rows for the TV Home tab: Continue Watching (titles in progress plus the last few live
     * channels) and the Watchlist. Built from [parentalHistory], so locked titles never appear, and
     * locked channels and saved titles are filtered here too.
     */
    val tvHome: StateFlow<TvHomeData> = combine(
        playlistId,
        parentalHistory,
        settingsRepo.settings.map { it.parentalEnabled to it.lockedGroups }.distinctUntilChanged(),
        watchlistCounts,
    ) { pid, history, _, _ -> pid to history }
        .map { (pid, history) ->
            val lock = settingsRepo.settings.value.asLockSettings()
            if (pid.isBlank()) return@map TvHomeData()
            withContext(Dispatchers.IO) {
                val titles = ContinueWatchingPolicy.rail(history).map { TvContinueItem.Title(it) }
                // A full row of channels for the Live TV filter; the mixed row keeps only a few.
                val live = history.asSequence()
                    .filter { it.kind == WatchKind.LIVE && it.liveChannelId().isNotBlank() }
                    .distinctBy { it.liveChannelId() }
                    .take(TV_HOME_CONTINUE * 2)
                    .toList()
                    .mapNotNull { h ->
                        playlists.getChannel(h.liveChannelId())
                            ?.takeUnless { it.hidden || MobileParentalPolicy.isLocked(it, lock) }
                            ?.let { TvContinueItem.Live(it, h) }
                    }
                    .take(TV_HOME_CONTINUE)
                val byType = HomeRowFilter.BUTTONS.associateWith { filter ->
                    if (filter == HomeRowFilter.LIVE) live
                    else titles.filter { filter.matches(it.history) }.take(TV_HOME_CONTINUE)
                }
                TvHomeData(
                    continueItems = (titles + live.take(TV_HOME_LIVE)).sortedByDescending { it.history.watchedAt }.take(TV_HOME_CONTINUE),
                    continueByType = byType,
                    watchlist = loadWatchlist(pid, lock, TV_HOME_WATCHLIST),
                )
            }
        }
        .catch { emit(TvHomeData()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TvHomeData())

    /**
     * "New Episodes" and "New from Provider", for both Home screens. Computed from Room only (watch
     * history, stored episode lists, catalogue `addedMs`): opening Home never goes to the network.
     * Episode lists of followed series are kept current by the playlist refresh
     * ([com.nova.iptv.data.playlist.NewEpisodeRefresher]). Every series and title passes
     * [MobileParentalPolicy] first. Playback progress does not rebuild it, only the history's shape
     * (and a finished episode).
     */
    val discovery: StateFlow<HomeDiscovery> = combine(
        playlistId,
        parentalHistory,
        settingsRepo.settings.map { it.parentalEnabled to it.lockedGroups }.distinctUntilChanged(),
        isLoading,
    ) { pid, history, parental, loading ->
        val shape = history.take(DISCOVERY_HISTORY).joinToString(",") { it.id + ":" + (it.fraction >= 0.9f) }
        Triple(pid, history, "$pid:$loading:${parental.hashCode()}:$shape")
    }
        .distinctUntilChangedBy { it.third }
        .map { (pid, history, _) ->
            if (pid.isBlank()) return@map HomeDiscovery()
            withContext(Dispatchers.IO) { buildDiscovery(pid, history) }
        }
        .catch { emit(HomeDiscovery()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeDiscovery())

    private suspend fun buildDiscovery(pid: String, history: List<WatchHistory>): HomeDiscovery {
        val lock = settingsRepo.settings.value.asLockSettings()
        val gate = lock.asParentalGate()
        // Series the viewer watched, most recent first, with their history rows.
        val seriesRows = LinkedHashMap<String, MutableList<WatchHistory>>()
        val episodeSeries = HashMap<String, String>()
        for (entry in history) {
            if (entry.kind != WatchKind.SERIES) continue
            val seriesId = entry.seriesId.ifBlank {
                episodeSeries.getOrPut(entry.targetId) { playlists.getEpisode(entry.targetId)?.seriesId.orEmpty() }
            }
            if (seriesId.isBlank()) continue
            if (seriesId !in seriesRows && seriesRows.size >= DISCOVERY_SERIES) continue
            seriesRows.getOrPut(seriesId) { ArrayList() } += entry
        }
        val stamps = seriesUpdates.stamps(seriesRows.keys)
        val progress = seriesRows.mapNotNull { (seriesId, rows) ->
            val series = playlists.getVod(seriesId) ?: return@mapNotNull null
            NewEpisodeDetector.SeriesProgress(
                series = series,
                episodes = playlists.episodes(seriesId).first(),
                history = rows,
                providerUpdatedMs = stamps[seriesId] ?: 0L,
            )
        }
        val newEpisodes = NewEpisodeDetector.detect(progress, gate, DISCOVERY_ROW)
        val watchedIds = HashSet<String>()
        history.forEach { if (it.kind == WatchKind.MOVIE) watchedIds += it.targetId }
        watchedIds += seriesRows.keys
        val newFromProvider = NewFromProvider.rank(
            NewFromProvider.Input(
                nowMs = System.currentTimeMillis(),
                sources = playlists.newFromProviderSources(pid, NEW_FROM_PROVIDER_PER_KIND),
                parental = gate,
                watchedIds = watchedIds,
                limit = NEW_FROM_PROVIDER_ROW,
            ),
        )
        return HomeDiscovery(newEpisodes, newFromProvider)
    }

    /**
     * "Because you watched X" for the most recent VOD history entry that still resolves to a catalog
     * row. Hidden (null) when the library is too small for a rail, and the reason is part of the
     * payload so the title can name the seed.
     */
    private fun recomputeBecauseYouWatched(history: List<WatchHistory> = cachedHistory.value) {
        becauseJob?.cancel()
        becauseJob = viewModelScope.launch {
            val pid = playlistId.value
            if (pid.isBlank()) {
                becauseYouWatched.value = null
                return@launch
            }
            val seed = history.firstOrNull {
                it.kind == WatchKind.MOVIE || it.kind == WatchKind.SERIES
            }
            val seedItem = seed?.let { history -> resolveVodFor(history) }
            val lock = settingsRepo.settings.value.asLockSettings()
            if (seedItem == null || (lock.parentalEnabled && MobileParentalPolicy.isVodLocked(seedItem, lock))) {
                becauseYouWatched.value = null
                return@launch
            }
            val items = playlists.similarVod(seedItem, BECAUSE_LIMIT)
            becauseYouWatched.value = if (items.size >= BECAUSE_MIN_ITEMS) {
                BecauseYouWatched(seedItem.title.ifBlank { seed?.title.orEmpty() }, items)
            } else {
                null
            }
        }
    }

    /**
     * The series (or movie) a history row belongs to. Series history stores the *episode* id in
     * `targetId`, so the catalog lookup has to go through the episode table — without this the
     * "Because you watched" rail silently never appeared for anything but movies.
     */
    private suspend fun resolveVodFor(history: WatchHistory): VodItem? {
        history.seriesId.takeIf { it.isNotBlank() }?.let { id ->
            playlists.getVod(id)?.let { return it }
        }
        playlists.getVod(history.targetId)?.let { return it }
        val seriesId = playlists.getEpisode(history.targetId)?.seriesId ?: return null
        return playlists.getVod(seriesId)
    }

    /**
     * "Up next": the episode following the last one this viewer finished. Resolved only when the
     * phone Home asks (see [requestPersonalisedRails]), and null for mid-episode progress, the last
     * episode of a series, or a series the catalog no longer holds.
     */
    private fun recomputeUpNext(history: List<WatchHistory> = cachedHistory.value) {
        upNextJob?.cancel()
        upNextJob = viewModelScope.launch {
            val candidate = UpNextPolicy.candidate(history) { episodeId ->
                playlists.getEpisode(episodeId)?.seriesId
            }
            if (candidate == null) {
                upNext.value = null
                return@launch
            }
            val episodes = playlists.episodes(candidate.seriesId).first()
            val next = UpNextPolicy.next(candidate.entry, episodes)
            if (next == null) {
                upNext.value = null
                return@launch
            }
            val series = playlists.getVod(candidate.seriesId)
            val lock = settingsRepo.settings.value.asLockSettings()
            if (lock.parentalEnabled && series != null && MobileParentalPolicy.isVodLocked(series, lock)) {
                upNext.value = null
                return@launch
            }
            upNext.value = UpNext(
                seriesId = candidate.seriesId,
                seriesTitle = series?.title?.takeIf(String::isNotBlank)
                    ?: candidate.entry.title.ifBlank { next.title },
                posterUrl = series?.posterUrl?.takeIf(String::isNotBlank)
                    ?: candidate.entry.posterUrl,
                episode = next,
            )
        }
    }

    private fun resumeSubtitle(history: WatchHistory): String {
        val minutesLeft = if (history.durationMs > history.positionMs) {
            ((history.durationMs - history.positionMs) / 60_000L).toInt()
        } else {
            0
        }
        return buildList {
            // The player records the label as "S2:E4" in `subtitle`, so the explicit fields are not
            // the only place an episode number can come from.
            UpNextPolicy.seasonEpisodeOf(history)?.let { (season, episode) ->
                add(context.getString(R.string.mobile_home_season_episode, season, episode))
            }
            if (minutesLeft > 0) add(context.getString(R.string.mobile_home_minutes_left, minutesLeft))
        }.joinToString(" · ")
    }

    private fun featuredSubtitle(vod: VodItem): String = buildList {
        if (vod.year > 0) add(vod.year.toString())
        vod.genres.take(2).takeIf { it.isNotEmpty() }?.let { add(it.joinToString(", ")) }
        com.nova.iptv.core.util.RatingFormat.label(vod.rating).takeIf { it.isNotEmpty() }
            ?.let { add(context.getString(R.string.rating_badge, it)) }
    }.joinToString(" · ")

    /**
     * The phone Home rail has no focus to drive EPG lookups (that is how TV Home fills its cells),
     * so the rail asks for its visible channels in one debounced batch. Database-only on purpose: a
     * rail must never fire dozens of provider EPG requests while the user is scrolling, and the
     * cards render without a programme rather than waiting for one.
     */
    fun prefetchRailEpg(channelIds: List<String>) {
        val missing = channelIds.asSequence()
            .filter { it.isNotBlank() && !hasUsableEpg(it) && !nowNext.value.containsKey(it) }
            .take(RAIL_EPG_LIMIT)
            .toList()
        if (missing.isEmpty()) return
        railEpgJob?.cancel()
        railEpgJob = viewModelScope.launch {
            delay(250)
            missing.forEach { id ->
                if (!hasUsableEpg(id) && !nowNext.value.containsKey(id)) {
                    loadEpg(id, allowProviderLookup = false)
                }
            }
        }
    }

    private suspend fun refreshNowNext() {
        if (playlistId.value.isBlank()) return
        val ch = playlists.snapshotChannelsLimited(playlistId.value, 80)
        val now = System.currentTimeMillis()
        val map = LinkedHashMap<String, NowNext>()
        ch.forEach { map[it.id] = epg.nowAndNext(it.id, now) }
        // Never discard rows prefetched for the currently visible category.
        // Replacing the map here made EPG cells briefly turn into "No info"
        // every 30 seconds until focus caused another database lookup.
        nowNext.value = nowNext.value + map
    }

    /**
     * Sets the selected folder. On TV only the current tab's catalog list takes it (see
     * [perCategoryGroups]); on a phone, or with [allCatalogs], every list does.
     */
    private fun setGroup(id: String, allCatalogs: Boolean = false) {
        groupId.value = id
        if (!perCategoryGroups || allCatalogs) {
            movieGroupId.value = id
            seriesGroupId.value = id
            liveGroupId.value = id
            return
        }
        when (category.value) {
            HomeCategory.MOVIES -> movieGroupId.value = id
            HomeCategory.SERIES -> seriesGroupId.value = id
            HomeCategory.LIVE -> liveGroupId.value = id
            else -> Unit
        }
    }

    fun selectCategory(cat: HomeCategory) {
        if (category.value == cat) return
        category.value = cat
        setGroup("all")
        viewModelScope.launch {
            settingsRepo.update { it.copy(lastCategory = cat, lastGroup = "all") }
        }
    }

    fun selectGroup(id: String) {
        if (groupId.value == id) return
        setGroup(id)
        viewModelScope.launch { settingsRepo.update { it.copy(lastGroup = id) } }
    }

    fun saveGroupOrder(ids: List<String>) {
        val kind = when (category.value) {
            HomeCategory.LIVE -> GroupOrder.KIND_LIVE
            HomeCategory.MOVIES -> GroupOrder.KIND_MOVIES
            HomeCategory.SERIES -> GroupOrder.KIND_SERIES
            else -> return
        }
        val pid = playlistId.value
        if (pid.isBlank()) return
        viewModelScope.launch {
            settingsRepo.update { current ->
                current.copy(groupOrderJson = GroupOrder.put(current.groupOrderJson, kind, pid, ids))
            }
        }
    }

    fun openLiveFavorites() {
        category.value = HomeCategory.LIVE
        setGroup("favorites")
        viewModelScope.launch {
            settingsRepo.update { it.copy(lastCategory = HomeCategory.LIVE, lastGroup = "favorites") }
        }
    }

    fun focusChannel(id: String?) {
        focused.value = id
        // Focus movement is always immediate. Guide lookup follows after a very
        // short settle period and a newer D-pad move cancels the previous lookup.
        focusedEpgJob?.cancel()
        if (id == null || hasUsableEpg(id)) return
        focusedEpgJob = viewModelScope.launch {
            delay(90)
            loadEpg(id)
        }
    }

    fun prefetchChannelEpg(id: String) {
        if (hasUsableEpg(id) || nowNext.value.containsKey(id)) return
        viewModelScope.launch { loadEpg(id) }
    }

    /**
     * One EPG lookup for [id], with the provider short-EPG fallback for Xtream providers that ship
     * no guide. The phone rail passes `allowProviderLookup = false`.
     */
    private suspend fun loadEpg(id: String, allowProviderLookup: Boolean = true) {
        var value = epg.nowAndNext(id, System.currentTimeMillis())
        if (allowProviderLookup && value.now == null && value.next == null) {
            fetchXtreamShortEpg(id)
            value = epg.nowAndNext(id, System.currentTimeMillis())
        }
        nowNext.value = nowNext.value + (id to value)
    }

    fun recordProgram(channel: Channel, program: Program) = viewModelScope.launch {
        if (!premiumActionGate.allow(PremiumFeature.SCHEDULED_RECORDING)) return@launch
        val active = recordings.activeFor(channel.id, program.id)
        if (active != null) return@launch
        recordings.schedule(program, channel.id, program.title)
            .onSuccess {
                if (!recordings.hasExactAlarmAccess()) {
                    android.widget.Toast.makeText(
                        context,
                        context.getString(com.nova.iptv.R.string.rec_schedule_best_effort),
                        android.widget.Toast.LENGTH_LONG,
                    ).show()
                }
            }
            .onFailure { err ->
                val text = when (err.message) {
                    "busy" -> context.getString(com.nova.iptv.R.string.rec_busy)
                    "no_space" -> context.getString(com.nova.iptv.R.string.rec_no_space)
                    else -> context.getString(com.nova.iptv.R.string.rec_failed)
                }
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_LONG).show()
                }
            }
    }

    fun stopRecording(channel: Channel, program: Program) = viewModelScope.launch {
        recordings.activeFor(channel.id, program.id)?.let { recordings.stop(it.id) }
    }

    fun remindProgram(channel: Channel, program: Program) = viewModelScope.launch {
        if (!premiumActionGate.allow(PremiumFeature.PROGRAM_REMINDERS)) return@launch
        val result = reminders.schedule(
            programStartMs = program.startMs,
            title = program.title,
            channelName = channel.name,
            channelId = channel.id,
            programId = program.id,
        )
        val exactAccess = recordings.hasExactAlarmAccess()
        val notificationAccess = reminders.notificationsEnabled()
        val message = if (result.isSuccess && !notificationAccess) {
            context.getString(com.nova.iptv.R.string.reminder_scheduled_notifications_disabled)
        } else if (result.isSuccess && exactAccess) {
            context.getString(com.nova.iptv.R.string.reminder_scheduled)
        } else if (result.isSuccess) {
            context.getString(com.nova.iptv.R.string.reminder_scheduled_best_effort)
        } else {
            context.getString(com.nova.iptv.R.string.reminder_schedule_failed)
        }
        android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
    }

    fun allowCatchup(): Boolean = premiumActionGate.allow(PremiumFeature.CATCH_UP)

    private fun hasUsableEpg(id: String, now: Long = System.currentTimeMillis()): Boolean {
        val value = nowNext.value[id] ?: return false
        return value.now?.isNow(now) == true || value.next?.endMs?.let { it > now } == true
    }

    private suspend fun fetchXtreamShortEpg(channelId: String) {
        val now = System.currentTimeMillis()
        val skip = synchronized(shortEpgLock) {
            val lastAttempt = shortEpgAttemptedAt[channelId] ?: 0L
            if (now - lastAttempt < 15 * 60_000L) {
                true
            } else {
                shortEpgAttemptedAt[channelId] = now
                false
            }
        }
        if (skip) return
        shortEpgPermits.withPermit {
            val channel = playlists.getChannel(channelId) ?: return@withPermit
            val streamId = channel.xtreamStreamId.takeIf { it.isNotBlank() } ?: return@withPermit
            val playlist = playlists.getPlaylist(channel.playlistId)?.takeIf { it.type.isXtreamLike }
                ?: return@withPermit
            val password = playlists.resolvedPassword(playlist).takeIf { it.isNotBlank() } ?: return@withPermit
            val api = "${playlist.url.trim().trimEnd('/')}/player_api.php"
            val response = runCatching {
                xtreamApi.simpleEpg(api, playlist.username.trim(), password.trim(), streamId = streamId)
            }.recoverCatching {
                xtreamApi.shortEpg(api, playlist.username.trim(), password.trim(), streamId = streamId)
            }.getOrNull() ?: return@withPermit
            val programs = response.listings.orEmpty().mapNotNull { listing ->
                val start = XtreamEpgTime.parse(listing.startTs, listing.start)
                val end = XtreamEpgTime.parse(listing.stopTs, listing.end ?: listing.stop)
                if (start <= 0L || end <= start) return@mapNotNull null
                Program(
                    id = "xtream:${channel.id}:$start",
                    channelId = channel.id,
                    title = decodeXtreamEpgText(listing.title).ifBlank { context.getString(R.string.program_info) },
                    description = decodeXtreamEpgText(listing.description),
                    startMs = start,
                    endMs = end,
                    catchup = channel.catchup && end < now,
                )
            }
            if (programs.isNotEmpty()) epg.ingestPrograms(programs)
        }
    }

    private fun decodeXtreamEpgText(value: String?): String {
        val raw = value.orEmpty()
        if (raw.isBlank()) return ""
        return runCatching {
            val decoded = android.util.Base64.decode(raw, android.util.Base64.DEFAULT).decodeToString()
            decoded.takeIf { text -> text.all { !it.isISOControl() || it in "\n\r\t" } } ?: raw
        }.getOrDefault(raw)
    }

    fun updateMovieBrowser(query: String, sort: CatalogSort) {
        if (movieQuery.value != query) movieQuery.value = query
        if (movieSort.value != sort) {
            movieSort.value = sort
            viewModelScope.launch { settingsRepo.update { it.copy(movieSort = sort) } }
        }
    }

    fun updateSeriesBrowser(query: String, sort: CatalogSort) {
        if (seriesQuery.value != query) seriesQuery.value = query
        if (seriesSort.value != sort) {
            seriesSort.value = sort
            viewModelScope.launch { settingsRepo.update { it.copy(seriesSort = sort) } }
        }
    }

    fun updateLiveBrowser(query: String, sort: CatalogSort) {
        if (liveQuery.value != query) liveQuery.value = query
        if (liveSort.value != sort) {
            liveSort.value = sort
            viewModelScope.launch { settingsRepo.update { it.copy(liveSort = sort) } }
        }
    }

    private var previewResolveJob: Job? = null

    fun selectPreviewChannel(id: String) {
        focusChannel(id)
        previewResolveJob?.cancel()
        previewResolveJob = viewModelScope.launch {
            delay(200L)
            val ch = playlists.getChannel(id)
            if (focused.value == id) {
                if (ch != null) {
                    val pl = playlists.getPlaylist(ch.playlistId)
                    val resolvedUrl = runCatching { streamResolver.resolveUrl(pl, ch.streamUrl) }.getOrNull() ?: ch.streamUrl
                    previewChannel.value = ch.copy(streamUrl = resolvedUrl)
                } else {
                    previewChannel.value = null
                }
            }
        }
    }

    /**
     * Back from fullscreen after a zap: the demoted player is still showing [id]. Point the
     * preview at it directly. Unlike [selectPreviewChannel] this does not depend on which row
     * has focus, because focus is restored to the row the user originally opened.
     */
    fun adoptWatchedPreviewChannel(id: String) {
        if (previewChannel.value?.id == id) return
        previewResolveJob?.cancel()
        previewResolveJob = viewModelScope.launch {
            val ch = playlists.getChannel(id) ?: return@launch
            val pl = playlists.getPlaylist(ch.playlistId)
            val resolvedUrl = runCatching { streamResolver.resolveUrl(pl, ch.streamUrl) }.getOrNull() ?: ch.streamUrl
            previewChannel.value = ch.copy(streamUrl = resolvedUrl)
        }
    }

    fun toggleFavorite(id: String) = viewModelScope.launch { playlists.toggleFavorite(id) }

    fun hideChannel(id: String) = viewModelScope.launch { playlists.hideChannel(id) }

    fun assignEpg(channelId: String, xmltvId: String) = viewModelScope.launch {
        playlists.setEpgId(channelId, xmltvId)
    }

    fun searchEpgNames(q: String, onResult: (List<Pair<String, String>>) -> Unit) = viewModelScope.launch {
        onResult(epg.searchXmltvNames(q))
    }

    val virtualGroups: StateFlow<List<VirtualGroup>> = playlists.virtualGroups()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun channelVirtualGroupIds(channelId: String): Flow<List<String>> =
        playlists.channelVirtualGroupIds(channelId)

    fun setChannelNumber(channelId: String, number: Int?) = viewModelScope.launch {
        playlists.setChannelNumber(channelId, number)
    }

    fun toggleChannelInVirtualGroup(groupId: String, channelId: String, playlistId: String, isMember: Boolean) = viewModelScope.launch {
        if (isMember) {
            playlists.addChannelToVirtualGroup(groupId, channelId, playlistId)
        } else {
            playlists.removeChannelFromVirtualGroup(groupId, channelId)
        }
    }

    fun createVirtualGroup(name: String, channelId: String, playlistId: String) = viewModelScope.launch {
        val groupId = playlists.createVirtualGroup(name)
        playlists.addChannelToVirtualGroup(groupId, channelId, playlistId)
    }
}

/** Channels whose EPG the phone Home rail asks for in one batch; the rail is ~7 cards wide. */
private const val RAIL_EPG_LIMIT = 20

/** "Because you watched …" sizes: below the minimum the rail is not worth a row. */
private const val BECAUSE_LIMIT = 12

private const val TONIGHT_REFRESH_MS = 15 * 60_000L
private const val TONIGHT_CHANNELS = 30
private const val TONIGHT_HISTORY = 20
private const val TONIGHT_SEEDS = 3
private const val TONIGHT_SIMILAR = 12
private const val TONIGHT_WATCHLIST = 20
private const val TONIGHT_GROUPS = 2
private const val TONIGHT_PER_GROUP = 8
private const val TV_HOME_LIVE = 4
private const val TV_HOME_CONTINUE = 15
private const val TV_HOME_WATCHLIST = 30

/** Picks on one Tonight row; the curator returns [TONIGHT_POOL] so every filter has a full row. */
const val TONIGHT_ROW = 12
private const val TONIGHT_POOL = 36
private const val DISCOVERY_HISTORY = 40
private const val DISCOVERY_SERIES = 20
private const val DISCOVERY_ROW = 12
private const val NEW_FROM_PROVIDER_PER_KIND = 40
private const val NEW_FROM_PROVIDER_ROW = 20
private const val BECAUSE_MIN_ITEMS = 6

private data class VodGroupSnapshot(
    val cat: HomeCategory,
    val movies: List<CatalogGroup>,
    val series: List<CatalogGroup>,
    val hist: List<WatchHistory>,
    val watchlist: Pair<Int, Int>,
)

private data class MoviePageRequest(
    val playlistId: String,
    val groupId: String,
    val query: String,
    val sort: CatalogSort,
)
