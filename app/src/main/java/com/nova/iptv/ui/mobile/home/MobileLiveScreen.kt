package com.nova.iptv.ui.mobile.home

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import coil.compose.AsyncImage
import com.nova.iptv.R
import com.nova.iptv.core.util.TimeFmt
import com.nova.iptv.domain.model.CatalogSort
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.Program
import com.nova.iptv.ui.home.GroupItem
import com.nova.iptv.ui.home.HomeUiState
import com.nova.iptv.ui.mobile.components.MobileEmptyState
import com.nova.iptv.ui.mobile.components.MobileErrorState
import com.nova.iptv.ui.mobile.components.MobileLoadingState
import com.nova.iptv.ui.theme.MobileDimens

/** Two taps inside this window on the same row mean "full screen", not two preview switches. */
private const val DOUBLE_TAP_MS = 320L

/**
 * Live TV for phones and tablets.
 *
 * Portrait: top bar → title/sort → category chips → **preview player** → channel list with a
 * scrollable guide strip per row. Landscape and tablets get the same content as two panes so the
 * player does not eat the screen.
 *
 * Interaction contract (one tap = preview, tap again = full screen) is implemented once in
 * [MobileGuideChannelRow] and in the preview surface, so every affordance agrees:
 * - tap a channel → the preview player starts that channel next to the list;
 * - tap the channel that is already previewing, or double-tap any row → full screen;
 * - tap the preview player → full screen;
 * - tap a programme cell → preview that channel (the cell belongs to its channel).
 */
