@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package com.nova.iptv.ui.home

import android.view.KeyEvent
import android.view.ViewGroup
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import com.nova.iptv.ui.components.TvTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Close
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.nova.iptv.domain.model.WatchHistory
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.exoplayer.ExoPlayer
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import com.nova.iptv.R
import com.nova.iptv.core.util.GroupOrder
import com.nova.iptv.core.util.TimeFmt
import com.nova.iptv.data.player.PlayerManager
import com.nova.iptv.data.playlist.PlaylistImporter
import com.nova.iptv.data.player.headersFor
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.CatalogSort
import com.nova.iptv.domain.model.HomeCategory
import com.nova.iptv.domain.model.ImportProgress
import com.nova.iptv.domain.model.ListStyle
import com.nova.iptv.domain.model.NowNext
import com.nova.iptv.domain.model.PosterSize
import com.nova.iptv.domain.model.Program
import com.nova.iptv.domain.model.*
import com.nova.iptv.nav.PlayTarget
import com.nova.iptv.ui.mobile.parental.MobileParentalPolicy
import com.nova.iptv.ui.mobile.parental.asLockSettings
import com.nova.iptv.nav.Routes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import com.nova.iptv.nav.TvLazyColumn
import com.nova.iptv.nav.TvLazyVerticalGrid
import com.nova.iptv.nav.dpadClickable
import com.nova.iptv.nav.focusHighlight
import com.nova.iptv.nav.rememberFocusRestorer
import com.nova.iptv.nav.rememberTrackedFocus
import com.nova.iptv.ui.components.CenteredProgressIndicator
import com.nova.iptv.ui.components.ChannelRow
import com.nova.iptv.ui.components.EmptyState
import com.nova.iptv.ui.components.FocusButton
import com.nova.iptv.ui.components.GlassPanel
import com.nova.iptv.ui.components.NovaTopBar
import com.nova.iptv.ui.components.PinDialog
import com.nova.iptv.ui.components.PosterCard
import com.nova.iptv.ui.theme.FocusAnimMs
import com.nova.iptv.ui.theme.GlassPanelWidthDialog
import com.nova.iptv.ui.theme.inkOn
import com.nova.iptv.ui.theme.LocalNovaPalette
import com.nova.iptv.ui.theme.NovaEmphasized
import com.nova.iptv.ui.theme.PaneGroups
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

data class HomeBrowserActions(
    val onMovieBrowserChange: (String, CatalogSort) -> Unit = { _, _ -> },
    val onSeriesBrowserChange: (String, CatalogSort) -> Unit = { _, _ -> },
    val onLiveBrowserChange: (String, CatalogSort) -> Unit = { _, _ -> },
)

data class HomeVirtualGroupActions(
    val groups: List<VirtualGroup> = emptyList(),
    val channelVirtualGroupIds: (String) -> Flow<List<String>> = { flowOf(emptyList()) },
    val onToggleChannel: (groupId: String, channelId: String, playlistId: String, isMember: Boolean) -> Unit = { _, _, _, _ -> },
    val onCreateGroup: (name: String, channelId: String, playlistId: String) -> Unit = { _, _, _ -> },
)

@HiltViewModel
class HomePlayerBridge @Inject constructor(
    val playerManager: PlayerManager,
    val settings: com.nova.iptv.data.local.SettingsRepository,
    val importer: PlaylistImporter,
    val artworkEnrichment: com.nova.iptv.data.remote.ArtworkEnrichment,
) : ViewModel()

@Composable
fun HomeRoute(
    onNavigate: (String) -> Unit,
    onPlay: (PlayTarget) -> Unit,
    onDetail: (String, String) -> Unit,
    openFavoritesOnStart: Boolean = false,
    onExit: () -> Unit = {},
    onResumeHistory: (WatchHistory) -> Unit = {},
    vm: HomeViewModel = hiltViewModel(),
    bridge: HomePlayerBridge = hiltViewModel(),
) {
    var startupDestinationApplied by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(openFavoritesOnStart, startupDestinationApplied) {
        if (openFavoritesOnStart && !startupDestinationApplied) {
            startupDestinationApplied = true
            vm.openLiveFavorites()
        }
    }
    val state by vm.state.collectAsStateWithLifecycle()
    // Back from fullscreen after a zap: the demoted player is still showing the channel the
    // user ended on. Point the preview at that channel rather than the one they started from.
    val latestState = rememberUpdatedState(state)
    val routeLifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(routeLifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val current = latestState.value
                val watchedId = bridge.playerManager.demotedPreviewChannelId()
                if (watchedId != null &&
                    current.settings.preview &&
                    current.category == HomeCategory.LIVE &&
                    current.previewChannel?.id != watchedId
                ) {
                    vm.adoptWatchedPreviewChannel(watchedId)
                }
            }
        }
        routeLifecycleOwner.lifecycle.addObserver(observer)
        onDispose { routeLifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // While a title page (or the player, Settings…) covers Home, catalog writes are held back from
    // the Movies/Series grids; Back then shows the grid from its cache at once instead of an empty
    // grid and a spinner, and the held change reloads it in place a moment later.
    val catalogGateScope = rememberCoroutineScope()
    DisposableEffect(routeLifecycleOwner) {
        var reopen: kotlinx.coroutines.Job? = null
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    reopen?.cancel()
                    vm.setCatalogVisible(false)
                }
                Lifecycle.Event.ON_RESUME -> {
                    reopen?.cancel()
                    reopen = catalogGateScope.launch {
                        kotlinx.coroutines.delay(CATALOG_REOPEN_DELAY_MS)
                        vm.setCatalogVisible(true)
                    }
                }
                else -> Unit
            }
        }
        routeLifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            reopen?.cancel()
            routeLifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    val movieItems = vm.moviesPaging.collectAsLazyPagingItems()
    val seriesItems = vm.seriesPaging.collectAsLazyPagingItems()
    val liveItems = vm.livePaging.collectAsLazyPagingItems()
    val syncProgress by bridge.importer.syncProgress.collectAsStateWithLifecycle()
    val artworkStatus by bridge.artworkEnrichment.status.collectAsStateWithLifecycle()
    val tvHome by vm.tvHome.collectAsStateWithLifecycle()
    val discovery by vm.discovery.collectAsStateWithLifecycle()
    HomeScreen(
        state = state,
        movieItems = movieItems,
        seriesItems = seriesItems,
        liveItems = liveItems,
        browserActions = HomeBrowserActions(
            onMovieBrowserChange = vm::updateMovieBrowser,
            onSeriesBrowserChange = vm::updateSeriesBrowser,
            onLiveBrowserChange = vm::updateLiveBrowser,
        ),
        onCategory = { cat ->
            when (cat) {
                HomeCategory.GUIDE -> onNavigate(Routes.Guide)
                HomeCategory.RECORDINGS -> onNavigate(Routes.Recordings)
                HomeCategory.MULTIVIEW -> onNavigate(Routes.MultiView)
                HomeCategory.SEARCH -> onNavigate(Routes.Search)
                HomeCategory.SETTINGS -> onNavigate(Routes.Settings)
                else -> vm.selectCategory(cat)
            }
        },
        onGroup = vm::selectGroup,
        onReorderGroups = vm::saveGroupOrder,
        onChannelFocus = vm::focusChannel,
        onChannelVisible = vm::prefetchChannelEpg,
        onPreviewChannel = vm::selectPreviewChannel,
        onWatch = { ch ->
            if (state.previewChannel?.id == ch.id) {
                bridge.playerManager.beginPreviewHandoff()
            }
            onPlay(PlayTarget.live(ch.id, ch.name, ch.number, ch.streamUrl, state.groupId))
        },
        onCatchup = { ch, program ->
            onPlay(PlayTarget.catchup(ch.id, program.id, program.startMs, program.endMs, program.title, null))
        },
        onRecordProgram = vm::recordProgram,
        onStopRecording = vm::stopRecording,
        onRemindProgram = vm::remindProgram,
        onVod = { item ->
            onDetail(if (item.kind.name == "SERIES") "series" else "movie", item.id)
        },
        onToggleFav = vm::toggleFavorite,
        onHide = vm::hideChannel,
        onAssignEpg = vm::assignEpg,
        onSearchEpg = vm::searchEpgNames,
        onAddPlaylist = { onNavigate(Routes.AddPlaylist) },
        onMobileSetup = { onNavigate(Routes.AddPlaylist + "?mode=mobile") },
        onExit = onExit,
        onSetChannelNumber = vm::setChannelNumber,
        virtualGroupActions = HomeVirtualGroupActions(
            groups = vm.virtualGroups.collectAsStateWithLifecycle().value,
            channelVirtualGroupIds = vm::channelVirtualGroupIds,
            onToggleChannel = vm::toggleChannelInVirtualGroup,
            onCreateGroup = vm::createVirtualGroup,
        ),
        playerManager = bridge.playerManager,
        verifyPin = { pin -> bridge.settings.verifyPin(pin) },
        syncProgress = syncProgress,
        artworkStatus = artworkStatus,
        tvHome = tvHome,
        discovery = discovery,
        onAskVesper = { query -> onNavigate(Routes.search(query)) },
        onResumeHistory = onResumeHistory,
    )
}

@Stable
internal class HomeDialogState {
    var actionsFor by mutableStateOf<Channel?>(null)
    var changeNumberFor by mutableStateOf<Channel?>(null)
    var virtualGroupsFor by mutableStateOf<Channel?>(null)
    var assignFor by mutableStateOf<Channel?>(null)
    var selectedProgram by mutableStateOf<Pair<Channel, Program>?>(null)
    var pendingPinAction by mutableStateOf<(() -> Unit)?>(null)
    var pinError by mutableStateOf(false)
}

