package com.nova.iptv.nav

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.widget.Toast
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.data.billing.BillingGateway
import com.nova.iptv.data.billing.PremiumActionGate
import com.nova.iptv.data.player.PlayerManager
import com.nova.iptv.data.playlist.PlaylistRepository
import com.nova.iptv.data.recordings.ReminderLaunch
import com.nova.iptv.domain.model.StartupMode
import com.nova.iptv.domain.monetization.FeatureAccess
import com.nova.iptv.domain.monetization.PremiumFeature
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.ui.mobile.parental.asLockSettings
import com.nova.iptv.ui.components.ExitConfirm
import com.nova.iptv.ui.guide.GuideRoute
import com.nova.iptv.ui.home.HomeRoute
import com.nova.iptv.ui.multiview.MultiViewRoute
import com.nova.iptv.ui.player.PlayerRoute
import com.nova.iptv.ui.playlist.AddPlaylistRoute
import com.nova.iptv.ui.recordings.RecordingsRoute
import com.nova.iptv.ui.search.SearchRoute
import com.nova.iptv.ui.settings.DiagnosticsRoute
import com.nova.iptv.ui.settings.SettingsRoute
import com.nova.iptv.ui.splash.SplashScreen
import com.nova.iptv.ui.subscription.SubscriptionRoute
import com.nova.iptv.ui.theme.NovaTheme
import com.nova.iptv.ui.theme.novaColors
import com.nova.iptv.ui.vod.DetailRoute
import com.nova.iptv.ui.vod.MoviesRoute
import com.nova.iptv.ui.vod.SeriesRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import androidx.lifecycle.ViewModel

/** Where a BACK press on [route] lands. Extracted from the composable so the rule is testable. */
internal enum class BackDecision { EXIT_APP, POP_BACK_STACK, GO_HOME }

/**
 * BACK behaviour for the TV shell.
 *
 * Add Playlist is the first screen of a fresh install (Splash is popped when we land there), so
 * "back" has to open Home instead of asking whether to exit the app. The route carries an
 * optional `?mode=` argument, hence startsWith rather than equals.
 */
internal fun backDecision(route: String?, hasPreviousBackStackEntry: Boolean): BackDecision = when {
    route?.startsWith("player") == true -> BackDecision.POP_BACK_STACK
    route == Routes.Home || route == Routes.HomeFavorites || route == Routes.Splash -> BackDecision.EXIT_APP
    route?.startsWith(Routes.AddPlaylist) == true -> BackDecision.GO_HOME
    hasPreviousBackStackEntry -> BackDecision.POP_BACK_STACK
    else -> BackDecision.EXIT_APP
}

@HiltViewModel
class RootViewModel @Inject constructor(
    val settings: SettingsRepository,
    val playerManager: PlayerManager,
    val playlists: PlaylistRepository,
    val billingGateway: BillingGateway,
    val premiumActionGate: PremiumActionGate,
) : ViewModel() {
    val startupPlaylists: StateFlow<List<Playlist>?> = playlists.playlists()
        .map<List<Playlist>, List<Playlist>?> { it }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val entitlement = billingGateway.entitlement
    val activeMiniTarget: StateFlow<PlayTarget?> = playerManager.miniPlayerTarget
    private var billingRefreshJob: kotlinx.coroutines.Job? = null

    fun minimizeToMiniPlayer(target: PlayTarget) {
        playerManager.enterMiniPlayer(target)
    }

    fun dismissMiniPlayer(stopPlayback: Boolean) {
        playerManager.exitMiniPlayer(stopPlayback)
    }

    fun refreshBilling() {
        if (billingRefreshJob?.isActive == true) return
        billingRefreshJob = viewModelScope.launch { billingGateway.refresh() }
    }

}

