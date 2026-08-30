@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package com.nova.iptv.ui.home

import android.view.KeyEvent
import android.view.ViewGroup
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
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
import androidx.tv.material3.Icon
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
import com.nova.iptv.domain.model.RecommendationCollection
import com.nova.iptv.domain.model.RecommendationSection
import com.nova.iptv.domain.model.RecommendationVod
import com.nova.iptv.ui.home.RecommendationsViewModel
import com.nova.iptv.domain.model.ImportProgress
import com.nova.iptv.domain.model.ListStyle
import com.nova.iptv.domain.model.NowNext
import com.nova.iptv.domain.model.PosterSize
import com.nova.iptv.domain.model.Program
import com.nova.iptv.domain.model.VodItem
import com.nova.iptv.domain.model.VodKind
import com.nova.iptv.nav.PlayTarget
import com.nova.iptv.nav.Routes
import com.nova.iptv.nav.TvLazyColumn
import com.nova.iptv.nav.TvLazyRow
import com.nova.iptv.nav.TvLazyVerticalGrid
import com.nova.iptv.nav.dpadClickable
import com.nova.iptv.nav.focusHighlight
import com.nova.iptv.nav.rememberFocusRestorer
import com.nova.iptv.ui.components.CategoryIcon
import com.nova.iptv.ui.components.CenteredProgressIndicator
import com.nova.iptv.ui.components.ChannelRow
import com.nova.iptv.ui.components.ConfirmDialog
import com.nova.iptv.ui.components.EmptyState
import com.nova.iptv.ui.components.FocusButton
import com.nova.iptv.ui.components.GlassPanel
import com.nova.iptv.ui.components.NovaTopBar
import com.nova.iptv.ui.components.PinDialog
import com.nova.iptv.ui.components.PosterCard
import com.nova.iptv.ui.components.categoryLabel
import com.nova.iptv.ui.theme.LocalNovaPalette
import com.nova.iptv.ui.theme.PaneCategories
import com.nova.iptv.ui.theme.PaneGroups
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.util.concurrent.atomic.AtomicBoolean

private enum class VodSort(val label: String) {
    PROVIDER("Provider"), TITLE("A–Z"), NEWEST("Newest")
}

private object RecommendationFilter {
    const val ALL = "all"
    const val MOVIES = "movies"
    const val SERIES = "series"
    const val CONTINUE = "continue"
}

private data class RecommendationTab(
    val id: String,
    val label: String,
)

/** Ten generic catalog tabs shared by the Movies and Series filters. */
private val RECOMMENDATION_TABS = listOf(
    RecommendationTab("all", "All"),
    RecommendationTab(RecommendationCollection.TRENDING.name, "Trending"),
    RecommendationTab(RecommendationCollection.TOP_10.name, "Top 10"),
    RecommendationTab(RecommendationCollection.POPULAR.name, "Popular"),
    RecommendationTab(RecommendationCollection.NOW_PLAYING.name, "New & Airing"),
    RecommendationTab(RecommendationCollection.ACTION.name, "Action"),
    RecommendationTab(RecommendationCollection.COMEDY.name, "Comedy"),
    RecommendationTab(RecommendationCollection.DRAMA.name, "Drama"),
    RecommendationTab(RecommendationCollection.THRILLER.name, "Thriller"),
    RecommendationTab(RecommendationCollection.SCI_FI.name, "Sci-Fi"),
    RecommendationTab(RecommendationCollection.HORROR.name, "Horror"),
)

private fun recommendationMatches(item: Any, filter: String): Boolean = when (filter) {
    RecommendationFilter.MOVIES -> item is RecommendationVod && item.vodItem.kind == VodKind.MOVIE
    RecommendationFilter.SERIES -> item is RecommendationVod && item.vodItem.kind == VodKind.SERIES
    RecommendationFilter.CONTINUE -> item is RecommendationVod &&
        item.source == com.nova.iptv.domain.model.RecommendationSource.CONTINUE_WATCHING
    else -> item is RecommendationVod
}

private fun recommendationCount(sections: List<RecommendationSection>, filter: String): Int =
    sections.sumOf { section -> section.items.count { recommendationMatches(it, filter) } }

private suspend fun safeScrollToItem(
    state: androidx.compose.foundation.lazy.LazyListState,
    index: Int,
) {
    try {
        state.scrollToItem(index)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        // The list may be replaced while a navigation transition is running.
    }
}