@Composable
fun HomeScreen(
    state: HomeUiState,
    movieItems: LazyPagingItems<VodItem>? = null,
    seriesItems: LazyPagingItems<VodItem>? = null,
    liveItems: LazyPagingItems<Channel>? = null,
    browserActions: HomeBrowserActions = HomeBrowserActions(),
    onCategory: (HomeCategory) -> Unit,
    onGroup: (String) -> Unit,
    onReorderGroups: (List<String>) -> Unit = {},
    onChannelFocus: (String?) -> Unit,
    onChannelVisible: (String) -> Unit,
    onPreviewChannel: (String) -> Unit,
    onWatch: (Channel) -> Unit,
    onCatchup: (Channel, Program) -> Unit,
    onRecordProgram: (Channel, Program) -> Unit,
    onStopRecording: (Channel, Program) -> Unit,
    onRemindProgram: (Channel, Program) -> Unit,
    onVod: (VodItem) -> Unit,
    onToggleFav: (String) -> Unit,
    onHide: (String) -> Unit,
    onAssignEpg: (String, String) -> Unit,
    onSearchEpg: (String, (List<Pair<String, String>>) -> Unit) -> Unit,
    onAddPlaylist: () -> Unit,
    onMobileSetup: () -> Unit = {},
    onExit: () -> Unit = {},
    onSetChannelNumber: (String, Int?) -> Unit = { _, _ -> },
    virtualGroupActions: HomeVirtualGroupActions = HomeVirtualGroupActions(),
    playerManager: PlayerManager,
    verifyPin: suspend (String) -> Boolean,
    syncProgress: ImportProgress?,
    artworkStatus: com.nova.iptv.data.remote.ArtworkEnrichStatus = com.nova.iptv.data.remote.ArtworkEnrichStatus(),
    tvHome: TvHomeData = TvHomeData(),
    discovery: HomeDiscovery = HomeDiscovery(),
    onAskVesper: (String) -> Unit = {},
    onResumeHistory: (WatchHistory) -> Unit = {},
) {
    val colors = LocalNovaPalette.current
    val isHome = state.category == HomeCategory.HOME
    val homeFocus = rememberTrackedFocus()
    // The Home card that opened the player/details page, so Back lands on it again.
    var homeReturnKey by rememberSaveable { mutableStateOf<String?>(null) }
    var homeAutoFocused by rememberSaveable { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val catFocus = rememberTrackedFocus()
    val groupFocus = rememberFocusRestorer()
    val contentFocus = rememberFocusRestorer()
    val dialogState = remember { HomeDialogState() }
    val gateChannel: (Channel, () -> Unit) -> Unit = { ch, action ->
        if (MobileParentalPolicy.isLocked(ch, state.settings.asLockSettings())) {
            dialogState.pendingPinAction = action
        } else {
            action()
        }
    }
    // main = full Live/Movies labels; folders = icon rail + groups; content = both hidden.
    var chrome by rememberSaveable { mutableStateOf("main") }
    var restoreGroupRequest by rememberSaveable { mutableStateOf(0) }
    var returnChannelId by rememberSaveable { mutableStateOf<String?>(null) }
    var returnChannelIndex by rememberSaveable { mutableIntStateOf(-1) }
    var returnChannelListKey by rememberSaveable { mutableStateOf("") }
    // Keep the actively selected channel independent from the currently visible
    // category. Browsing another Live group must not stop or replace playback.
    var returnVodId by rememberSaveable { mutableStateOf<String?>(null) }
    var returnVodIndex by rememberSaveable { mutableIntStateOf(-1) }
    var returnVodListKey by rememberSaveable { mutableStateOf("") }
    val lifecycleOwner = LocalLifecycleOwner.current
    var resumeTick by remember { mutableIntStateOf(1) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // Do not consume a return target on the click that created it. The Home
    // entry can still be composed for a short transition while Player/Detail
    // takes focus. These arms are enabled only after Home resumes, or when a
    // restored Home entry is created with an already-pending target.
    var channelRestoreArmed by remember { mutableStateOf(returnChannelId != null) }
    var vodRestoreArmed by remember { mutableStateOf(returnVodId != null) }
    // Same arming for the Home tab's cards and chips.
    var homeRestoreArmed by remember { mutableStateOf(homeReturnKey != null) }
    val firstResumeTick = remember { resumeTick }
    LaunchedEffect(resumeTick) {
        if (resumeTick != firstResumeTick) {
            if (returnChannelId != null) channelRestoreArmed = true
            if (returnVodId != null) vodRestoreArmed = true
            if (homeReturnKey != null) homeRestoreArmed = true
        }
    }
    var vodQuery by rememberSaveable { mutableStateOf("") }
    // Not `var by`: every D-pad move wrote this and recomposed HomeScreen +
    // the whole poster grid, which ANR'd hold-Down (input timed out 5s).
    val focusedContentIndex = rememberSaveable { mutableIntStateOf(-1) }

    // Bumped when Back leaves the toolbar: the content pane refocuses the
    // last browsed item instead of the app exiting.
    var contentRefocusRequest by rememberSaveable { mutableIntStateOf(0) }
    var movieSort by rememberSaveable(state.settings.movieSort) {
        mutableStateOf(VodSort.valueOf(state.settings.movieSort.name))
    }
    var seriesSort by rememberSaveable(state.settings.seriesSort) {
        mutableStateOf(VodSort.valueOf(state.settings.seriesSort.name))
    }
    var liveQuery by rememberSaveable { mutableStateOf("") }
    var liveSort by rememberSaveable(state.settings.liveSort) {
        mutableStateOf(VodSort.valueOf(state.settings.liveSort.name))
    }
    val groupListState = rememberLazyListState()
    // A saved restore point must survive returning from detail, but must not
    // jump the grid after the query/sort actually changes.
    var lastBrowserSignature by rememberSaveable { mutableStateOf(" ") }
    val activeVodSort = when (state.category) {
        HomeCategory.MOVIES -> movieSort
        HomeCategory.SERIES -> seriesSort
        else -> VodSort.PROVIDER
    }
    val browserSignature = "$vodQuery|$activeVodSort"
    LaunchedEffect(browserSignature) {
        if (lastBrowserSignature != " " && browserSignature != lastBrowserSignature) {
            returnVodId = null
            returnVodIndex = -1
            returnVodListKey = ""
            vodRestoreArmed = false
        }
        lastBrowserSignature = browserSignature
    }
    var lastCatGroup by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(state.category, state.groupId) {
        focusedContentIndex.intValue = -1
        val key = "${state.category.name}:${state.groupId}"
        if (lastCatGroup != null && lastCatGroup != key) {
            returnVodId = null
            returnVodIndex = -1
            returnVodListKey = ""
            returnChannelId = null
            returnChannelIndex = -1
            returnChannelListKey = ""
            channelRestoreArmed = false
            vodRestoreArmed = false
        }
        lastCatGroup = key
    }
    LaunchedEffect(state.category, state.groupId, vodQuery, activeVodSort) {
        // Debounce keystrokes so typing does not re-query Room per character.
        if (vodQuery.isNotEmpty()) delay(180)
        when (state.category) {
            HomeCategory.MOVIES -> browserActions.onMovieBrowserChange(vodQuery, CatalogSort.valueOf(movieSort.name))
            HomeCategory.SERIES -> browserActions.onSeriesBrowserChange(vodQuery, CatalogSort.valueOf(seriesSort.name))
            else -> Unit
        }
    }
    LaunchedEffect(state.category, state.groupId, liveQuery, liveSort) {
        if (state.category == HomeCategory.LIVE) {
            if (liveQuery.isNotEmpty()) delay(180)
            browserActions.onLiveBrowserChange(liveQuery, CatalogSort.valueOf(liveSort.name))
        }
    }
    val showPreview = state.settings.preview && state.category == HomeCategory.LIVE
    // PreviewPane releases the preview when it leaves composition, but it cannot do that when
    // it was never composed. Returning here with a demoted fullscreen player and no pane to
    // show it would leave live audio playing behind the screen.
    val previewPaneExpected = showPreview && state.previewChannel != null
    LaunchedEffect(resumeTick, previewPaneExpected) {
        if (!previewPaneExpected) playerManager.releasePreview()
    }
    val posterMode = state.category == HomeCategory.MOVIES || state.category == HomeCategory.SERIES
    val selectedFolder = state.groups.firstOrNull { it.id == state.groupId }
    val contentCatalog = state.category == HomeCategory.LIVE || posterMode
    val pagedForCount = when (state.category) {
        HomeCategory.MOVIES -> movieItems
        HomeCategory.SERIES -> seriesItems
        HomeCategory.LIVE -> liveItems
        else -> null
    }
    val loadedCount = pagedForCount?.itemCount ?: 0
    val pagingFinished = pagedForCount != null &&
        pagedForCount.loadState.refresh is LoadState.NotLoading &&
        (pagedForCount.loadState.append as? LoadState.NotLoading)?.endOfPaginationReached == true
    val showFolderHeadline = chrome == "content" && contentCatalog && selectedFolder != null
    val folderLabel = selectedFolder?.label.orEmpty()
    val folderCount = selectedFolder?.count ?: 0
    val searchingFolder = vodQuery.isNotBlank() || liveQuery.isNotBlank()
    val onVodLatest = rememberUpdatedState(onVod)
    val contentListKey = "${state.category.name}:${state.groupId}"
    val contentListKeyLatest = rememberUpdatedState(contentListKey)
    // Capture the exact row before navigating to Player. The list can be
    // paged, reordered by the provider, or rebuilt while the player is open, so
    // the return target needs both the list key and the index that was focused
    // at the moment playback started.
    val rememberChannelReturn: (Channel, Int) -> Unit = { channel, index ->
        // This is a new navigation request, not the completion of an older
        // restore. Re-arm it only when Home comes back from Player.
        channelRestoreArmed = false
        returnChannelId = channel.id
        returnChannelIndex = index.coerceAtLeast(0)
        returnChannelListKey = contentListKey
    }
    val rememberFocusedChannelReturn: (Channel) -> Unit = { channel ->
        rememberChannelReturn(channel, focusedContentIndex.intValue)
    }
    val onPosterClick = remember {
        { item: VodItem, index: Int ->
            // This is a new navigation request, not the completion of an older
            // restore. Re-arm it only when Home comes back from Detail/Player.
            vodRestoreArmed = false
            returnVodIndex = index
            returnVodId = item.id
            returnVodListKey = contentListKeyLatest.value
            onVodLatest.value(item)
        }
    }
    // Remembered so hold-Down does not rebuild PagedVodPane's item lambdas.
    // Writing intValue must not go through `var by` or HomeScreen recomposes.
    val onPosterFocus = remember(focusedContentIndex) {
        { id: String, index: Int ->
            focusedContentIndex.intValue = index
            // Clear only after Home has actually resumed. Without this arm a
            // focus callback during the outgoing navigation could consume the
            // target before the detail/player route was opened.
            if (vodRestoreArmed && id == returnVodId && returnVodListKey == contentListKeyLatest.value) {
                vodRestoreArmed = false
                returnVodId = null
                returnVodIndex = -1
                returnVodListKey = ""
            }
        }
    }
    val onChannelFocusLatest = rememberUpdatedState(onChannelFocus)
    // Do not write returnChannelId here: that recomposed HomeScreen + PreviewPane
    // (SurfaceView) on every live D-pad move and ANR'd hold-Down.
    val onLiveFocus = remember(focusedContentIndex) {
        { id: String?, index: Int ->
            focusedContentIndex.intValue = index
            if (channelRestoreArmed && id != null && id == returnChannelId && returnChannelListKey == contentListKeyLatest.value) {
                channelRestoreArmed = false
                returnChannelId = null
                returnChannelIndex = -1
                returnChannelListKey = ""
            }
            onChannelFocusLatest.value(id)
        }
    }
    val catCollapsed = chrome != "main"
    val catPaneWidth by animateDpAsState(
        targetValue = if (catCollapsed) 72.dp else 156.dp,
        animationSpec = tween(FocusAnimMs, easing = NovaEmphasized),
        label = "catPaneWidth",
    )
    val showNav = chrome != "content"
    var contentPaneHasFocus by remember { mutableStateOf(false) }
    val syncActive = syncProgress?.active == true
    BackHandler(enabled = chrome == "folders") {
        chrome = "main"
        runCatching { catFocus.requestFocus() }
    }
    BackHandler(enabled = !isHome && (chrome == "content" || contentPaneHasFocus)) {
        chrome = "folders"
        restoreGroupRequest++
    }
    // Home has no folder list: Back from its rows returns to the side rail.
    BackHandler(enabled = isHome && contentPaneHasFocus) {
        chrome = "main"
        runCatching { catFocus.requestFocus() }
    }
    // Opening the app on Home puts focus straight on the Ask Vesper bar (once; the rail keeps focus
    // when Home is picked from it). Two frames let the rail's own focus request settle first.
    LaunchedEffect(isHome) {
        if (isHome && !homeAutoFocused) {
            homeAutoFocused = true
            withFrameNanos { }
            withFrameNanos { }
            runCatching { homeFocus.requestFocus() }
        }
    }

    Box(Modifier.fillMaxSize().background(colors.background)) {
        Column(Modifier.fillMaxSize()) {
            NovaTopBar(
                clock24h = state.settings.clock24h,
                showClock = chrome != "content",
                showBrand = chrome != "content",
                headlineContent = if (showFolderHeadline) {
                    {
                        FolderPosHeadline(
                            label = folderLabel,
                            index = focusedContentIndex,
                            folderCount = folderCount,
                            loadedCount = loadedCount,
                            pagingFinished = pagingFinished,
                            searching = searchingFolder,
                            compact = chrome == "content",
                        )
                    }
                } else null,
                trailing = {
                    // Status first, buttons after it: the buttons keep their place when a
                    // status appears or goes away. (TV Guide lives in the side menu only.)
                    if (syncActive) {
                        Row(
                            Modifier.padding(end = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CenteredProgressIndicator(Modifier.size(22.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                syncProgress?.userMessage().orEmpty(),
                                color = colors.muted,
                                fontSize = 12.sp,
                                maxLines = 1,
                                modifier = Modifier.width(280.dp),
                            )
                        }
                    } else if (artworkStatus.running &&
                        (state.category == HomeCategory.MOVIES || state.category == HomeCategory.SERIES)
                    ) {
                        // Short on purpose: the counts are in Settings › General. Posters only
                        // matter on the Movies and Series pages.
                        Row(
                            Modifier.padding(end = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CenteredProgressIndicator(Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                stringResource(R.string.artwork_finding_posters),
                                color = colors.muted,
                                fontSize = 12.sp,
                                maxLines = 1,
                            )
                        }
                    }
                    // Search/sort live in the top bar next to the clock so the
                    // content pane keeps its full height.
                    when (state.category) {
                        HomeCategory.LIVE -> VodToolbar(
                            query = liveQuery,
                            onQueryChange = { liveQuery = it },
                            sort = liveSort,
                            onSort = { liveSort = it },
                            liveMode = true,
                            contentHasFocus = contentPaneHasFocus,
                            resumeTick = resumeTick,
                            onExit = { contentRefocusRequest++ },
                            onSearchAll = onAskVesper,
                        )
                        HomeCategory.MOVIES, HomeCategory.SERIES -> VodToolbar(
                            query = vodQuery,
                            onQueryChange = { vodQuery = it },
                            sort = activeVodSort,
                            onSort = { selected ->
                                when (state.category) {
                                    HomeCategory.MOVIES -> movieSort = selected
                                    HomeCategory.SERIES -> seriesSort = selected
                                    else -> Unit
                                }
                            },
                            contentHasFocus = contentPaneHasFocus,
                            resumeTick = resumeTick,
                            onExit = { contentRefocusRequest++ },
                            onSearchAll = onAskVesper,
                        )
                        else -> {}
                    }
                },
            )
            Row(Modifier.weight(1f).fillMaxWidth()) {
                if (showNav) {
                    CategoryPane(
                        selected = state.category,
                        selectedFocusRequester = catFocus,
                        collapsed = catCollapsed,
                        recordingActive = state.recordingInProgress,
                        onSelect = onCategory,
                        modifier = Modifier
                            .width(catPaneWidth)
                            .fillMaxHeight()
                            .onFocusChanged { if (it.hasFocus) chrome = "main" }
                            .focusProperties { right = if (isHome) homeFocus.orDefault else groupFocus },
                    )
                    if (!isHome) GroupPane(
                        groups = state.groups,
                        selected = state.groupId,
                        onSelect = onGroup,
                        onReorder = onReorderGroups,
                        isLoading = state.isLoading,
                        restoreRequest = restoreGroupRequest,
                        listState = groupListState,
                        onAddPlaylist = onAddPlaylist,
                        modifier = Modifier
                            .width(PaneGroups)
                            .fillMaxHeight()
                            .onFocusChanged { if (it.hasFocus) chrome = "folders" }
                            .focusRequester(groupFocus)
                            .focusProperties {
                                left = catFocus.orDefault
                                right = contentFocus
                                // `left` above only applies while the pane itself holds focus. A folder
                                // row leaving the list used the nearest rail item instead, so Left from
                                // "All" in Movies landed on Live TV. Send it to the active rail item.
                                @Suppress("DEPRECATION")
                                exit = { direction ->
                                    if (direction == FocusDirection.Left) catFocus.orDefault else FocusRequester.Default
                                }
                            },
                    )
                }
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .onFocusChanged {
                            contentPaneHasFocus = it.hasFocus
                            // Home keeps the (collapsed) rail on screen: it is the only way back.
                            if (it.hasFocus) chrome = if (isHome) "home" else "content"
                        }
                        .onKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_BACK) {
                                if (isHome) {
                                    chrome = "main"
                                    runCatching { catFocus.requestFocus() }
                                } else {
                                    chrome = "folders"
                                    restoreGroupRequest++
                                }
                                true
                            } else false
                        }
                        .focusRequester(contentFocus)
                        .focusProperties { left = FocusRequester.Cancel },
                ) {
                    if (isHome) {
                        TvHomePane(
                            onOpenSection = { f ->
                                onCategory(
                                    when (f) {
                                        com.nova.iptv.domain.smart.HomeRowFilter.LIVE -> HomeCategory.LIVE
                                        com.nova.iptv.domain.smart.HomeRowFilter.SERIES -> HomeCategory.SERIES
                                        else -> HomeCategory.MOVIES
                                    },
                                )
                            },
                            tonight = state.tonight,
                            home = tvHome,
                            discovery = discovery,
                            entryFocus = homeFocus,
                            restoreKey = homeReturnKey.takeIf { homeRestoreArmed },
                            resumeTick = resumeTick,
                            onRestored = {
                                homeReturnKey = null
                                homeRestoreArmed = false
                            },
                            onAskVesper = { key, query ->
                                homeRestoreArmed = false
                                homeReturnKey = key
                                onAskVesper(query)
                            },
                            onResume = { key, history ->
                                homeRestoreArmed = false
                                homeReturnKey = key
                                onResumeHistory(history)
                            },
                            onChannel = { key, channel ->
                                gateChannel(channel) {
                                    homeRestoreArmed = false
                                    homeReturnKey = key
                                    onWatch(channel)
                                }
                            },
                            onVod = { key, vod ->
                                homeRestoreArmed = false
                                homeReturnKey = key
                                onVod(vod)
                            },
                            onEpisode = { key, pick ->
                                homeRestoreArmed = false
                                homeReturnKey = key
                                // Played like a Continue Watching episode from its start: same PIN gate,
                                // and the player resolves the stream from the episode id.
                                onResumeHistory(
                                    WatchHistory(
                                        id = "",
                                        targetId = pick.episode.id,
                                        title = pick.series.title,
                                        kind = com.nova.iptv.domain.model.WatchKind.SERIES,
                                        positionMs = 0L,
                                        durationMs = 0L,
                                        watchedAt = 0L,
                                    ),
                                )
                            },
                            onExitLeft = {
                                chrome = "main"
                                runCatching { catFocus.requestFocus() }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else if (state.isLoading && state.groups.isEmpty()) {
                        CenteredProgressIndicator()
                    } else {
                        when (state.category) {
                            HomeCategory.MOVIES, HomeCategory.SERIES -> {
                                // All metadata and the toolbar moved: the grid
                                // now owns the full content area below the top bar.
                                val pagedItems = if (state.category == HomeCategory.MOVIES) movieItems else seriesItems
                                if (pagedItems != null) {
                                    // key() is not ColumnScope — do not use Modifier.weight here.
                                    key(contentListKey) {
                                        PagedVodPane(
                                            items = pagedItems,
                                            history = state.history,
                                            posterSize = state.settings.posterSize,
                                            emptyTitle = stringResource(
                                                if (state.category == HomeCategory.MOVIES) R.string.empty_movies else R.string.empty_series
                                            ),
                                            hasPlaylists = state.playlists.isNotEmpty(),
                                            onAddPlaylist = onAddPlaylist,
                                            listKey = contentListKey,
                                            restoreFocusId = returnVodId.takeIf { returnVodListKey == contentListKey },
                                            restoreFocusIndex = if (returnVodListKey == contentListKey) returnVodIndex else -1,
                                            refocusRequest = contentRefocusRequest,
                                            screenResumeTick = resumeTick,
                                            onClick = onPosterClick,
                                            onFocus = onPosterFocus,
                                            onExitLeft = {
                                                chrome = "folders"
                                                restoreGroupRequest++
                                            },
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                            }
                            else -> {
                                // Named composable (not a local lambda): a new lambda
                                // identity on every Home recompose used to remount the
                                // list, jump focus to the top, and snap hold-Down back.
                                if (showPreview) {
                                    // TiviMate-style: list left, large 16:9 preview right.
                                    Row(Modifier.fillMaxSize()) {
                                        val previewChannel = state.previewChannel
                                        HomeLiveChannels(
                                            channels = liveItems,
                                            state = state,
                                            listKey = contentListKey,
                                            restoreFocusId = returnChannelId.takeIf { returnChannelListKey == contentListKey },
                                            restoreFocusIndex = if (returnChannelListKey == contentListKey) returnChannelIndex else -1,
                                            refocusRequest = contentRefocusRequest,
                                            screenResumeTick = resumeTick,
                                            compactForPreview = true,
                                            onWatch = { ch, index ->
                                                gateChannel(ch) {
                                                    if (!showPreview || state.previewChannel?.id == ch.id) {
                                                        rememberChannelReturn(ch, index)
                                                        playerManager.beginPreviewHandoff()
                                                        onWatch(ch)
                                                    } else {
                                                        onPreviewChannel(ch.id)
                                                    }
                                                }
                                            },
                                            onLongPress = { dialogState.actionsFor = it },
                                            onProgram = { channel, program -> dialogState.selectedProgram = channel to program },
                                            onFocus = onLiveFocus,
                                            onVisible = onChannelVisible,
                                            onExitLeft = {
                                                chrome = "folders"
                                                restoreGroupRequest++
                                            },
                                            onAddPlaylist = onAddPlaylist,
                                            modifier = Modifier
                                                .weight(if (previewChannel != null) 0.44f else 1f)
                                                .fillMaxHeight(),
                                        )
                                        if (previewChannel != null) {
                                            PreviewPane(
                                                channel = previewChannel,
                                                nowNext = state.nowNext[previewChannel.id],
                                                playerManager = playerManager,
                                                clock24h = state.settings.clock24h,
                                                resumeTick = resumeTick,
                                                modifier = Modifier
                                                    .weight(0.56f)
                                                    .fillMaxHeight()
                                                    .padding(start = 8.dp, end = 14.dp, top = 4.dp, bottom = 10.dp),
                                            )
                                        }
                                    }
                                } else {
                                    Column(Modifier.fillMaxSize()) {
                                        if (state.settings.listStyle == ListStyle.LIST) {
                                            LiveGuideHeader(state.settings.clock24h)
                                        }
                                        HomeLiveChannels(
                                            channels = liveItems,
                                            state = state,
                                            listKey = contentListKey,
                                            restoreFocusId = returnChannelId.takeIf { returnChannelListKey == contentListKey },
                                            restoreFocusIndex = if (returnChannelListKey == contentListKey) returnChannelIndex else -1,
                                            refocusRequest = contentRefocusRequest,
                                            screenResumeTick = resumeTick,
                                            compactForPreview = false,
                                            onWatch = { ch, index ->
                                                gateChannel(ch) {
                                                    if (!showPreview || state.previewChannel?.id == ch.id) {
                                                        rememberChannelReturn(ch, index)
                                                        playerManager.beginPreviewHandoff()
                                                        onWatch(ch)
                                                    } else {
                                                        onPreviewChannel(ch.id)
                                                    }
                                                }
                                            },
                                            onLongPress = { dialogState.actionsFor = it },
                                            onProgram = { channel, program -> dialogState.selectedProgram = channel to program },
                                            onFocus = onLiveFocus,
                                            onVisible = onChannelVisible,
                                            onExitLeft = {
                                                chrome = "folders"
                                                restoreGroupRequest++
                                            },
                                            onAddPlaylist = onAddPlaylist,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (state.firstRun) {
            FirstRunCard(onAdd = onAddPlaylist, onMobileSetup = onMobileSetup, onExit = onExit)
        }

        HomeDialogs(
            dialogState = dialogState,
            state = state,
            virtualGroupActions = virtualGroupActions,
            gateChannel = gateChannel,
            rememberFocusedChannelReturn = rememberFocusedChannelReturn,
            onWatch = onWatch,
            onToggleFav = onToggleFav,
            onCategory = onCategory,
            onHide = onHide,
            onRecordProgram = onRecordProgram,
            onStopRecording = onStopRecording,
            onRemindProgram = onRemindProgram,
            onCatchup = onCatchup,
            onSetChannelNumber = onSetChannelNumber,
            onSearchEpg = onSearchEpg,
            onAssignEpg = onAssignEpg,
            verifyPin = verifyPin,
        )
    }
}

@Composable
private fun HomeDialogs(
    dialogState: HomeDialogState,
    state: HomeUiState,
    virtualGroupActions: HomeVirtualGroupActions,
    gateChannel: (Channel, () -> Unit) -> Unit,
    rememberFocusedChannelReturn: (Channel) -> Unit,
    onWatch: (Channel) -> Unit,
    onToggleFav: (String) -> Unit,
    onCategory: (HomeCategory) -> Unit,
    onHide: (String) -> Unit,
    onRecordProgram: (Channel, Program) -> Unit,
    onStopRecording: (Channel, Program) -> Unit,
    onRemindProgram: (Channel, Program) -> Unit,
    onCatchup: (Channel, Program) -> Unit,
    onSetChannelNumber: (String, Int?) -> Unit,
    onSearchEpg: (String, (List<Pair<String, String>>) -> Unit) -> Unit,
    onAssignEpg: (String, String) -> Unit,
    verifyPin: suspend (String) -> Boolean,
) {
    val coroutineScope = rememberCoroutineScope()
    val memberGroupIds by remember(dialogState.virtualGroupsFor) {
        dialogState.virtualGroupsFor?.let { virtualGroupActions.channelVirtualGroupIds(it.id) } ?: flowOf(emptyList<String>())
    }.collectAsStateWithLifecycle(emptyList<String>())

    dialogState.actionsFor?.let { ch ->
        val nowMs = System.currentTimeMillis()
        val nowProgram = state.nowNext[ch.id]?.now ?: Program(
            id = "live-${ch.id}-$nowMs",
            channelId = ch.id,
            title = ch.name,
            startMs = nowMs,
            endMs = nowMs + 3600_000L,
            description = ch.name,
        )
        ChannelActionsDialog(
            channel = ch,
            onWatch = {
                dialogState.actionsFor = null
                gateChannel(ch) {
                    rememberFocusedChannelReturn(ch)
                    onWatch(ch)
                }
            },
            onFavorite = { onToggleFav(ch.id); dialogState.actionsFor = null },
            onGuide = {
                dialogState.actionsFor = null
                onCategory(HomeCategory.GUIDE)
            },
            onHide = { onHide(ch.id); dialogState.actionsFor = null },
            onRecord = {
                dialogState.actionsFor = null
                gateChannel(ch) {
                    onRecordProgram(ch, nowProgram)
                }
            },
            onChangeNumber = {
                dialogState.changeNumberFor = ch
                dialogState.actionsFor = null
            },
            onVirtualGroups = {
                dialogState.virtualGroupsFor = ch
                dialogState.actionsFor = null
            },
            onAssign = { dialogState.actionsFor = null; dialogState.assignFor = ch },
            onDismiss = { dialogState.actionsFor = null },
        )
    }
    dialogState.changeNumberFor?.let { ch ->
        ChangeChannelNumberDialog(
            channel = ch,
            onSave = { num -> onSetChannelNumber(ch.id, num) },
            onDismiss = { dialogState.changeNumberFor = null },
        )
    }
    dialogState.virtualGroupsFor?.let { ch ->
        ChannelVirtualGroupsDialog(
            channel = ch,
            groups = virtualGroupActions.groups,
            memberGroupIds = memberGroupIds.toSet(),
            onToggle = { groupId, isMember -> virtualGroupActions.onToggleChannel(groupId, ch.id, ch.playlistId, isMember) },
            onCreateGroup = { name -> virtualGroupActions.onCreateGroup(name, ch.id, ch.playlistId) },
            onDismiss = { dialogState.virtualGroupsFor = null },
        )
    }
    dialogState.assignFor?.let { ch ->
        AssignEpgDialog(
            channel = ch,
            onSearch = onSearchEpg,
            onPick = { id -> onAssignEpg(ch.id, id); dialogState.assignFor = null },
            onDismiss = { dialogState.assignFor = null },
        )
    }
    dialogState.selectedProgram?.let { (channel, program) ->
        LiveProgramDialog(
            channel = channel,
            program = program,
            recording = program.id in state.activeRecordingProgramIds,
            clock24h = state.settings.clock24h,
            onWatch = {
                dialogState.selectedProgram = null
                gateChannel(channel) {
                    rememberFocusedChannelReturn(channel)
                    onWatch(channel)
                }
            },
            onCatchup = {
                dialogState.selectedProgram = null
                gateChannel(channel) {
                    onCatchup(channel, program)
                }
            },
            onRecord = {
                dialogState.selectedProgram = null
                gateChannel(channel) {
                    onRecordProgram(channel, program)
                }
            },
            onStopRecording = {
                dialogState.selectedProgram = null
                onStopRecording(channel, program)
            },
            onRemind = {
                dialogState.selectedProgram = null
                onRemindProgram(channel, program)
            },
            onDismiss = { dialogState.selectedProgram = null },
        )
    }
    dialogState.pendingPinAction?.let { action ->
        PinDialog(
            title = stringResource(R.string.parental_enter_pin),
            error = dialogState.pinError,
            onSubmit = { pin ->
                coroutineScope.launch {
                    if (verifyPin(pin)) {
                        dialogState.pinError = false
                        val toRun = dialogState.pendingPinAction
                        dialogState.pendingPinAction = null
                        toRun?.invoke()
                    } else dialogState.pinError = true
                }
            },
            onDismiss = {
                dialogState.pinError = false
                dialogState.pendingPinAction = null
            },
        )
    }
}

@Composable
private fun GroupPane(
    groups: List<GroupItem>,
    selected: String,
    onSelect: (String) -> Unit,
    onReorder: (List<String>) -> Unit,
    isLoading: Boolean,
    restoreRequest: Int,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onAddPlaylist: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalNovaPalette.current
    val selectedRequester = remember { FocusRequester() }
    var draft by remember { mutableStateOf<List<GroupItem>?>(null) }
    var movingId by remember { mutableStateOf<String?>(null) }
    val displayed = draft ?: groups
    val reordering = draft != null
    BackHandler(enabled = reordering) { draft = null; movingId = null }
    LaunchedEffect(movingId, displayed, reordering) {
        if (!reordering) return@LaunchedEffect
        val index = displayed.indexOfFirst { it.id == movingId }
        if (index < 0) return@LaunchedEffect
        val visible = listState.layoutInfo.visibleItemsInfo
        if (visible.isEmpty()) {
            listState.scrollToItem(index)
            return@LaunchedEffect
        }
        val first = visible.first().index
        val last = visible.last().index
        when {
            index <= first -> listState.scrollToItem(index)
            index >= last -> {
                val window = (last - first).coerceAtLeast(1)
                listState.scrollToItem((index - window + 1).coerceAtLeast(0))
            }
        }
    }
    // Groups load on explicit OK/click only. Browsing the list with the D-pad
    // must never swap the content pane underneath the user.
    LaunchedEffect(restoreRequest, displayed, selected) {
        if (restoreRequest > 0 && !reordering) {
            val index = displayed.indexOfFirst { it.id == selected }.coerceAtLeast(0)
            val selectedIsVisible = listState.layoutInfo.visibleItemsInfo.any { it.index == index }
            if (!selectedIsVisible) listState.scrollToItem(index)
            delay(40)
            // The pane can disappear again during this delay. A detached requester
            // must never be allowed to crash the app.
            runCatching { selectedRequester.requestFocus() }
        }
    }
    if (groups.isEmpty() && !isLoading) {
        EmptyState(
            stringResource(R.string.empty_channels),
            stringResource(R.string.empty_channels_hint),
            modifier,
            actionLabel = stringResource(R.string.add_playlist),
            onAction = onAddPlaylist,
        )
        return
    }
    // The hint shows only while a folder is focused: always on, it sat under the last
    // half-visible folder and read as if it were drawn over it.
    var foldersFocused by remember { mutableStateOf(false) }
    Column(modifier.padding(end = 8.dp)) {
        if (reordering) {
            Text(
                stringResource(R.string.reorder_hint_active),
                color = colors.accentText,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 12.dp, end = 8.dp, bottom = 6.dp),
            )
        }
        TvLazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).onFocusChanged { foldersFocused = it.hasFocus },
            contentPadding = PaddingValues(bottom = 12.dp),
        ) {
            items(displayed, key = { it.id }, contentType = { "group" }) { g ->
                var focused by remember { mutableStateOf(false) }
                val groupRowFocus = remember { FocusRequester() }
                val onTint = inkOn(colors.accent)
                val moving = reordering && g.id == movingId
                val fixed = GroupOrder.isPinned(g.id)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .then(
                            if (g.id == selected || (reordering && g.id == movingId)) {
                                Modifier.focusRequester(selectedRequester)
                            } else {
                                Modifier
                            },
                        )
                        .focusRequester(groupRowFocus)
                        .padding(vertical = 2.dp)
                        .onFocusChanged { focusState ->
                            focused = focusState.isFocused
                            if (focusState.isFocused && reordering && !fixed) movingId = g.id
                        }
                        .onPreviewKeyEvent { event ->
                            if (!reordering || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            when (event.nativeKeyEvent.keyCode) {
                                KeyEvent.KEYCODE_DPAD_UP -> {
                                    val next = GroupOrder.move(
                                        displayed,
                                        g.id,
                                        -1,
                                        displayed.filter(GroupItem::pinned).mapTo(linkedSetOf(), GroupItem::id),
                                    ) { it.id }
                                    if (next !== displayed) {
                                        draft = next
                                        movingId = g.id
                                    }
                                    true
                                }
                                KeyEvent.KEYCODE_DPAD_DOWN -> {
                                    val next = GroupOrder.move(
                                        displayed,
                                        g.id,
                                        1,
                                        displayed.filter(GroupItem::pinned).mapTo(linkedSetOf(), GroupItem::id),
                                    ) { it.id }
                                    if (next !== displayed) {
                                        draft = next
                                        movingId = g.id
                                    }
                                    true
                                }
                                else -> false
                            }
                        }
                        .focusHighlight(
                            focusedScale = 1.02f,
                            cornerRadius = 0.dp,
                            tint = colors.accent,
                            unfocusedTint = when {
                                moving -> colors.accent.copy(alpha = 0.28f)
                                g.id == selected -> colors.accent.copy(alpha = 0.14f)
                                else -> Color.Transparent
                            },
                            showBorder = moving,
                        )
                        .clip(RoundedCornerShape(0.dp))
                        .dpadClickable(
                            onLongPress = {
                                if (!fixed && displayed.any { !GroupOrder.isPinned(it.id) }) {
                                    draft = displayed
                                    movingId = g.id
                                }
                            },
                            onClick = {
                                // Pointer selection must have the same focus
                                // result as an OK press on the already-focused
                                // group row.
                                runCatching { groupRowFocus.requestFocus() }
                                if (reordering) {
                                    onReorder(displayed.map { it.id })
                                    draft = null
                                    movingId = null
                                } else {
                                    onSelect(g.id)
                                }
                            },
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .width(3.dp)
                            .height(18.dp)
                            .background(
                                if ((g.id == selected && !focused) || moving) colors.accent else Color.Transparent,
                                RoundedCornerShape(2.dp),
                            ),
                    )
                    Spacer(Modifier.width(9.dp))
                    Text(
                        when {
                            reordering && !fixed -> "↕  ${g.label}"
                            g.pinned -> "★  ${g.label}"
                            else -> g.label
                        },
                        color = if (focused) onTint else colors.onBackground,
                        fontSize = 14.sp,
                        fontWeight = if (g.id == selected || focused || moving) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                    )
                    Text(
                        g.count.toString(),
                        color = if (focused) onTint.copy(alpha = 0.7f) else colors.muted,
                        fontSize = 12.sp,
                        fontWeight = if (g.id == selected || focused || moving) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }
        if (!reordering && foldersFocused && displayed.any { !GroupOrder.isPinned(it.id) }) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(colors.surface2))
            Text(
                stringResource(R.string.reorder_hint),
                color = colors.muted,
                fontSize = 11.sp,
                modifier = Modifier.padding(start = 12.dp, end = 8.dp, bottom = 8.dp, top = 6.dp),
            )
        }
    }
}

private fun channelPagingKey(idx: Int): String = "ch-$idx"

private fun channelAt(channels: LazyPagingItems<Channel>, idx: Int): Channel? {
    if (idx !in 0 until channels.itemCount) return null
    return runCatching { channels[idx] }.getOrNull()
}

@Composable
private fun HomeLiveChannels(
    channels: LazyPagingItems<Channel>?,
    state: HomeUiState,
    listKey: String,
    restoreFocusId: String?,
    restoreFocusIndex: Int,
    refocusRequest: Int,
    screenResumeTick: Int,
    compactForPreview: Boolean,
    onWatch: (Channel, Int) -> Unit,
    onLongPress: (Channel) -> Unit,
    onProgram: (Channel, Program) -> Unit,
    onFocus: (String?, Int) -> Unit,
    onVisible: (String) -> Unit,
    onExitLeft: () -> Unit,
    onAddPlaylist: () -> Unit,
    modifier: Modifier = Modifier,
) {
    key(listKey) {
        PagedChannelPane(
            channels = channels,
            state = state,
            listKey = listKey,
            restoreFocusId = restoreFocusId,
            restoreFocusIndex = restoreFocusIndex,
            refocusRequest = refocusRequest,
            screenResumeTick = screenResumeTick,
            compactForPreview = compactForPreview,
            onWatch = onWatch,
            onLongPress = onLongPress,
            onProgram = onProgram,
            onFocus = onFocus,
            onVisible = onVisible,
            onExitLeft = onExitLeft,
            onAddPlaylist = onAddPlaylist,
            modifier = modifier,
        )
    }
}

@Composable
private fun PagedChannelPane(
    channels: LazyPagingItems<Channel>?,
    state: HomeUiState,
    listKey: String = "",
    restoreFocusId: String?,
    restoreFocusIndex: Int,
    refocusRequest: Int = 0,
    screenResumeTick: Int = 0,
    compactForPreview: Boolean = false,
    onWatch: (Channel, Int) -> Unit,
    onLongPress: (Channel) -> Unit,
    onProgram: (Channel, Program) -> Unit,
    onFocus: (String?, Int) -> Unit,
    onVisible: (String) -> Unit,
    onExitLeft: () -> Unit,
    onAddPlaylist: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (channels != null && channels.loadState.refresh is LoadState.Error && channels.itemCount == 0) {
        EmptyState(
            title = stringResource(R.string.channel_load_failed),
            body = stringResource(R.string.channel_load_retry_hint),
            modifier = modifier.fillMaxSize(),
            actionLabel = stringResource(R.string.action_retry),
            onAction = { channels.retry() },
        )
        return
    }
    // While Home is still resolving the playlist (cold start), the pager runs against a blank
    // playlist id and reports "0 items, not loading". Showing the empty state then told users
    // "No channels in this group yet / Add a playlist" for seconds on a full catalogue.
    if (state.isLoading && (channels == null || channels.itemCount == 0)) return
    if (channels == null || (channels.loadState.refresh is LoadState.NotLoading && channels.itemCount == 0)) {
        val hasPlaylists = state.playlists.isNotEmpty()
        val title = when (state.groupId) {
            "favorites" -> stringResource(R.string.empty_favorites_title)
            "recent" -> stringResource(R.string.empty_history_title)
            else -> stringResource(R.string.empty_channels)
        }
        val hint = when {
            !hasPlaylists -> stringResource(R.string.empty_channels_hint)
            state.groupId == "favorites" -> stringResource(R.string.empty_favorites_hint)
            state.groupId == "recent" -> stringResource(R.string.empty_history_hint)
            else -> stringResource(R.string.empty_group_hint)
        }
        EmptyState(
            title = title,
            body = hint,
            modifier = modifier.fillMaxSize(),
            actionLabel = if (!hasPlaylists) stringResource(R.string.add_playlist) else null,
            onAction = if (!hasPlaylists) onAddPlaylist else null,
        )
        return
    }
    if (channels.loadState.refresh is LoadState.Loading && channels.itemCount == 0) {
        CenteredProgressIndicator(modifier.fillMaxSize())
        return
    }
    val nowMs by produceState(initialValue = System.currentTimeMillis()) {
        while (true) { delay(30_000); value = System.currentTimeMillis() }
    }
    val restoreRequester = remember { FocusRequester() }
    val style = state.settings.listStyle
    // Same gate as posters: Fire TV hold is often repeatCount=0, so close on
    // every directional KeyDown before newly revealed rows start Coil / EPG.
    val logoLoadGate = remember { AtomicBoolean(true) }
    val lastNavAt = remember { longArrayOf(0L) }
    var resumeTick by remember { mutableIntStateOf(0) }
    val canLoadLogo = remember(logoLoadGate, resumeTick) { { logoLoadGate.get() } }
    LaunchedEffect(Unit) {
        while (true) {
            delay(250)
            if (!logoLoadGate.get() && SystemClock.uptimeMillis() - lastNavAt[0] >= 250L) {
                logoLoadGate.set(true)
                resumeTick++
            }
        }
    }
    val lastFocusedIndex = remember(listKey) { intArrayOf(-1) }
    var pendingFocusIndex by remember(listKey) { mutableIntStateOf(-1) }
    val navGate: Modifier = Modifier.onPreviewKeyEvent { event ->
        val code = event.nativeKeyEvent.keyCode
        val nav = code == KeyEvent.KEYCODE_DPAD_UP ||
            code == KeyEvent.KEYCODE_DPAD_DOWN ||
            code == KeyEvent.KEYCODE_DPAD_LEFT ||
            code == KeyEvent.KEYCODE_DPAD_RIGHT
        if (event.type == KeyEventType.KeyDown && nav) {
            // A directional key after the return transition is an explicit user
            // choice; cancel a still-pending automatic restore before focus moves.
            pendingFocusIndex = -1
            lastNavAt[0] = SystemClock.uptimeMillis()
            logoLoadGate.set(false)
        }
        false
    }
    // Create a restore request only when the target changes or Home resumes.
    // The item-count effect below only walks Paging forward while this pending
    // request is waiting; ordinary paging must never reset the focused row.
    LaunchedEffect(restoreFocusId, restoreFocusIndex, screenResumeTick) {
        if (restoreFocusId != null && restoreFocusIndex >= 0) {
            pendingFocusIndex = restoreFocusIndex
        } else {
            pendingFocusIndex = -1
        }
    }
    // Only a request made while this pane is showing counts. The counter is saved across
    // navigation, so a pane rebuilt on return from details would otherwise replay an old
    // request with no remembered item and jump to the first one, over the return target.
    val refocusOnEntry = remember(listKey) { refocusRequest }
    LaunchedEffect(refocusRequest) {
        if (refocusRequest > 0 && refocusRequest != refocusOnEntry && channels.itemCount > 0) {
            pendingFocusIndex = lastFocusedIndex[0].takeIf { it in 0 until channels.itemCount } ?: 0
        }
    }
    if (style == ListStyle.LOGOS) {
        val gridState = remember(listKey) { androidx.compose.foundation.lazy.grid.LazyGridState() }
        LaunchedEffect(pendingFocusIndex, channels.itemCount, channels.loadState.append) {
            val target = pendingFocusIndex
            val append = channels.loadState.append
            when {
                target in 0 until channels.itemCount -> {
                    runCatching { gridState.scrollToItem(target) }
                }
                target >= channels.itemCount && channels.itemCount > 0 &&
                    append !is LoadState.Loading &&
                    (append as? LoadState.NotLoading)?.endOfPaginationReached != true -> {
                    // A fresh Paging collection may only contain its first page.
                    // Walk the viewport to the loaded tail so Paging appends until
                    // the remembered row exists; never fall back to row zero.
                    runCatching { gridState.scrollToItem(channels.itemCount - 1) }
                }
                target >= channels.itemCount &&
                    (append as? LoadState.NotLoading)?.endOfPaginationReached == true -> {
                    pendingFocusIndex = -1
                }
            }
        }
        TvLazyVerticalGrid(
            columns = GridCells.Fixed(if (compactForPreview) 3 else 6),
            state = gridState,
            modifier = modifier.fillMaxSize().padding(8.dp).then(navGate),
            contentPadding = PaddingValues(8.dp),
            dpadRepeatMs = 120L,
        ) {
            items(
                count = channels.itemCount,
                key = { idx -> channelPagingKey(idx) },
                contentType = { "channel-logo" },
            ) { idx ->
                val ch = channelAt(channels, idx) ?: return@items
                LaunchedEffect(ch.id, resumeTick) { if (logoLoadGate.get()) onVisible(ch.id) }
                val restoreHere = pendingFocusIndex == idx
                if (restoreHere) {
                    LaunchedEffect(ch.id, pendingFocusIndex) {
                        repeat(8) {
                            withFrameNanos { }
                            runCatching { restoreRequester.requestFocus() }
                            delay(40)
                        }
                        if (pendingFocusIndex == idx) pendingFocusIndex = -1
                    }
                }
                ChannelRow(
                    channel = ch, nowNext = state.nowNext[ch.id], style = style,
                    showNumber = state.settings.showNumbers, clock24h = state.settings.clock24h, nowMs = nowMs,
                    recording = state.nowNext[ch.id]?.now?.id in state.activeRecordingProgramIds,
                    onClick = { onWatch(ch, idx) }, onLongPress = { onLongPress(ch) },
                    onProgramClick = { onProgram(ch, it) },
                    canLoadImage = canLoadLogo,
                    modifier = Modifier
                        .then(if (restoreHere) Modifier.focusRequester(restoreRequester) else Modifier)
                        .onPreviewKeyEvent { event ->
                            val leftEdge = gridState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == idx }?.column == 0
                            if (leftEdge && event.type == KeyEventType.KeyDown && event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                                onExitLeft(); true
                            } else false
                        }
                        .onFocusChanged {
                            if (it.isFocused) {
                                lastFocusedIndex[0] = idx
                                if (pendingFocusIndex == idx) pendingFocusIndex = -1
                                onFocus(ch.id, idx)
                            }
                        },
                )
            }
        }
    } else {
        val listState = remember(listKey) { androidx.compose.foundation.lazy.LazyListState() }
        LaunchedEffect(pendingFocusIndex, channels.itemCount, channels.loadState.append) {
            val target = pendingFocusIndex
            val append = channels.loadState.append
            when {
                target in 0 until channels.itemCount -> {
                    runCatching { listState.scrollToItem(target) }
                }
                target >= channels.itemCount && channels.itemCount > 0 &&
                    append !is LoadState.Loading &&
                    (append as? LoadState.NotLoading)?.endOfPaginationReached != true -> {
                    // A fresh Paging collection may only contain its first page.
                    // Walk the viewport to the loaded tail so Paging appends until
                    // the remembered row exists; never fall back to row zero.
                    runCatching { listState.scrollToItem(channels.itemCount - 1) }
                }
                target >= channels.itemCount &&
                    (append as? LoadState.NotLoading)?.endOfPaginationReached == true -> {
                    pendingFocusIndex = -1
                }
            }
        }
        TvLazyColumn(
            state = listState,
            // Inset on both sides: full width, a focused row used to touch the screen edge.
            modifier = modifier.fillMaxSize().padding(horizontal = 16.dp).then(navGate),
            contentPadding = PaddingValues(bottom = 24.dp),
            dpadRepeatMs = 120L,
        ) {
            items(
                count = channels.itemCount,
                key = { idx -> channelPagingKey(idx) },
                contentType = { "channel-row" },
            ) { idx ->
                val ch = channelAt(channels, idx) ?: return@items
                LaunchedEffect(ch.id, resumeTick) { if (logoLoadGate.get()) onVisible(ch.id) }
                val restoreHere = pendingFocusIndex == idx
                if (restoreHere) {
                    LaunchedEffect(ch.id, pendingFocusIndex) {
                        repeat(8) {
                            withFrameNanos { }
                            runCatching { restoreRequester.requestFocus() }
                            delay(40)
                        }
                        if (pendingFocusIndex == idx) pendingFocusIndex = -1
                    }
                }
                ChannelRow(
                    channel = ch, nowNext = state.nowNext[ch.id], style = style,
                    showNumber = state.settings.showNumbers, clock24h = state.settings.clock24h, nowMs = nowMs,
                    recording = state.nowNext[ch.id]?.now?.id in state.activeRecordingProgramIds,
                    onClick = { onWatch(ch, idx) }, onLongPress = { onLongPress(ch) },
                    onProgramClick = { onProgram(ch, it) },
                    simpleRow = compactForPreview,
                    canLoadImage = canLoadLogo,
                    modifier = Modifier
                        .then(if (restoreHere) Modifier.focusRequester(restoreRequester) else Modifier)
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                                onExitLeft(); true
                            } else false
                        }
                        .onFocusChanged {
                            if (it.isFocused) {
                                lastFocusedIndex[0] = idx
                                if (pendingFocusIndex == idx) pendingFocusIndex = -1
                                onFocus(ch.id, idx)
                            }
                        },
                )
            }
        }
    }
}

@Composable
private fun PreviewPane(
    channel: Channel?,
    nowNext: NowNext?,
    playerManager: PlayerManager,
    clock24h: Boolean,
    resumeTick: Int = 0,
    modifier: Modifier = Modifier,
) {
    val colors = LocalNovaPalette.current
    val previewDescription = stringResource(R.string.cd_preview)
    val nowMs by produceState(initialValue = System.currentTimeMillis()) {
        while (true) {
            delay(30_000)
            value = System.currentTimeMillis()
        }
    }
    val current = nowNext?.now
    val previewAlive by playerManager.previewAlive.collectAsStateWithLifecycle()
    var previewPlayer by remember { mutableStateOf(playerManager.currentPreviewPlayer()) }
    LaunchedEffect(channel?.id, resumeTick) {
        if (channel == null) {
            playerManager.releasePreview()
            previewPlayer = null
        } else {
            // Back from fullscreen after a zap: HomeRoute is about to switch this pane to the
            // channel the demoted player is still showing. Asking for the old channel first would
            // reconnect to it and then back again. This effect restarts when the channel changes;
            // the timeout only matters if that adoption never happens.
            val demotedId = playerManager.demotedPreviewChannelId()
            if (demotedId != null && demotedId != channel.id) {
                previewPlayer = playerManager.currentPreviewPlayer()
                delay(DEMOTED_ADOPT_WAIT_MS)
            }
            previewPlayer = try {
                playerManager.previewPlayer(
                    url = channel.streamUrl,
                    headers = headersFor(channel.userAgent, channel.referrer),
                    autoPlay = true,
                    playlistId = channel.playlistId,
                    channelId = channel.id,
                    label = channel.name,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                null
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose { playerManager.releasePreview() }
    }
    Column(modifier) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.Black),
        ) {
            if (channel != null) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            contentDescription = previewDescription
                            useController = false
                            isFocusable = false
                            isFocusableInTouchMode = false
                            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            player = if (previewAlive) (playerManager.currentPreviewPlayer() ?: previewPlayer) else null
                        }
                    },
                    update = { view ->
                        view.contentDescription = previewDescription
                        val targetPlayer = if (previewAlive) (playerManager.currentPreviewPlayer() ?: previewPlayer) else null
                        if (view.player !== targetPlayer) {
                            view.player = targetPlayer
                        }
                    },
                    onRelease = { view ->
                        view.player = null
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f))))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(7.dp).background(colors.live, CircleShape))
                        Spacer(Modifier.width(7.dp))
                        Text(stringResource(R.string.live_pill), color = colors.live, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        channel?.name ?: stringResource(R.string.preview_select_channel),
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                    current?.title?.takeIf { it.isNotBlank() }?.let { title ->
                        Text(title, color = Color.White.copy(alpha = 0.88f), fontSize = 14.sp, maxLines = 1)
                    }
                }
            }
        }
        if (current != null) {
            Spacer(Modifier.height(10.dp))
            Text(
                TimeFmt.range(current.startMs, current.endMs, clock24h),
                color = colors.muted,
                fontSize = 12.sp,
            )
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(colors.surface2),
            ) {
                Box(Modifier.fillMaxWidth(current.progress(nowMs)).height(3.dp).background(colors.accent))
            }
            current.description.takeIf { it.isNotBlank() }?.let { description ->
                Spacer(Modifier.height(8.dp))
                Text(description, color = colors.muted, fontSize = 12.sp, maxLines = 3)
            }
        } else if (channel != null) {
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.guide_no_information), color = colors.muted, fontSize = 13.sp)
        }
        nowNext?.next?.title?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.next_program, it), color = colors.onBackground.copy(alpha = 0.78f), fontSize = 13.sp, maxLines = 1)
        }
    }
}

