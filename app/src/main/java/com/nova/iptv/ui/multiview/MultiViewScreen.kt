@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package com.nova.iptv.ui.multiview

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import com.nova.iptv.ui.components.TvTextField
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.activity.compose.BackHandler
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.cachedIn
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.media3.common.Player
import androidx.tv.material3.Text
import androidx.tv.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import com.nova.iptv.R
import com.nova.iptv.core.perf.ConnectionLease
import com.nova.iptv.core.perf.ConnectionSource
import com.nova.iptv.core.perf.LeaseAcquireResult
import com.nova.iptv.core.perf.MultiViewPlaybackPolicy
import com.nova.iptv.core.perf.ProviderConnectionCoordinator
import com.nova.iptv.core.perf.ProviderConnectionPolicy
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.data.player.PlayerManager
import com.nova.iptv.data.player.headersFor
import com.nova.iptv.data.playlist.PlaylistRepository
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.PlaylistType
import com.nova.iptv.nav.PlayTarget
import com.nova.iptv.nav.TvLazyColumn
import com.nova.iptv.nav.dpadClickable
import com.nova.iptv.nav.glowBorderOnFocus
import com.nova.iptv.ui.components.FocusButton
import com.nova.iptv.ui.components.NovaTopBar
import com.nova.iptv.ui.theme.LocalNovaPalette
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.delay
import javax.inject.Inject

private enum class TilePlaybackState { EMPTY, LOADING, READY, ERROR }

@Composable
private fun MultiViewLayoutIcon(
    tileCount: Int,
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalNovaPalette.current
    var focused by remember { mutableStateOf(false) }
    val cellColor = if (selected || focused) colors.accent else colors.muted
    Box(
        modifier
            // Wide enough for "Four-channel view" on one line under the icon.
            .width(112.dp)
            .height(54.dp)
            .semantics {
                contentDescription = label
                role = Role.RadioButton
                this.selected = selected
            }
            .clip(RoundedCornerShape(8.dp))
            .background(if (focused) colors.surface2 else androidx.compose.ui.graphics.Color.Transparent)
            .glowBorderOnFocus(radius = 0.dp)
            .onFocusChanged { focused = it.isFocused }
            .dpadClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (tileCount == 2) {
            Row(
                Modifier.width(38.dp).height(23.dp).align(Alignment.TopCenter).padding(top = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                repeat(2) {
                    Box(Modifier.weight(1f).fillMaxSize().background(cellColor, RoundedCornerShape(2.dp)))
                }
            }
        } else {
            Column(
                Modifier.width(38.dp).height(25.dp).align(Alignment.TopCenter).padding(top = 3.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                repeat(2) {
                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        repeat(2) {
                            Box(Modifier.weight(1f).fillMaxSize().background(cellColor, RoundedCornerShape(2.dp)))
                        }
                    }
                }
            }
        }
        if (selected) {
            Box(Modifier.align(Alignment.Center).width(26.dp).height(2.dp).background(colors.accent, RoundedCornerShape(1.dp)))
        }
        if (focused) {
            Text(label, color = colors.onBackground, fontSize = 10.sp, maxLines = 1, softWrap = false, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp))
        }
    }
}