@Composable
fun MobileLiveScreen(
    state: HomeUiState,
    liveChannels: LazyPagingItems<Channel>,
    groups: List<GroupItem>,
    selectedGroupId: String,
    onGroupSelected: (String) -> Unit,
    onSortSelected: (CatalogSort) -> Unit,
    onChannelSelect: (Channel) -> Unit,
    onPlayFullscreen: (Channel) -> Unit,
    vm: MobileLiveViewModel,
    onSearchClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tick by vm.tick.collectAsStateWithLifecycle()
    val previewAlive by vm.previewAlive.collectAsStateWithLifecycle()
    val previewChannel = state.previewChannel
    val clock24h = state.settings.clock24h
    val landscape = LocalConfiguration.current.screenWidthDp >= 600 ||
        LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE

    // The decoder follows the resolved preview target. HomeViewModel resolves the stream URL
    // (Xtream/Stalker aware) before it lands in state.previewChannel, so a tap is registered here
    // as a pending request and fulfilled once the resolved channel arrives.
    var previewPlayer by remember { mutableStateOf(vm.currentPreviewPlayer()) }
    var tapToken by remember { mutableIntStateOf(0) }
    var pendingTapId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(previewChannel?.id, previewAlive, tapToken) {
        val resolved = previewChannel
        if (resolved == null) pendingTapId = null
        if (resolved != null && pendingTapId != null && resolved.id == pendingTapId) {
            // Explicit tap: start (or restart) that channel even if it is already the selection.
            pendingTapId = null
            previewPlayer = vm.startPreview(resolved)
        } else {
            // No tap pending: adopt a decoder handed back from fullscreen, never auto-play.
            previewPlayer = vm.bindPreview(resolved)
        }
    }
    val selectChannel: (Channel) -> Unit = { channel ->
        pendingTapId = channel.id
        tapToken++
        onChannelSelect(channel)
    }
    DisposableEffect(Unit) {
        onDispose { vm.releasePreview() }
    }

    // Guide strip for whatever is previewing, shared by both layouts.
    val previewPrograms by produceState(
        initialValue = emptyList<Program>(),
        previewChannel?.id,
        tick,
    ) {
        value = previewChannel?.id?.let { vm.programs(it) }.orEmpty()
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            MobileHomeTopBar(
                onSearchClick = onSearchClick,
                onSettingsClick = onSettingsClick,
                modifier = Modifier.padding(horizontal = MobileDimens.ScreenPadX),
            )

            LiveHeader(
                sort = state.settings.liveSort,
                onSortSelected = onSortSelected,
                windowHours = (vm.windowMs() / 3_600_000L).toInt(),
            )

            if (groups.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = MobileDimens.ScreenPadX),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = MobileDimens.SpacingSm),
                ) {
                    items(groups, key = { it.id }) { group ->
                        MobilePillTab(
                            selected = selectedGroupId == group.id,
                            onClick = { onGroupSelected(group.id) },
                            label = if (group.count > 0) "${group.label} (${group.count})" else group.label,
                        )
                    }
                }
            }

            if (landscape) {
                Row(modifier = Modifier.fillMaxSize()) {
                    LivePreviewPane(
                        channel = previewChannel,
                        previewPlayer = previewPlayer,
                        previewAlive = previewAlive,
                        programs = previewPrograms,
                        nowMs = tick,
                        clock24h = clock24h,
                        onFullscreen = { previewChannel?.let(onPlayFullscreen) },
                        vm = vm,
                        modifier = Modifier
                            .weight(0.42f)
                            .fillMaxHeight()
                            .padding(start = MobileDimens.ScreenPadX, end = MobileDimens.SpacingSm),
                    )
                    ChannelGuideList(
                        liveChannels = liveChannels,
                        previewId = previewChannel?.id?.takeIf { previewPlayer != null },
                        vm = vm,
                        tick = tick,
                        clock24h = clock24h,
                        onChannelSelect = selectChannel,
                        onPlayFullscreen = onPlayFullscreen,
                        modifier = Modifier
                            .weight(0.58f)
                            .fillMaxHeight(),
                    )
                }
            } else {
                LivePreviewPane(
                    channel = previewChannel,
                    previewPlayer = previewPlayer,
                    previewAlive = previewAlive,
                    programs = previewPrograms,
                    nowMs = tick,
                    clock24h = clock24h,
                    onFullscreen = { previewChannel?.let(onPlayFullscreen) },
                    vm = vm,
                    modifier = Modifier.padding(horizontal = MobileDimens.ScreenPadX),
                )
                Spacer(modifier = Modifier.height(MobileDimens.SpacingSm))
                ChannelGuideList(
                    liveChannels = liveChannels,
                    previewId = previewChannel?.id?.takeIf { previewPlayer != null },
                    vm = vm,
                    tick = tick,
                    clock24h = clock24h,
                    onChannelSelect = selectChannel,
                    onPlayFullscreen = onPlayFullscreen,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun produceStrip(
    vm: MobileLiveViewModel,
    channelId: String,
    tick: Long,
) = produceState(initialValue = emptyList<Program>(), channelId, tick) {
    value = vm.programs(channelId)
}

@Composable
private fun LiveHeader(
    sort: CatalogSort,
    onSortSelected: (CatalogSort) -> Unit,
    windowHours: Int,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = MobileDimens.ScreenPadX, vertical = MobileDimens.SpacingSm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.mobile_live_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = stringResource(R.string.mobile_live_guide_window, windowHours),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .clickable { menuOpen = true }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Default.Sort,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.sort_posters, stringResource(sort.liveLabelRes())),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                CatalogSort.entries.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(stringResource(option.liveLabelRes())) },
                        onClick = {
                            menuOpen = false
                            onSortSelected(option)
                        },
                        trailingIcon = {
                            if (option == sort) {
                                Icon(Icons.Default.Sort, contentDescription = null)
                            }
                        },
                    )
                }
            }
        }
    }
}

/** Label for a live-channel sort. [CatalogSort.NEWEST] is channel-number order for channels. */
private fun CatalogSort.liveLabelRes(): Int = when (this) {
    CatalogSort.PROVIDER -> R.string.sort_provider
    CatalogSort.TITLE -> R.string.sort_title_az
    CatalogSort.NEWEST -> R.string.sort_channel_number
}

