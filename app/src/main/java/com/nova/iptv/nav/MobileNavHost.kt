package com.nova.iptv.nav

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Event
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.paging.compose.collectAsLazyPagingItems
import com.nova.iptv.R
import com.nova.iptv.data.recordings.ReminderLaunch
import com.nova.iptv.domain.model.AppSettings
import com.nova.iptv.domain.model.HomeCategory
import com.nova.iptv.domain.model.VodKind
import com.nova.iptv.ui.guide.GuideViewModel
import com.nova.iptv.ui.home.HomeViewModel
import com.nova.iptv.ui.mobile.guide.MobileGuideScreen
import com.nova.iptv.ui.mobile.home.MobileHomeScreen
import com.nova.iptv.ui.mobile.home.MobileLiveScreen
import com.nova.iptv.ui.mobile.home.MobileLiveViewModel
import com.nova.iptv.ui.mobile.home.MobileMoviesScreen
import com.nova.iptv.ui.mobile.home.MobileSeriesScreen
import com.nova.iptv.ui.mobile.parental.MobileParentalGate
import com.nova.iptv.ui.mobile.parental.MobileParentalPolicy
import com.nova.iptv.ui.mobile.parental.asLockSettings
import com.nova.iptv.ui.mobile.parental.rememberMobileParentalGate
import com.nova.iptv.ui.mobile.player.MiniPlayerVisibilityPolicy
import com.nova.iptv.ui.mobile.player.MobileMiniPlayerBar
import com.nova.iptv.ui.mobile.player.MobilePlayerScreen
import com.nova.iptv.domain.model.SearchHit
import com.nova.iptv.domain.model.fraction
import com.nova.iptv.ui.mobile.search.MobileSearchCategoryScreen
import com.nova.iptv.ui.mobile.search.MobileSearchCategoryViewModel
import com.nova.iptv.ui.mobile.search.MobileSearchScreen
import com.nova.iptv.ui.mobile.search.MobileSearchViewModel
import com.nova.iptv.ui.mobile.rememberMobileHaptics
import androidx.compose.material.icons.filled.Videocam
import com.nova.iptv.ui.mobile.recordings.MobileRecordingsScreen
import com.nova.iptv.ui.mobile.settings.MobileSettingsScreen
import com.nova.iptv.ui.mobile.vod.MobileDetailScreen
import com.nova.iptv.ui.player.PlayerViewModel
import com.nova.iptv.ui.playlist.AddMode
import com.nova.iptv.ui.playlist.AddPlaylistRoute
import com.nova.iptv.ui.support.SupportPromptDialog
import com.nova.iptv.ui.support.SupportRoute
import com.nova.iptv.ui.support.openPlayListing
import com.nova.iptv.ui.settings.SettingsViewModel
import com.nova.iptv.ui.vod.DetailViewModel

/**
 * Single routing rule for a search hit so the preview rails and the "See all" screen can never
 * disagree about where a tap lands.
 */
private fun NavHostController.navigateToSearchHit(hit: SearchHit, gate: MobileParentalGate) {
    when (hit.kind) {
        // Locked channels, movies, and series all check the parental gate before opening.
        "channel" -> gate.play(hit.id) {
            navigate(MobileScreen.player(PlayTarget.live(hit.id, hit.title)))
        }
        "movie" -> gate.openVod(hit.id) {
            navigate(MobileScreen.detail("MOVIE", hit.id))
        }
        "series" -> gate.openVod(hit.id) {
            navigate(MobileScreen.detail("SERIES", hit.id))
        }
        else -> gate.play(hit.id) {
            navigate(MobileScreen.player(PlayTarget.live(hit.id, hit.title)))
        }
    }
}

sealed class MobileScreen(val route: String, val title: String, val icon: ImageVector) {
    data object Splash : MobileScreen("mobile/splash", "Splash", Icons.Default.Home)
    data object AddPlaylist : MobileScreen("mobile/add_playlist", "Add Playlist", Icons.Default.Home)
    data object Home : MobileScreen("mobile/home", "Home", Icons.Default.Home)
    data object Live : MobileScreen("mobile/live", "Live TV", Icons.Default.Tv)
    data object Movies : MobileScreen("mobile/movies", "Movies", Icons.Default.Movie)
    data object Series : MobileScreen("mobile/series", "Series", Icons.Default.VideoLibrary)
    data object Guide : MobileScreen("mobile/guide", "Guide", Icons.Default.Event)
    data object Search : MobileScreen("mobile/search", "Search", Icons.Default.Search)
    data object Settings : MobileScreen("mobile/settings", "Settings", Icons.Default.Settings)
    data object Recordings : MobileScreen("mobile/recordings", "Recordings", Icons.Default.Videocam)
    data object Support : MobileScreen("mobile/support", "Support", Icons.Default.Settings)

