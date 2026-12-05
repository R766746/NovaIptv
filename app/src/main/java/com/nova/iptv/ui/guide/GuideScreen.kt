@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package com.nova.iptv.ui.guide

import com.nova.iptv.core.util.CategoryNames

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import com.nova.iptv.ui.components.TvTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import com.nova.iptv.R
import com.nova.iptv.core.util.TimeFmt
import com.nova.iptv.data.player.PlayerManager
import com.nova.iptv.data.player.headersFor
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.GuideRow
import com.nova.iptv.domain.model.Program
import com.nova.iptv.nav.PlayTarget
import com.nova.iptv.nav.TvLazyColumn
import com.nova.iptv.nav.TvLazyRow
import com.nova.iptv.nav.dpadClickable
import com.nova.iptv.nav.glowBorderOnFocus
import com.nova.iptv.nav.scaleOnFocus
import com.nova.iptv.ui.components.EmptyState
import com.nova.iptv.ui.components.FocusButton
import com.nova.iptv.domain.model.VirtualGroup
import com.nova.iptv.ui.components.GlassPanel
import com.nova.iptv.ui.components.LogoTile
import com.nova.iptv.ui.components.NovaTopBar
import com.nova.iptv.ui.home.AssignEpgDialog
import com.nova.iptv.ui.home.ChannelActionsDialog
import com.nova.iptv.ui.home.ChangeChannelNumberDialog
import com.nova.iptv.ui.home.ChannelVirtualGroupsDialog
import com.nova.iptv.ui.theme.LocalNovaPalette
import com.nova.iptv.ui.theme.rowHeight
import com.nova.iptv.data.recordings.SeriesRecordingPolicy
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.nova.iptv.nav.digitFromKey
import com.nova.iptv.ui.player.NumericChannelJumpPolicy
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

private val ChannelColumnWidth = 230.dp

@Composable
fun GuideRoute(
    onPlay: (PlayTarget) -> Unit,
    onBack: () -> Unit,
    initialProgramId: String? = null,
    vm: GuideViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(initialProgramId) {
        initialProgramId?.takeIf(String::isNotBlank)?.let(vm::openProgram)
    }
    GuideScreen(
        state = state,
        playerManager = vm.playerManager,
        onSelect = vm::select,
        onDismiss = vm::dismiss,
        onFocusChannel = vm::focusChannel,
        onFocusProgram = vm::focusProgram,
        onWatchLive = { channel ->
            vm.dismiss()
            vm.playerManager.beginPreviewHandoff()
            onPlay(PlayTarget.live(channel.id, channel.name, channel.number, channel.streamUrl, channel.groupName))
        },
        onCatchup = { channel, program ->
            vm.dismiss()
            onPlay(PlayTarget.catchup(channel.id, program.id, program.startMs, program.endMs, program.title, null))
        },
        onRecord = vm::recordSelected,
        onRecordSeries = vm::recordSeriesSelected,
        onRemind = vm::remind,
        onFavorite = vm::toggleFavorite,
        onToggleFavoriteChannel = vm::toggleFavoriteChannel,
        onHideChannel = vm::hideChannel,
        onShift = vm::shiftWindow,
        onShiftDay = vm::shiftDay,
        onNow = vm::jumpToNow,
        onGroup = vm::chooseGroup,
        onRefresh = vm::refreshEpg,
        onSearchEpg = vm::searchEpgNames,
        onAssignEpg = vm::assignEpg,
        onSearchPrograms = vm::searchPrograms,
        onProgramResult = vm::openProgramResult,
        onSetChannelNumber = vm::setChannelNumber,
        virtualGroups = vm.virtualGroups.collectAsStateWithLifecycle().value,
        channelVirtualGroupIds = vm::channelVirtualGroupIds,
        onToggleChannelInVirtualGroup = vm::toggleChannelInVirtualGroup,
        onCreateVirtualGroup = vm::createVirtualGroup,
        onViewportChanged = vm::onViewportChanged,
        onBack = onBack,
    )
}