private suspend fun safeScrollToItem(
    state: androidx.compose.foundation.lazy.grid.LazyGridState,
    index: Int,
) {
    try {
        state.scrollToItem(index)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        // The grid may be replaced while a navigation transition is running.
    }
}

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
    vm: HomeViewModel = hiltViewModel(),
    bridge: HomePlayerBridge = hiltViewModel(),
    recVm: RecommendationsViewModel = hiltViewModel(),
) {
    var startupDestinationApplied by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(openFavoritesOnStart, startupDestinationApplied) {
        if (openFavoritesOnStart && !startupDestinationApplied) {
            startupDestinationApplied = true
            vm.openLiveFavorites()
        }
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val movieItems = vm.moviesPaging.collectAsLazyPagingItems()
    val seriesItems = vm.seriesPaging.collectAsLazyPagingItems()
    val liveItems = vm.livePaging.collectAsLazyPagingItems()
    val recState by recVm.state.collectAsStateWithLifecycle()
    val syncProgress by bridge.importer.syncProgress.collectAsStateWithLifecycle()
    val artworkStatus by bridge.artworkEnrichment.status.collectAsStateWithLifecycle()
    // Use one debounced trigger rather than separate "opened" and "history"
    // effects. The old pair could cancel the first load several times while
    // Home restored settings and the playlist list, leaving the pane on its
    // initial loading state. Include playlists so a catalog that finishes
    // loading after Home starts also gets a recommendation refresh.
    LaunchedEffect(state.playlistId, state.playlists, state.history, state.settings, state.category) {
        if (state.category == HomeCategory.RECOMMENDATIONS) {
            // History is written while the player is open. Debouncing keeps the
            // shelves current without rebuilding them for every progress tick.
            delay(650)
            recVm.refresh(state.playlistId)
        }
    }
    HomeScreen(
        state = state,
        recState = recState,
        onRefreshRecommendations = { recVm.refresh(state.playlistId) },
        movieItems = movieItems,
        seriesItems = seriesItems,
        liveItems = liveItems,
        onMovieBrowserChange = vm::updateMovieBrowser,
        onSeriesBrowserChange = vm::updateSeriesBrowser,
        onLiveBrowserChange = vm::updateLiveBrowser,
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
        playerManager = bridge.playerManager,
        verifyPin = { pin -> bridge.settings.verifyPin(pin) },
        syncProgress = syncProgress,
        artworkStatus = artworkStatus,
    )
}

@Composable
fun HomeScreen(
    state: HomeUiState,
    recState: RecommendationsUiState = RecommendationsUiState(),
    onRefreshRecommendations: () -> Unit = {},
    movieItems: LazyPagingItems<VodItem>? = null,
    seriesItems: LazyPagingItems<VodItem>? = null,
    liveItems: LazyPagingItems<Channel>? = null,
    onMovieBrowserChange: (String, CatalogSort) -> Unit = { _, _ -> },
    onSeriesBrowserChange: (String, CatalogSort) -> Unit = { _, _ -> },
    onLiveBrowserChange: (String, CatalogSort) -> Unit = { _, _ -> },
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
    playerManager: PlayerManager,
    verifyPin: (String) -> Boolean,
    syncProgress: ImportProgress?,
    artworkStatus: com.nova.iptv.data.remote.ArtworkEnrichStatus = com.nova.iptv.data.remote.ArtworkEnrichStatus(),
) {
    val colors = LocalNovaPalette.current
    val catFocus = rememberFocusRestorer()
    val groupFocus = rememberFocusRestorer()
    val contentFocus = rememberFocusRestorer()
    var actionsFor by remember { mutableStateOf<Channel?>(null) }
    var assignFor by remember { mutableStateOf<Channel?>(null) }
    var pinFor by remember { mutableStateOf<Pair<Channel, Int>?>(null) }
    var pinError by remember { mutableStateOf(false) }
    var selectedProgram by remember { mutableStateOf<Pair<Channel, Program>?>(null) }
    var recommendationInfo by remember { mutableStateOf<RecommendationVod?>(null) }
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
    val recListKey = "recommendations:${state.playlistId}"
    val recListKeyLatest = rememberUpdatedState(recListKey)
    var returnRecId by rememberSaveable { mutableStateOf<String?>(null) }
    var returnRecIndex by rememberSaveable { mutableIntStateOf(-1) }
    var returnRecListKey by rememberSaveable { mutableStateOf("") }
    var channelRestoreArmed by remember { mutableStateOf(returnChannelId != null) }
    var vodRestoreArmed by remember { mutableStateOf(returnVodId != null) }
    var recRestoreArmed by remember { mutableStateOf(returnRecId != null) }
    val firstResumeTick = remember { resumeTick }
    LaunchedEffect(resumeTick) {
        if (resumeTick != firstResumeTick) {
            if (returnChannelId != null) channelRestoreArmed = true
            if (returnVodId != null) vodRestoreArmed = true
            if (returnRecId != null) recRestoreArmed = true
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
            returnRecId = null
            returnRecIndex = -1
            returnRecListKey = ""
            channelRestoreArmed = false
            vodRestoreArmed = false
            recRestoreArmed = false
        }
        lastCatGroup = key
    }
    LaunchedEffect(state.category, state.groupId, vodQuery, activeVodSort) {
        // Debounce keystrokes so typing does not re-query Room per character.
        if (vodQuery.isNotEmpty()) delay(180)
        when (state.category) {
            HomeCategory.MOVIES -> onMovieBrowserChange(vodQuery, CatalogSort.valueOf(movieSort.name))
            HomeCategory.SERIES -> onSeriesBrowserChange(vodQuery, CatalogSort.valueOf(seriesSort.name))
            else -> Unit
        }
    }
    LaunchedEffect(state.category, state.groupId, liveQuery, liveSort) {
        if (state.category == HomeCategory.LIVE) {
            if (liveQuery.isNotEmpty()) delay(180)
            onLiveBrowserChange(liveQuery, CatalogSort.valueOf(liveSort.name))
        }
    }
    val showPreview = state.settings.preview && state.category == HomeCategory.LIVE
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

    // Recommendations content key for focus restoration (state declared above).
    val onRecClick = remember {
        { item: Any, index: Int ->
            val recommendation = item as? RecommendationVod
            if (recommendation == null) {
                Unit
            } else if (!recommendation.availableOnProvider) {
                // TMDB-only cards are intentionally inspectable, but never enter
                // the provider playback/detail route with a synthetic id.
                recommendationInfo = recommendation
            } else {
                recRestoreArmed = false
                returnRecIndex = index
                returnRecId = recommendation.vodItem.id
                returnRecListKey = recListKeyLatest.value
                onVodLatest.value(recommendation.vodItem)
            }
        }
    }
    val recRestoreArmedLatest = rememberUpdatedState(recRestoreArmed)
    val returnRecIdLatest = rememberUpdatedState(returnRecId)
    val returnRecListKeyLatest = rememberUpdatedState(returnRecListKey)
    val onRecFocus = remember(focusedContentIndex) {
        { id: String?, index: Int ->
            focusedContentIndex.intValue = index
            if (recRestoreArmedLatest.value &&
                id != null &&
                id == returnRecIdLatest.value &&
                returnRecListKeyLatest.value == recListKeyLatest.value
            ) {
                recRestoreArmed = false
                returnRecId = null
                returnRecIndex = -1
                returnRecListKey = ""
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
    val showNav = chrome != "content"
    var contentPaneHasFocus by remember { mutableStateOf(false) }
    var recommendationFilter by rememberSaveable { mutableStateOf(RecommendationFilter.ALL) }
    var previousRecommendationFilter by rememberSaveable { mutableStateOf(RecommendationFilter.ALL) }
    LaunchedEffect(Unit) {
        // Migrate a saved For You selection from builds that exposed Live TV.
        if (recommendationFilter !in setOf(
                RecommendationFilter.ALL,
                RecommendationFilter.MOVIES,
                RecommendationFilter.SERIES,
                RecommendationFilter.CONTINUE,
            )
        ) {
            recommendationFilter = RecommendationFilter.ALL
        }
    }
    LaunchedEffect(state.playlistId) {
        recommendationFilter = RecommendationFilter.ALL
    }
    LaunchedEffect(recommendationFilter) {
        if (previousRecommendationFilter != recommendationFilter) {
            // A return target from another filter is not a valid shelf index.
            recRestoreArmed = false
            returnRecId = null
            returnRecIndex = -1
            returnRecListKey = ""
            previousRecommendationFilter = recommendationFilter
        }
    }
    val recommendationGroups = listOf(
        GroupItem(
            RecommendationFilter.ALL,
            "All",
            recommendationCount(recState.sections, RecommendationFilter.ALL),
        ),
        GroupItem(
            RecommendationFilter.MOVIES,
            "Movies",
            recommendationCount(recState.sections, RecommendationFilter.MOVIES),
        ),
        GroupItem(
            RecommendationFilter.SERIES,
            "Series",
            recommendationCount(recState.sections, RecommendationFilter.SERIES),
        ),
        GroupItem(
            RecommendationFilter.CONTINUE,
            "Continue Watching",
            recommendationCount(recState.sections, RecommendationFilter.CONTINUE),
        ),
    )
    val syncActive = syncProgress?.active == true
    BackHandler(enabled = chrome == "folders") {
        chrome = "main"
        runCatching { catFocus.requestFocus() }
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
                    } else if (artworkStatus.running) {
                        Row(
                            Modifier.padding(end = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CenteredProgressIndicator(Modifier.size(22.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                artworkStatus.message.ifBlank { "Finding posters…" },
                                color = colors.muted,
                                fontSize = 12.sp,
                                maxLines = 1,
                                modifier = Modifier.width(220.dp),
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
                            .width(if (catCollapsed) 72.dp else 156.dp)
                            .fillMaxHeight()
                            .onFocusChanged { if (it.hasFocus) chrome = "main" }
                            .focusProperties { right = groupFocus },
                    )
                    GroupPane(
                        groups = if (state.category == HomeCategory.RECOMMENDATIONS) {
                            recommendationGroups
                        } else {
                            state.groups
                        },
                        selected = if (state.category == HomeCategory.RECOMMENDATIONS) {
                            recommendationFilter
                        } else {
                            state.groupId
                        },
                        onSelect = { selected ->
                            if (state.category == HomeCategory.RECOMMENDATIONS) {
                                recommendationFilter = selected
                            } else {
                                onGroup(selected)
                            }
                        },
                        onReorder = onReorderGroups,
                        allowReorder = state.category != HomeCategory.RECOMMENDATIONS,
                        isLoading = if (state.category == HomeCategory.RECOMMENDATIONS) {
                            recState.isLoading
                        } else {
                            state.isLoading
                        },
                        restoreRequest = restoreGroupRequest,
                        listState = groupListState,
                        modifier = Modifier
                            .width(PaneGroups)
                            .fillMaxHeight()
                            .onFocusChanged { if (it.hasFocus) chrome = "folders" }
                            .focusRequester(groupFocus)
                            .focusProperties {
                                left = catFocus
                                right = contentFocus
                            },
                    )
                }
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .onFocusChanged {
                            contentPaneHasFocus = it.hasFocus
                            if (it.hasFocus) chrome = "content"
                        }
                        .onKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_BACK) {
                                chrome = "folders"
                                restoreGroupRequest++
                                true
                            } else false
                        }
                        .focusRequester(contentFocus)
                        .focusProperties { left = FocusRequester.Cancel },
                ) {
                    // For You owns its loading/error state. Do not let the
                    // live/movie catalog bootstrap mask recommendation shelves
                    // (the recommendation filter rail is intentionally present
                    // even while those catalog groups are still empty).
                    if (state.category != HomeCategory.RECOMMENDATIONS &&
                        state.isLoading &&
                        state.groups.isEmpty()
                    ) {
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
                            HomeCategory.RECOMMENDATIONS -> {
                                key(recListKey) {
                                    RecommendationsPane(
                                        recState = recState,
                                        filter = recommendationFilter,
                                        listKey = recListKey,
                                        onRetry = onRefreshRecommendations,
                                        restoreFocusId = returnRecId.takeIf { returnRecListKey == recListKey },
                                        restoreFocusIndex = if (returnRecListKey == recListKey) returnRecIndex else -1,
                                        refocusRequest = contentRefocusRequest,
                                        screenResumeTick = resumeTick,
                                        onClick = onRecClick,
                                        onFocus = onRecFocus,
                                        onExitLeft = {
                                            chrome = "folders"
                                            restoreGroupRequest++
                                        },
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                            else -> {
                                // Named composable (not a local lambda): a new lambda
                                // identity on every Home recompose used to remount the
                                // list, jump focus to the top, and snap hold-Down back.
                                if (showPreview) {
                                    // TiviMate-style: list left, large 16:9 preview right.
                                    Row(Modifier.fillMaxSize()) {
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
                                                val locked = state.settings.parentalEnabled &&
                                                    (ch.locked || ch.groupName in state.settings.lockedGroups)
                                                if (locked) pinFor = ch to index else {
                                                    if (!showPreview || state.previewChannel?.id == ch.id) {
                                                        rememberChannelReturn(ch, index)
                                                        playerManager.beginPreviewHandoff()
                                                        onWatch(ch)
                                                    } else {
                                                        onPreviewChannel(ch.id)
                                                    }
                                                }
                                            },
                                            onLongPress = { actionsFor = it },
                                            onProgram = { channel, program -> selectedProgram = channel to program },
                                            onFocus = onLiveFocus,
                                            onVisible = onChannelVisible,
                                            onExitLeft = {
                                                chrome = "folders"
                                                restoreGroupRequest++
                                            },
                                            modifier = Modifier.weight(0.44f).fillMaxHeight(),
                                        )
                                        PreviewPane(
                                            channel = state.previewChannel,
                                            nowNext = state.previewChannel?.let { state.nowNext[it.id] },
                                            playerManager = playerManager,
                                            clock24h = state.settings.clock24h,
                                            modifier = Modifier
                                                .weight(0.56f)
                                                .fillMaxHeight()
                                                .padding(start = 8.dp, end = 14.dp, top = 4.dp, bottom = 10.dp),
                                        )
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
                                                val locked = state.settings.parentalEnabled &&
                                                    (ch.locked || ch.groupName in state.settings.lockedGroups)
                                                if (locked) pinFor = ch to index else {
                                                    if (!showPreview || state.previewChannel?.id == ch.id) {
                                                        rememberChannelReturn(ch, index)
                                                        playerManager.beginPreviewHandoff()
                                                        onWatch(ch)
                                                    } else {
                                                        onPreviewChannel(ch.id)
                                                    }
                                                }
                                            },
                                            onLongPress = { actionsFor = it },
                                            onProgram = { channel, program -> selectedProgram = channel to program },
                                            onFocus = onLiveFocus,
                                            onVisible = onChannelVisible,
                                            onExitLeft = {
                                                chrome = "folders"
                                                restoreGroupRequest++
                                            },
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
            FirstRunCard(onAdd = onAddPlaylist)
        }

        actionsFor?.let { ch ->
            ChannelActionsDialog(
                channel = ch,
                onWatch = {
                    actionsFor = null
                    rememberFocusedChannelReturn(ch)
                    onWatch(ch)
                },
                onFavorite = { onToggleFav(ch.id); actionsFor = null },
                onGuide = { actionsFor = null },
                onHide = { onHide(ch.id); actionsFor = null },
                onAssign = { actionsFor = null; assignFor = ch },
                onDismiss = { actionsFor = null },
            )
        }
        assignFor?.let { ch ->
            AssignEpgDialog(
                channel = ch,
                onSearch = onSearchEpg,
                onPick = { id -> onAssignEpg(ch.id, id); assignFor = null },
                onDismiss = { assignFor = null },
            )
        }
        selectedProgram?.let { (channel, program) ->
            LiveProgramDialog(
                channel = channel,
                program = program,
                recording = program.id in state.activeRecordingProgramIds,
                clock24h = state.settings.clock24h,
                onWatch = {
                    selectedProgram = null
                    rememberFocusedChannelReturn(channel)
                    onWatch(channel)
                },
                onCatchup = {
                    selectedProgram = null
                    onCatchup(channel, program)
                },
                onRecord = {
                    selectedProgram = null
                    onRecordProgram(channel, program)
                },
                onStopRecording = {
                    selectedProgram = null
                    onStopRecording(channel, program)
                },
                onRemind = {
                    selectedProgram = null
                    onRemindProgram(channel, program)
                },
                onDismiss = { selectedProgram = null },
            )
        }
        recommendationInfo?.let { recommendation ->
            RecommendationInfoDialog(
                recommendation = recommendation,
                onDismiss = { recommendationInfo = null },
            )
        }
        pinFor?.let {
            PinDialog(
                title = stringResource(R.string.parental_enter_pin),
                error = pinError,
                onSubmit = { pin ->
                    if (verifyPin(pin)) {
                        pinError = false
                        val target = pinFor
                        pinFor = null
                        if (target != null) {
                            rememberChannelReturn(target.first, target.second)
                            onWatch(target.first)
                        }
                    } else pinError = true
                },
                onDismiss = { pinFor = null },
            )
        }
    }
}

@Composable
private fun CategoryPane(
    selected: HomeCategory,
    selectedFocusRequester: FocusRequester,
    collapsed: Boolean,
    recordingActive: Boolean,
    onSelect: (HomeCategory) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalNovaPalette.current
    val cats = listOf(
        HomeCategory.LIVE, HomeCategory.MOVIES, HomeCategory.SERIES, HomeCategory.RECOMMENDATIONS,
        HomeCategory.GUIDE, HomeCategory.RECORDINGS, HomeCategory.MULTIVIEW,
        HomeCategory.SEARCH, HomeCategory.SETTINGS,
    )
    TvLazyColumn(
        modifier = modifier.padding(start = 12.dp, end = 8.dp, top = 4.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        items(cats, key = { it.name }, contentType = { "category" }) { cat ->
            val active = cat == selected
            var focused by remember { mutableStateOf(false) }
            val rowFocus = remember { FocusRequester() }
            val categoryFocus = if (active) selectedFocusRequester else rowFocus
            // A pointer/touch click does not reliably move TV focus. More
            // importantly, changing the category replaces the content pane and
            // can leave the old content child as the platform's fallback target.
            // Re-assert the selected rail item after that change so the category
            // the user clicked remains focused instead of jumping into its list.
            LaunchedEffect(active) {
                if (active) {
                    withFrameNanos { }
                    runCatching { selectedFocusRequester.requestFocus() }
                }
            }
            val onTint = if (colors.isLight) Color(0xFF0B0E16) else Color.White
            Row(
                Modifier
                    .fillMaxWidth()
                    .focusRequester(categoryFocus)
                    .padding(vertical = 3.dp)
                    .onFocusChanged { focused = it.isFocused }
                    .focusHighlight(
                        focusedScale = 1.02f,
                        cornerRadius = 0.dp,
                        tint = colors.accent,
                        unfocusedTint = if (active) colors.accent.copy(alpha = 0.14f) else Color.Transparent,
                        showBorder = false,
                    )
                    .clip(RoundedCornerShape(0.dp))
                    .dpadClickable {
                        // Focus the clicked rail item before changing the content
                        // branch. This prevents the outgoing content child from
                        // becoming the platform fallback while the new list is
                        // being composed.
                        runCatching { categoryFocus.requestFocus() }
                        onSelect(cat)
                    }
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .width(3.dp)
                        .height(20.dp)
                        .background(if (active && !focused) colors.accent else Color.Transparent, RoundedCornerShape(2.dp)),
                )
                Spacer(Modifier.width(9.dp))
                Icon(CategoryIcon(cat), contentDescription = stringResource(categoryLabel(cat)), tint = if (focused) onTint else if (active) colors.accent else colors.muted, modifier = Modifier.size(19.dp))
                if (!collapsed) {
                    Spacer(Modifier.width(9.dp))
                    Text(
                        stringResource(categoryLabel(cat)),
                        color = if (focused) onTint else colors.onBackground,
                        fontSize = 14.sp,
                        fontWeight = if (active || focused) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                    )
                }
                if (cat == HomeCategory.RECORDINGS && recordingActive) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier
                            .size(8.dp)
                            .background(Color(0xFFFF3B30), CircleShape),
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveProgramDialog(
    channel: Channel,
    program: Program,
    recording: Boolean,
    clock24h: Boolean,
    onWatch: () -> Unit,
    onCatchup: () -> Unit,
    onRecord: () -> Unit,
    onStopRecording: () -> Unit,
    onRemind: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    var confirmStopRecording by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.58f)), contentAlignment = Alignment.Center) {
            GlassPanel(Modifier.width(860.dp)) {
                Column(Modifier.padding(24.dp)) {
                    Text(channel.name, color = colors.accent, fontSize = 13.sp, maxLines = 1)
                    Spacer(Modifier.height(5.dp))
                    Text(program.title, color = colors.onBackground, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
                    Text(TimeFmt.range(program.startMs, program.endMs, clock24h), color = colors.muted, fontSize = 13.sp)
                    Spacer(Modifier.height(12.dp))
                    Text(program.description.ifBlank { "No programme description available." }, color = colors.onBackground, fontSize = 14.sp, maxLines = 5)
                    Spacer(Modifier.height(18.dp))
                    Row {
                        FocusButton("Watch live", onWatch)
                        if (program.isPast(System.currentTimeMillis()) && channel.catchup) {
                            Spacer(Modifier.width(10.dp))
                            FocusButton("Play catch-up", onCatchup)
                        }
                        Spacer(Modifier.width(10.dp))
                        FocusButton(
                            if (recording) "Stop recording" else "Record",
                            if (recording) ({ confirmStopRecording = true }) else onRecord,
                        )
                        Spacer(Modifier.width(10.dp))
                        FocusButton("Remind", onRemind)
                        Spacer(Modifier.width(10.dp))
                        FocusButton("Close", onDismiss)
                    }
                }
            }
        }
        if (confirmStopRecording) {
            ConfirmDialog(
                title = stringResource(R.string.recording_stop_title),
                body = stringResource(R.string.recording_stop_body, channel.name),
                confirmLabel = stringResource(R.string.recording_stop_action),
                onConfirm = {
                    confirmStopRecording = false
                    onStopRecording()
                },
                onDismiss = { confirmStopRecording = false },
            )
        }
    }
}

@Composable
private fun LiveGuideHeader(clock24h: Boolean) {
    val colors = LocalNovaPalette.current
    val now by produceState(initialValue = System.currentTimeMillis()) {
        while (true) {
            delay(30_000)
            value = System.currentTimeMillis()
        }
    }
    val halfHour = TimeFmt.floorToHalfHour(now)
    val position = ((now - halfHour).toFloat() / (30 * 60_000f)).coerceIn(0.01f, 0.99f)
    Row(
        Modifier.fillMaxWidth().height(38.dp).padding(end = 16.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("CHANNEL", color = colors.muted, fontSize = 10.sp, letterSpacing = 1.1.sp, modifier = Modifier.weight(0.42f).padding(start = 18.dp))
        Box(Modifier.weight(0.34f).fillMaxHeight()) {
            Text(TimeFmt.clock(halfHour, clock24h), color = colors.muted, fontSize = 11.sp, modifier = Modifier.align(Alignment.TopStart))
            Text(TimeFmt.clock(halfHour + 30 * 60_000L, clock24h), color = colors.muted, fontSize = 11.sp, modifier = Modifier.align(Alignment.TopEnd))
            Row(Modifier.fillMaxSize().padding(top = 20.dp)) {
                Spacer(Modifier.weight(position))
                Box(Modifier.width(2.dp).fillMaxHeight().background(colors.live))
                Spacer(Modifier.weight(1f - position))
            }
        }
        Spacer(Modifier.width(3.dp))
        Text(
            TimeFmt.clock(halfHour + 60 * 60_000L, clock24h),
            color = colors.muted,
            fontSize = 11.sp,
            modifier = Modifier.weight(0.24f).padding(start = 8.dp),
        )
    }
}

@Composable
private fun VodToolbar(
    query: String,
    onQueryChange: (String) -> Unit,
    sort: VodSort,
    onSort: (VodSort) -> Unit,
    liveMode: Boolean = false,
    contentHasFocus: Boolean = false,
    resumeTick: Int = 0,
    onExit: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = LocalNovaPalette.current
    val keyboard = LocalSoftwareKeyboardController.current
    var searchFocused by remember { mutableStateOf(false) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var searchEditing by rememberSaveable { mutableStateOf(false) }
    var sortOpen by rememberSaveable { mutableStateOf(false) }
    val searchFieldFocus = remember { FocusRequester() }
    val searchIconFocus = remember { FocusRequester() }
    val clearSearchFocus = remember { FocusRequester() }
    val sortIconFocus = remember { FocusRequester() }
    val firstSortFocus = remember { FocusRequester() }
    LaunchedEffect(searchOpen) {
        if (searchOpen) {
            withFrameNanos { }
            runCatching { searchFieldFocus.requestFocus() }
        }
    }
    LaunchedEffect(searchEditing) {
        if (searchEditing) {
            withFrameNanos { }
            keyboard?.show()
        }
    }
    var toolbarHasFocus by remember { mutableStateOf(false) }
    // Latch so Search stays reachable after Up. Tying canFocus to
    // contentHasFocus bounced immediately: Up made the grid lose hasFocus,
    // which disabled Search, which kicked focus back to the row.
    var toolbarUnlocked by remember { mutableStateOf(false) }
    LaunchedEffect(resumeTick) { toolbarUnlocked = false }
    LaunchedEffect(contentHasFocus, resumeTick) {
        if (contentHasFocus) toolbarUnlocked = true
    }
    val toolbarFocusEnabled = toolbarUnlocked || toolbarHasFocus || searchOpen || sortOpen
    // Back from the toolbar (nothing open) hands focus back to the content
    // pane instead of triggering the app exit dialog.
    BackHandler(enabled = sortOpen || searchOpen || toolbarHasFocus) {
        when {
            sortOpen -> {
                sortOpen = false
                runCatching { sortIconFocus.requestFocus() }
            }
            searchOpen -> {
                searchEditing = false
                keyboard?.hide()
                if (query.isBlank()) searchOpen = false
                onExit()
            }
            else -> onExit()
        }
    }
    LaunchedEffect(sortOpen) {
        if (sortOpen) {
            // Wait for the popup content to attach before requesting focus,
            // otherwise the menu opens with nothing selected.
            withFrameNanos { }
            delay(30)
            runCatching { firstSortFocus.requestFocus() }
        }
    }
    Box(
        modifier
            .padding(end = 16.dp)
            .onFocusChanged { toolbarHasFocus = it.hasFocus }
            .onPreviewKeyEvent { event ->
                val code = event.nativeKeyEvent.keyCode
                when {
                    searchOpen && code == KeyEvent.KEYCODE_BACK -> {
                        if (event.type == KeyEventType.KeyDown) {
                            searchEditing = false
                            keyboard?.hide()
                            if (query.isBlank()) searchOpen = false
                            onExit()
                        }
                        true
                    }
                    searchFocused && code == KeyEvent.KEYCODE_DPAD_RIGHT && event.type == KeyEventType.KeyDown -> {
                        runCatching { if (query.isNotEmpty()) clearSearchFocus.requestFocus() else searchIconFocus.requestFocus() }
                        true
                    }
                    else -> false
                }
            },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (searchOpen) {
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    readOnly = !searchEditing,
                    singleLine = true,
                    textStyle = TextStyle(color = colors.onBackground, fontSize = 14.sp),
                    cursorBrush = SolidColor(colors.accent),
                    modifier = Modifier
                        .width(if (query.isNotEmpty()) 208.dp else 250.dp)
                        .focusRequester(searchFieldFocus)
                        .focusProperties {
                            canFocus = toolbarFocusEnabled
                            right = if (query.isNotEmpty()) clearSearchFocus else searchIconFocus
                        }
                        .onPreviewKeyEvent { event ->
                            val code = event.nativeKeyEvent.keyCode
                            if (code == KeyEvent.KEYCODE_DPAD_RIGHT && event.type == KeyEventType.KeyDown) {
                                runCatching { if (query.isNotEmpty()) clearSearchFocus.requestFocus() else searchIconFocus.requestFocus() }
                                return@onPreviewKeyEvent true
                            }
                            val activate = code == KeyEvent.KEYCODE_DPAD_CENTER ||
                                code == KeyEvent.KEYCODE_ENTER ||
                                code == KeyEvent.KEYCODE_NUMPAD_ENTER
                            if (activate && event.type == KeyEventType.KeyUp) {
                                searchEditing = true
                                true
                            } else false
                        }
                        .onFocusChanged { searchFocused = it.isFocused }
                        .background(colors.surface2.copy(alpha = 0.94f), RoundedCornerShape(0.dp))
                        .border(1.dp, if (searchFocused) colors.accent else colors.muted.copy(alpha = 0.4f), RoundedCornerShape(0.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    decorationBox = { inner ->
                        Box {
                            if (query.isEmpty()) Text(stringResource(R.string.search_posters_hint), color = colors.muted, fontSize = 14.sp)
                            inner()
                        }
                    },
                )
                if (query.isNotEmpty()) {
                    Spacer(Modifier.width(4.dp))
                    ToolbarIconButton(
                        icon = Icons.Default.Close,
                        description = "Clear search",
                        onClick = {
                            onQueryChange("")
                            searchOpen = false
                            runCatching { searchIconFocus.requestFocus() }
                        },
                        focusEnabled = toolbarFocusEnabled,
                        modifier = Modifier
                            .focusRequester(clearSearchFocus)
                            .focusProperties { left = searchFieldFocus; right = searchIconFocus },
                    )
                }
                Spacer(Modifier.width(8.dp))
            }
            ToolbarIconButton(
                icon = Icons.Default.Search,
                description = "Search",
                active = searchOpen,
                onClick = {
                    if (searchOpen) {
                        searchEditing = false
                        keyboard?.hide()
                        searchOpen = false
                    } else {
                        searchOpen = true
                    }
                    sortOpen = false
                },
                focusEnabled = toolbarFocusEnabled,
                modifier = Modifier
                    .focusRequester(searchIconFocus)
                    .focusProperties {
                        canFocus = toolbarFocusEnabled
                        if (searchOpen) left = searchFieldFocus
                        right = sortIconFocus
                    },
            )
            Spacer(Modifier.width(8.dp))
            ToolbarIconButton(
                icon = Icons.Default.MoreVert,
                description = stringResource(R.string.sort_posters, if (liveMode && sort == VodSort.NEWEST) "Channel number" else sort.label),
                active = sortOpen,
                onClick = { sortOpen = !sortOpen },
                focusEnabled = toolbarFocusEnabled,
                modifier = Modifier
                    .focusRequester(sortIconFocus)
                    .focusProperties {
                        canFocus = toolbarFocusEnabled
                        left = searchIconFocus
                    }
                    .onPreviewKeyEvent { event ->
                        if (event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_LEFT && event.type == KeyEventType.KeyDown) {
                            runCatching { searchIconFocus.requestFocus() }
                            true
                        } else false
                    },
            )
        }
        if (sortOpen) {
            // A focusable Popup renders in its own window layer: the poster
            // grid can never draw over it and the D-pad enters it directly.
            Popup(
                alignment = Alignment.BottomEnd,
                offset = IntOffset(0, 10),
                onDismissRequest = {
                    sortOpen = false
                    runCatching { sortIconFocus.requestFocus() }
                },
                properties = PopupProperties(focusable = true),
            ) {
                GlassPanel(Modifier.width(196.dp)) {
                    Column(Modifier.padding(8.dp)) {
                        VodSort.entries.forEachIndexed { index, option ->
                            SortMenuItem(
                                label = if (liveMode && option == VodSort.NEWEST) "Channel number" else option.label,
                                selected = option == sort,
                                onClick = {
                                    onSort(option)
                                    sortOpen = false
                                    runCatching { sortIconFocus.requestFocus() }
                                },
                                modifier = if (index == 0) Modifier.focusRequester(firstSortFocus) else Modifier,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolbarIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    active: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusEnabled: Boolean = true,
) {
    val colors = LocalNovaPalette.current
    var focused by remember { mutableStateOf(false) }
    val onTint = if (colors.isLight) Color(0xFF0B0E16) else Color.White
    Box(
        modifier
            .size(42.dp)
            .focusProperties { canFocus = focusEnabled }
            .onFocusChanged { focused = it.isFocused }
            .focusHighlight(
                focusedScale = 1.05f,
                cornerRadius = 0.dp,
                tint = colors.accent,
                unfocusedTint = if (active) colors.surface2.copy(alpha = 0.85f) else colors.surface2.copy(alpha = 0.45f),
                showBorder = false,
            )
            .dpadClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = if (focused) onTint else colors.onBackground,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun SortMenuItem(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalNovaPalette.current
    var focused by remember { mutableStateOf(false) }
    val onTint = if (colors.isLight) Color(0xFF0B0E16) else Color.White
    Row(
        modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .focusHighlight(
                focusedScale = 1.0f,
                cornerRadius = 0.dp,
                tint = colors.accent,
                unfocusedTint = if (selected) colors.accent.copy(alpha = 0.12f) else Color.Transparent,
                showBorder = false,
            )
            .clip(RoundedCornerShape(0.dp))
            .dpadClickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (selected) "✓  $label" else label,
            color = if (focused) onTint else colors.onBackground,
            fontSize = 13.sp,
            fontWeight = if (selected || focused) FontWeight.Medium else FontWeight.Normal,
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
    allowReorder: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val colors = LocalNovaPalette.current
    val selectedRequester = remember { FocusRequester() }
    var draft by remember { mutableStateOf<List<GroupItem>?>(null) }
    var movingId by remember { mutableStateOf<String?>(null) }
    val displayed = if (allowReorder) draft ?: groups else groups
    val reordering = allowReorder && draft != null
    BackHandler(enabled = reordering) { draft = null; movingId = null }
    LaunchedEffect(allowReorder) {
        if (!allowReorder) {
            draft = null
            movingId = null
        }
    }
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
        EmptyState(stringResource(R.string.empty_channels), stringResource(R.string.empty_channels_hint), modifier)
        return
    }
    Column(modifier.padding(end = 8.dp)) {
        if (reordering) {
            Text(
                stringResource(R.string.reorder_hint_active),
                color = colors.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 12.dp, end = 8.dp, bottom = 6.dp),
            )
        }
        TvLazyColumn(state = listState, modifier = Modifier.weight(1f), contentPadding = PaddingValues(bottom = 12.dp)) {
            items(displayed, key = { it.id }, contentType = { "group" }) { g ->
                var focused by remember { mutableStateOf(false) }
                val groupRowFocus = remember { FocusRequester() }
                val onTint = if (colors.isLight) Color(0xFF0B0E16) else Color.White
                val moving = reordering && g.id == movingId
                val pinned = GroupOrder.isPinned(g.id)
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
                            if (focusState.isFocused && allowReorder && reordering && !pinned) movingId = g.id
                        }
                        .onPreviewKeyEvent { event ->
                            if (!allowReorder || !reordering || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            when (event.nativeKeyEvent.keyCode) {
                                KeyEvent.KEYCODE_DPAD_UP -> {
                                    val next = GroupOrder.move(displayed, g.id, -1) { it.id }
                                    if (next !== displayed) {
                                        draft = next
                                        movingId = g.id
                                    }
                                    true
                                }
                                KeyEvent.KEYCODE_DPAD_DOWN -> {
                                    val next = GroupOrder.move(displayed, g.id, 1) { it.id }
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
                                if (allowReorder && !pinned && displayed.any { !GroupOrder.isPinned(it.id) }) {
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
                        if (reordering && !pinned) "↕  ${g.label}" else g.label,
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
        if (allowReorder && !reordering && displayed.any { !GroupOrder.isPinned(it.id) }) {
            Text(
                stringResource(R.string.reorder_hint),
                color = colors.muted,
                fontSize = 10.sp,
                modifier = Modifier.padding(start = 12.dp, end = 8.dp, bottom = 8.dp, top = 2.dp),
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
    modifier: Modifier = Modifier,
) {
    if (channels == null || (channels.loadState.refresh is LoadState.NotLoading && channels.itemCount == 0)) {
        val title = when (state.groupId) {
            "favorites" -> stringResource(R.string.empty_favorites)
            "recent" -> stringResource(R.string.empty_history)
            else -> stringResource(R.string.empty_channels)
        }
        EmptyState(title, stringResource(R.string.empty_channels_hint), modifier.fillMaxSize())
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
    LaunchedEffect(refocusRequest) {
        if (refocusRequest > 0 && channels.itemCount > 0) {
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
                    safeScrollToItem(gridState, target)
                }
                target >= channels.itemCount && channels.itemCount > 0 &&
                    append !is LoadState.Loading &&
                    (append as? LoadState.NotLoading)?.endOfPaginationReached != true -> {
                    // A fresh Paging collection may only contain its first page.
                    // Walk the viewport to the loaded tail so Paging appends until
                    // the remembered row exists; never fall back to row zero.
                    safeScrollToItem(gridState, channels.itemCount - 1)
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
                    safeScrollToItem(listState, target)
                }
                target >= channels.itemCount && channels.itemCount > 0 &&
                    append !is LoadState.Loading &&
                    (append as? LoadState.NotLoading)?.endOfPaginationReached != true -> {
                    // A fresh Paging collection may only contain its first page.
                    // Walk the viewport to the loaded tail so Paging appends until
                    // the remembered row exists; never fall back to row zero.
                    safeScrollToItem(listState, channels.itemCount - 1)
                }
                target >= channels.itemCount &&
                    (append as? LoadState.NotLoading)?.endOfPaginationReached == true -> {
                    pendingFocusIndex = -1
                }
            }
        }
        TvLazyColumn(
            state = listState,
            modifier = modifier.fillMaxSize().padding(end = 16.dp).then(navGate),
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
private fun ChannelPane(
    channels: List<Channel>,
    state: HomeUiState,
    restoreFocusId: String?,
    onWatch: (Channel) -> Unit,
    onLongPress: (Channel) -> Unit,
    onFocus: (String?) -> Unit,
    onExitLeft: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val nowMs by produceState(initialValue = System.currentTimeMillis()) {
        while (true) {
            delay(30_000)
            value = System.currentTimeMillis()
        }
    }
    if (channels.isEmpty()) {
        val title = when (state.groupId) {
            "favorites" -> stringResource(R.string.empty_favorites)
            "recent" -> stringResource(R.string.empty_history)
            else -> stringResource(R.string.empty_channels)
        }
        EmptyState(title, stringResource(R.string.empty_channels_hint), modifier.fillMaxSize())
        return
    }
    val style = state.settings.listStyle
    val restoreRequester = remember { FocusRequester() }
    if (style == ListStyle.LOGOS) {
        val gridState = rememberLazyGridState()
        LaunchedEffect(restoreFocusId, channels) {
            val index = channels.indexOfFirst { it.id == restoreFocusId }
            if (index >= 0) {
                gridState.scrollToItem(index)
                delay(40)
                runCatching { restoreRequester.requestFocus() }
            }
        }
        TvLazyVerticalGrid(
            columns = GridCells.Fixed(6),
            state = gridState,
            modifier = modifier.fillMaxSize().padding(8.dp),
            contentPadding = PaddingValues(8.dp),
        ) {
            items(channels.size, key = { idx -> channels[idx].id.toString() + "~" + idx }, contentType = { "channel-logo" }) { idx ->
                val ch = channels[idx]
                ChannelRow(
                    channel = ch,
                    nowNext = state.nowNext[ch.id],
                    style = style,
                    showNumber = state.settings.showNumbers,
                    clock24h = state.settings.clock24h,
                    nowMs = nowMs,
                    recording = state.nowNext[ch.id]?.now?.id in state.activeRecordingProgramIds,
                    onClick = { onWatch(ch) },
                    onLongPress = { onLongPress(ch) },
                    modifier = Modifier
                        .then(if (ch.id == restoreFocusId) Modifier.focusRequester(restoreRequester) else Modifier)
                        .onPreviewKeyEvent { event ->
                            val atLeftEdge = gridState.layoutInfo.visibleItemsInfo
                                .firstOrNull { it.index == idx }?.column == 0
                            if (atLeftEdge && event.type == KeyEventType.KeyDown && event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                                onExitLeft()
                                true
                            } else false
                        }
                        .onFocusChanged {
                            if (it.isFocused) onFocus(ch.id)
                        },
                )
            }
        }
    } else {
        val listState = rememberLazyListState()
        LaunchedEffect(restoreFocusId, channels) {
            val index = channels.indexOfFirst { it.id == restoreFocusId }
            if (index >= 0) {
                listState.scrollToItem(index)
                delay(40)
                runCatching { restoreRequester.requestFocus() }
            }
        }
        TvLazyColumn(state = listState, modifier = modifier.fillMaxSize().padding(end = 16.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            itemsIndexed(channels, key = { idx, ch -> ch.id.toString() + "~" + idx }, contentType = { _, _ -> "channel-row" }) { _, ch ->
                ChannelRow(
                    channel = ch,
                    nowNext = state.nowNext[ch.id],
                    style = style,
                    showNumber = state.settings.showNumbers,
                    clock24h = state.settings.clock24h,
                    nowMs = nowMs,
                    recording = state.nowNext[ch.id]?.now?.id in state.activeRecordingProgramIds,
                    onClick = { onWatch(ch) },
                    onLongPress = { onLongPress(ch) },
                    modifier = Modifier
                        .then(if (ch.id == restoreFocusId) Modifier.focusRequester(restoreRequester) else Modifier)
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                                onExitLeft()
                                true
                            } else false
                        }
                        .onFocusChanged {
                            if (it.isFocused) onFocus(ch.id)
                        },
                )
            }
        }
    }
}

@Composable
private fun VodPane(
    items: List<VodItem>,
    history: List<com.nova.iptv.domain.model.WatchHistory>,
    posterSize: PosterSize,
    restoreFocusId: String?,
    restoreFocusIndex: Int,
    onClick: (VodItem, Int) -> Unit,
    onFocus: (String) -> Unit,
    onExitLeft: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) {
        EmptyState(stringResource(R.string.empty_movies), stringResource(R.string.empty_channels_hint), modifier.fillMaxSize())
        return
    }
    val progress = history.associate { it.refId to it.fraction }
    val width = when (posterSize) {
        PosterSize.SMALL -> 112.dp
        PosterSize.MEDIUM -> 132.dp
        PosterSize.LARGE -> 156.dp
    }
    val gridState = rememberLazyGridState()
    // Focus-driven navigation, mirroring PagedVodPane.
    var pendingFocusIndex by remember { mutableIntStateOf(-1) }
    var lastFocusedIndex by remember { mutableIntStateOf(-1) }
    LaunchedEffect(restoreFocusId, restoreFocusIndex, items.size) {
        if (restoreFocusId != null && restoreFocusIndex in items.indices) {
            pendingFocusIndex = restoreFocusIndex
            gridState.scrollToItem(restoreFocusIndex)
        }
    }
    TvLazyVerticalGrid(
        columns = GridCells.Adaptive(width),
        state = gridState,
        modifier = modifier.fillMaxSize().padding(8.dp),
        contentPadding = PaddingValues(12.dp),
    ) {
        items(items.size, key = { idx -> items[idx].id.toString() + "~" + idx }, contentType = { "poster" }) { idx ->
            val item = items[idx]
            val returnFocus = remember { FocusRequester() }
            if (item.id == restoreFocusId || idx == pendingFocusIndex) {
                LaunchedEffect(item.id, restoreFocusId, pendingFocusIndex) {
                    repeat(3) {
                        withFrameNanos { }
                        runCatching { returnFocus.requestFocus() }
                        delay(50)
                    }
                }
            }
            PosterCard(
                title = item.title,
                year = item.year,
                posterUrl = item.posterUrl,
                rating = item.rating,
                progress = progress[item.id] ?: 0f,
                onClick = { onClick(item, idx) },
                posterWidth = width,
                loadImage = true,
                dateLabel = item.dateLabel(),
                modifier = Modifier
                    .then(if (item.id == restoreFocusId || idx == pendingFocusIndex) Modifier.focusRequester(returnFocus) else Modifier)
                    .onPreviewKeyEvent { event ->
                        val atLeftEdge = gridState.layoutInfo.visibleItemsInfo
                            .firstOrNull { it.index == idx }?.column == 0
                        if (atLeftEdge && event.type == KeyEventType.KeyDown && event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                            onExitLeft()
                            true
                        } else false
                    }
                    .onFocusChanged {
                        if (it.isFocused) {
                            lastFocusedIndex = idx
                            pendingFocusIndex = -1
                            onFocus(item.id)
                        }
                    },
            )
        }
    }
}

@Composable
private fun PreviewPane(
    channel: Channel?,
    nowNext: NowNext?,
    playerManager: PlayerManager,
    clock24h: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = LocalNovaPalette.current
    val nowMs by produceState(initialValue = System.currentTimeMillis()) {
        while (true) {
            delay(30_000)
            value = System.currentTimeMillis()
        }
    }
    val current = nowNext?.now
    val previewAlive by playerManager.previewAlive.collectAsStateWithLifecycle()
    var previewPlayer by remember { mutableStateOf(playerManager.currentPreviewPlayer()) }
    LaunchedEffect(channel?.id, previewAlive) {
        previewPlayer = channel?.let {
            runCatching {
                playerManager.previewPlayer(it.streamUrl, headersFor(it.userAgent, it.referrer), autoPlay = true)
            }.getOrNull()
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
                            useController = false
                            isFocusable = false
                            isFocusableInTouchMode = false
                            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            player = previewPlayer
                        }
                    },
                    update = { view ->
                        view.player = if (previewAlive) {
                            playerManager.currentPreviewPlayer() ?: previewPlayer
                        } else {
                            null
                        }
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
                        Text("LIVE", color = colors.live, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        channel?.name ?: "Press OK on a channel to preview",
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
            Text("No programme information", color = colors.muted, fontSize = 13.sp)
        }
        nowNext?.next?.title?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.height(6.dp))
            Text("Next: $it", color = colors.onBackground.copy(alpha = 0.78f), fontSize = 13.sp, maxLines = 1)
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
    if (items.loadState.refresh is LoadState.Loading && items.itemCount == 0) {
        CenteredProgressIndicator(modifier.fillMaxSize())
        return
    }
    if (items.loadState.refresh is LoadState.Error && items.itemCount == 0) {
        EmptyState("Could not load movies", "Try this category again.", modifier.fillMaxSize())
        return
    }
    if (items.loadState.refresh is LoadState.NotLoading && items.itemCount == 0) {
        EmptyState(stringResource(R.string.empty_movies), stringResource(R.string.empty_channels_hint), modifier.fillMaxSize())
        return
    }
    val progress = remember(history) { history.associate { it.refId to it.fraction } }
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
                safeScrollToItem(gridState, target)
            }
            target >= items.itemCount && items.itemCount > 0 &&
                append !is LoadState.Loading &&
                (append as? LoadState.NotLoading)?.endOfPaginationReached != true -> {
                // Restore may target an item beyond Paging's first page. Scroll
                // to the loaded tail to request the next page, then repeat only
                // while this one restore target is still pending.
                safeScrollToItem(gridState, items.itemCount - 1)
            }
            target >= items.itemCount &&
                (append as? LoadState.NotLoading)?.endOfPaginationReached == true -> {
                pendingFocusIndex = -1
            }
        }
    }
    // Returning from the toolbar: refocus the last browsed poster.
    LaunchedEffect(refocusRequest) {
        if (refocusRequest > 0 && items.itemCount > 0) {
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

private fun recommendationItemId(item: Any): String? =
    (item as? RecommendationVod)?.vodItem?.id

private fun recommendationFilterLabel(filter: String): String = when (filter) {
    RecommendationFilter.MOVIES -> "Movies"
    RecommendationFilter.SERIES -> "Series"
    RecommendationFilter.CONTINUE -> "Continue Watching"
    else -> "All"
}

@Composable
private fun RecommendationStatusLegend() {
    val colors = LocalNovaPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(9.dp).background(Color(0xFF35D07F), CircleShape))
        Spacer(Modifier.width(5.dp))
        Text("On provider", color = colors.muted, fontSize = 11.sp)
        Spacer(Modifier.width(12.dp))
        Box(Modifier.size(9.dp).background(Color(0xFFFF5264), CircleShape))
        Spacer(Modifier.width(5.dp))
        Text("Not on provider", color = colors.muted, fontSize = 11.sp)
    }
}

@Composable
private fun RecommendationCollectionTabs(
    selected: String,
    onSelect: (String) -> Unit,
    onExitLeft: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    val tabListState = remember { androidx.compose.foundation.lazy.LazyListState() }
    TvLazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown ||
                    event.nativeKeyEvent.keyCode != KeyEvent.KEYCODE_DPAD_LEFT
                ) {
                    return@onPreviewKeyEvent false
                }
                val firstVisible = tabListState.layoutInfo.visibleItemsInfo.minByOrNull { it.index }?.index
                if (firstVisible == 0) {
                    onExitLeft()
                    true
                } else {
                    false
                }
            },
        state = tabListState,
        contentPadding = PaddingValues(start = 12.dp, end = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        dpadRepeatMs = 120L,
    ) {
        itemsIndexed(
            RECOMMENDATION_TABS,
            key = { _, tab -> "recommendation-tab:${tab.id}" },
        ) { _, tab ->
            val isSelected = tab.id == selected
            Row(
                Modifier
                    .background(
                        if (isSelected) colors.accent.copy(alpha = 0.82f) else colors.surface2,
                        RoundedCornerShape(18.dp),
                    )
                    .focusHighlight(
                        focusedScale = 1.02f,
                        cornerRadius = 18.dp,
                        tint = colors.accent,
                        unfocusedTint = Color.Transparent,
                        showBorder = false,
                    )
                    .clip(RoundedCornerShape(18.dp))
                    .dpadClickable { onSelect(tab.id) }
                    .padding(horizontal = 15.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    tab.label,
                    color = if (isSelected) Color.White else colors.onBackground,
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun RecommendationsPane(
    recState: RecommendationsUiState,
    filter: String,
    listKey: String = "",
    restoreFocusId: String?,
    restoreFocusIndex: Int,
    refocusRequest: Int = 0,
    screenResumeTick: Int = 0,
    onClick: (Any, Int) -> Unit,
    onFocus: (String?, Int) -> Unit,
    onExitLeft: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalNovaPalette.current
    val sections = recState.sections
    val error = recState.error
    var selectedCollection by rememberSaveable(listKey, filter) { mutableStateOf("all") }
    LaunchedEffect(filter) { selectedCollection = "all" }

    val filteredSections = sections.mapNotNull { section ->
        val categoryMatches = selectedCollection == "all" ||
            section.collection.name == selectedCollection
        if (!categoryMatches) return@mapNotNull null
        val matching = section.items.filter { recommendationMatches(it, filter) }
        section.takeIf { matching.isNotEmpty() }?.copy(items = matching)
    }
    val showCollectionTabs = filter != RecommendationFilter.CONTINUE

    if (recState.isLoading && sections.isEmpty()) {
        CenteredProgressIndicator(modifier.fillMaxSize())
        return
    }

    if (error != null && sections.isEmpty()) {
        Column(
            modifier.fillMaxSize().padding(28.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "Recommendations unavailable",
                color = colors.onBackground,
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                error,
                color = colors.muted,
                fontSize = 13.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Spacer(Modifier.height(14.dp))
            FocusButton("Retry", onRetry)
        }
        return
    }

    if (filteredSections.isEmpty()) {
        Column(modifier.fillMaxSize()) {
            RecommendationStatusLegend()
            if (showCollectionTabs) {
                RecommendationCollectionTabs(selectedCollection, { selectedCollection = it }, onExitLeft)
            }
            EmptyState(
                title = "No ${recommendationFilterLabel(filter)} recommendations yet",
                body = if (filter == RecommendationFilter.ALL) {
                    "Add a playlist or wait for the online catalog to build your For You shelves."
                } else {
                    "Try another category or keep watching to personalize this filter."
                },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        }
        return
    }

    val rowListState = remember(listKey, filter, selectedCollection) {
        androidx.compose.foundation.lazy.LazyListState()
    }
    val lastFocusedIndex = remember(listKey, filter, selectedCollection) { intArrayOf(-1) }
    var pendingFocusIndex by remember(listKey, filter, selectedCollection) { mutableIntStateOf(-1) }
    val sectionOffsets = remember(filteredSections) {
        buildList {
            var offset = 0
            filteredSections.forEach { section ->
                add(offset)
                offset += section.items.size
            }
        }
    }
    val flatItemIds = remember(filteredSections) {
        filteredSections.flatMap { section -> section.items.map(::recommendationItemId) }
    }
    val itemCount = flatItemIds.size

    LaunchedEffect(restoreFocusId, restoreFocusIndex, screenResumeTick, flatItemIds) {
        val idIndex = restoreFocusId?.let { flatItemIds.indexOf(it) } ?: -1
        pendingFocusIndex = when {
            idIndex >= 0 -> idIndex
            restoreFocusId != null -> -1
            restoreFocusIndex in 0 until itemCount -> restoreFocusIndex
            else -> -1
        }
    }

    LaunchedEffect(refocusRequest, itemCount) {
        if (refocusRequest > 0 && itemCount > 0) {
            pendingFocusIndex = lastFocusedIndex[0]
                .takeIf { it in 0 until itemCount }
                ?: 0
        }
    }

    LaunchedEffect(pendingFocusIndex, itemCount) {
        val target = pendingFocusIndex
        if (target in 0 until itemCount) {
            val row = sectionOffsets.indexOfLast { it <= target }.coerceAtLeast(0)
            safeScrollToItem(rowListState, row)
        }
    }

    Column(modifier.fillMaxSize()) {
        RecommendationStatusLegend()
        if (showCollectionTabs) {
            RecommendationCollectionTabs(selectedCollection, { selectedCollection = it }, onExitLeft)
        }
        TvLazyColumn(
            state = rowListState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(8.dp)
                .onPreviewKeyEvent { event ->
                    val code = event.nativeKeyEvent.keyCode
                    val nav = code == KeyEvent.KEYCODE_DPAD_UP ||
                        code == KeyEvent.KEYCODE_DPAD_DOWN ||
                        code == KeyEvent.KEYCODE_DPAD_LEFT ||
                        code == KeyEvent.KEYCODE_DPAD_RIGHT
                    if (event.type == KeyEventType.KeyDown && nav) pendingFocusIndex = -1
                    false
                },
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            dpadRepeatMs = 120L,
        ) {
            itemsIndexed(
                filteredSections,
                key = { _, section ->
                    "${listKey}:${filter}:${selectedCollection}:${section.collection.name}:${section.kind}"
                },
                contentType = { _, _ -> "recommendation-shelf" },
            ) { sectionIndex, section ->
                val rowState = remember(listKey, filter, selectedCollection, sectionIndex, section.collection) {
                    androidx.compose.foundation.lazy.LazyListState()
                }
                Column(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                section.title,
                                color = colors.onBackground,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                            section.subtitle?.let { subtitle ->
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    subtitle,
                                    color = colors.muted,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    TvLazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        state = rowState,
                        contentPadding = PaddingValues(start = 4.dp, end = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        dpadRepeatMs = 120L,
                    ) {
                        itemsIndexed(
                            section.items,
                            key = { itemIndex, item ->
                                "${recommendationItemId(item) ?: "item"}-$itemIndex"
                            },
                            contentType = { _, _ -> "vod-recommendation" },
                        ) { itemIndex, item ->
                            // The recommendation VM only emits VOD cards. Keep
                            // the section model broad for compatibility with
                            // older saved state, but do not render a live card here.
                            val recommendation = item as? RecommendationVod ?: return@itemsIndexed
                            val globalIndex = sectionOffsets[sectionIndex] + itemIndex
                            val itemId = recommendationItemId(recommendation)
                            val restoreHere = pendingFocusIndex == globalIndex
                            val returnFocus = remember(itemId, globalIndex) { FocusRequester() }

                            if (restoreHere) {
                                LaunchedEffect(itemId, pendingFocusIndex) {
                                    // First bring the horizontal shelf item into
                                    // composition; vertical scroll alone only
                                    // guarantees that the shelf header is visible.
                                    safeScrollToItem(rowState, itemIndex)
                                    repeat(8) {
                                        withFrameNanos { }
                                        runCatching { returnFocus.requestFocus() }
                                        delay(40)
                                    }
                                    if (pendingFocusIndex == globalIndex) pendingFocusIndex = -1
                                }
                            }

                            Box(
                                Modifier
                                    .width(136.dp)
                                    .then(if (restoreHere) Modifier.focusRequester(returnFocus) else Modifier)
                                    .onPreviewKeyEvent { event ->
                                        if (event.type == KeyEventType.KeyDown &&
                                            event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_LEFT
                                        ) {
                                            val firstVisible = rowState.layoutInfo.visibleItemsInfo.minByOrNull { it.index }?.index
                                            if (firstVisible == itemIndex) {
                                                onExitLeft()
                                                true
                                            } else {
                                                false
                                            }
                                        } else {
                                            false
                                        }
                                    }
                                    .onFocusChanged {
                                        if (it.isFocused) {
                                            lastFocusedIndex[0] = globalIndex
                                            if (pendingFocusIndex == globalIndex) pendingFocusIndex = -1
                                            onFocus(itemId, globalIndex)
                                        }
                                    }
                                    .dpadClickable { onClick(recommendation, globalIndex) }
                                    .focusHighlight(
                                        focusedScale = 1.05f,
                                        cornerRadius = 8.dp,
                                        tint = colors.accent,
                                        unfocusedTint = Color.Transparent,
                                        showBorder = false,
                                    )
                                    .clip(RoundedCornerShape(8.dp))
                                    .padding(horizontal = 4.dp, vertical = 4.dp),
                                contentAlignment = Alignment.TopCenter,
                            ) {
                                RecommendationVodCard(recommendation)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecommendationVodCard(item: RecommendationVod) {
    val vod = item.vodItem
    val colors = LocalNovaPalette.current
    val statusColor = if (item.availableOnProvider) Color(0xFF35D07F) else Color(0xFFFF5264)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.width(120.dp)) {
            PosterCard(
                title = vod.title,
                year = vod.year,
                posterUrl = vod.posterUrl,
                rating = vod.rating,
                progress = item.progress,
                onClick = { },
                posterWidth = 120.dp,
                loadImage = true,
                focusable = false,
                dateLabel = vod.dateLabel(),
                modifier = Modifier.width(120.dp),
            )
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(14.dp)
                    .background(statusColor, CircleShape)
                    .border(2.dp, Color.Black.copy(alpha = 0.8f), CircleShape),
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            item.reason,
            color = colors.muted,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.width(128.dp),
        )
    }
}

@Composable
private fun RecommendationInfoDialog(
    recommendation: RecommendationVod,
    onDismiss: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    val closeFocus = remember { FocusRequester() }
    val vod = recommendation.vodItem
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BackHandler(onBack = onDismiss)
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { closeFocus.requestFocus() }
        }
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.58f)),
            contentAlignment = Alignment.Center,
        ) {
            GlassPanel(Modifier.width(520.dp)) {
                Column(Modifier.padding(24.dp)) {
                    Text(
                        vod.title,
                        color = colors.onBackground,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text("TMDB online catalog", color = colors.muted, fontSize = 11.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(12.dp)
                                .background(Color(0xFFFF5264), CircleShape)
                                .border(2.dp, Color.Black.copy(alpha = 0.8f), CircleShape),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Not available on the active provider",
                            color = Color(0xFFFFA8B1),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    if (vod.year > 0 || vod.rating.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            listOfNotNull(
                                vod.year.takeIf { it > 0 }?.toString(),
                                vod.rating.takeIf { it.isNotBlank() }?.let { "★ $it" },
                            ).joinToString("  ·  "),
                            color = colors.muted,
                            fontSize = 12.sp,
                        )
                    }
                    if (vod.genres.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            vod.genres.joinToString("  ·  "),
                            color = colors.muted,
                            fontSize = 12.sp,
                            maxLines = 2,
                        )
                    }
                    if (vod.description.isNotBlank()) {
                        Spacer(Modifier.height(14.dp))
                        Text(
                            vod.description,
                            color = colors.onBackground.copy(alpha = 0.86f),
                            fontSize = 13.sp,
                            maxLines = 6,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                    FocusButton(
                        "Close",
                        onDismiss,
                        Modifier.focusRequester(closeFocus),
                    )
                }
            }
        }
    }
}

@Composable
private fun FirstRunCard(onAdd: () -> Unit) {
    val colors = LocalNovaPalette.current
    val addFocus = remember { FocusRequester() }
    Dialog(
        onDismissRequest = { /* A playlist is required to leave first run. */ },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = false, dismissOnClickOutside = false),
    ) {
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
                    FocusButton(stringResource(R.string.first_run_add), onAdd, Modifier.focusRequester(addFocus))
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
            GlassPanel(Modifier.width(360.dp)) {
                Column(Modifier.padding(20.dp)) {
                    Text(channel.name, color = colors.onBackground, fontSize = 18.sp)
                    Spacer(Modifier.height(12.dp))
                    listOf(
                        stringResource(R.string.action_watch) to onWatch,
                        stringResource(if (channel.favorite) R.string.action_favorite_remove else R.string.action_favorite_add) to onFavorite,
                        stringResource(R.string.action_open_guide) to onGuide,
                        stringResource(R.string.action_record) to onDismiss,
                        stringResource(R.string.action_hide) to onHide,
                        stringResource(R.string.action_assign_epg) to onAssign,
                    ).forEachIndexed { index, (label, act) ->
                        FocusButton(label, act, Modifier.then(if (index == 0) Modifier.focusRequester(firstFocus) else Modifier).fillMaxWidth().padding(vertical = 4.dp))
                    }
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
                        androidx.compose.foundation.text.BasicTextField(
                            value = q,
                            onValueChange = { q = it },
                            modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                            textStyle = androidx.compose.ui.text.TextStyle(color = colors.onBackground, fontSize = 14.sp),
                        )
                        if (q.isNotEmpty()) {
                            ToolbarIconButton(Icons.Default.Close, "Clear search", onClick = { q = "" })
                        }
                    }
                    TvLazyColumn(Modifier.weight(1f)) {
                        items(hits, key = { it.first + it.second }, contentType = { "epg-hit" }) { (id, name) ->
                            FocusButton("$name  ($id)", { onPick(id) }, Modifier.fillMaxWidth().padding(vertical = 3.dp))
                        }
                    }
                    FocusButton(stringResource(R.string.action_cancel), onDismiss, Modifier.focusRequester(cancelFocus))
                }
            }
        }
    }
}