    companion object {
        const val SearchCategory = "mobile/search_category/{kind}/{query}"
        fun searchCategory(kind: String, query: String): String = "mobile/search_category/$kind/${Uri.encode(query)}"

        const val Detail = "mobile/detail/{kind}/{id}"
        fun detail(kind: String, id: String): String = "mobile/detail/$kind/${Uri.encode(id)}"

        const val Player = "mobile/player/{targetJson}"
        fun player(target: PlayTarget): String {
            val keepUrl = target.kind.equals("RECORDING", true) ||
                target.kind.equals("STREAM", true) ||
                target.kind.equals("LOCAL_MEDIA", true)
            val safe = if (keepUrl) target else target.copy(url = null)
            val json = PlayTarget.moshi.adapter(PlayTarget::class.java).toJson(safe)
            return "mobile/player/${Uri.encode(json)}"
        }
    }
}

private val MobileTabs = listOf(
    MobileScreen.Home,
    MobileScreen.Live,
    MobileScreen.Movies,
    MobileScreen.Series,
    MobileScreen.Settings,
)

/**
 * The mobile Live screen owns the guide, so its channel query is always unfiltered — search lives
 * on its own screen. Kept as a constant so the sort menu cannot accidentally clear another
 * screen's query.
 */
private const val LIVE_QUERY = ""

/** Same idea for the VOD tabs: sort changes must not clear a query set elsewhere. */
private const val MOVIE_QUERY = ""
private const val SERIES_QUERY = ""