@Composable
fun NovaNav(
    reminderLaunch: ReminderLaunch? = null,
    onReminderConsumed: () -> Unit = {},
    watchNextLaunch: PlayTarget? = null,
    onWatchNextConsumed: () -> Unit = {},
    searchLaunch: PlayTarget? = null,
    onSearchConsumed: () -> Unit = {},
    vm: RootViewModel = hiltViewModel(),
) {
    val settings by vm.settings.settings.collectAsStateWithLifecycle()
    val loadedSettings by vm.settings.loadedSettings.collectAsStateWithLifecycle()
    val playlists by vm.startupPlaylists.collectAsStateWithLifecycle()
    val premiumRequest by vm.premiumActionGate.request.collectAsStateWithLifecycle()
    val pendingPremiumFeature by vm.premiumActionGate.pendingFeature.collectAsStateWithLifecycle()
    NovaTheme(settings) {
        val nav = rememberNavController()
        val ctx = LocalContext.current
        val entry by nav.currentBackStackEntryAsState()
        val route = entry?.destination?.route
        var exit by remember { mutableStateOf(false) }

        fun go(dest: String) {
            if (route != dest) nav.navigate(dest) { launchSingleTop = true }
        }


        fun goPremium(dest: String, feature: PremiumFeature) {
            if (vm.premiumActionGate.allow(feature)) go(dest)
        }

        LaunchedEffect(premiumRequest?.id) {
            val request = premiumRequest ?: return@LaunchedEffect
            vm.premiumActionGate.consume(request.id)
            when (request.access) {
                FeatureAccess.Allowed -> Unit
                FeatureAccess.Pending -> {
                    vm.refreshBilling()
                    Toast.makeText(ctx, ctx.getString(com.nova.iptv.R.string.subscription_checking_action), Toast.LENGTH_SHORT).show()
                }
                is FeatureAccess.Denied -> if (nav.currentDestination?.route != Routes.Subscription) {
                    nav.navigate(Routes.Subscription) { launchSingleTop = true }
                }
            }
        }

        val parentalGate = com.nova.iptv.ui.parental.rememberTvParentalGate(
            isLocked = { channelId ->
                val channel = vm.playlists.channelById(channelId)
                channel != null && com.nova.iptv.ui.mobile.parental.MobileParentalPolicy.isLocked(
                    channel,
                    vm.settings.settings.value.asLockSettings(),
                )
            },
            verifyPin = { pin -> vm.settings.verifyPin(pin) },
            isVodLocked = { vodId ->
                val vod = vm.playlists.getVod(vodId)
                vod != null && com.nova.iptv.ui.mobile.parental.MobileParentalPolicy.isVodLocked(
                    vod,
                    vm.settings.settings.value.asLockSettings(),
                )
            },
            isEpisodeLocked = { targetId ->
                val lock = vm.settings.settings.value.asLockSettings()
                val directVod = vm.playlists.getVod(targetId)
                if (directVod != null) {
                    com.nova.iptv.ui.mobile.parental.MobileParentalPolicy.isVodLocked(directVod, lock)
                } else {
                    val episode = vm.playlists.getEpisode(targetId)
                    val series = episode?.let { vm.playlists.getVod(it.seriesId) }
                    series != null && com.nova.iptv.ui.mobile.parental.MobileParentalPolicy.isVodLocked(series, lock)
                }
            },
        )

        LaunchedEffect(settings.parentalEnabled, settings.lockedGroups, settings.parentalPinHash) {
            parentalGate.forgetUnlocked()
        }

        LaunchedEffect(reminderLaunch, watchNextLaunch, loadedSettings, playlists, route) {
            if (watchNextLaunch != null) return@LaunchedEffect
            val reminder = reminderLaunch ?: return@LaunchedEffect
            if (loadedSettings == null || playlists == null || route == Routes.Splash) return@LaunchedEffect
            val destination = if (reminder.playNow) {
                Routes.player(PlayTarget.live(reminder.channelId))
            } else {
                reminder.programId.takeIf { it.isNotBlank() }?.let(Routes::guideProgram) ?: Routes.Guide
            }
            if (reminder.playNow) {
                parentalGate.play(reminder.channelId) {
                    nav.navigate(destination) { launchSingleTop = true }
                }
            } else {
                nav.navigate(destination) { launchSingleTop = true }
            }
            onReminderConsumed()
        }

        LaunchedEffect(watchNextLaunch, loadedSettings, playlists, route) {
            val target = watchNextLaunch ?: return@LaunchedEffect
            val readySettings = loadedSettings
            if (readySettings == null) return@LaunchedEffect
            if (playlists == null || route == Routes.Splash) return@LaunchedEffect
            if (!readySettings.tvHomeContinueWatching || readySettings.parentalEnabled) {
                onWatchNextConsumed()
                return@LaunchedEffect
            }
            val channelId = target.channelId ?: target.id.takeIf { target.kind.equals("LIVE", true) }
            if (channelId != null) {
                parentalGate.play(channelId) {
                    nav.navigate(Routes.player(target)) { launchSingleTop = true }
                }
            } else {
                nav.navigate(Routes.player(target)) { launchSingleTop = true }
            }
            onWatchNextConsumed()
        }

        LaunchedEffect(searchLaunch, loadedSettings, playlists, route) {
            val target = searchLaunch ?: return@LaunchedEffect
            if (playlists == null || route == Routes.Splash) return@LaunchedEffect
            val channelId = target.channelId ?: target.id.takeIf { target.kind.equals("LIVE", true) }
            when {
                channelId != null -> parentalGate.play(channelId) {
                    nav.navigate(Routes.player(target)) { launchSingleTop = true }
                }
                target.kind.equals("MOVIE", true) -> parentalGate.openVod(target.id) {
                    nav.navigate(Routes.detail("movie", target.id)) { launchSingleTop = true }
                }
                target.kind.equals("SERIES", true) -> {
                    val isSeriesVod = vm.playlists.getVod(target.id) != null
                    parentalGate.playEpisode(target.id) {
                        val dest = if (isSeriesVod) Routes.detail("series", target.id) else Routes.player(target)
                        nav.navigate(dest) { launchSingleTop = true }
                    }
                }
                else -> nav.navigate(Routes.player(target)) { launchSingleTop = true }
            }
            onSearchConsumed()
        }

        BackHandler(enabled = true) {
            when (backDecision(route, nav.previousBackStackEntry != null)) {
                BackDecision.EXIT_APP -> exit = true
                BackDecision.POP_BACK_STACK -> nav.popBackStack()
                BackDecision.GO_HOME -> {
                    if (!nav.popBackStack()) {
                        nav.navigate(Routes.Home) { popUpTo(0) { inclusive = true } }
                    }
                }
            }
        }

        Box(
            Modifier
                .fillMaxSize()
                .background(novaColors().background)
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyUp) return@onPreviewKeyEvent false
                    val code = event.nativeKeyEvent.keyCode
                    val playing = route?.startsWith("player") == true
                    when (code) {
                        KeyEvent.KEYCODE_GUIDE -> {
                            go(Routes.Guide); true
                        }
                        KeyEvent.KEYCODE_SEARCH -> {
                            go(Routes.Search); true
                        }
                        KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_CHANNEL_DOWN -> playing
                        else -> false
                    }
                }
                .onKeyEvent { event ->
                    if (event.type != KeyEventType.KeyUp) return@onKeyEvent false
                    val code = event.nativeKeyEvent.keyCode
                    val playing = route?.startsWith("player") == true
                    when (code) {
                        KeyEvent.KEYCODE_MENU -> {
                            if (playing) false else {
                                go(Routes.Settings); true
                            }
                        }
                        else -> false
                    }
                },
        ) {
            NavHost(
                navController = nav,
                startDestination = Routes.Splash,
                enterTransition = { fadeIn() },
                exitTransition = { fadeOut() },
            ) {
                composable(Routes.Splash) {
                    SplashScreen()
                    LaunchedEffect(loadedSettings, playlists, reminderLaunch, watchNextLaunch) {
                        val readySettings = loadedSettings ?: return@LaunchedEffect
                        val readyPlaylists = playlists ?: return@LaunchedEffect
                        // Give the startup mark a minimum moment on screen; the
                        // logo animation itself runs in parallel with loading.
                        kotlinx.coroutines.delay(750)
                        withFrameNanos { }
                        if (readyPlaylists.isEmpty()) {
                            nav.navigate(Routes.AddPlaylist) {
                                popUpTo(Routes.Splash) { inclusive = true }
                            }
                            return@LaunchedEffect
                        }
                        val allowedWatchNext = watchNextLaunch?.takeIf {
                            readySettings.tvHomeContinueWatching && !readySettings.parentalEnabled
                        }
                        val deferPlayReminderToGate = reminderLaunch?.playNow == true && readySettings.parentalEnabled
                        val directReminder = reminderLaunch?.takeUnless { deferPlayReminderToGate }
                        val dest = allowedWatchNext?.let(Routes::player) ?: directReminder?.let { reminder ->
                            if (reminder.playNow) Routes.player(PlayTarget.live(reminder.channelId))
                            else reminder.programId.takeIf { it.isNotBlank() }?.let(Routes::guideProgram) ?: Routes.Guide
                        } ?: when (readySettings.startupMode) {
                            // Home opens on the Home tab, Live TV on the channel list (HomeViewModel).
                            StartupMode.HOME, StartupMode.LIVE_TV -> Routes.Home
                            StartupMode.FAVORITES -> Routes.HomeFavorites
                            StartupMode.GUIDE -> Routes.Guide
                            // Never open fullscreen on cold start: a bad last
                            // URL used to crash before Home or Add Playlist.
                            StartupMode.LAST_CHANNEL -> Routes.Home
                        }
                        nav.navigate(dest) { popUpTo(Routes.Splash) { inclusive = true } }
                        if (watchNextLaunch != null) onWatchNextConsumed()
                        else if (directReminder != null) onReminderConsumed()
                    }
                }
                composable(Routes.Home) {
                    HomeRoute(
                        onNavigate = { destination ->
                            when (destination) {
                                Routes.MultiView -> goPremium(destination, PremiumFeature.MULTIVIEW)
                                Routes.AddPlaylist -> {
                                    if (playlists.orEmpty().isEmpty()) go(destination)
                                    else goPremium(destination, PremiumFeature.ADDITIONAL_PLAYLISTS)
                                }
                                else -> go(destination)
                            }
                        },
                        onPlay = { target -> nav.navigate(Routes.player(target)) },
                        onDetail = { kind, id ->
                            parentalGate.openVod(id) { nav.navigate(Routes.detail(kind, id)) }
                        },
                        onExit = { exit = true },
                        onResumeHistory = { history ->
                            // Continue Watching on the Home tab: resume in place, behind the PIN gate.
                            when (history.kind) {
                                com.nova.iptv.domain.model.WatchKind.MOVIE -> parentalGate.openVod(history.targetId) {
                                    nav.navigate(Routes.player(PlayTarget.vod(id = history.targetId, title = history.title, resumeMs = history.positionMs)))
                                }
                                com.nova.iptv.domain.model.WatchKind.SERIES -> parentalGate.playEpisode(history.targetId) {
                                    nav.navigate(Routes.player(PlayTarget.episode(id = history.targetId, title = history.title, resumeMs = history.positionMs)))
                                }
                                else -> Unit
                            }
                        },
                    )
                }
                composable(Routes.HomeFavorites) {
                    HomeRoute(
                        onNavigate = { destination ->
                            when (destination) {
                                Routes.MultiView -> goPremium(destination, PremiumFeature.MULTIVIEW)
                                Routes.AddPlaylist -> {
                                    if (playlists.orEmpty().isEmpty()) go(destination)
                                    else goPremium(destination, PremiumFeature.ADDITIONAL_PLAYLISTS)
                                }
                                else -> go(destination)
                            }
                        },
                        onPlay = { target -> nav.navigate(Routes.player(target)) },
                        onDetail = { kind, id ->
                            parentalGate.openVod(id) { nav.navigate(Routes.detail(kind, id)) }
                        },
                        openFavoritesOnStart = true,
                        onExit = { exit = true },
                        onResumeHistory = { history ->
                            // Continue Watching on the Home tab: resume in place, behind the PIN gate.
                            when (history.kind) {
                                com.nova.iptv.domain.model.WatchKind.MOVIE -> parentalGate.openVod(history.targetId) {
                                    nav.navigate(Routes.player(PlayTarget.vod(id = history.targetId, title = history.title, resumeMs = history.positionMs)))
                                }
                                com.nova.iptv.domain.model.WatchKind.SERIES -> parentalGate.playEpisode(history.targetId) {
                                    nav.navigate(Routes.player(PlayTarget.episode(id = history.targetId, title = history.title, resumeMs = history.positionMs)))
                                }
                                else -> Unit
                            }
                        },
                    )
                }
                composable(Routes.Guide) {
                    GuideRoute(
                        onPlay = { target ->
                            val channelId = target.channelId ?: target.id.takeIf { target.kind.equals("LIVE", true) }
                            if (channelId != null) {
                                parentalGate.play(channelId) { nav.navigate(Routes.player(target)) }
                            } else {
                                nav.navigate(Routes.player(target))
                            }
                        },
                        onBack = { nav.popBackStack() },
                    )
                }
                composable(
                    Routes.GuideProgram,
                    arguments = listOf(navArgument("programId") { type = NavType.StringType }),
                ) { reminderEntry ->
                    GuideRoute(
                        onPlay = { target ->
                            val channelId = target.channelId ?: target.id.takeIf { target.kind.equals("LIVE", true) }
                            if (channelId != null) {
                                parentalGate.play(channelId) { nav.navigate(Routes.player(target)) }
                            } else {
                                nav.navigate(Routes.player(target))
                            }
                        },
                        onBack = { nav.popBackStack() },
                        initialProgramId = reminderEntry.arguments?.getString("programId"),
                    )
                }
                composable(
                    Routes.Player,
                    arguments = listOf(navArgument("targetJson") { type = NavType.StringType }),
                ) { be ->
                    val raw = be.arguments?.getString("targetJson").orEmpty()
                    // Captured once per entry: during the pop transition the "previous" entry
                    // is no longer the screen this player was opened from.
                    val previousRoute = remember(be) { nav.previousBackStackEntry?.destination?.route }
                    PlayerRoute(
                        target = PlayTarget.parse(raw),
                        returnToPreviewHost = previousRoute in PREVIEW_HOST_ROUTES,
                        previewHostAutoplays = previousRoute in AUTOPLAY_PREVIEW_HOST_ROUTES,
                        onBack = { nav.popBackStack() },
                        onGuide = { go(Routes.Guide) },
                        onMulti = { goPremium(Routes.MultiView, PremiumFeature.MULTIVIEW) },
                        onZapTarget = { nav.navigate(Routes.player(it)) { popUpTo(Routes.Player) { inclusive = true } } },
                    )
                }
                composable(Routes.Movies) {
                    MoviesRoute(
                        onDetail = { id ->
                            parentalGate.openVod(id) { nav.navigate(Routes.detail("movie", id)) }
                        },
                        onBack = { nav.popBackStack() },
                    )
                }
                composable(Routes.Series) {
                    SeriesRoute(
                        onDetail = { id ->
                            parentalGate.openVod(id) { nav.navigate(Routes.detail("series", id)) }
                        },
                        onBack = { nav.popBackStack() },
                    )
                }
                composable(
                    Routes.Detail,
                    arguments = listOf(
                        navArgument("kind") { type = NavType.StringType },
                        navArgument("id") { type = NavType.StringType },
                    ),
                ) { be ->
                    DetailRoute(
                        kind = be.arguments?.getString("kind").orEmpty(),
                        id = be.arguments?.getString("id").orEmpty(),
                        onPlay = { nav.navigate(Routes.player(it)) },
                        onOpen = { k, i ->
                            parentalGate.openVod(i) { nav.navigate(Routes.detail(k, i)) }
                        },
                        onBack = { nav.popBackStack() },
                    )
                }
                composable(Routes.Recordings) {
                    RecordingsRoute(
                        onPlay = { nav.navigate(Routes.player(it)) },
                        onBack = { nav.popBackStack() },
                    )
                }
                composable(
                    Routes.SearchWithQuery,
                    arguments = listOf(navArgument("q") { type = NavType.StringType; defaultValue = "" }),
                ) {
                    SearchRoute(
                        onPlay = { target ->
                            val channelId = target.channelId ?: target.id.takeIf { target.kind.equals("LIVE", true) }
                            if (channelId != null) {
                                parentalGate.play(channelId) { nav.navigate(Routes.player(target)) }
                            } else {
                                nav.navigate(Routes.player(target))
                            }
                        },
                        onDetail = { k, i ->
                            parentalGate.openVod(i) { nav.navigate(Routes.detail(k, i)) }
                        },
                        onBack = { nav.popBackStack() },
                    )
                }
                composable(Routes.Settings) {
                    SettingsRoute(
                        onAddPlaylist = {
                            if (playlists.orEmpty().isEmpty()) go(Routes.AddPlaylist)
                            else goPremium(Routes.AddPlaylist, PremiumFeature.ADDITIONAL_PLAYLISTS)
                        },
                        onDiagnostics = { go(Routes.Diagnostics) },
                        onSubscription = { go(Routes.Subscription) },
                        onBack = { nav.popBackStack() },
                    )
                }
                composable(
                    route = "${Routes.AddPlaylist}?mode={mode}",
                    arguments = listOf(androidx.navigation.navArgument("mode") { defaultValue = "pick" })
                ) { backStackEntry ->
                    val modeParam = backStackEntry.arguments?.getString("mode") ?: "pick"
                    val initialMode = if (modeParam == "mobile") com.nova.iptv.ui.playlist.AddMode.MOBILE_LOGIN else com.nova.iptv.ui.playlist.AddMode.PICK
                    AddPlaylistRoute(
                        initialMode = initialMode,
                        onDone = {
                            nav.navigate(Routes.Home) {
                                popUpTo(Routes.Splash) { inclusive = true }
                            }
                        },
                        onBack = {
                            if (!nav.popBackStack()) {
                                nav.navigate(Routes.Home) { popUpTo(Routes.Splash) { inclusive = true } }
                            }
                        },
                        onPlayTarget = { target -> nav.navigate(Routes.player(target)) },
                        onListPlaylists = { nav.navigate(Routes.Settings) },
                    )
                }
                composable(Routes.MultiView) {
                    MultiViewRoute(
                        onFullscreen = { nav.navigate(Routes.player(it)) },
                        onBack = { nav.popBackStack() },
                    )
                }
                composable(Routes.Diagnostics) {
                    DiagnosticsRoute(onBack = { nav.popBackStack() })
                }
                composable(Routes.Subscription) {
                    SubscriptionRoute(
                        returnAfterPurchase = pendingPremiumFeature != null,
                        onBack = {
                            vm.premiumActionGate.clearPendingFeature()
                            nav.popBackStack()
                        },
                    )
                }
            }
            if (exit) {
                ExitConfirm(
                    onExit = { ctx.findActivity()?.finish() },
                    onStay = { exit = false },
                )
            }
        }
    }
}


private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Routes whose screen hosts a live preview pane that can adopt a demoted fullscreen player. */
private val PREVIEW_HOST_ROUTES = setOf(
    Routes.Home,
    Routes.HomeFavorites,
    Routes.Guide,
    Routes.GuideProgram,
)

/** Preview hosts whose pane always plays; the Guide pane follows the "Autoplay preview" setting. */
private val AUTOPLAY_PREVIEW_HOST_ROUTES = setOf(
    Routes.Home,
    Routes.HomeFavorites,
)
