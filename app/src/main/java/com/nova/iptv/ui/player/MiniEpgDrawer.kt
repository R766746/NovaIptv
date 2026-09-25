package com.nova.iptv.ui.player

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.nova.iptv.R
import com.nova.iptv.core.util.TimeFmt
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.Program
import com.nova.iptv.nav.TvLazyColumn
import com.nova.iptv.nav.dpadClickable
import com.nova.iptv.nav.focusHighlight
import com.nova.iptv.ui.components.CenteredProgressIndicator
import com.nova.iptv.ui.components.LogoTile
import com.nova.iptv.ui.theme.LocalNovaPalette

/**
 * In-player translucent side drawer displaying live channels with Now/Next
 * program info and real-time progress bars over uninterrupted video playback.
 */
@Composable
fun MiniEpgDrawer(
    state: QuickListState,
    clock24h: Boolean,
    currentlyPlayingChannelId: String?,
    onGroupPrevious: () -> Unit,
    onGroupNext: () -> Unit,
    onChannelFocused: (String) -> Unit,
    onChannelClick: (Channel) -> Unit,
    onChannelLongClick: (Channel) -> Unit,
    onOpenArchive: (Channel) -> Unit = {},
    onCloseArchive: () -> Unit = {},
    onArchiveProgramClick: (Channel, Program) -> Unit = { _, _ -> },
    onArchiveProgramFocused: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = LocalNovaPalette.current
    val listState = rememberLazyListState()
    val initialFocusRequester = remember { FocusRequester() }
    var hasRequestedInitialFocus by remember { mutableStateOf(false) }

    // Auto-scroll to the currently playing channel when the drawer opens
    LaunchedEffect(state.visible, state.channels.isNotEmpty()) {
        if (state.visible && state.channels.isNotEmpty() && state.mode == QuickListMode.CHANNELS) {
            val targetIdx = state.channels.indexOfFirst { it.channel.id == currentlyPlayingChannelId }
                .takeIf { it >= 0 }
                ?: state.channels.indexOfFirst { it.channel.id == state.focusedChannelId }.takeIf { it >= 0 }
                ?: 0
            listState.scrollToItem((targetIdx - 2).coerceAtLeast(0))
        }
    }

    // Hand focus to the initial item when drawer appears
    LaunchedEffect(state.visible) {
        if (state.visible && !hasRequestedInitialFocus) {
            withFrameNanos { }
            runCatching { initialFocusRequester.requestFocus() }
            hasRequestedInitialFocus = true
        } else if (!state.visible) {
            hasRequestedInitialFocus = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxHeight()
            .width(460.dp)
            .background(
                Brush.horizontalGradient(
                    listOf(
                        Color(0xF80B0C10),
                        Color(0xF010131A),
                        Color(0xEB141720),
                        Color(0xE0171B26),
                    )
                )
            )
    ) {
        // Subtle 1dp right vertical border separator
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(1.dp)
                .background(Color.White.copy(alpha = 0.12f))
        )

        if (state.mode == QuickListMode.ARCHIVE && state.archiveChannel != null) {
            MiniEpgArchiveView(
                channel = state.archiveChannel,
                programs = state.archivePrograms,
                isLoading = state.isLoading,
                clock24h = clock24h,
                focusedProgramId = state.focusedArchiveProgramId,
                onClose = onCloseArchive,
                onProgramClick = { prog -> onArchiveProgramClick(state.archiveChannel, prog) },
                onProgramFocused = onArchiveProgramFocused,
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 18.dp, bottom = 12.dp)
            ) {
                // --- HEADER: Group Switcher ---
                val currentGroup = state.groups.getOrNull(state.selectedGroupIndex)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                // Left Arrow Button
                MiniEpgNavButton(
                    icon = Icons.Default.ChevronLeft,
                    contentDescription = stringResource(R.string.mini_epg_prev_category),
                    onClick = onGroupPrevious,
                )

                // Category Title & Count
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = currentGroup?.name ?: stringResource(R.string.mini_epg_title),
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(R.string.mini_epg_channels_count, state.channels.size),
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Normal,
                    )
                }

                // Right Arrow Button
                MiniEpgNavButton(
                    icon = Icons.Default.ChevronRight,
                    contentDescription = stringResource(R.string.mini_epg_next_category),
                    onClick = onGroupNext,
                )
            }

            Spacer(Modifier.height(10.dp))

            // --- BODY: Channel List ---
            if (state.isLoading && state.channels.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CenteredProgressIndicator(Modifier.size(32.dp))
                }
            } else if (state.channels.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.mini_epg_empty_group),
                        color = Color.White.copy(alpha = 0.5f),
                        fontSize = 14.sp,
                    )
                }
            } else {
                TvLazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    dpadRepeatMs = 48L,
                ) {
                    items(
                        items = state.channels,
                        key = { it.channel.id },
                        contentType = { "mini_epg_channel" },
                    ) { item ->
                        val isPlaying = item.channel.id == currentlyPlayingChannelId
                        val isInitialTarget = item.channel.id == state.focusedChannelId ||
                            (state.focusedChannelId == null && isPlaying)

                        MiniEpgChannelRow(
                            item = item,
                            isPlaying = isPlaying,
                            clock24h = clock24h,
                            focusRequester = if (isInitialTarget) initialFocusRequester else null,
                            onFocused = { onChannelFocused(item.channel.id) },
                            onClick = { onChannelClick(item.channel) },
                            onLongClick = { onChannelLongClick(item.channel) },
                            onGroupPrevious = onGroupPrevious,
                            onGroupNext = onGroupNext,
                            onOpenArchive = { onOpenArchive(item.channel) },
                        )
                    }
                }
            }
        }
    }
}
}