@Composable
private fun MultiViewTilePlayer(
    player: androidx.media3.exoplayer.ExoPlayer?,
    modifier: Modifier = Modifier,
    onDecoderFailure: () -> Unit = {},
    onPlaybackState: (TilePlaybackState) -> Unit = {},
) {
    val colors = LocalNovaPalette.current
    var state by remember(player) {
        mutableStateOf(if (player == null) TilePlaybackState.EMPTY else TilePlaybackState.LOADING)
    }
    DisposableEffect(player) {
        if (player == null) return@DisposableEffect onDispose { }
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                state = when (playbackState) {
                    Player.STATE_READY -> TilePlaybackState.READY
                    Player.STATE_BUFFERING -> TilePlaybackState.LOADING
                    else -> state
                }
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                state = TilePlaybackState.ERROR
                if (
                    error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                    error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FAILED
                ) {
                    onDecoderFailure()
                }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    LaunchedEffect(player, state) {
        onPlaybackState(state)
    }

    Box(modifier.background(colors.surface)) {
        if (player != null) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        this.player = player
                    }
                },
                update = {
                    it.player = player
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
        val status = when (state) {
            TilePlaybackState.EMPTY -> stringResource(R.string.multiview_empty_tile)
            TilePlaybackState.LOADING -> stringResource(R.string.multiview_loading)
            TilePlaybackState.ERROR -> stringResource(R.string.multiview_stream_error)
            TilePlaybackState.READY -> null
        }
        if (status != null) {
            Text(
                text = status,
                color = if (state == TilePlaybackState.ERROR) colors.danger else colors.muted,
                fontSize = 13.sp,
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }
}

@Composable
private fun MultiViewTile(
    channel: Channel?,
    player: androidx.media3.exoplayer.ExoPlayer?,
    onClick: () -> Unit,
    onDecoderFailure: () -> Unit,
    onPlaybackState: (TilePlaybackState) -> Unit,
    lowerQualityFeed: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = LocalNovaPalette.current
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier
            .padding(6.dp)
            .clip(RoundedCornerShape(0.dp))
            .glowBorderOnFocus(radius = 0.dp)
            .onFocusChanged {
                focused = it.isFocused
                player?.volume = if (it.isFocused) 1f else 0f
            }
            .dpadClickable(onLongPress = {}, onClick = onClick),
    ) {
        MultiViewTilePlayer(
            player = player.takeIf { channel != null },
            modifier = Modifier.fillMaxSize(),
            onDecoderFailure = onDecoderFailure,
            onPlaybackState = onPlaybackState,
        )
        Text(
            channel?.name.orEmpty(),
            color = colors.onBackground,
            fontSize = 12.sp,
            modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
        )
        if (lowerQualityFeed) {
            Text(
                stringResource(R.string.multiview_optimized_feed),
                color = colors.accentText,
                fontSize = 10.sp,
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
                    .background(colors.background.copy(alpha = 0.78f), RoundedCornerShape(5.dp))
                    .padding(horizontal = 7.dp, vertical = 4.dp),
            )
        }
        if (focused) {
            Text(
                stringResource(R.string.multiview_audio_active),
                color = colors.accentText,
                fontSize = 10.sp,
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
                    .background(colors.background.copy(alpha = 0.78f), RoundedCornerShape(5.dp))
                    .padding(horizontal = 7.dp, vertical = 4.dp),
            )
        }
    }
}


@Composable
fun MultiViewRoute(
    onFullscreen: (PlayTarget) -> Unit,
    onBack: () -> Unit,
    vm: MultiViewViewModel = hiltViewModel(),
) {
    val pickerChannels = vm.allChannels.collectAsLazyPagingItems()
    val pickerQuery by vm.pickerQueryState.collectAsStateWithLifecycle()
    val pickerGroup by vm.pickerGroupState.collectAsStateWithLifecycle()
    val pickerGroups by vm.channelGroups.collectAsStateWithLifecycle()
    val channels by vm.tileChannels.collectAsStateWithLifecycle()
    val layout by vm.layout.collectAsStateWithLifecycle()
    val providerReportedLimit by vm.providerReportedLimit.collectAsStateWithLifecycle()
    val providerEnforcedLimit by vm.providerEnforcedLimit.collectAsStateWithLifecycle()
    val settings by vm.clock24h.collectAsStateWithLifecycle()
    val colors = LocalNovaPalette.current
    var pickerFor by remember { mutableIntStateOf(-1) }
    var actionsFor by remember { mutableIntStateOf(-1) }
    var players by remember { mutableStateOf<List<androidx.media3.exoplayer.ExoPlayer?>>(emptyList()) }
    var boundChannelIds by remember { mutableStateOf(List(4) { "" }) }
    var performanceFallback by remember { mutableStateOf(false) }
    var showLimitWarning by remember { mutableStateOf(false) }
    var warningFocused by remember { mutableStateOf(false) }
    var tilePlaybackStates by remember {
        mutableStateOf(List(4) { TilePlaybackState.EMPTY })
    }
    var lowerQualityFeeds by remember { mutableStateOf(List(4) { false }) }
    val scope = rememberCoroutineScope()

    val maxActiveTiles = ProviderConnectionPolicy.activeTilesFor(layout, providerEnforcedLimit)
    val visibleChannels = channels.take(layout).mapIndexed { index, channel ->
        channel.takeIf { index < maxActiveTiles }
    }
    val occupancyKey = visibleChannels.joinToString(separator = "") { if (it == null) "0" else "1" }
    DisposableEffect(layout, occupancyKey) {
        val activeCount = visibleChannels.count { it != null }
        val created = if (activeCount > 0) {
            vm.playerManager.createMultiView(activeCount)
        } else {
            vm.playerManager.releaseMultiView()
            emptyList()
        }
        var playerIndex = 0
        val assignedPlayers = visibleChannels.map { ch ->
            if (ch == null) null else created.getOrNull(playerIndex++)
        }
        assignedPlayers.forEach { it?.volume = 0f }
        players = assignedPlayers
        boundChannelIds = List(4) { "" }
        lowerQualityFeeds = List(4) { false }
        tilePlaybackStates = List(4) { index ->
            if (visibleChannels.getOrNull(index) == null) TilePlaybackState.EMPTY
            else TilePlaybackState.LOADING
        }
        onDispose {
            players = emptyList()
            boundChannelIds = List(4) { "" }
            vm.playerManager.releaseMultiView()
            vm.releaseAllTileLeasesDetached()
        }
    }

    LaunchedEffect(players, visibleChannels.map { it?.id.orEmpty() }) {
        val updated = boundChannelIds.toMutableList()
        var started = 0
        visibleChannels.forEachIndexed { index, channel ->
            val player = players.getOrNull(index)
            if (channel != null && player != null && updated[index] != channel.id) {
                // Avoid opening four network connections and hardware codecs
                // on the same frame, which overwhelms smaller TV chipsets.
                if (started > 0) delay(if (layout == 4) 350L else 150L)
                // Fail closed on Stalker resolution: the raw CMD is not a network URL. PlayerViewModel
                // already does this; MultiView used to fall back to the CMD and burn a decoder.
                val playbackChannel = try {
                    vm.resolvePlaybackChannel(channel)
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
                if (playbackChannel == null) {
                    vm.invalidateStalkerCaches(channel)
                    val err = tilePlaybackStates.toMutableList()
                    if (index in err.indices) {
                        err[index] = TilePlaybackState.ERROR
                        tilePlaybackStates = err
                    }
                    updated[index] = channel.id
                    boundChannelIds = updated.toList()
                    vm.releaseTileLease(index)
                    started++
                    return@forEachIndexed
                }
                val leaseResult = vm.acquireTileLease(index, playbackChannel)
                if (leaseResult is LeaseAcquireResult.Denied) {
                    val err = tilePlaybackStates.toMutableList()
                    if (index in err.indices) {
                        err[index] = TilePlaybackState.ERROR
                        tilePlaybackStates = err
                    }
                    updated[index] = channel.id
                    boundChannelIds = updated.toList()
                    started++
                    return@forEachIndexed
                }
                val qualityFlags = lowerQualityFeeds.toMutableList()
                qualityFlags[index] = playbackChannel.id != channel.id
                lowerQualityFeeds = qualityFlags
                runCatching {
                    vm.playerManager.playMultiView(
                        player = player,
                        url = playbackChannel.streamUrl,
                        title = playbackChannel.name,
                        headers = headersFor(playbackChannel.userAgent, playbackChannel.referrer),
                    )
                }.onSuccess {
                    updated[index] = channel.id
                    boundChannelIds = updated.toList()
                }.onFailure {
                    // Bind the id so LaunchedEffect does not spin retries every frame.
                    updated[index] = channel.id
                    boundChannelIds = updated.toList()
                    val err = tilePlaybackStates.toMutableList()
                    if (index in err.indices) {
                        err[index] = TilePlaybackState.ERROR
                        tilePlaybackStates = err
                    }
                    scope.launch { vm.releaseTileLease(index) }
                }
                started++
            }
        }
        boundChannelIds = updated
    }

    LaunchedEffect(layout, visibleChannels.map { it?.id.orEmpty() }, tilePlaybackStates) {
        val activeIndices = visibleChannels.indices.filter { visibleChannels[it] != null }
        val loadingCount = activeIndices.count { tilePlaybackStates.getOrNull(it) == TilePlaybackState.LOADING }
        if (layout == 4 && MultiViewPlaybackPolicy.shouldFallbackToTwo(activeIndices.size, loadingCount)) {
            // Normal startup buffering settles well before this. If most tiles
            // remain stuck, the network/decoder cannot sustain four streams.
            delay(15_000L)
            val stillLoading = activeIndices.count {
                tilePlaybackStates.getOrNull(it) == TilePlaybackState.LOADING
            }
            if (layout == 4 && MultiViewPlaybackPolicy.shouldFallbackToTwo(activeIndices.size, stillLoading)) {
                performanceFallback = true
                vm.setLayout(2)
            }
        }
    }

    Column(Modifier.fillMaxSize().background(colors.background)) {
        NovaTopBar(settings.clock24h) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                providerReportedLimit?.takeIf { it < maxActiveTiles }?.let { limit ->
                    // Same focus treatment as the layout toggles beside it: on a TV, an icon button
                    // without a focus ring is an icon button the viewer cannot find. The full notice
                    // belongs in the dialog; the icon's description names it briefly.
                    val limitIconDescription = stringResource(R.string.multiview_provider_limit_icon)
                    Box(
                        Modifier
                            .padding(end = 12.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (warningFocused) colors.surface2 else androidx.compose.ui.graphics.Color.Transparent)
                            .glowBorderOnFocus(radius = 8.dp)
                            .onFocusChanged { warningFocused = it.isFocused }
                            .semantics {
                                contentDescription = limitIconDescription
                                role = Role.Button
                            }
                            .dpadClickable { showLimitWarning = true }
                            .padding(10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.Warning,
                            contentDescription = null,
                            tint = if (warningFocused) colors.accent else colors.muted,
                        )
                    }
                }
                MultiViewLayoutIcon(
                    tileCount = 2,
                    selected = layout == 2,
                    label = stringResource(R.string.multiview_two_view),
                    onClick = { vm.setLayout(2) },
                    modifier = Modifier.padding(end = 8.dp),
                )
                MultiViewLayoutIcon(
                    tileCount = 4,
                    selected = layout == 4,
                    label = stringResource(R.string.multiview_four_view),
                    onClick = {
                        performanceFallback = false
                        vm.setLayout(4)
                    },
                )
            }
        }
        if (performanceFallback) {
            Text(
                stringResource(R.string.multiview_decoder_fallback),
                color = colors.danger,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            )
        }
        // Four bounded cells share the remaining viewport height. A lazy,
        // aspect-ratio grid measured its rows from width and made the second
        // row taller than the TV viewport, which caused unwanted scrolling.
        Column(Modifier.weight(1f).fillMaxWidth().padding(12.dp)) {
            repeat(layout / 2) { row ->
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    repeat(2) { column ->
                        val index = row * 2 + column
                        val channel = channels.getOrNull(index)
                        MultiViewTile(
                            channel = channel,
                            player = players.getOrNull(index),
                            onClick = {
                                if (channel == null) pickerFor = index else actionsFor = index
                            },
                            onDecoderFailure = {
                                if (layout == 4) {
                                    performanceFallback = true
                                    vm.setLayout(2)
                                }
                            },
                            onPlaybackState = { state ->
                                val updated = tilePlaybackStates.toMutableList()
                                if (updated[index] != state) {
                                    updated[index] = state
                                    tilePlaybackStates = updated
                                }
                            },
                            lowerQualityFeed = lowerQualityFeeds.getOrElse(index) { false },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
            }
        }
        if (showLimitWarning) {
            providerReportedLimit?.let { limit ->
                Dialog(
                    onDismissRequest = { showLimitWarning = false },
                    properties = DialogProperties(usePlatformDefaultWidth = false),
                ) {
                    BackHandler { showLimitWarning = false }
                    val dismissFocus = remember { FocusRequester() }
                    LaunchedEffect(Unit) {
                        // A dialog opens with no focus owner unless it is asked for one, and a TV
                        // dialog with no focus owner is a dialog the remote cannot drive. The extra
                        // frame is for the dialog's window to exist first.
                        withFrameNanos { }
                        runCatching { dismissFocus.requestFocus() }
                    }
                    Box(Modifier.fillMaxSize().background(colors.background.copy(alpha = 0.9f)), contentAlignment = Alignment.Center) {
                        Column(
                            Modifier.width(440.dp).background(colors.surface2, RoundedCornerShape(12.dp)).padding(24.dp),
                        ) {
                            Text(
                                stringResource(R.string.provider_limit_notice, limit, maxActiveTiles),
                                color = colors.onBackground,
                                fontSize = 16.sp
                            )
                            FocusButton(
                                label = stringResource(R.string.action_done),
                                onClick = { showLimitWarning = false },
                                modifier = Modifier.fillMaxWidth().padding(top = 24.dp).focusRequester(dismissFocus)
                            )
                        }
                    }
                }
            }
        }
        if (actionsFor >= 0) {
            val tile = actionsFor
            val channel = channels.getOrNull(tile)
            Dialog(
                onDismissRequest = { actionsFor = -1 },
                properties = DialogProperties(usePlatformDefaultWidth = false),
            ) {
                BackHandler { actionsFor = -1 }
                Box(Modifier.fillMaxSize().background(colors.background.copy(alpha = 0.9f)), contentAlignment = Alignment.Center) {
                    Column(
                        Modifier.width(440.dp).background(colors.surface2, RoundedCornerShape(12.dp)).padding(24.dp),
                    ) {
                        Text(channel?.name.orEmpty(), color = colors.onBackground, fontSize = 20.sp)
                        Text(stringResource(R.string.multiview_tile_actions), color = colors.muted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 14.dp))
                        FocusButton(stringResource(R.string.multiview_fullscreen), onClick = {
                            if (channel != null) {
                                actionsFor = -1
                                vm.playerManager.releaseMultiView()
                                onFullscreen(PlayTarget.live(channel.id, channel.name, channel.number, channel.streamUrl))
                            }
                        }, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp))
                        FocusButton(stringResource(R.string.multiview_replace), onClick = {
                            actionsFor = -1
                            pickerFor = tile
                        }, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp))
                        FocusButton(stringResource(R.string.multiview_retry), onClick = {
                            val player = players.getOrNull(tile)
                            actionsFor = -1
                            if (player != null && channel != null) {
                                scope.launch {
                                    val loadingStates = tilePlaybackStates.toMutableList()
                                    if (tile in loadingStates.indices) {
                                        loadingStates[tile] = TilePlaybackState.LOADING
                                        tilePlaybackStates = loadingStates
                                    }
                                    val playbackChannel = try {
                                        vm.retryPlaybackChannel(channel)
                                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                        throw cancelled
                                    } catch (_: Exception) {
                                        null
                                    }
                                    if (playbackChannel == null) {
                                        val errStates = tilePlaybackStates.toMutableList()
                                        if (tile in errStates.indices) {
                                            errStates[tile] = TilePlaybackState.ERROR
                                            tilePlaybackStates = errStates
                                        }
                                        vm.releaseTileLease(tile)
                                        return@launch
                                    }
                                    val leaseResult = vm.acquireTileLease(tile, playbackChannel)
                                    if (leaseResult is LeaseAcquireResult.Denied) {
                                        val errStates = tilePlaybackStates.toMutableList()
                                        if (tile in errStates.indices) {
                                            errStates[tile] = TilePlaybackState.ERROR
                                            tilePlaybackStates = errStates
                                        }
                                        return@launch
                                    }
                                    val qualityFlags = lowerQualityFeeds.toMutableList()
                                    if (tile in qualityFlags.indices) {
                                        qualityFlags[tile] = playbackChannel.id != channel.id
                                        lowerQualityFeeds = qualityFlags
                                    }
                                    runCatching {
                                        vm.playerManager.playMultiView(
                                            player = player,
                                            url = playbackChannel.streamUrl,
                                            title = playbackChannel.name,
                                            headers = headersFor(playbackChannel.userAgent, playbackChannel.referrer),
                                        )
                                    }.onFailure {
                                        val errStates = tilePlaybackStates.toMutableList()
                                        if (tile in errStates.indices) {
                                            errStates[tile] = TilePlaybackState.ERROR
                                            tilePlaybackStates = errStates
                                        }
                                        vm.releaseTileLease(tile)
                                    }
                                }
                            }
                        }, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp))
                        FocusButton(stringResource(R.string.multiview_swap), onClick = {
                            vm.swapTile(tile)
                            actionsFor = -1
                        }, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp))
                        FocusButton(stringResource(R.string.multiview_remove), onClick = {
                            vm.clearTile(tile)
                            actionsFor = -1
                        }, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp))
                        FocusButton(stringResource(R.string.action_cancel), onClick = { actionsFor = -1 }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                    }
                }
            }
        }
        if (pickerFor >= 0) {
            val keyboard = LocalSoftwareKeyboardController.current
            val closePicker = {
                // The system keyboard belongs to the text field; the field hides it when editing
                // stops. This is the safety net for the dialog closing while it is still up.
                keyboard?.hide()
                vm.setPickerQuery("")
                vm.setPickerGroup("all")
                pickerFor = -1
            }
            Dialog(
                onDismissRequest = closePicker,
                properties = DialogProperties(usePlatformDefaultWidth = false),
            ) {
                // While the search field is editing, the field consumes Back itself to stop editing
                // and hide the keyboard, so this only fires once focus is back on the dialog.
                BackHandler { closePicker() }
                val searchFocus = remember { FocusRequester() }
                var searchFocused by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                    // Search is the primary target here - a provider can hold thousands of channels -
                    // so land on it rather than on the first category, and no D-pad guesswork is
                    // needed to reach it. The category list is one Down press away. The dialog window
                    // needs a frame to exist before a focus request can land, hence the second try.
                    repeat(2) {
                        withFrameNanos { }
                        runCatching { searchFocus.requestFocus() }
                        if (searchFocused) return@LaunchedEffect
                    }
                }
                Box(
                    Modifier.fillMaxSize().background(colors.background.copy(alpha = 0.94f)).padding(64.dp),
                ) {
                    Column(Modifier.fillMaxSize()) {
                        Text(stringResource(R.string.multiview_pick_all), color = colors.onBackground, fontSize = 21.sp)
                        Text(stringResource(R.string.multiview_picker_hint), color = colors.muted, fontSize = 13.sp)
                        Row(Modifier.weight(1f).fillMaxWidth().padding(top = 14.dp)) {
                            Column(Modifier.width(290.dp).fillMaxSize()) {
                                Text(stringResource(R.string.multiview_categories), color = colors.muted, fontSize = 12.sp)
                                TvLazyColumn(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp)) {
                                    item {
                                        FocusButton(
                                            label = if (pickerGroup == "all") {
                                                stringResource(R.string.multiview_group_selected, stringResource(R.string.all_channels))
                                            } else {
                                                stringResource(R.string.all_channels)
                                            },
                                            onClick = { vm.setPickerGroup("all") },
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                        )
                                    }
                                    items(pickerGroups, key = { it.name }) { group ->
                                        val label = "${group.name}  (${group.count})"
                                        FocusButton(
                                            label = if (pickerGroup == "g:${group.name}") {
                                                stringResource(R.string.multiview_group_selected, label)
                                            } else {
                                                label
                                            },
                                            onClick = { vm.setPickerGroup("g:${group.name}") },
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                        )
                                    }
                                }
                                FocusButton(
                                    label = stringResource(R.string.action_cancel),
                                    onClick = closePicker,
                                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                                )
                            }
                            Spacer(Modifier.width(22.dp))
                            Column(Modifier.weight(1f).fillMaxSize()) {
                            Row(
                            Modifier.fillMaxWidth()
                                .background(colors.surface2, RoundedCornerShape(8.dp))
                                .border(
                                    width = if (searchFocused) 2.dp else 1.dp,
                                    color = if (searchFocused) colors.accent else colors.muted.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(8.dp),
                                )
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // No key handler here on purpose: TvTextField owns its TV edit lifecycle
                            // (OK starts editing, OK/Back stops it, D-pad leaves and hides the
                            // keyboard). A handler in front of it consumed the OK press before the
                            // field saw it, which left the field read-only while the keyboard opened
                            // over the list - nothing could be typed.
                            TvTextField(
                                value = pickerQuery,
                                onValueChange = vm::setPickerQuery,
                                singleLine = true,
                                textStyle = TextStyle(color = colors.onBackground, fontSize = 15.sp),
                                cursorBrush = SolidColor(colors.accent),
                                modifier = Modifier.weight(1f).padding(vertical = 12.dp)
                                    .focusRequester(searchFocus)
                                    .onFocusChanged { searchFocused = it.isFocused },
                                decorationBox = @Composable { inner ->
                                    Box {
                                        if (pickerQuery.isBlank()) {
                                            Text(
                                                stringResource(R.string.multiview_search_hint),
                                                color = if (searchFocused) colors.onBackground else colors.muted,
                                                fontSize = 15.sp,
                                            )
                                        }
                                        inner()
                                    }
                                },
                            )
                            if (pickerQuery.isNotEmpty()) {
                                val clearSearchDescription = stringResource(R.string.clear_search)
                                Box(
                                    Modifier
                                        .padding(start = 8.dp)
                                        .semantics {
                                            contentDescription = clearSearchDescription
                                            role = Role.Button
                                        }
                                        .dpadClickable {
                                            // Clearing keeps the field in editing mode (pressing Down
                                            // is the deliberate way out, and it hides the keyboard).
                                            vm.setPickerQuery("")
                                        }
                                        .padding(8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = null, tint = colors.onBackground)
                                }
                            }
                        }
                        TvLazyColumn(Modifier.weight(1f).fillMaxWidth().padding(top = 16.dp)) {
                            items(
                                count = pickerChannels.itemCount,
                                key = { idx ->
                                    val id = runCatching { pickerChannels.peek(idx)?.id }.getOrNull()
                                    if (id.isNullOrBlank()) "mv-slot-$idx" else "$id~$idx"
                                },
                                contentType = { "mv-channel" },
                            ) { index ->
                                if (index !in 0 until pickerChannels.itemCount) return@items
                                val ch = runCatching { pickerChannels[index] }.getOrNull() ?: return@items
                                FocusButton(
                                    label = if (ch.number > 0) "${ch.number}  ${ch.name}" else ch.name,
                                    onClick = {
                                        val tile = pickerFor
                                        if (tile in channels.indices) {
                                            vm.selectTile(tile, ch)
                                        }
                                        closePicker()
                                    },
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                )
                            }
                        }
                            }
                        }
                    }
                }
            }
        }
    }
}


