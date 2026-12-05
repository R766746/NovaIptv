@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package com.nova.iptv.ui.mobile.home

import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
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
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.platform.LocalContext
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
import com.nova.iptv.ui.mobile.rememberMobileHaptics
import com.nova.iptv.ui.mobile.components.MobileEmptyState
import com.nova.iptv.ui.mobile.components.MobileErrorState
import com.nova.iptv.ui.mobile.components.MobileLoadingState
import com.nova.iptv.ui.mobile.parental.MobileParentalPolicy
import com.nova.iptv.ui.mobile.parental.asLockSettings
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
 * - tap a programme cell → preview that channel (the cell belongs to its channel);
 * - long-press a channel, or tap the star under the preview → add it to / remove it from Favorites.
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
    modifier: Modifier = Modifier,
    onGuideClick: (() -> Unit)? = null,
    onToggleFavorite: (Channel) -> Unit = {},
) {
    val tick by vm.tick.collectAsStateWithLifecycle()
    val previewAlive by vm.previewAlive.collectAsStateWithLifecycle()
    val previewChannel = state.previewChannel
    val clock24h = state.settings.clock24h
    // Same rule the TV applies in its guide: a locked channel is not part of the browsable list.
    // The PIN path still exists for locked channels reached another way (a search result), which the
    // navigation host gates.
    val isLocked: (Channel) -> Boolean = remember(state.settings) {
        val lockSettings = state.settings.asLockSettings()
        val predicate: (Channel) -> Boolean = { channel -> MobileParentalPolicy.isLocked(channel, lockSettings) }
        predicate
    }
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

    // List rows reload with the stored flag after a toggle, but the previewing channel is a copy
    // taken when it was tapped. What the user last chose wins until a reloaded row agrees with it.
    val favoriteOverrides = remember { mutableStateMapOf<String, Boolean>() }
    val loadedChannels = liveChannels.itemSnapshotList.items
    val isFavorite: (Channel) -> Boolean = { channel -> favoriteOverrides[channel.id] ?: channel.favorite }
    // The preview copy is stale after a toggle, so it reads the reloaded row when the list has it.
    val currentFavorite: (Channel) -> Boolean = { channel ->
        favoriteOverrides[channel.id]
            ?: loadedChannels.firstOrNull { it.id == channel.id }?.favorite
            ?: channel.favorite
    }
    val previewFavorite = previewChannel?.let(currentFavorite) == true
    val context = LocalContext.current
    val haptics = rememberMobileHaptics()
    val toggleFavorite: (Channel) -> Unit = { channel ->
        val nowFavorite = !currentFavorite(channel)
        favoriteOverrides[channel.id] = nowFavorite
        haptics.confirm()
        onToggleFavorite(channel)
        android.widget.Toast.makeText(
            context,
            context.getString(
                if (nowFavorite) R.string.mobile_live_favorite_added else R.string.mobile_live_favorite_removed,
                channel.name,
            ),
            android.widget.Toast.LENGTH_SHORT,
        ).show()
    }
    LaunchedEffect(loadedChannels) {
        loadedChannels.forEach { channel ->
            if (favoriteOverrides[channel.id] == channel.favorite) favoriteOverrides.remove(channel.id)
        }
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

            MobileCatalogHeader(
                title = stringResource(R.string.mobile_live_title),
                subtitle = stringResource(
                    R.string.mobile_live_guide_window,
                    (vm.windowMs() / 3_600_000L).toInt(),
                ),
                sort = state.settings.liveSort,
                onSortSelected = onSortSelected,
                live = true,
                onSearchClick = onSearchClick,
                onGuideClick = onGuideClick,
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
                        favorite = previewFavorite,
                        onToggleFavorite = { previewChannel?.let(toggleFavorite) },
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
                        isLocked = isLocked,
                        selectedGroupId = selectedGroupId,
                        onChannelSelect = selectChannel,
                        onPlayFullscreen = onPlayFullscreen,
                        isFavorite = isFavorite,
                        onToggleFavorite = toggleFavorite,
                        modifier = Modifier
                            .weight(0.58f)
                            .fillMaxHeight(),
                    )
                }
            } else {
                AnimatedVisibility(
                    visible = previewPlayer != null && previewAlive && previewChannel != null,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    Column {
                        LivePreviewPane(
                            channel = previewChannel,
                            previewPlayer = previewPlayer,
                            previewAlive = previewAlive,
                            programs = previewPrograms,
                            nowMs = tick,
                            clock24h = clock24h,
                            onFullscreen = { previewChannel?.let(onPlayFullscreen) },
                            favorite = previewFavorite,
                            onToggleFavorite = { previewChannel?.let(toggleFavorite) },
                            onDismiss = {
                                vm.releasePreview()
                                previewPlayer = null
                            },
                            vm = vm,
                            modifier = Modifier.padding(horizontal = MobileDimens.ScreenPadX),
                        )
                        Spacer(modifier = Modifier.height(MobileDimens.SpacingSm))
                    }
                }
                ChannelGuideList(
                    liveChannels = liveChannels,
                    previewId = previewChannel?.id?.takeIf { previewPlayer != null },
                    vm = vm,
                    tick = tick,
                    clock24h = clock24h,
                    isLocked = isLocked,
                    selectedGroupId = selectedGroupId,
                    onChannelSelect = selectChannel,
                    onPlayFullscreen = onPlayFullscreen,
                    isFavorite = isFavorite,
                    onToggleFavorite = toggleFavorite,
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
private fun LivePreviewPane(
    channel: Channel?,
    previewPlayer: androidx.media3.exoplayer.ExoPlayer?,
    previewAlive: Boolean,
    programs: List<Program>,
    nowMs: Long,
    clock24h: Boolean,
    onFullscreen: () -> Unit,
    favorite: Boolean,
    onToggleFavorite: () -> Unit,
    vm: MobileLiveViewModel,
    modifier: Modifier = Modifier,
    onDismiss: (() -> Unit)? = null,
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
                    if (onDismiss != null) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(6.dp)
                                // Dark disc so the icon stays visible over bright video and channel captions.
                                .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                                .size(40.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.mobile_live_preview_close),
                                tint = Color.White,
                            )
                        }
                    }

                    IconButton(
                        onClick = { muted = !muted },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            // Dark disc so the icon stays visible over bright video and channel captions.
                            .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                            .size(40.dp),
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
                            .padding(6.dp)
                            // Dark disc so the icon stays visible over bright video and channel captions.
                            .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                            .size(40.dp),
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
                        IconButton(onClick = onToggleFavorite, modifier = Modifier.size(40.dp)) {
                            Icon(
                                imageVector = if (favorite) Icons.Default.Star else Icons.Default.StarBorder,
                                contentDescription = stringResource(
                                    if (favorite) R.string.mobile_live_favorite_remove else R.string.mobile_live_favorite_add,
                                ),
                                tint = if (favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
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
    isLocked: (Channel) -> Boolean,
    selectedGroupId: String? = null,
    onChannelSelect: (Channel) -> Unit,
    onPlayFullscreen: (Channel) -> Unit,
    isFavorite: (Channel) -> Boolean,
    onToggleFavorite: (Channel) -> Unit,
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

            loadState is LoadState.NotLoading && liveChannels.itemCount == 0 -> {
                val message = when (selectedGroupId) {
                    "favorites" -> stringResource(R.string.empty_favorites_mobile)
                    "recent" -> stringResource(R.string.empty_history_mobile)
                    else -> stringResource(R.string.mobile_live_empty_group)
                }
                MobileEmptyState(
                    modifier = Modifier.fillMaxSize(),
                    message = message,
                )
            }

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
                    // Locked channels are skipped rather than filtered out of the paging source, so
                    // the loaded window, the keys and the scroll position all stay as they were.
                    if (isLocked(channel)) return@items
                    MobileGuideChannelRow(
                        channel = channel,
                        isPreviewing = channel.id == previewId,
                        favorite = isFavorite(channel),
                        vm = vm,
                        tick = tick,
                        clock24h = clock24h,
                        // With preview turned off a tap cannot show a picture in the mini pane,
                        // so it goes straight to fullscreen instead of doing nothing.
                        onSelect = {
                            if (vm.previewEnabled()) onChannelSelect(channel) else onPlayFullscreen(channel)
                        },
                        onFullscreen = { onPlayFullscreen(channel) },
                        onLongPress = { onToggleFavorite(channel) },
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
    favorite: Boolean,
    vm: MobileLiveViewModel,
    tick: Long,
    clock24h: Boolean,
    onSelect: () -> Unit,
    onFullscreen: () -> Unit,
    onLongPress: () -> Unit,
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
                detectTapGestures(onLongPress = { onLongPress() }) {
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
            // Without a guide strip the name gets the whole row, so long names stop being cut off.
            val noGuide = programs.isEmpty()
            Column(modifier = if (noGuide) Modifier.weight(1f) else Modifier.width(104.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (channel.number > 0) "${channel.number}" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (favorite) {
                        if (channel.number > 0) Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = stringResource(R.string.group_favorites),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
                Text(
                    text = channel.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = if (noGuide) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (noGuide) {
                    Text(
                        text = stringResource(R.string.mobile_live_no_guide),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }

            if (!noGuide) {
                Spacer(modifier = Modifier.width(6.dp))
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
