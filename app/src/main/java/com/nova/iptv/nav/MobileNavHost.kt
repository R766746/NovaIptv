package com.nova.iptv.nav

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.paging.compose.collectAsLazyPagingItems
import com.nova.iptv.data.recordings.ReminderLaunch
import com.nova.iptv.domain.model.AppSettings
import com.nova.iptv.domain.model.VodKind
import com.nova.iptv.ui.guide.GuideViewModel
import com.nova.iptv.ui.home.HomeViewModel
import com.nova.iptv.ui.mobile.guide.MobileGuideScreen
import com.nova.iptv.ui.mobile.home.MobileHomeScreen
import com.nova.iptv.ui.mobile.player.MobilePlayerScreen
import com.nova.iptv.ui.mobile.search.MobileSearchScreen
import com.nova.iptv.ui.mobile.settings.MobileSettingsScreen
import com.nova.iptv.ui.mobile.vod.MobileDetailScreen
import com.nova.iptv.ui.player.PlayerViewModel
import com.nova.iptv.ui.search.SearchViewModel
import com.nova.iptv.ui.settings.SettingsViewModel
import com.nova.iptv.ui.vod.DetailViewModel

sealed class MobileScreen(val route: String, val title: String, val icon: ImageVector) {
    data object Home : MobileScreen("mobile/home", "Home", Icons.Default.Home)
    data object Guide : MobileScreen("mobile/guide", "Guide", Icons.Default.Tv)
    data object Search : MobileScreen("mobile/search", "Search", Icons.Default.Search)
    data object Settings : MobileScreen("mobile/settings", "Settings", Icons.Default.Settings)

    companion object {
        const val Detail = "mobile/detail/{kind}/{id}"
        fun detail(kind: String, id: String): String = "mobile/detail/$kind/${Uri.encode(id)}"

        const val Player = "mobile/player/{targetJson}"
        fun player(target: PlayTarget): String = "mobile/player/${Uri.encode(PlayTarget.moshi.adapter(PlayTarget::class.java).toJson(target))}"
    }
}

private val MobileTabs = listOf(
    MobileScreen.Home,
    MobileScreen.Guide,
    MobileScreen.Search,
    MobileScreen.Settings,
)

@Composable
fun MobileNavHost(
    reminderLaunch: ReminderLaunch? = null,
    onReminderConsumed: () -> Unit = {},
    watchNextLaunch: PlayTarget? = null,
    onWatchNextConsumed: () -> Unit = {},
    searchLaunch: PlayTarget? = null,
    onSearchConsumed: () -> Unit = {},
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    // Adaptive detection: < 600dp = Phone (Compact), >= 600dp = Tablet/Foldable (Medium/Expanded)
    val configuration = LocalConfiguration.current
    val isTablet = configuration.screenWidthDp >= 600

    val isNavigationVisible = currentRoute in MobileTabs.map { it.route }

    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Color(0xFF101216),
            surface = Color(0xFF161920),
            primary = Color(0xFFC9A36A),
            onPrimary = Color.Black,
            onBackground = Color.White,
            onSurface = Color.White,
        ),
    ) {
        Scaffold(
            bottomBar = {
                // Render NavigationBar on Phone when on a primary tab
                if (!isTablet && isNavigationVisible) {
                    NavigationBar(
                        containerColor = Color(0xFF161920),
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
                        containerColor = Color(0xFF161920),
                        contentColor = Color.White,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        MobileTabs.forEach { screen ->
                            val selected = currentRoute == screen.route
                            NavigationRailItem(
                                icon = { Icon(screen.icon, contentDescription = screen.title) },
                                label = { Text(screen.title) },
                                selected = selected,
                                onClick = {
                                    if (currentRoute != screen.route) {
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
                                    indicatorColor = Color(0xFFC9A36A),
                                    unselectedIconColor = Color.White,
                                    selectedTextColor = Color(0xFFC9A36A),
                                    unselectedTextColor = Color.Gray,
                                ),
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = MobileScreen.Home.route,
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f),
                ) {
                    composable(MobileScreen.Home.route) {
                        val homeViewModel: HomeViewModel = hiltViewModel()
                        val state by homeViewModel.state.collectAsStateWithLifecycle()
                        val liveChannels = homeViewModel.livePaging.collectAsLazyPagingItems()
                        val movies = homeViewModel.moviesPaging.collectAsLazyPagingItems()

                        MobileHomeScreen(
                            state = state,
                            liveChannels = liveChannels,
                            movies = movies,
                            onCategorySelected = { cat -> homeViewModel.selectCategory(cat) },
                            onChannelClick = { channel ->
                                val target = PlayTarget.live(
                                    channelId = channel.id,
                                    title = channel.name,
                                    number = channel.number,
                                    url = channel.streamUrl,
                                    groupId = channel.groupName,
                                )
                                navController.navigate(MobileScreen.player(target))
                            },
                            onVodClick = { vod ->
                                navController.navigate(MobileScreen.detail(vod.kind.name, vod.id))
                            },
                        )
                    }
                    composable(MobileScreen.Guide.route) {
                        val guideViewModel: GuideViewModel = hiltViewModel()
                        val state by guideViewModel.state.collectAsStateWithLifecycle()

                        MobileGuideScreen(
                            state = state,
                            onGroupSelected = { group -> guideViewModel.chooseGroup(group) },
                            onProgramClick = { program -> guideViewModel.openProgramResult(program) },
                        )
                    }
                    composable(MobileScreen.Search.route) {
                        val searchViewModel: SearchViewModel = hiltViewModel()
                        val query by searchViewModel.query.collectAsStateWithLifecycle()
                        val results by searchViewModel.results.collectAsStateWithLifecycle()

                        MobileSearchScreen(
                            query = query,
                            onQueryChange = { newQuery -> searchViewModel.query.value = newQuery },
                            results = results,
                            onHitClick = { hit ->
                                when (hit.kind) {
                                    "channel" -> {
                                        val target = PlayTarget.live(hit.id, hit.title)
                                        navController.navigate(MobileScreen.player(target))
                                    }
                                    "movie" -> {
                                        navController.navigate(MobileScreen.detail("MOVIE", hit.id))
                                    }
                                    "series" -> {
                                        navController.navigate(MobileScreen.detail("SERIES", hit.id))
                                    }
                                    else -> {
                                        val target = PlayTarget.live(hit.id, hit.title)
                                        navController.navigate(MobileScreen.player(target))
                                    }
                                }
                            },
                        )
                    }
                    composable(MobileScreen.Settings.route) {
                        val settingsViewModel: SettingsViewModel = hiltViewModel()
                        val loadedSettings by settingsViewModel.settings.loadedSettings.collectAsStateWithLifecycle()
                        val currentSettings = loadedSettings ?: AppSettings()

                        MobileSettingsScreen(
                            settings = currentSettings,
                            onUpdate = { transform -> settingsViewModel.update(transform) },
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
                            item = detailViewModel.item,
                            onBack = { navController.popBackStack() },
                            onPlay = { item ->
                                val target = if (item.kind == VodKind.SERIES) {
                                    PlayTarget.episode(
                                        id = item.id,
                                        title = item.title,
                                        url = item.streamUrl,
                                    )
                                } else {
                                    PlayTarget.vod(
                                        id = item.id,
                                        title = item.title,
                                        url = item.streamUrl,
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

                        MobilePlayerScreen(
                            target = target,
                            onBack = { navController.popBackStack() },
                            vm = playerViewModel,
                        )
                    }
                }
            }
        }
    }
}