@Composable
fun GuideScreen(
    state: GuideUiState,
    playerManager: PlayerManager,
    onSelect: (Channel, Program?) -> Unit,
    onDismiss: () -> Unit,
    onFocusChannel: (Channel) -> Unit,
    onFocusProgram: (Channel, Program) -> Unit,
    onWatchLive: (Channel) -> Unit,
    onCatchup: (Channel, Program) -> Unit,
    onRecord: () -> Unit,
    onRecordSeries: () -> Unit,
    onRemind: (Channel, Program) -> Unit,
    onFavorite: () -> Unit,
    onToggleFavoriteChannel: (String) -> Unit = {},
    onHideChannel: (String) -> Unit = {},
    onShift: (Int) -> Unit,
    onShiftDay: (Int) -> Unit,
    onNow: () -> Unit,
    onGroup: (String) -> Unit,
    onRefresh: () -> Unit,
    onSearchEpg: (String, (List<Pair<String, String>>) -> Unit) -> Unit,
    onAssignEpg: (String, String) -> Unit,
    onSearchPrograms: (String, (List<Program>) -> Unit) -> Unit,
    onProgramResult: (Program) -> Unit,
    onSetChannelNumber: (String, Int?) -> Unit = { _, _ -> },
    virtualGroups: List<VirtualGroup> = emptyList(),
    channelVirtualGroupIds: (String) -> Flow<List<String>> = { flowOf(emptyList()) },
    onToggleChannelInVirtualGroup: (groupId: String, channelId: String, playlistId: String, isMember: Boolean) -> Unit = { _, _, _, _ -> },
    onCreateVirtualGroup: (name: String, channelId: String, playlistId: String) -> Unit = { _, _, _ -> },
    onViewportChanged: (Int) -> Unit = {},
    onBack: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    val rowHeight = rowHeight(state.settings)
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val initialFocus = remember { FocusRequester() }
    val programReturnFocus = remember { FocusRequester() }
    var initialFocusApplied by remember { mutableStateOf(false) }
    // Survives the trip to fullscreen and back, but is false on a fresh guide, whose focus
    // stays on All Channels even though the view model pre-selects the first channel.
    var channelRowFocused by rememberSaveable { mutableStateOf(false) }
    val rowFocusRequesters = remember(state.selectedGroup) { HashMap<String, FocusRequester>() }
    var assignFor by remember { mutableStateOf<Channel?>(null) }
    var actionsFor by remember { mutableStateOf<Channel?>(null) }
    var changeNumberFor by remember { mutableStateOf<Channel?>(null) }
    var virtualGroupsFor by remember { mutableStateOf<Channel?>(null) }
    val memberGroupIds by remember(virtualGroupsFor) {
        virtualGroupsFor?.let { channelVirtualGroupIds(it.id) } ?: flowOf(emptyList<String>())
    }.collectAsStateWithLifecycle(emptyList<String>())
    var searchOpen by remember { mutableStateOf(false) }
    var digitBuffer by remember { mutableStateOf("") }
    var digitJob by remember { mutableStateOf<Job?>(null) }
    val windowEnd = state.windowStart + state.hours * 3_600_000L
    val nowFraction = guideNowFraction(state.now, state.windowStart, windowEnd)
    var resumeTick by remember { mutableIntStateOf(0) }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex }
            .collect { index -> onViewportChanged(index) }
    }

    fun stepChannel(delta: Int) {
        if (state.rows.isEmpty()) return
        val current = state.rows.indexOfFirst { it.channel.id == state.focusedChannel?.id }.coerceAtLeast(0)
        val target = (current + delta).coerceIn(0, state.rows.lastIndex)
        onFocusChannel(state.rows[target].channel)
        scope.launch {
            listState.animateScrollToItem(target)
            withFrameNanos { }
            runCatching { rowFocusRequesters[state.rows[target].channel.id]?.requestFocus() }
        }
    }

    fun jumpToChannelNumber(digits: String) {
        val targetNum = digits.toIntOrNull() ?: return
        val targetIndex = findGuideRowIndexByNumber(state.rows, targetNum)
        if (targetIndex >= 0) {
            onFocusChannel(state.rows[targetIndex].channel)
            scope.launch {
                listState.animateScrollToItem(targetIndex)
                withFrameNanos { }
                runCatching { rowFocusRequesters[state.rows[targetIndex].channel.id]?.requestFocus() }
            }
        }
    }

    LaunchedEffect(state.loading, state.rows, state.focusedProgramId) {
        if (state.loading || initialFocusApplied) return@LaunchedEffect
        initialFocusApplied = true
        val focusedProgramId = state.focusedProgramId
        val rowIndex = focusedProgramId?.let { id ->
            state.rows.indexOfFirst { row -> row.programs.any { it.id == id } }
        } ?: -1
        // Back from fullscreen rebuilds this screen: return to the channel that was playing.
        // A channel with no guide data has no programme to focus, and the All Channels chip is
        // often scrolled out of the category row, so focus used to fall to Search (top left).
        val channelIndex = if (channelRowFocused) {
            guideReturnRowIndex(state.rows.map { it.channel.id }, state.focusedChannel?.id)
        } else {
            -1
        }
        val visible = listState.layoutInfo.visibleItemsInfo
        suspend fun bringIntoView(index: Int) {
            val fullyShown = visible.any { it.index == index } && visible.lastOrNull()?.index != index
            if (!fullyShown) listState.scrollToItem(index)
            withFrameNanos { }
        }
        fun focusChannelRow(): Boolean {
            val id = state.rows.getOrNull(channelIndex)?.channel?.id ?: return false
            val requester = rowFocusRequesters[id] ?: return false
            return runCatching { requester.requestFocus(); true }.getOrDefault(false)
        }
        if (rowIndex >= 0) {
            bringIntoView(rowIndex)
            runCatching { programReturnFocus.requestFocus() }
                .onFailure { if (!focusChannelRow()) runCatching { initialFocus.requestFocus() } }
        } else if (channelIndex >= 0) {
            bringIntoView(channelIndex)
            // Rows register their focus requesters as they compose; give them a frame if needed.
            if (!focusChannelRow()) {
                withFrameNanos { }
                if (!focusChannelRow()) runCatching { initialFocus.requestFocus() }
            }
        } else {
            withFrameNanos { }
            runCatching { initialFocus.requestFocus() }
        }
    }

    BackHandler(enabled = digitBuffer.isNotEmpty()) {
        digitJob?.cancel()
        digitBuffer = ""
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .background(colors.background)
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val code = event.nativeKeyEvent.keyCode
                    if (digitBuffer.isNotEmpty()) {
                        if (code == KeyEvent.KEYCODE_BACK) {
                            digitJob?.cancel()
                            digitBuffer = ""
                            return@onPreviewKeyEvent true
                        }
                        if (NumericChannelJumpPolicy.isCommitKey(code)) {
                            digitJob?.cancel()
                            jumpToChannelNumber(digitBuffer)
                            digitBuffer = ""
                            return@onPreviewKeyEvent true
                        }
                    }
                    when (code) {
                        KeyEvent.KEYCODE_CHANNEL_UP -> { stepChannel(-1); true }
                        KeyEvent.KEYCODE_CHANNEL_DOWN -> { stepChannel(1); true }
                        KeyEvent.KEYCODE_MENU -> {
                            if (actionsFor == null && assignFor == null && !searchOpen && state.selected == null && changeNumberFor == null && virtualGroupsFor == null) {
                                val target = state.focusedChannel ?: state.rows.firstOrNull()?.channel
                                if (target != null) {
                                    actionsFor = target
                                    true
                                } else false
                            } else false
                        }
                        else -> {
                            if (!searchOpen && actionsFor == null && assignFor == null && state.selected == null && changeNumberFor == null && virtualGroupsFor == null) {
                                val digit = digitFromKey(code)
                                if (digit != null) {
                                    val next = appendDigitBuffer(digitBuffer, digit)
                                    digitBuffer = next
                                    digitJob?.cancel()
                                    digitJob = scope.launch {
                                        delay(NumericChannelJumpPolicy.AUTO_COMMIT_DELAY_MS)
                                        jumpToChannelNumber(next)
                                        digitBuffer = ""
                                    }
                                    true
                                } else false
                            } else false
                        }
                    }
                },
        ) {
        NovaTopBar(clock24h = state.settings.clock24h)
        GuideToolbar(
            state = state,
            playerManager = playerManager,
            onGroup = onGroup,
            onShift = onShift,
            onShiftDay = onShiftDay,
            onNow = onNow,
            onRefresh = onRefresh,
            onSearch = { searchOpen = true },
            initialFocus = initialFocus,
            resumeTick = resumeTick,
        )
        TimeHeader(state.windowStart, state.hours, state.settings.clock24h)
        when {
            state.loading -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.guide_loading), color = colors.muted, fontSize = 14.sp)
            }
            state.rows.isEmpty() -> EmptyState(
                stringResource(R.string.guide_no_channels),
                stringResource(R.string.guide_no_channels_hint),
                Modifier.weight(1f),
            )
            else -> Box(Modifier.weight(1f)) {
                TvLazyColumn(Modifier.fillMaxSize(), state = listState) {
                    itemsIndexed(state.rows, key = { _, row -> row.channel.id }, contentType = { _, _ -> "guide-row" }) { _, row ->
                        val rowRequester = remember { FocusRequester() }
                        DisposableEffect(row.channel.id, rowRequester) {
                            rowFocusRequesters[row.channel.id] = rowRequester
                            onDispose {
                                if (rowFocusRequesters[row.channel.id] === rowRequester) {
                                    rowFocusRequesters.remove(row.channel.id)
                                }
                            }
                        }
                        GuideRowView(
                            row = row,
                            windowStart = state.windowStart,
                            hours = state.hours,
                            now = state.now,
                            rowHeight = rowHeight,
                            grid = state.settings.epgGridLines,
                            clock24h = state.settings.clock24h,
                            channelFocusRequester = rowRequester,
                            returnFocusProgramId = state.focusedProgramId,
                            programReturnFocus = programReturnFocus,
                            onFocused = {
                                channelRowFocused = true
                                onFocusChannel(row.channel)
                            },
                            onProgramFocused = { program -> onFocusProgram(row.channel, program) },
                            onProgram = { onSelect(row.channel, it) },
                            onWatch = { onWatchLive(row.channel) },
                            onAssign = { actionsFor = row.channel },
                        )
                    }
                }
                nowFraction?.let { GuideNowLine(it) }
            }
        }
    }
        if (digitBuffer.isNotEmpty()) {
            val candidateName = digitBuffer.toIntOrNull()?.let { targetNum ->
                val idx = findGuideRowIndexByNumber(state.rows, targetNum)
                if (idx >= 0) state.rows[idx].channel.name else null
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 90.dp, end = 40.dp),
                contentAlignment = Alignment.TopEnd,
            ) {
                GlassPanel(
                    modifier = Modifier.padding(16.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = NumericChannelJumpPolicy.formatPreviewLabel(digitBuffer, candidateName),
                            color = if (candidateName != null) colors.accentText else colors.onBackground,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }

    state.selected?.let { program ->
        val channel = state.selectedChannel
        ProgramInfoDialog(
            program = program,
            channel = channel,
            now = state.now,
            clock24h = state.settings.clock24h,
            debug = state.settings.debugEpgTimes,
            recordingScheduled = program.id in state.activeRecordingProgramIds,
            seriesRecordingScheduled = channel?.let {
                SeriesRecordingPolicy.ruleKey(it.id, program.title) in state.activeSeriesRuleKeys
            } == true,
            onWatch = { channel?.let(onWatchLive) },
            onCatchup = { if (channel != null) onCatchup(channel, program) },
            onRecord = onRecord,
            onRecordSeries = onRecordSeries,
            onRemind = { if (channel != null) onRemind(channel, program) },
            onFavorite = onFavorite,
            onAssign = { if (channel != null) { onDismiss(); assignFor = channel } },
            onDismiss = onDismiss,
        )
    }

    actionsFor?.let { channel ->
        ChannelActionsDialog(
            channel = channel,
            onWatch = {
                actionsFor = null
                onWatchLive(channel)
            },
            onFavorite = {
                onToggleFavoriteChannel(channel.id)
                actionsFor = null
            },
            onGuide = {
                actionsFor = null
            },
            onHide = {
                onHideChannel(channel.id)
                actionsFor = null
            },
            onChangeNumber = {
                changeNumberFor = channel
                actionsFor = null
            },
            onVirtualGroups = {
                virtualGroupsFor = channel
                actionsFor = null
            },
            onAssign = {
                actionsFor = null
                assignFor = channel
            },
            onDismiss = { actionsFor = null },
        )
    }

    changeNumberFor?.let { ch ->
        ChangeChannelNumberDialog(
            channel = ch,
            onSave = { num -> onSetChannelNumber(ch.id, num) },
            onDismiss = { changeNumberFor = null },
        )
    }

    virtualGroupsFor?.let { ch ->
        ChannelVirtualGroupsDialog(
            channel = ch,
            groups = virtualGroups,
            memberGroupIds = memberGroupIds.toSet(),
            onToggle = { groupId, isMember -> onToggleChannelInVirtualGroup(groupId, ch.id, ch.playlistId, isMember) },
            onCreateGroup = { name -> onCreateVirtualGroup(name, ch.id, ch.playlistId) },
            onDismiss = { virtualGroupsFor = null },
        )
    }

    assignFor?.let { channel ->
        AssignEpgDialog(
            channel = channel,
            onSearch = onSearchEpg,
            onPick = { xmltvId -> onAssignEpg(channel.id, xmltvId); assignFor = null },
            onDismiss = { assignFor = null },
        )
    }

    if (searchOpen) {
        GuideSearchDialog(
            onSearch = onSearchPrograms,
            onPick = { result -> searchOpen = false; onProgramResult(result) },
            onDismiss = { searchOpen = false },
        )
    }
}

@Composable
private fun GuideToolbar(
    state: GuideUiState,
    playerManager: PlayerManager,
    onGroup: (String) -> Unit,
    onShift: (Int) -> Unit,
    onShiftDay: (Int) -> Unit,
    onNow: () -> Unit,
    onRefresh: () -> Unit,
    onSearch: () -> Unit,
    initialFocus: FocusRequester,
    resumeTick: Int = 0,
) {
    val colors = LocalNovaPalette.current
    // Two rows: the time/actions row never scrolls, and the category row starts at All Channels,
    // so focusing All Channels on entry no longer pushes the first action off the left edge.
    Row(Modifier.fillMaxWidth().height(118.dp).padding(horizontal = 16.dp, vertical = 6.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth().height(40.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                GuideFilterChip(stringResource(R.string.guide_search), false, onClick = onSearch)
                GuideFilterChip(stringResource(R.string.guide_previous_day), false) { onShiftDay(-1) }
                GuideFilterChip(stringResource(R.string.guide_earlier), false) { onShift(-1) }
                GuideFilterChip(stringResource(R.string.guide_now), false, onClick = onNow)
                GuideFilterChip(stringResource(R.string.guide_later), false) { onShift(1) }
                GuideFilterChip(stringResource(R.string.guide_next_day), false) { onShiftDay(1) }
                GuideFilterChip(stringResource(R.string.epg_refresh_now), false, onClick = onRefresh)
            }
            TvLazyRow(Modifier.fillMaxWidth().height(40.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                item {
                    GuideFilterChip(
                        stringResource(R.string.group_all_channels),
                        state.selectedGroup == GUIDE_GROUP_ALL,
                        Modifier.focusRequester(initialFocus),
                    ) { onGroup(GUIDE_GROUP_ALL) }
                }
                item { GuideFilterChip(stringResource(R.string.group_favorites), state.selectedGroup == GUIDE_GROUP_FAVORITES) { onGroup(GUIDE_GROUP_FAVORITES) } }
                items(state.groups, key = { it }) { group ->
                    val displayName = if (group.startsWith("v:")) {
                        val vgId = group.removePrefix("v:")
                        state.virtualGroups.find { it.id == vgId }?.name ?: group
                    } else {
                        CategoryNames.display(group, state.settings.normalizeCategoryNames)
                    }
                    GuideFilterChip(displayName, state.selectedGroup == group) { onGroup(group) }
                }
            }
            val total = state.rows.size
            // The matched count can arrive before the rows ("684 of 0 channels"); never exceed the total.
            val matched = state.matchedChannels.coerceAtMost(total)
            val percent = if (total == 0) {
                0
            } else {
                (matched * 100f / total).roundToInt()
            }
            val refreshed = if (state.lastEpgAtMs > 0) formatDateTime(state.lastEpgAtMs) else stringResource(R.string.guide_never_refreshed)
            val health = if (state.loading) {
                stringResource(R.string.guide_loading)
            } else {
                stringResource(R.string.guide_health, matched, total, percent, refreshed)
            }
            Text(
                health +
                    state.refreshMessage.takeIf { it.isNotBlank() }?.let { "  ·  $it" }.orEmpty(),
                color = if (state.refreshing) colors.accentText else colors.muted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (state.settings.preview) {
            Spacer(Modifier.width(10.dp))
            GuidePreview(
                channel = state.focusedChannel ?: state.rows.firstOrNull()?.channel,
                playerManager = playerManager,
                autoPlay = state.settings.autoplayPreview,
                resumeTick = resumeTick,
                modifier = Modifier.width(210.dp).fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun GuideFilterChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    Box(
        modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) colors.accentDim else colors.surface2)
            .glowBorderOnFocus(radius = 7.dp)
            .dpadClickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = colors.onBackground, fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
private fun TimeHeader(start: Long, hours: Int, clock24h: Boolean) {
    val colors = LocalNovaPalette.current
    Row(Modifier.fillMaxWidth().height(34.dp).padding(bottom = 5.dp)) {
        Text(
            formatDay(start),
            color = colors.onBackground,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.width(ChannelColumnWidth).padding(start = 16.dp, top = 4.dp),
        )
        Row(Modifier.weight(1f).fillMaxHeight()) {
            var time = start
            repeat(hours * 2) {
                Text(
                    TimeFmt.clock(time, clock24h),
                    color = colors.muted,
                    fontSize = 11.sp,
                    modifier = Modifier.weight(1f).padding(start = 3.dp, top = 4.dp),
                )
                time += 30 * 60_000L
            }
        }
    }
}

@Composable
private fun GuideNowLine(fraction: Float) {
    val colors = LocalNovaPalette.current
    Row(Modifier.fillMaxSize()) {
        Spacer(Modifier.width(ChannelColumnWidth))
        Box(Modifier.weight(1f).fillMaxHeight()) {
            Box(Modifier.fillMaxWidth(fraction).fillMaxHeight()) {
                Box(Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(2.dp).background(colors.live))
            }
        }
    }
}

@Composable
private fun GuideRowView(
    row: GuideRow,
    windowStart: Long,
    hours: Int,
    now: Long,
    rowHeight: Dp,
    grid: Boolean,
    clock24h: Boolean,
    channelFocusRequester: FocusRequester?,
    returnFocusProgramId: String?,
    programReturnFocus: FocusRequester,
    onFocused: () -> Unit,
    onProgramFocused: (Program) -> Unit,
    onProgram: (Program) -> Unit,
    onWatch: () -> Unit,
    onAssign: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    Row(Modifier.fillMaxWidth().height(rowHeight).padding(vertical = 2.dp)) {
        Row(
            Modifier
                .width(ChannelColumnWidth)
                .fillMaxHeight()
                .padding(end = 8.dp)
                .then(channelFocusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
                .onFocusChanged { if (it.isFocused) onFocused() }
                .glowBorderOnFocus(radius = 0.dp)
                .dpadClickable(onLongPress = onAssign, onClick = onWatch)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LogoTile(row.channel.name, row.channel.logoUrl, row.channel.logoText, row.channel.logoColor, 36.dp)
            Spacer(Modifier.width(8.dp))
            Column {
                Text(row.channel.name, color = colors.onBackground, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(row.channel.number.toString(), color = colors.muted, fontSize = 11.sp)
            }
        }
        Box(Modifier.weight(1f).fillMaxHeight()) {
            if (grid) {
                Row(Modifier.fillMaxSize()) {
                    repeat(hours * 2) { index ->
                        Box(Modifier.weight(1f).fillMaxHeight().background(if (index % 2 == 0) Color.Transparent else colors.surface.copy(0.35f)))
                    }
                }
            }
            if (row.programs.isEmpty()) {
                NoInformationCell(
                    modifier = Modifier.fillMaxSize(),
                    nowFraction = guideNowFraction(now, windowStart, windowStart + hours * 3_600_000L),
                    onFocused = onFocused,
                    onWatch = onWatch,
                    onAssign = onAssign,
                )
            } else {
                ProgramTimeline(
                    programs = row.programs,
                    windowStart = windowStart,
                    windowEnd = windowStart + hours * 3_600_000L,
                    modifier = Modifier.fillMaxSize(),
                ) { program ->
                    ProgramCell(
                        program = program,
                        now = now,
                        clock24h = clock24h,
                        catchup = isCatchupAvailable(row.channel, program, now),
                        modifier = Modifier
                            .fillMaxHeight()
                            .padding(end = 3.dp)
                            .then(
                                if (program.id == returnFocusProgramId) {
                                    Modifier.focusRequester(programReturnFocus)
                                } else {
                                    Modifier
                                },
                            ),
                        onFocused = { onProgramFocused(program) },
                        onClick = { onProgram(program) },
                    )
                }
            }
        }
    }
}

@Composable
private fun NoInformationCell(
    modifier: Modifier,
    nowFraction: Float?,
    onFocused: () -> Unit,
    onWatch: () -> Unit,
    onAssign: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    var focused by remember { mutableStateOf(false) }
    // One cell, one message. The assign hint shows only on the focused row and sits under the
    // message, so it no longer reads as a second programme on the other side of the now line.
    Column(
        modifier
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .glowBorderOnFocus(radius = 0.dp)
            .background(colors.surface2.copy(alpha = 0.7f))
            .dpadClickable(onLongPress = onAssign, onClick = onWatch),
        verticalArrangement = Arrangement.Center,
    ) {
        // The text starts just right of the red now line instead of under it (unless the line is
        // so far right that the text would not fit).
        val start = nowFraction?.takeIf { it < 0.7f }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (start != null && start > 0f) Spacer(Modifier.fillMaxWidth(start))
            Column(Modifier.padding(horizontal = 12.dp)) {
                Text(stringResource(R.string.guide_no_information), color = colors.muted, fontSize = 12.sp, maxLines = 1)
                if (focused) {
                    Text(stringResource(R.string.guide_hold_assign), color = colors.accentText, fontSize = 10.sp, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun ProgramTimeline(
    programs: List<Program>,
    windowStart: Long,
    windowEnd: Long,
    modifier: Modifier = Modifier,
    content: @Composable (Program) -> Unit,
) {
    Layout(modifier = modifier, content = { programs.forEach { content(it) } }) { measurables, constraints ->
        val duration = (windowEnd - windowStart).coerceAtLeast(1L)
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val placements = measurables.mapIndexed { index, measurable ->
            val program = programs[index]
            val clippedStart = program.startMs.coerceIn(windowStart, windowEnd)
            val clippedEnd = program.endMs.coerceIn(windowStart, windowEnd)
            val x = (((clippedStart - windowStart).toDouble() / duration) * width).roundToInt()
            val right = (((clippedEnd - windowStart).toDouble() / duration) * width).roundToInt()
            x to measurable.measure(androidx.compose.ui.unit.Constraints.fixed((right - x).coerceAtLeast(1), height))
        }
        layout(width, height) { placements.forEach { (x, placeable) -> placeable.placeRelative(x, 0) } }
    }
}

@Composable
private fun GuidePreview(
    channel: Channel?,
    playerManager: PlayerManager,
    autoPlay: Boolean,
    resumeTick: Int = 0,
    modifier: Modifier = Modifier,
) {
    val previewAlive by playerManager.previewAlive.collectAsStateWithLifecycle()
    val previewDescription = stringResource(R.string.cd_preview)
    var preview by remember { mutableStateOf(playerManager.currentPreviewPlayer()) }
    LaunchedEffect(channel?.id, channel?.streamUrl, autoPlay, resumeTick) {
        if (channel == null) {
            playerManager.releasePreview()
            preview = null
        } else {
            if (playerManager.currentPreviewPlayer() == null) {
                delay(350)
            }
            preview = playerManager.previewPlayer(
                channel.streamUrl,
                headersFor(channel.userAgent, channel.referrer),
                autoPlay = autoPlay,
                playlistId = channel.playlistId,
                channelId = channel.id,
                label = channel.name,
            )
        }
    }
    DisposableEffect(Unit) { onDispose { playerManager.releasePreview() } }
    Box(modifier.clip(RoundedCornerShape(8.dp)).background(Color.Black)) {
        AndroidView(
            factory = { context ->
                PlayerView(context).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    player = if (previewAlive) (playerManager.currentPreviewPlayer() ?: preview) else null
                    contentDescription = previewDescription
                }
            },
            update = {
                val targetPlayer = if (previewAlive) (playerManager.currentPreviewPlayer() ?: preview) else null
                if (it.player !== targetPlayer) it.player = targetPlayer
                it.contentDescription = previewDescription
            },
            onRelease = { it.player = null },
            modifier = Modifier.fillMaxSize(),
        )
        if (!autoPlay) {
            // Without autoplay the box stays black; say which channel it would show and why not.
            Column(
                Modifier.align(Alignment.Center).padding(horizontal = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                channel?.let {
                    Text(it.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(stringResource(R.string.guide_preview_paused), color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp, maxLines = 2)
            }
        }
    }
}

@Composable
private fun ProgramCell(
    program: Program,
    now: Long,
    clock24h: Boolean,
    catchup: Boolean,
    modifier: Modifier,
    onFocused: () -> Unit,
    onClick: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    val past = program.isPast(now)
    val categoryColor = GuideCategoryPolicy.colorFor(program)
    Box(
        modifier
            .onFocusChanged { if (it.isFocused) onFocused() }
            .scaleOnFocus(1.02f)
            .glowBorderOnFocus(radius = 0.dp)
            .background(if (program.isNow(now)) colors.accentDim else colors.surface2)
            .alpha(if (past && !catchup) 0.55f else 1f)
            .dpadClickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Column(Modifier.padding(start = if (categoryColor != null) 6.dp else 0.dp)) {
            Text(program.title, color = colors.onBackground, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
            Text(TimeFmt.range(program.startMs, program.endMs, clock24h), color = colors.muted, fontSize = 11.sp, maxLines = 1)
        }
        categoryColor?.let { color ->
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .width(3.dp)
                    .padding(vertical = 2.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(color),
            )
        }
        if (program.isNow(now)) {
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(program.progress(now)).height(2.dp).background(colors.accent))
        }
        if (catchup) {
            Text(stringResource(R.string.catchup_badge), color = colors.accentText, fontSize = 9.sp, modifier = Modifier.align(Alignment.TopEnd))
        }
    }
}

@Composable
private fun ProgramInfoDialog(
    program: Program,
    channel: Channel?,
    now: Long,
    clock24h: Boolean,
    debug: Boolean,
    recordingScheduled: Boolean,
    seriesRecordingScheduled: Boolean,
    onWatch: () -> Unit,
    onCatchup: () -> Unit,
    onRecord: () -> Unit,
    onRecordSeries: () -> Unit,
    onRemind: () -> Unit,
    onFavorite: () -> Unit,
    onAssign: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    val watchFocus = remember { FocusRequester() }
    val catchupFocus = remember { FocusRequester() }
    val catchupAvailable = channel?.let { isCatchupAvailable(it, program, now) } == true
    val expiresAt = channel?.let { catchupExpiresAt(it, program) }
    val isPastProgram = program.endMs <= now
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching {
                if (isPastProgram && catchupAvailable) {
                    catchupFocus.requestFocus()
                } else {
                    watchFocus.requestFocus()
                }
            }
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
            GlassPanel(Modifier.width(760.dp).height(430.dp)) {
                Column(Modifier.padding(24.dp)) {
                    Text(program.title, color = colors.onBackground, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${channel?.name.orEmpty()}  ·  ${TimeFmt.range(program.startMs, program.endMs, clock24h)}",
                        color = colors.muted,
                        fontSize = 13.sp,
                    )
                    val categoryLabel = program.categories
                        .ifEmpty { program.category.takeIf(String::isNotBlank)?.let(::listOf).orEmpty() }
                        .distinct()
                        .joinToString(" · ")
                    if (categoryLabel.isNotBlank()) {
                        Text(categoryLabel, color = colors.accentText, fontSize = 11.sp, modifier = Modifier.padding(top = 5.dp))
                    }
                    val metadata = listOf(program.episode, program.subTitle, program.rating).filter(String::isNotBlank)
                    if (metadata.isNotEmpty()) {
                        Text(metadata.joinToString("  ·  "), color = colors.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                    if (catchupAvailable && expiresAt != null && expiresAt != Long.MAX_VALUE) {
                        Text(stringResource(R.string.guide_catchup_until, formatDateTime(expiresAt)), color = colors.accentText, fontSize = 11.sp)
                    }
                    if (debug) {
                        Text(
                            stringResource(R.string.guide_debug_raw_times, program.startMs, program.endMs),
                            color = colors.muted,
                            fontSize = 11.sp,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        program.description.ifBlank { stringResource(R.string.guide_no_description) },
                        color = colors.onBackground,
                        fontSize = 14.sp,
                        modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FocusButton(stringResource(R.string.watch_live), onWatch, Modifier.focusRequester(watchFocus))
                        if (catchupAvailable) {
                            FocusButton(
                                label = stringResource(R.string.play_catchup),
                                onClick = onCatchup,
                                modifier = Modifier.focusRequester(catchupFocus),
                            )
                        }
                        if (recordingScheduled) {
                            Text(
                                stringResource(R.string.guide_recording_scheduled),
                                color = colors.accentText,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            )
                        } else if (program.endMs > now) {
                            FocusButton(stringResource(R.string.action_record), onRecord)
                        }
                        if (seriesRecordingScheduled) {
                            Text(
                                stringResource(R.string.guide_series_recording_scheduled),
                                color = colors.accentText,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            )
                        } else if (program.endMs > now) {
                            FocusButton(stringResource(R.string.action_record_series), onRecordSeries)
                        }
                        if (program.startMs > now) FocusButton(stringResource(R.string.remind), onRemind)
                        FocusButton(
                            stringResource(if (channel?.favorite == true) R.string.action_favorite_remove else R.string.action_favorite_add),
                            onFavorite,
                        )
                        FocusButton(stringResource(R.string.action_assign_epg), onAssign)
                        FocusButton(stringResource(R.string.action_cancel), onDismiss)
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideSearchDialog(
    onSearch: (String, (List<Program>) -> Unit) -> Unit,
    onPick: (Program) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<Program>()) }
    val fieldFocus = remember { FocusRequester() }
    LaunchedEffect(query) {
        delay(250)
        onSearch(query) { results = it }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        LaunchedEffect(Unit) { withFrameNanos { }; runCatching { fieldFocus.requestFocus() } }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
            GlassPanel(Modifier.width(620.dp).height(440.dp)) {
                Column(Modifier.padding(20.dp)) {
                    Text(stringResource(R.string.guide_search_title), color = colors.onBackground, fontSize = 19.sp)
                    Spacer(Modifier.height(8.dp))
                    TvTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = colors.onBackground, fontSize = 15.sp),
                        cursorBrush = SolidColor(colors.accent),
                        modifier = Modifier.fillMaxWidth().focusRequester(fieldFocus).background(colors.surface2, RoundedCornerShape(7.dp)).padding(12.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                    if (query.isNotBlank() && results.isEmpty()) {
                        Text(stringResource(R.string.guide_search_empty), color = colors.muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    } else {
                        TvLazyColumn(Modifier.weight(1f)) {
                            itemsIndexed(
                                results,
                                key = { index, program ->
                                    "${program.id}\u0000${program.channelId}\u0000${program.startMs}\u0000$index"
                                },
                                contentType = { _, _ -> "program-result" },
                            ) { _, program ->
                                FocusButton(
                                    "${program.title}  ·  ${formatDateTime(program.startMs)}",
                                    { onPick(program) },
                                    Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                )
                            }
                        }
                    }
                    FocusButton(stringResource(R.string.action_cancel), onDismiss)
                }
            }
        }
    }
}

private fun formatDay(epochMs: Long): String = SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date(epochMs))

private fun formatDateTime(epochMs: Long): String = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(epochMs))