@Composable
private fun FolderPosHeadline(
    label: String,
    index: MutableIntState,
    folderCount: Int,
    loadedCount: Int,
    pagingFinished: Boolean,
    searching: Boolean,
    compact: Boolean,
) {
    val colors = LocalNovaPalette.current
    val total = when {
        searching -> loadedCount
        pagingFinished && loadedCount > 0 -> loadedCount
        else -> maxOf(folderCount, loadedCount)
    }
    val pos = (index.intValue + 1).coerceAtLeast(1).coerceAtMost(total.coerceAtLeast(1))
    Text(
        text = "$label  ·  $pos / $total",
        color = colors.onBackground,
        fontSize = if (compact) 16.sp else 15.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
    )
}

@Composable
private fun PagedVodPane(
    items: LazyPagingItems<VodItem>,
    history: List<com.nova.iptv.domain.model.WatchHistory>,
    posterSize: PosterSize,
    emptyTitle: String,
    hasPlaylists: Boolean = true,
    onAddPlaylist: () -> Unit,
    listKey: String = "",
    restoreFocusId: String?,
    restoreFocusIndex: Int,
    refocusRequest: Int = 0,
    screenResumeTick: Int = 0,
    onClick: (VodItem, Int) -> Unit,
    onFocus: (String, Int) -> Unit,
    onExitLeft: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // A list that has not finished its first load is "loading", not "empty": before the first
    // page arrives Paging reports NotLoading too, which used to flash "No series in this
    // collection" for a moment on every tab switch. Only a load that reached the end is empty.
    val settledEmpty = items.loadState.refresh is LoadState.NotLoading &&
        items.loadState.append.endOfPaginationReached
    if (items.itemCount == 0 && items.loadState.refresh !is LoadState.Error && !settledEmpty) {
        CenteredProgressIndicator(modifier.fillMaxSize())
        return
    }
    if (items.loadState.refresh is LoadState.Error && items.itemCount == 0) {
        EmptyState(
            stringResource(R.string.vod_load_failed),
            stringResource(R.string.vod_load_retry_hint),
            modifier.fillMaxSize(),
            actionLabel = stringResource(R.string.action_retry),
            onAction = { items.retry() },
        )
        return
    }
    if (settledEmpty && items.itemCount == 0) {
        EmptyState(
            title = emptyTitle,
            body = if (!hasPlaylists) stringResource(R.string.empty_vod_hint) else stringResource(R.string.empty_group_hint),
            modifier = modifier.fillMaxSize(),
            actionLabel = if (!hasPlaylists) stringResource(R.string.add_playlist) else null,
            onAction = if (!hasPlaylists) onAddPlaylist else null,
        )
        return
    }
    val progress = remember(history) { history.associate { it.targetId to it.fraction } }
    val width = when (posterSize) {
        PosterSize.SMALL -> 112.dp
        PosterSize.MEDIUM -> 132.dp
        PosterSize.LARGE -> 156.dp
    }
    // Fixed columns: Adaptive + hold-Down focus search crashed Compose on
    // large folders. D-pad needs a stable column count.
    val columns = when (posterSize) {
        PosterSize.SMALL -> 7
        PosterSize.MEDIUM -> 6
        PosterSize.LARGE -> 5
    }
    val colors = LocalNovaPalette.current
    val gridState = remember(listKey) { androidx.compose.foundation.lazy.grid.LazyGridState() }
    // Atomic so onPreviewKeyEvent can close the gate on this same KeyEvent,
    // before LazyGrid composes newly revealed posters. Snapshot state would
    // only flip on the next frame — too late, Coil already started.
    val posterLoadGate = remember { AtomicBoolean(true) }
    val lastNavAt = remember { longArrayOf(0L) }
    var resumeImagesTick by remember { mutableIntStateOf(0) }
    val canLoadPoster = remember(posterLoadGate, resumeImagesTick) { { posterLoadGate.get() } }
    LaunchedEffect(Unit) {
        while (true) {
            delay(250)
            if (!posterLoadGate.get() &&
                SystemClock.uptimeMillis() - lastNavAt[0] >= 250L
            ) {
                posterLoadGate.set(true)
                resumeImagesTick++
            }
        }
    }
    // Focus-driven navigation only: LazyVerticalGrid performs beyond-bounds
    // focus search and scrolls just enough to reveal the target.
    var pendingFocusIndex by remember(listKey) { mutableIntStateOf(-1) }
    // Not snapshot state: writing this on every D-pad move used to recompose
    // the whole poster grid and made hold-to-scroll feel stuck.
    val lastFocusedIndex = remember(listKey) { intArrayOf(-1) }
    // Create a restore request only when the target changes or Home resumes.
    // The item-count effect below only walks Paging forward while this pending
    // request is waiting; ordinary paging must never reset the focused poster.
    LaunchedEffect(restoreFocusId, restoreFocusIndex, screenResumeTick) {
        if (restoreFocusId != null && restoreFocusIndex >= 0) {
            pendingFocusIndex = restoreFocusIndex
        } else {
            pendingFocusIndex = -1
        }
    }
    LaunchedEffect(pendingFocusIndex, items.itemCount, items.loadState.append) {
        val target = pendingFocusIndex
        val append = items.loadState.append
        when {
            target in 0 until items.itemCount -> {
                runCatching { gridState.scrollToItem(target) }
            }
            target >= items.itemCount && items.itemCount > 0 &&
                append !is LoadState.Loading &&
                (append as? LoadState.NotLoading)?.endOfPaginationReached != true -> {
                // Restore may target an item beyond Paging's first page. Scroll
                // to the loaded tail to request the next page, then repeat only
                // while this one restore target is still pending.
                runCatching { gridState.scrollToItem(items.itemCount - 1) }
            }
            target >= items.itemCount &&
                (append as? LoadState.NotLoading)?.endOfPaginationReached == true -> {
                pendingFocusIndex = -1
            }
        }
    }
    // Returning from the toolbar: refocus the last browsed poster.
    // Only a request made while this pane is showing counts. The counter is saved across
    // navigation, so a pane rebuilt on return from details would otherwise replay an old
    // request with no remembered item and jump to the first one, over the return target.
    val refocusOnEntry = remember(listKey) { refocusRequest }
    LaunchedEffect(refocusRequest) {
        if (refocusRequest > 0 && refocusRequest != refocusOnEntry && items.itemCount > 0) {
            val target = lastFocusedIndex[0].takeIf { it in 0 until items.itemCount } ?: 0
            pendingFocusIndex = target
        }
    }
    TvLazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        state = gridState,
        modifier = modifier
            .fillMaxSize()
            .padding(8.dp)
            .onPreviewKeyEvent { event ->
                val code = event.nativeKeyEvent.keyCode
                val nav = code == KeyEvent.KEYCODE_DPAD_UP ||
                    code == KeyEvent.KEYCODE_DPAD_DOWN ||
                    code == KeyEvent.KEYCODE_DPAD_LEFT ||
                    code == KeyEvent.KEYCODE_DPAD_RIGHT
                if (event.type == KeyEventType.KeyDown && nav) {
                    // Let an explicit D-pad move win over an automatic return
                    // request instead of snapping back to the saved poster.
                    pendingFocusIndex = -1
                    lastNavAt[0] = SystemClock.uptimeMillis()
                    posterLoadGate.set(false)
                }
                false
            },
        contentPadding = PaddingValues(12.dp),
        dpadRepeatMs = 120L,
    ) {
        items(
            count = items.itemCount,
            // Index-only: peek() going null → item used to flip
            // vod-slot-N to id~N and crash the grid mid-hold.
            key = { idx -> "vod-$idx" },
            contentType = { "poster" },
        ) { idx ->
            if (idx !in 0 until items.itemCount) return@items
            // Must use get() (items[idx]), not peek(): peek never asks Paging
            // for the next page, so folders froze at the first 160 posters.
            val item = runCatching { items[idx] }.getOrNull()
            if (item == null) {
                Box(
                    Modifier
                        .width(width)
                        .height(width * 1.5f)
                        .background(colors.surface),
                )
                return@items
            }
            val returnFocus = remember(item.id) { FocusRequester() }
            val restoreHere = pendingFocusIndex == idx
            if (restoreHere) {
                LaunchedEffect(item.id, pendingFocusIndex) {
                    // Retry: during the return transition the window may not be
                    // focusable on the first frame, which used to leave focus
                    // stranded on the toolbar.
                    repeat(8) {
                        withFrameNanos { }
                        runCatching { returnFocus.requestFocus() }
                        delay(40)
                    }
                    if (pendingFocusIndex == idx) pendingFocusIndex = -1
                }
            }
            PosterCard(
                title = item.title,
                year = item.year,
                posterUrl = item.posterUrl,
                posterKey = item.id,
                rating = item.rating,
                progress = progress[item.id] ?: 0f,
                onClick = { onClick(item, idx) },
                posterWidth = width,
                loadImage = true,
                canLoadImage = canLoadPoster,
                dateLabel = item.dateLabel(),
                modifier = Modifier
                    .then(if (restoreHere) Modifier.focusRequester(returnFocus) else Modifier)
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown ||
                            event.nativeKeyEvent.keyCode != KeyEvent.KEYCODE_DPAD_LEFT
                        ) {
                            return@onPreviewKeyEvent false
                        }
                        val atLeftEdge = runCatching {
                            gridState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == idx }?.column == 0
                        }.getOrDefault(false)
                        if (atLeftEdge) {
                            onExitLeft()
                            true
                        } else false
                    }
                    .onFocusChanged {
                        if (it.isFocused) {
                            lastFocusedIndex[0] = idx
                            if (pendingFocusIndex == idx) pendingFocusIndex = -1
                            onFocus(item.id, idx)
                        }
                    },
            )
        }
    }
}