@Composable
fun MobileNavHost(
    reminderLaunch: ReminderLaunch? = null,
    onReminderConsumed: () -> Unit = {},
    watchNextLaunch: PlayTarget? = null,
    onWatchNextConsumed: () -> Unit = {},
    searchLaunch: PlayTarget? = null,
    onSearchConsumed: () -> Unit = {},
    vm: RootViewModel = hiltViewModel(),
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val loadedSettings by vm.settings.loadedSettings.collectAsStateWithLifecycle()
    val playlists by vm.startupPlaylists.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // A locked channel or VOD category asks for the PIN here, once, wherever the tap came from.
    val parentalGate = rememberMobileParentalGate(
        isLocked = { channelId ->
            val channel = vm.playlists.channelById(channelId)
            channel != null && MobileParentalPolicy.isLocked(channel, vm.settings.settings.value.asLockSettings())
        },
        verifyPin = { pin -> vm.settings.verifyPin(pin) },
        isVodLocked = { vodId ->
            val vod = vm.playlists.getVod(vodId)
            vod != null && MobileParentalPolicy.isVodLocked(vod, vm.settings.settings.value.asLockSettings())
        },
        isEpisodeLocked = { targetId ->
            val lock = vm.settings.settings.value.asLockSettings()
            val directVod = vm.playlists.getVod(targetId)
            if (directVod != null) {
                MobileParentalPolicy.isVodLocked(directVod, lock)
            } else {
                val episode = vm.playlists.getEpisode(targetId)
                val series = episode?.let { vm.playlists.getVod(it.seriesId) }
                series != null && MobileParentalPolicy.isVodLocked(series, lock)
            }
        },
    )

    // Occasional support reminder: only on Home, a few seconds after arriving, never in playback.
    var showSupportPrompt by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.supportPrompt.noteAppOpened() }
    LaunchedEffect(currentRoute) {
        if (currentRoute != MobileScreen.Home.route) return@LaunchedEffect
        kotlinx.coroutines.delay(4_000)
        if (vm.supportPrompt.shouldShow()) showSupportPrompt = true
    }
    if (showSupportPrompt) {
        SupportPromptDialog(
            onRate = {
                showSupportPrompt = false
                vm.supportPrompt.optOut()
                openPlayListing(context)
            },
            onSupport = {
                showSupportPrompt = false
                vm.supportPrompt.optOut()
                navController.navigate(MobileScreen.Support.route) { launchSingleTop = true }
            },
            onLater = {
                showSupportPrompt = false
                vm.supportPrompt.markShown()
            },
            onNever = {
                showSupportPrompt = false
                vm.supportPrompt.optOut()
            },
        )
    }

    // Adaptive detection: use NavigationRail only on tablet-sized smallest widths so landscape
    // phones keep the horizontal NavigationBar without cramping rail destinations.
    val configuration = LocalConfiguration.current
    val isTablet = configuration.smallestScreenWidthDp >= 600
    val mobileHaptics = rememberMobileHaptics()

    val isNavigationVisible = currentRoute in MobileTabs.map { it.route }
    val activeMiniTarget by vm.activeMiniTarget.collectAsStateWithLifecycle()
    val isMiniPlaying by vm.playerManager.isPlaying.collectAsStateWithLifecycle()
    val showMiniPlayer = MiniPlayerVisibilityPolicy.shouldShow(activeMiniTarget, currentRoute)

    val onToggleMiniPlayPause: () -> Unit = {
        vm.playerManager.attachablePlayer()?.let { player ->
            if (player.isPlaying) player.pause() else player.play()
        }
    }
    val onExpandMiniPlayer: (PlayTarget) -> Unit = { miniTarget ->
        navController.navigate(MobileScreen.player(miniTarget)) { launchSingleTop = true }
    }
    val onCloseMiniPlayer: () -> Unit = {
        vm.dismissMiniPlayer(stopPlayback = true)
    }

    com.nova.iptv.ui.theme.NovaMobileTheme(settings = vm.settings.settings.collectAsStateWithLifecycle().value) {

        LaunchedEffect(reminderLaunch, watchNextLaunch, loadedSettings, playlists, currentRoute) {
            if (watchNextLaunch != null) return@LaunchedEffect
            val reminder = reminderLaunch ?: return@LaunchedEffect
            if (loadedSettings == null || playlists == null || currentRoute == MobileScreen.Splash.route) return@LaunchedEffect
            val targetRoute = MobileScreen.player(PlayTarget.live(reminder.channelId))
            parentalGate.play(reminder.channelId) {
                navController.navigate(targetRoute) { launchSingleTop = true }
            }
            onReminderConsumed()
        }

        LaunchedEffect(watchNextLaunch, loadedSettings, playlists, currentRoute) {
            val target = watchNextLaunch ?: return@LaunchedEffect
            val readySettings = loadedSettings
            if (readySettings == null) return@LaunchedEffect
            if (playlists == null || currentRoute == MobileScreen.Splash.route) return@LaunchedEffect
            if (readySettings.parentalEnabled) {
                onWatchNextConsumed()
                return@LaunchedEffect
            }
            val channelId = target.channelId ?: target.id.takeIf { target.kind.equals("LIVE", true) }
            if (channelId != null) {
                parentalGate.play(channelId) {
                    navController.navigate(MobileScreen.player(target)) { launchSingleTop = true }
                }
            } else {
                navController.navigate(MobileScreen.player(target)) { launchSingleTop = true }
            }
            onWatchNextConsumed()
        }

        LaunchedEffect(searchLaunch, loadedSettings, playlists, currentRoute) {
            val target = searchLaunch ?: return@LaunchedEffect
            if (playlists == null || currentRoute == MobileScreen.Splash.route) return@LaunchedEffect
            val channelId = target.channelId ?: target.id.takeIf { target.kind.equals("LIVE", true) }
            when {
                channelId != null -> parentalGate.play(channelId) {
                    navController.navigate(MobileScreen.player(target)) { launchSingleTop = true }
                }
                target.kind.equals("MOVIE", true) -> parentalGate.openVod(target.id) {
                    navController.navigate(MobileScreen.detail("MOVIE", target.id)) { launchSingleTop = true }
                }
                target.kind.equals("SERIES", true) -> {
                    val isSeriesVod = vm.playlists.getVod(target.id) != null
                    parentalGate.playEpisode(target.id) {
                        val dest = if (isSeriesVod) MobileScreen.detail("SERIES", target.id) else MobileScreen.player(target)
                        navController.navigate(dest) { launchSingleTop = true }
                    }
                }
                else -> navController.navigate(MobileScreen.player(target)) { launchSingleTop = true }
            }
            onSearchConsumed()
        }

        Scaffold(
            bottomBar = {
                if (!isTablet && (showMiniPlayer || isNavigationVisible)) {
                    Column {
                        val miniTarget = activeMiniTarget
                        if (showMiniPlayer && miniTarget != null) {
                            MobileMiniPlayerBar(
                                target = miniTarget,
                                isPlaying = isMiniPlaying,
                                playerManager = vm.playerManager,
                                onExpand = onExpandMiniPlayer,
                                onTogglePlayPause = onToggleMiniPlayPause,
                                onClose = onCloseMiniPlayer,
                            )
                        }
                        if (isNavigationVisible) {
                            NavigationBar(
                                containerColor = com.nova.iptv.ui.theme.novaColors().surface,
                                contentColor = Color.White,
                            ) {
                                MobileTabs.forEach { screen ->
                                    val selected = currentRoute == screen.route
                                    NavigationBarItem(
                                        icon = { Icon(screen.icon, contentDescription = screen.title) },
                                        label = { Text(screen.title) },
                                        selected = selected,
                                        onClick = {
                                            if (currentRoute != screen.route) {
                                                mobileHaptics.tick()
                                                navController.navigate(screen.route) {
                                                    popUpTo(navController.graph.findStartDestination().id) {
                                                        saveState = true
                                                    }
                                                    launchSingleTop = true
                                                    restoreState = true
                                                }
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                // Render NavigationRail on Tablet when on a primary tab
                if (isTablet && isNavigationVisible) {
                    NavigationRail(
                        containerColor = com.nova.iptv.ui.theme.novaColors().surface,
                        contentColor = Color.White,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                            MobileTabs.forEach { screen ->
                                val selected = currentRoute == screen.route
                                NavigationRailItem(
                                    icon = { Icon(screen.icon, contentDescription = screen.title) },
                                    label = { Text(screen.title) },
                                    selected = selected,
                                    onClick = {
                                        if (currentRoute != screen.route) {
                                            mobileHaptics.tick()
                                            navController.navigate(screen.route) {
                                                popUpTo(navController.graph.findStartDestination().id) {
                                                    saveState = true
                                                }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        }
                                    },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = Color.Black,
                                        indicatorColor = com.nova.iptv.ui.theme.novaColors().accent,
                                        unselectedIconColor = Color.White,
                                        selectedTextColor = com.nova.iptv.ui.theme.novaColors().accent,
                                        unselectedTextColor = Color.Gray,
                                    ),
                                )
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f),
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = MobileScreen.Splash.route,
                        modifier = Modifier
                            .fillMaxSize()
                            .weight(1f),
                    ) {
                    composable(MobileScreen.Splash.route) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        }

                        LaunchedEffect(loadedSettings, playlists) {
                            val readySettings = loadedSettings ?: return@LaunchedEffect
                            val readyPlaylists = playlists ?: return@LaunchedEffect

                            if (readyPlaylists.isEmpty()) {
                                navController.navigate(MobileScreen.AddPlaylist.route) {
                                    popUpTo(MobileScreen.Splash.route) { inclusive = true }
                                }
                            } else {
                                navController.navigate(MobileScreen.Home.route) {
                                    popUpTo(MobileScreen.Splash.route) { inclusive = true }
                                }
                            }
                        }
                    }

                    composable(MobileScreen.AddPlaylist.route) {
                        AddPlaylistRoute(
                            initialMode = AddMode.PICK,
                            onDone = {
                                navController.navigate(MobileScreen.Home.route) {
                                    popUpTo(MobileScreen.Splash.route) { inclusive = true }
                                }
                            },
                            onBack = {
                                navController.navigate(MobileScreen.Home.route) {
                                    popUpTo(MobileScreen.Splash.route) { inclusive = true }
                                }
                            },
                            onPlayTarget = { target ->
                                navController.navigate(MobileScreen.player(target))
                            },
                            onListPlaylists = {
                                navController.navigate(MobileScreen.Settings.route)
                            },
                        )
                    }

                    composable(MobileScreen.Home.route) {
                        val homeViewModel: HomeViewModel = hiltViewModel()
                        val state by homeViewModel.state.collectAsStateWithLifecycle()
                        // Home rails are the unfiltered flows: the group filter belongs to the
                        // Live / Movies / Series tabs, which own their own ViewModel instances.
                        val liveChannels = homeViewModel.homeLivePaging.collectAsLazyPagingItems()
                        val movies = homeViewModel.homeMoviesPaging.collectAsLazyPagingItems()
                        val series = homeViewModel.homeSeriesPaging.collectAsLazyPagingItems()
                        val discovery by homeViewModel.discovery.collectAsStateWithLifecycle()
                        val tvHome by homeViewModel.tvHome.collectAsStateWithLifecycle()
                        val myList = homeViewModel.homeWatchlistPaging.collectAsLazyPagingItems()
                        val genreMovies = homeViewModel.homeGenreMoviePaging.collectAsLazyPagingItems()
                        val genreSeries = homeViewModel.homeGenreSeriesPaging.collectAsLazyPagingItems()
                        // Same singleton importer the settings screen observes, so a failed
                        // refresh is visible from Home instead of looking like an empty library.
                        val syncViewModel: SettingsViewModel = hiltViewModel()
                        val playlistSync by syncViewModel.playlistSync.collectAsStateWithLifecycle()
                        // Spotlight trailer (opt-in); its own flow so the shared Home state is untouched.
                        val heroTrailer by homeViewModel.heroTrailer.collectAsStateWithLifecycle()

                        MobileHomeScreen(
                            state = state,
                            liveChannels = liveChannels,
                            movies = movies,
                            series = series,
                            discovery = discovery,
                            continueLive = tvHome.continueFor(com.nova.iptv.domain.smart.HomeRowFilter.LIVE)
                                .mapNotNull { (it as? com.nova.iptv.ui.home.TvContinueItem.Live)?.channel },
                            watchlist = tvHome.watchlist,
                            onNewEpisodeClick = { pick ->
                                // Plays that episode from the start, behind the PIN gate, like Up next.
                                parentalGate.playEpisode(pick.episode.id) {
                                    navController.navigate(
                                        MobileScreen.player(
                                            PlayTarget.episode(id = pick.episode.id, title = pick.series.title, resumeMs = 0L),
                                        ),
                                    )
                                }
                            },
                            myList = myList,
                            genreMovies = genreMovies,
                            genreSeries = genreSeries,
                            playlistSync = playlistSync,
                            onChannelClick = { channel ->
                                parentalGate.play(channel.id) {
                                    val target = PlayTarget.live(
                                        channelId = channel.id,
                                        title = channel.name,
                                        number = channel.number,
                                        url = channel.streamUrl,
                                        groupId = channel.groupName,
                                    )
                                    navController.navigate(MobileScreen.player(target))
                                }
                            },
                            onVodClick = { vod ->
                                parentalGate.openVod(vod.id) {
                                    navController.navigate(MobileScreen.detail(vod.kind.name, vod.id))
                                }
                            },
                            onHistoryClick = { history ->
                                when (history.kind) {
                                    com.nova.iptv.domain.model.WatchKind.MOVIE -> parentalGate.openVod(history.targetId) {
                                        navController.navigate(
                                            MobileScreen.player(
                                                PlayTarget.vod(id = history.targetId, title = history.title, resumeMs = history.positionMs),
                                            ),
                                        )
                                    }
                                    com.nova.iptv.domain.model.WatchKind.SERIES -> parentalGate.playEpisode(history.targetId) {
                                        navController.navigate(
                                            MobileScreen.player(
                                                PlayTarget.episode(id = history.targetId, title = history.title, resumeMs = history.positionMs),
                                            ),
                                        )
                                    }
                                    else -> Unit
                                }
                            },
                            onRemoveHistory = { history -> homeViewModel.removeFromContinue(history) },
                            onRailsVisible = { keys -> homeViewModel.requestRails(keys) },
                            onRecordingClick = { recording ->
                                if (recording.completed && !recording.fileUri.isNullOrBlank()) {
                                    navController.navigate(
                                        MobileScreen.player(
                                            PlayTarget.recording(
                                                id = recording.id,
                                                title = recording.title,
                                                url = recording.fileUri,
                                            )
                                        )
                                    )
                                } else {
                                    // A scheduled or running capture has no file to play yet; the channel
                                    // it is recording is the honest destination.
                                    parentalGate.play(recording.channelId) {
                                        navController.navigate(
                                            MobileScreen.player(
                                                PlayTarget.live(
                                                    channelId = recording.channelId,
                                                    title = recording.title,
                                                )
                                            )
                                        )
                                    }
                                }
                            },
                            onOpenRecordings = {
                                navController.navigate(MobileScreen.Recordings.route)
                            },
                            onSearchClick = {
                                navController.navigate(MobileScreen.Search.route)
                            },
                            onSeeAll = { category ->
                                val route = when (category) {
                                    HomeCategory.MOVIES -> MobileScreen.Movies.route
                                    HomeCategory.SERIES -> MobileScreen.Series.route
                                    else -> MobileScreen.Live.route
                                }
                                navController.navigate(route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onAddPlaylist = {
                                navController.navigate(MobileScreen.AddPlaylist.route)
                            },
                            onUpNextClick = { upNext ->
                                // Plays the following episode from the start; the episode id is what
                                // the player resolves the stream from.
                                parentalGate.playEpisode(upNext.episode.id) {
                                    navController.navigate(
                                        MobileScreen.player(
                                            PlayTarget.episode(
                                                id = upNext.episode.id,
                                                title = upNext.seriesTitle,
                                                resumeMs = 0L,
                                            ),
                                        ),
                                    )
                                }
                            },
                            onReviewSync = {
                                navController.navigate(MobileScreen.Settings.route) {
                                    launchSingleTop = true
                                }
                            },
                            onDismissSync = { syncViewModel.dismissSyncResult() },
                            onPrefetchEpg = { channelIds -> homeViewModel.prefetchRailEpg(channelIds) },
                            onRequestPersonalisedRails = { homeViewModel.requestPersonalisedRails() },
                            heroTrailer = heroTrailer,
                            onHeroTrailer = { slide -> homeViewModel.playHeroTrailer(slide) },
                            onHeroTrailerFailed = { homeViewModel.heroTrailerFailed() },
                            onCloseHeroTrailer = { homeViewModel.closeHeroTrailer() },
                        )
                    }
                    composable(MobileScreen.Live.route) {
                        val homeViewModel: HomeViewModel = hiltViewModel()
                        val liveGuideViewModel: MobileLiveViewModel = hiltViewModel()
                        val state by homeViewModel.state.collectAsStateWithLifecycle()
                        val liveChannels = homeViewModel.livePaging.collectAsLazyPagingItems()
                        val liveGroups by homeViewModel.liveGroupsFlow.collectAsStateWithLifecycle(initialValue = emptyList())

                        MobileLiveScreen(
                            state = state,
                            liveChannels = liveChannels,
                            groups = liveGroups,
                            selectedGroupId = state.groupId,
                            onGroupSelected = { groupId -> homeViewModel.selectGroup(groupId) },
                            onSortSelected = { sort -> homeViewModel.updateLiveBrowser(LIVE_QUERY, sort) },
                            onToggleFavorite = { channel -> homeViewModel.toggleFavorite(channel.id) },
                            onChannelSelect = { channel ->
                                // The gate holds the action until the PIN clears, then the preview
                                // starts on the channel the user actually tapped.
                                parentalGate.play(channel.id) {
                                    homeViewModel.selectPreviewChannel(channel.id)
                                }
                            },
                            onPlayFullscreen = { channel ->
                                parentalGate.play(channel.id) {
                                    // Hand the running preview decoder to the player screen instead
                                    // of tearing it down: the player promotes it, so fullscreen is
                                    // instant.
                                    liveGuideViewModel.beginHandoff()
                                    val target = PlayTarget.live(
                                        channelId = channel.id,
                                        title = channel.name,
                                        number = channel.number,
                                        url = channel.streamUrl,
                                        groupId = channel.groupName,
                                    )
                                    navController.navigate(MobileScreen.player(target))
                                }
                            },
                            vm = liveGuideViewModel,
                            onSearchClick = {
                                navController.navigate(MobileScreen.Search.route)
                            },
                            onGuideClick = {
                                navController.navigate(MobileScreen.Guide.route)
                            },
                        )
                    }
                    composable(MobileScreen.Movies.route) {
                        val homeViewModel: HomeViewModel = hiltViewModel()
                        val state by homeViewModel.state.collectAsStateWithLifecycle()
                        val movies = homeViewModel.moviesPaging.collectAsLazyPagingItems()
                        val movieGroups by homeViewModel.movieGroupsFlow.collectAsStateWithLifecycle(initialValue = emptyList())

                        MobileMoviesScreen(
                            movies = movies,
                            groups = movieGroups,
                            selectedGroupId = state.groupId,
                            onGroupSelected = { groupId -> homeViewModel.selectGroup(groupId) },
                            onVodClick = { vod ->
                                parentalGate.openVod(vod.id) {
                                    navController.navigate(MobileScreen.detail(vod.kind.name, vod.id))
                                }
                            },
                            sort = state.settings.movieSort,
                            onSortSelected = { sort -> homeViewModel.updateMovieBrowser(MOVIE_QUERY, sort) },
                            onSearchClick = {
                                navController.navigate(MobileScreen.Search.route)
                            },
                        )
                    }
                    composable(MobileScreen.Series.route) {
                        val homeViewModel: HomeViewModel = hiltViewModel()
                        val state by homeViewModel.state.collectAsStateWithLifecycle()
                        val series = homeViewModel.seriesPaging.collectAsLazyPagingItems()
                        val seriesGroups by homeViewModel.seriesGroupsFlow.collectAsStateWithLifecycle(initialValue = emptyList())

                        MobileSeriesScreen(
                            series = series,
                            groups = seriesGroups,
                            selectedGroupId = state.groupId,
                            onGroupSelected = { groupId -> homeViewModel.selectGroup(groupId) },
                            onVodClick = { vod ->
                                parentalGate.openVod(vod.id) {
                                    navController.navigate(MobileScreen.detail(vod.kind.name, vod.id))
                                }
                            },
                            sort = state.settings.seriesSort,
                            onSortSelected = { sort -> homeViewModel.updateSeriesBrowser(SERIES_QUERY, sort) },
                            onSearchClick = {
                                navController.navigate(MobileScreen.Search.route)
                            },
                        )
                    }
                    composable(MobileScreen.Guide.route) {
                        val guideViewModel: GuideViewModel = hiltViewModel()
                        val state by guideViewModel.state.collectAsStateWithLifecycle()

                        MobileGuideScreen(
                            state = state,
                            onBack = { navController.popBackStack() },
                            onGroupSelected = { group -> guideViewModel.chooseGroup(group) },
                            onProgramClick = { program ->
                                parentalGate.play(program.channelId) {
                                    navController.navigate(
                                        MobileScreen.player(
                                            PlayTarget.live(
                                                channelId = program.channelId,
                                                title = program.title,
                                            )
                                        )
                                    )
                                }
                            },
                            onCatchupProgramClick = { channel, program ->
                                parentalGate.play(channel.id) {
                                    navController.navigate(
                                        MobileScreen.player(
                                            PlayTarget.catchup(
                                                channelId = channel.id,
                                                programId = program.id,
                                                start = program.startMs,
                                                end = program.endMs,
                                                title = program.title,
                                            ),
                                        ),
                                    )
                                }
                            },
                            onRemindProgram = { channel, program ->
                                guideViewModel.remind(channel, program)
                            },
                            onRecordProgram = { channel, program ->
                                guideViewModel.select(channel, program)
                                guideViewModel.recordSelected()
                            },
                            onChannelClick = { channel ->
                                parentalGate.play(channel.id) {
                                    navController.navigate(
                                        MobileScreen.player(
                                            PlayTarget.live(
                                                channelId = channel.id,
                                                title = channel.name,
                                                number = channel.number,
                                                url = channel.streamUrl,
                                                groupId = channel.groupName,
                                            )
                                        )
                                    )
                                }
                            },
                            onSearchClick = { navController.navigate(MobileScreen.Search.route) },
                        )
                    }
                    composable(MobileScreen.Search.route) {
                        val searchViewModel: MobileSearchViewModel = hiltViewModel()
                        val state by searchViewModel.state.collectAsStateWithLifecycle()

                        MobileSearchScreen(
                            state = state,
                            onQueryChange = searchViewModel::onQueryChange,
                            onHitClick = { hit -> navController.navigateToSearchHit(hit, parentalGate) },
                            onMoreClick = { kind -> navController.navigate(MobileScreen.searchCategory(kind, state.query.trim())) },
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(
                        route = MobileScreen.SearchCategory,
                        arguments = listOf(
                            navArgument("kind") { type = NavType.StringType },
                            navArgument("query") { type = NavType.StringType },
                        ),
                    ) {
                        val viewModel: MobileSearchCategoryViewModel = hiltViewModel()
                        val results = viewModel.results.collectAsLazyPagingItems()

                        MobileSearchCategoryScreen(
                            kind = viewModel.kind,
                            query = viewModel.query,
                            results = results,
                            onBack = { navController.popBackStack() },
                            onHitClick = { hit -> navController.navigateToSearchHit(hit, parentalGate) },
                        )
                    }
                    composable(MobileScreen.Support.route) {
                        // Same Support screen the TV uses (tips in the Play build, links in the web build).
                        SupportRoute(onBack = { navController.popBackStack() })
                    }
                    composable(MobileScreen.Settings.route) {
                        val settingsViewModel: SettingsViewModel = hiltViewModel()
                        val loadedSettings by settingsViewModel.settings.loadedSettings.collectAsStateWithLifecycle()
                        val playlists by settingsViewModel.playlistsFlow.collectAsStateWithLifecycle()
                        val playlistSync by settingsViewModel.playlistSync.collectAsStateWithLifecycle()
                        val refreshingIds by settingsViewModel.refreshingIds.collectAsStateWithLifecycle()
                        val refreshLabel by settingsViewModel.refreshLabel.collectAsStateWithLifecycle()
                        val currentSettings = loadedSettings ?: AppSettings()
                        val recordingSummary by settingsViewModel.recordingSummary.collectAsStateWithLifecycle()
                        val channelGroups by settingsViewModel.groups.collectAsStateWithLifecycle(
                            initialValue = emptyList(),
                        )

                        MobileSettingsScreen(
                            settings = currentSettings,
                            playlists = playlists,
                            playlistSync = playlistSync,
                            refreshingIds = refreshingIds,
                            refreshLabel = refreshLabel,
                            channelGroups = channelGroups,
                            vaultFallback = settingsViewModel.vaultFallback,
                            onUpdate = { transform ->
                                settingsViewModel.update(transform)
                                // Any settings change drops what the PIN already unlocked, so a
                                // group locked now asks for the PIN even if it played a moment ago.
                                parentalGate.forgetUnlockedChannels()
                            },
                            onAddPlaylist = { navController.navigate(MobileScreen.AddPlaylist.route) },
                            onRefreshPlaylist = { pl -> settingsViewModel.refresh(pl) },
                            onCancelRefreshPlaylist = { id -> settingsViewModel.cancelRefresh(id) },
                            onDeletePlaylist = { id -> settingsViewModel.delete(id) },
                            onSaveSource = { playlist, draft -> settingsViewModel.savePlaylistSource(playlist, draft) },
                            onSelectPlaylist = { id -> settingsViewModel.selectPlaylist(id) },
                            onSetPin = { pin ->
                                settingsViewModel.setPin(pin)
                                parentalGate.forgetUnlockedChannels()
                            },
                            onVerifyPin = { pin -> settingsViewModel.settings.verifyPin(pin) },
                            onClearCaches = { settingsViewModel.clearCaches() },
                            onClearHistory = { settingsViewModel.clearHistory() },
                            onClearFavorites = { settingsViewModel.clearFavorites() },
                            onOpenSupport = {
                                navController.navigate(MobileScreen.Support.route)
                            },
                            recordingSummary = recordingSummary,
                            onOpenRecordings = {
                                navController.navigate(MobileScreen.Recordings.route)
                            },
                            onDeleteAllRecordings = { settingsViewModel.deleteAllRecordings() },
                            onExportBackup = { uri -> settingsViewModel.export(uri) },
                            onImportBackup = { uri -> settingsViewModel.restore(uri) },
                        )
                    }
                    composable(MobileScreen.Recordings.route) {
                        MobileRecordingsScreen(
                            onPlay = { target -> navController.navigate(MobileScreen.player(target)) },
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(
                        route = MobileScreen.Detail,
                        arguments = listOf(
                            navArgument("kind") { type = NavType.StringType },
                            navArgument("id") { type = NavType.StringType },
                        ),
                    ) { backStackEntry ->
                        val id = backStackEntry.arguments?.getString("id").orEmpty()
                        val kind = backStackEntry.arguments?.getString("kind").orEmpty()
                        val detailViewModel: DetailViewModel = hiltViewModel()

                        LaunchedEffect(id) {
                            if (id.isNotBlank()) {
                                detailViewModel.load(id)
                            }
                        }

                        MobileDetailScreen(
                            vm = detailViewModel,
                            onBack = { navController.popBackStack() },
                            onPlay = { item, episode ->
                                // Resume where the viewer stopped, exactly like the TV detail
                                // screen's Resume button: a partial watch continues, anything at 0
                                // or past 96% starts clean.
                                fun resumeMsFor(targetId: String): Long? =
                                    detailViewModel.history[targetId]
                                        ?.takeIf { it.positionMs > 10_000L && it.fraction < 0.96f }
                                        ?.positionMs

                                val target = when {
                                    episode != null -> PlayTarget.episode(
                                        episode.id,
                                        episode.title,
                                        episode.streamUrl,
                                        resumeMs = resumeMsFor(episode.id),
                                    )
                                    item.kind == VodKind.SERIES -> {
                                        val first = detailViewModel.episodes.firstOrNull()
                                        if (first != null)
                                            PlayTarget.episode(
                                                first.id,
                                                first.title,
                                                first.streamUrl,
                                                resumeMs = resumeMsFor(first.id),
                                            )
                                        else
                                            PlayTarget.vod(item.id, item.title)
                                    }
                                    else -> PlayTarget.vod(
                                        item.id,
                                        item.title,
                                        item.streamUrl,
                                        resumeMs = resumeMsFor(item.id),
                                    )
                                }
                                navController.navigate(MobileScreen.player(target))
                            },
                        )
                    }
                    composable(
                        route = MobileScreen.Player,
                        arguments = listOf(
                            navArgument("targetJson") { type = NavType.StringType },
                        ),
                    ) { backStackEntry ->
                        val targetJson = backStackEntry.arguments?.getString("targetJson").orEmpty()
                        val target = PlayTarget.parse(targetJson)
                        val playerViewModel: PlayerViewModel = hiltViewModel()

                        LaunchedEffect(target.id, target.kind) {
                            vm.dismissMiniPlayer(stopPlayback = false)
                        }

                        MobilePlayerScreen(
                            target = target,
                            onBack = { navController.popBackStack() },
                            vm = playerViewModel,
                            onMinimize = { miniTarget ->
                                vm.minimizeToMiniPlayer(miniTarget)
                                navController.popBackStack()
                            },
                        )
                    }
                    }
                    val tabletMiniTarget = activeMiniTarget
                    if (isTablet && showMiniPlayer && tabletMiniTarget != null) {
                        MobileMiniPlayerBar(
                            target = tabletMiniTarget,
                            isPlaying = isMiniPlaying,
                            playerManager = vm.playerManager,
                            onExpand = onExpandMiniPlayer,
                            onTogglePlayPause = onToggleMiniPlayPause,
                            onClose = onCloseMiniPlayer,
                        )
                    }
                }
            }
        }
    }
}