@Composable
private fun MiniEpgNavButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalNovaPalette.current
    Box(
        modifier = modifier
            .size(36.dp)
            .clip(CircleShape)
            .focusHighlight(
                focusedScale = 1.08f,
                cornerRadius = 18.dp,
                tint = colors.accent.copy(alpha = 0.35f),
                unfocusedTint = Color.White.copy(alpha = 0.08f),
            )
            .dpadClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun MiniEpgChannelRow(
    item: QuickChannelItem,
    isPlaying: Boolean,
    clock24h: Boolean,
    focusRequester: FocusRequester?,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onGroupPrevious: () -> Unit,
    onGroupNext: () -> Unit,
    onOpenArchive: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalNovaPalette.current
    val ch = item.channel
    val now = item.now

    var rowModifier = modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(8.dp))
        .focusHighlight(
            focusedScale = 1.02f,
            cornerRadius = 8.dp,
            tint = colors.accent.copy(alpha = 0.22f),
            unfocusedTint = if (isPlaying) colors.accent.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.04f),
        )
        .onFocusChanged { if (it.isFocused) onFocused() }
        .onPreviewKeyEvent { ev ->
            if (ev.type == KeyEventType.KeyDown) {
                when (ev.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        onGroupPrevious()
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (item.hasCatchup) {
                            onOpenArchive()
                            true
                        } else {
                            onGroupNext()
                            true
                        }
                    }
                    KeyEvent.KEYCODE_MENU -> {
                        onLongClick()
                        true
                    }
                    else -> false
                }
            } else false
        }
        .dpadClickable(
            onClick = onClick,
            onLongPress = onLongClick,
        )
        .padding(horizontal = 10.dp, vertical = 8.dp)

    if (focusRequester != null) {
        rowModifier = rowModifier.focusRequester(focusRequester)
    }

    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Playing Indicator Accent Bar
        if (isPlaying) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(30.dp)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(colors.accent)
            )
            Spacer(Modifier.width(6.dp))
        }

        // Channel Number Badge
        if (ch.number > 0) {
            Text(
                text = ch.number.toString(),
                color = if (isPlaying) colors.accent else Color.White.copy(alpha = 0.70f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.width(34.dp),
            )
        }

        // Channel Logo
        LogoTile(
            name = ch.name,
            logoUrl = ch.logoUrl,
            logoText = ch.logoText,
            logoColor = ch.logoColor,
            size = 38.dp,
        )

        Spacer(Modifier.width(10.dp))

        // Titles & EPG Progress
        Column(
            modifier = Modifier.weight(1f)
        ) {
            // Channel Name & Favorite Star
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = ch.name,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (ch.favorite) {
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = Color(0xFFFFC107),
                        modifier = Modifier.size(13.dp),
                    )
                }
                if (item.hasCatchup) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(colors.accent.copy(alpha = 0.20f))
                            .clickable(onClick = onOpenArchive)
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Restore,
                                contentDescription = stringResource(R.string.mini_epg_open_archive),
                                tint = colors.accent,
                                modifier = Modifier.size(10.dp),
                            )
                            Spacer(Modifier.width(2.dp))
                            Text(
                                text = stringResource(R.string.catchup_badge),
                                color = colors.accent,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(2.dp))

            // Now Program Title
            if (now != null) {
                Text(
                    text = now.title,
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(Modifier.height(3.dp))

                // Real-time Progress Bar
                val progress = now.progress(System.currentTimeMillis()).coerceIn(0f, 1f)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(1.5.dp))
                        .background(Color.White.copy(alpha = 0.15f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .height(3.dp)
                            .clip(RoundedCornerShape(1.5.dp))
                            .background(colors.accent)
                    )
                }

                Spacer(Modifier.height(2.dp))

                // Time Range & Remaining
                Text(
                    text = "${TimeFmt.range(now.startMs, now.endMs, clock24h)} · ${TimeFmt.remaining(now.endMs, System.currentTimeMillis())} left",
                    color = Color.White.copy(alpha = 0.50f),
                    fontSize = 10.sp,
                    maxLines = 1,
                )
            } else {
                Text(
                    text = stringResource(R.string.guide_no_information),
                    color = Color.White.copy(alpha = 0.45f),
                    fontSize = 11.sp,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun MiniEpgArchiveView(
    channel: Channel,
    programs: List<Program>,
    isLoading: Boolean,
    clock24h: Boolean,
    focusedProgramId: String?,
    onClose: () -> Unit,
    onProgramClick: (Program) -> Unit,
    onProgramFocused: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalNovaPalette.current
    val listState = rememberLazyListState()
    val initialFocus = remember { FocusRequester() }

    LaunchedEffect(programs.isNotEmpty()) {
        if (programs.isNotEmpty()) {
            withFrameNanos { }
            runCatching { initialFocus.requestFocus() }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(top = 18.dp, bottom = 12.dp)
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && ev.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                    onClose()
                    true
                } else false
            }
    ) {
        // --- HEADER ---
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MiniEpgNavButton(
                icon = Icons.Default.ChevronLeft,
                contentDescription = stringResource(R.string.mini_epg_back_to_channels),
                onClick = onClose,
            )
            Spacer(Modifier.width(8.dp))
            LogoTile(
                name = channel.name,
                logoUrl = channel.logoUrl,
                logoText = channel.logoText,
                logoColor = channel.logoColor,
                size = 36.dp,
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = channel.name,
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val days = channel.catchupDays.takeIf { it > 0 } ?: 7
                Text(
                    text = stringResource(R.string.mini_epg_archive_retention, days),
                    color = colors.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Normal,
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // --- BODY ---
        if (isLoading && programs.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CenteredProgressIndicator(Modifier.size(32.dp))
            }
        } else if (programs.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.mini_epg_archive_empty),
                    color = Color.White.copy(alpha = 0.5f),
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
            }
        } else {
            val todayLabel = stringResource(R.string.date_today)
            val yesterdayLabel = stringResource(R.string.date_yesterday)

            TvLazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                state = listState,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                dpadRepeatMs = 48L,
            ) {
                var lastDayHeader = ""
                programs.forEachIndexed { index, prog ->
                    val dayHeader = TimeFmt.dayLabel(prog.startMs, todayLabel, yesterdayLabel)
                    if (dayHeader != lastDayHeader) {
                        item(key = "header_${dayHeader}_${prog.id}") {
                            Text(
                                text = dayHeader,
                                color = colors.accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 6.dp, top = 8.dp, bottom = 4.dp),
                            )
                        }
                        lastDayHeader = dayHeader
                    }
                    item(key = prog.id) {
                        val isInitial = index == 0
                        MiniEpgArchiveProgramRow(
                            program = prog,
                            clock24h = clock24h,
                            focusRequester = if (isInitial) initialFocus else null,
                            onFocused = { onProgramFocused(prog.id) },
                            onClick = { onProgramClick(prog) },
                            onBack = onClose,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniEpgArchiveProgramRow(
    program: Program,
    clock24h: Boolean,
    focusRequester: FocusRequester?,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalNovaPalette.current
    var rowModifier = modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(8.dp))
        .focusHighlight(
            focusedScale = 1.02f,
            cornerRadius = 8.dp,
            tint = colors.accent.copy(alpha = 0.22f),
            unfocusedTint = Color.White.copy(alpha = 0.04f),
        )
        .onFocusChanged { if (it.isFocused) onFocused() }
        .onPreviewKeyEvent { ev ->
            if (ev.type == KeyEventType.KeyDown &&
                (ev.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
                    ev.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_BACK)
            ) {
                onBack()
                true
            } else false
        }
        .dpadClickable(onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 9.dp)

    if (focusRequester != null) {
        rowModifier = rowModifier.focusRequester(focusRequester)
    }

    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Time & duration column
        Column(
            modifier = Modifier.width(96.dp)
        ) {
            Text(
                text = TimeFmt.range(program.startMs, program.endMs, clock24h),
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
            val durationMin = ((program.endMs - program.startMs) / 60000L).coerceAtLeast(1)
            Text(
                text = "${durationMin}m",
                color = Color.White.copy(alpha = 0.45f),
                fontSize = 11.sp,
            )
        }

        Spacer(Modifier.width(8.dp))

        // Title and description
        Column(
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = program.title,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (program.description.isNotBlank()) {
                Text(
                    text = program.description,
                    color = Color.White.copy(alpha = 0.45f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(Modifier.width(8.dp))

        // Catch-up Play Action Icon
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(colors.accent.copy(alpha = 0.20f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = stringResource(R.string.play_catchup),
                tint = colors.accent,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