@Composable
private fun FirstRunCard(
    onAdd: () -> Unit,
    onMobileSetup: () -> Unit,
    onExit: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    val addFocus = remember { FocusRequester() }
    Dialog(
        onDismissRequest = onExit,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = true, dismissOnClickOutside = false),
    ) {
        BackHandler(onBack = onExit)
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { addFocus.requestFocus() }
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(0.45f)), contentAlignment = Alignment.Center) {
            GlassPanel(Modifier.width(520.dp)) {
                Column(Modifier.padding(28.dp)) {
                    Text(stringResource(R.string.first_run_title), color = colors.onBackground, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(R.string.first_run_body), color = colors.muted, fontSize = 14.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.first_run_legal), color = colors.muted, fontSize = 12.sp)
                    Spacer(Modifier.height(20.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FocusButton(stringResource(R.string.first_run_add), onAdd, Modifier.focusRequester(addFocus))
                        FocusButton(stringResource(R.string.playlist_type_mobile_short), onMobileSetup)
                    }
                }
            }
        }
    }
}

@Composable
fun ChannelActionsDialog(
    channel: Channel,
    onWatch: () -> Unit,
    onFavorite: () -> Unit,
    onGuide: () -> Unit,
    onHide: () -> Unit,
    onAssign: () -> Unit,
    onRecord: (() -> Unit)? = null,
    onChangeNumber: (() -> Unit)? = null,
    onVirtualGroups: (() -> Unit)? = null,
    onArchive: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    val firstFocus = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { firstFocus.requestFocus() }
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(0.5f)), contentAlignment = Alignment.Center) {
            GlassPanel(Modifier.width(GlassPanelWidthDialog)) {
                Column(Modifier.padding(20.dp)) {
                    Text(channel.name, color = colors.onBackground, fontSize = 18.sp)
                    Spacer(Modifier.height(12.dp))
                    val actions = buildList {
                        add(stringResource(R.string.action_watch) to onWatch)
                        onArchive?.let { add(stringResource(R.string.mini_epg_open_archive) to it) }
                        add(stringResource(if (channel.favorite) R.string.action_favorite_remove else R.string.action_favorite_add) to onFavorite)
                        add(stringResource(R.string.action_open_guide) to onGuide)
                        onRecord?.let { add(stringResource(R.string.action_record) to it) }
                        onChangeNumber?.let { add(stringResource(R.string.channel_action_change_number) to it) }
                        onVirtualGroups?.let { add(stringResource(R.string.channel_action_virtual_group) to it) }
                        add(stringResource(R.string.action_hide) to onHide)
                        add(stringResource(R.string.action_assign_epg) to onAssign)
                    }
                    actions.forEachIndexed { index, (label, act) ->
                        FocusButton(label, act, Modifier.then(if (index == 0) Modifier.focusRequester(firstFocus) else Modifier).fillMaxWidth().padding(vertical = 4.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun ChangeChannelNumberDialog(
    channel: Channel,
    onSave: (Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    var input by remember { mutableStateOf(channel.number.toString()) }
    val focusRequester = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { focusRequester.requestFocus() }
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(0.6f)), contentAlignment = Alignment.Center) {
            GlassPanel(Modifier.width(GlassPanelWidthDialog)) {
                Column(Modifier.padding(20.dp)) {
                    Text(
                        stringResource(R.string.channel_action_change_number),
                        color = colors.onBackground,
                        fontSize = 18.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(channel.name, color = colors.muted, fontSize = 13.sp)
                    Spacer(Modifier.height(16.dp))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(colors.surface2, RoundedCornerShape(6.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("#", color = colors.accentText, fontSize = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                        Spacer(Modifier.width(8.dp))
                        TvTextField(
                            value = input,
                            onValueChange = { input = it.filter(Char::isDigit).take(6) },
                            modifier = Modifier.weight(1f).focusRequester(focusRequester),
                            textStyle = androidx.compose.ui.text.TextStyle(color = colors.onBackground, fontSize = 16.sp),
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(Modifier.fillMaxWidth()) {
                        FocusButton(
                            stringResource(R.string.action_save),
                            {
                                onSave(input.toIntOrNull())
                                onDismiss()
                            },
                            Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        FocusButton(
                            stringResource(R.string.channel_editor_restore_number),
                            {
                                onSave(null)
                                onDismiss()
                            },
                            Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    FocusButton(stringResource(R.string.action_cancel), onDismiss, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
fun AssignEpgDialog(
    channel: Channel,
    onSearch: (String, (List<Pair<String, String>>) -> Unit) -> Unit,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    var q by remember { mutableStateOf(channel.name) }
    var hits by remember { mutableStateOf(listOf<Pair<String, String>>()) }
    val cancelFocus = remember { FocusRequester() }
    LaunchedEffect(q) { onSearch(q) { hits = it } }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { cancelFocus.requestFocus() }
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(0.5f)), contentAlignment = Alignment.Center) {
            GlassPanel(Modifier.width(480.dp).height(360.dp)) {
                Column(Modifier.padding(20.dp)) {
                    Text(stringResource(R.string.assign_epg_title), color = colors.onBackground, fontSize = 18.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.fillMaxWidth().background(colors.surface2, RoundedCornerShape(6.dp)).padding(start = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TvTextField(
                            value = q,
                            onValueChange = { q = it },
                            modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                            textStyle = androidx.compose.ui.text.TextStyle(color = colors.onBackground, fontSize = 14.sp),
                        )
                        if (q.isNotEmpty()) {
                            ToolbarIconButton(
                                Icons.Default.Close,
                                stringResource(R.string.clear_search),
                                onClick = { q = "" },
                            )
                        }
                    }
                    TvLazyColumn(Modifier.weight(1f)) {
                        itemsIndexed(
                            hits,
                            key = { index, hit -> epgSearchResultKey(index, hit) },
                            contentType = { _, _ -> "epg-hit" },
                        ) { _, (id, name) ->
                            FocusButton("$name  ($id)", { onPick(id) }, Modifier.fillMaxWidth().padding(vertical = 3.dp))
                        }
                    }
                    FocusButton(stringResource(R.string.action_cancel), onDismiss, Modifier.focusRequester(cancelFocus))
                }
            }
        }
    }
}




/** How long PreviewPane waits for Home to adopt the channel a demoted fullscreen player shows. */
private const val DEMOTED_ADOPT_WAIT_MS = 2_000L

/** After Home resumes: long enough for the grids to show their cached rows before held changes reload them. */
private const val CATALOG_REOPEN_DELAY_MS = 500L