@OptIn(UnstableApi::class)
@Composable
private fun LivePreviewPane(
    channel: Channel?,
    previewPlayer: androidx.media3.exoplayer.ExoPlayer?,
    previewAlive: Boolean,
    programs: List<Program>,
    nowMs: Long,
    clock24h: Boolean,
    onFullscreen: () -> Unit,
    vm: MobileLiveViewModel,
    modifier: Modifier = Modifier,
) {
    var muted by remember { mutableStateOf(false) }
    val current = remember(programs, nowMs) {
        programs.firstOrNull { nowMs >= it.startMs && nowMs < it.endMs }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(MobileDimens.CardRadius)),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(MobileDimens.CardRadius),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(Color.Black),
            ) {
                if (channel != null && previewPlayer != null) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                useController = false
                                isFocusable = false
                                isFocusableInTouchMode = false
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                player = previewPlayer
                            }
                        },
                        update = { view ->
                            view.player = if (previewAlive) vm.currentPreviewPlayer() ?: previewPlayer else null
                        },
                        // Detach before the decoder is released so a released player is never
                        // left attached to a live surface.
                        onRelease = { view -> view.player = null },
                    )
                    // Transparent layer above the surface: a PlayerView child would otherwise
                    // swallow the tap, which is how the fullscreen video player does it too.
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(channel.id) { detectTapGestures { onFullscreen() } },
                    )
                } else {
                    Text(
                        text = stringResource(
                            when {
                                !vm.previewEnabled() -> R.string.mobile_live_preview_off
                                channel != null -> R.string.mobile_live_preview_unavailable
                                else -> R.string.mobile_live_preview_idle
                            },
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.75f),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(16.dp),
                    )
                }

                if (previewPlayer != null) {
                    IconButton(
                        onClick = { muted = !muted },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp),
                    ) {
                        Icon(
                            imageVector = if (muted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                            contentDescription = stringResource(
                                if (muted) R.string.mobile_live_unmute else R.string.mobile_live_mute,
                            ),
                            tint = Color.White,
                        )
                    }
                    LaunchedEffect(muted, previewPlayer) {
                        previewPlayer.volume = if (muted) 0f else 1f
                    }

                    IconButton(
                        onClick = onFullscreen,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Fullscreen,
                            contentDescription = stringResource(R.string.mobile_live_fullscreen),
                            tint = Color.White,
                        )
                    }
                }
            }

            if (channel != null) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = channel.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (channel.groupName.isNotBlank()) {
                            Text(
                                text = channel.groupName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Text(
                        text = current?.let {
                            "${it.title} · ${TimeFmt.clock(it.startMs, clock24h)}–${TimeFmt.clock(it.endMs, clock24h)}"
                        } ?: stringResource(R.string.mobile_live_no_guide),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (current != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        val progress = if (current.endMs > current.startMs) {
                            ((nowMs - current.startMs).toFloat() / (current.endMs - current.startMs).toFloat())
                                .coerceIn(0f, 1f)
                        } else 0f
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelGuideList(
    liveChannels: LazyPagingItems<Channel>,
    previewId: String?,
    vm: MobileLiveViewModel,
    tick: Long,
    clock24h: Boolean,
    onChannelSelect: (Channel) -> Unit,
    onPlayFullscreen: (Channel) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        val loadState = liveChannels.loadState.refresh
        when {
            loadState is LoadState.Loading && liveChannels.itemCount == 0 -> MobileLoadingState(
                modifier = Modifier.fillMaxSize(),
                message = stringResource(R.string.mobile_live_loading),
            )

            loadState is LoadState.Error && liveChannels.itemCount == 0 -> MobileErrorState(
                modifier = Modifier.fillMaxSize(),
                message = loadState.error.localizedMessage ?: stringResource(R.string.mobile_live_load_failed),
                onRetry = { liveChannels.retry() },
            )

            loadState is LoadState.NotLoading && liveChannels.itemCount == 0 -> MobileEmptyState(
                modifier = Modifier.fillMaxSize(),
                message = stringResource(R.string.mobile_live_empty_group),
            )

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = MobileDimens.ScreenPadX,
                    end = MobileDimens.ScreenPadX,
                    bottom = MobileDimens.ScreenPadY,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(
                    count = liveChannels.itemCount,
                    key = liveChannels.itemKey { it.id },
                    contentType = liveChannels.itemContentType { "channel-guide" },
                ) { index ->
                    val channel = liveChannels[index] ?: return@items
                    MobileGuideChannelRow(
                        channel = channel,
                        isPreviewing = channel.id == previewId,
                        vm = vm,
                        tick = tick,
                        clock24h = clock24h,
                        // With preview turned off a tap cannot show a picture in the mini pane,
                        // so it goes straight to fullscreen instead of doing nothing.
                        onSelect = {
                            if (vm.previewEnabled()) onChannelSelect(channel) else onPlayFullscreen(channel)
                        },
                        onFullscreen = { onPlayFullscreen(channel) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/**
 * One channel: logo/number/name, then a horizontally scrollable strip of its programmes for the
 * guide window. The strip scrolls sideways, the list scrolls vertically, and neither blocks the
 * other (different axes scroll natively in Compose).
 */
@Composable
private fun MobileGuideChannelRow(
    channel: Channel,
    isPreviewing: Boolean,
    vm: MobileLiveViewModel,
    tick: Long,
    clock24h: Boolean,
    onSelect: () -> Unit,
    onFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val programs by produceStrip(vm = vm, channelId = channel.id, tick = tick)
    val previewing by rememberUpdatedState(isPreviewing)
    var lastTapAt by remember(channel.id) { mutableLongStateOf(0L) }

    val background = if (isPreviewing) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    val borderColor = if (isPreviewing) MaterialTheme.colorScheme.primary else Color.Transparent

    Surface(
        shape = RoundedCornerShape(MobileDimens.CardRadius),
        color = background,
        modifier = modifier
            .border(1.dp, borderColor, RoundedCornerShape(MobileDimens.CardRadius))
            .pointerInput(channel.id) {
                detectTapGestures {
                    val now = System.currentTimeMillis()
                    // Already previewing, or a second tap in quick succession → full screen.
                    if (previewing || now - lastTapAt < DOUBLE_TAP_MS) {
                        lastTapAt = 0L
                        onFullscreen()
                    } else {
                        lastTapAt = now
                        onSelect()
                    }
                }
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(88.dp)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChannelBadge(channel = channel)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.width(104.dp)) {
                Text(
                    text = if (channel.number > 0) "${channel.number}" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = channel.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(6.dp))

            if (programs.isEmpty()) {
                Text(
                    text = stringResource(R.string.mobile_live_no_guide),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 4.dp),
                )
            } else {
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(programs, key = { it.id }) { program ->
                        MobileProgramCell(
                            program = program,
                            nowMs = tick,
                            clock24h = clock24h,
                            onSelect = onSelect,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelBadge(channel: Channel) {
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
        contentAlignment = Alignment.Center,
    ) {
        if (channel.logoUrl.isNotBlank()) {
            AsyncImage(
                model = channel.logoUrl,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp),
            )
        } else {
            Icon(
                imageVector = Icons.Default.Tv,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * A programme block inside a channel strip. The live programme carries a progress bar; the rest
 * show their start time. Tapping any block previews the channel it belongs to.
 */
@Composable
private fun MobileProgramCell(
    program: Program,
    nowMs: Long,
    clock24h: Boolean,
    onSelect: () -> Unit,
) {
    val isNow = nowMs >= program.startMs && nowMs < program.endMs
    val width = if (isNow) 150.dp else 124.dp
    val container = if (isNow) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
    }

    Column(
        modifier = Modifier
            .width(width)
            .fillMaxHeight()
            .clip(RoundedCornerShape(6.dp))
            .background(container)
            .border(
                width = if (isNow) 1.dp else 0.dp,
                color = if (isNow) MaterialTheme.colorScheme.primary else Color.Transparent,
                shape = RoundedCornerShape(6.dp),
            )
            .pointerInput(program.id) { detectTapGestures { onSelect() } }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = program.title.ifBlank { stringResource(R.string.program_info) },
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (isNow) FontWeight.Bold else FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Column {
            Text(
                text = if (isNow) {
                    stringResource(R.string.mobile_live_program_now) +
                        " · " + TimeFmt.clock(program.startMs, clock24h) + "–" + TimeFmt.clock(program.endMs, clock24h)
                } else {
                    TimeFmt.clock(program.startMs, clock24h)
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (isNow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (isNow) {
                val progress = if (program.endMs > program.startMs) {
                    ((nowMs - program.startMs).toFloat() / (program.endMs - program.startMs).toFloat())
                        .coerceIn(0f, 1f)
                } else 0f
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .padding(top = 2.dp)
                        .clip(CircleShape),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
            }
        }
    }
}
