package com.nova.iptv.ui.home

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.nova.iptv.nav.TrackedFocus
import com.nova.iptv.nav.rememberTrackedFocus
import com.nova.iptv.nav.trackedFocusRequester
import com.nova.iptv.R
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.VodItem
import com.nova.iptv.domain.model.VodKind
import com.nova.iptv.domain.model.WatchHistory
import com.nova.iptv.domain.model.fraction
import com.nova.iptv.domain.smart.EpisodeBadge
import com.nova.iptv.domain.smart.HomeRowFilter
import com.nova.iptv.domain.smart.NewEpisodePick
import com.nova.iptv.domain.smart.TonightPick
import com.nova.iptv.domain.smart.TonightReason
import com.nova.iptv.nav.TvLazyColumn
import com.nova.iptv.nav.TvLazyRow
import com.nova.iptv.nav.dpadClickable
import com.nova.iptv.nav.focusHighlight
import com.nova.iptv.ui.components.FocusButton
import com.nova.iptv.ui.components.LogoTile
import com.nova.iptv.ui.components.PosterCard
import com.nova.iptv.ui.theme.LocalNovaPalette
import com.nova.iptv.ui.theme.inkOn
import kotlinx.coroutines.launch

/**
 * The quick-try queries shown by both global search screens when the box is empty.
 * No "Kids" chip: it was a plain title search, so it surfaced adult titles with "kids" in the name.
 */
internal val AskVesperChips = listOf(
    R.string.ask_chip_90s_movies,
    R.string.ask_chip_comedy_series,
    R.string.ask_chip_live_sports,
)

/** Short, one-line reason under a Tonight card. */
internal fun tonightReasonLabel(pick: TonightPick, nowMs: Long): Int {
    if (pick is TonightPick.Live) {
        val program = pick.program
        if (program != null && program.startMs <= nowMs && program.endMs > nowMs) return R.string.tonight_reason_on_now
        if (program == null && pick.reason == TonightReason.GENRE_MATCH) return R.string.tonight_reason_watched_category
    }
    return when (pick.reason) {
        TonightReason.WATCHLIST -> R.string.tonight_reason_watchlist
        TonightReason.FAVORITE_CHANNEL -> R.string.tonight_reason_favorite
        TonightReason.OFTEN_WATCHED -> R.string.tonight_reason_often
        TonightReason.GENRE_MATCH -> R.string.tonight_reason_genre
        TonightReason.ON_NOW -> R.string.tonight_reason_on_now
    }
}

/** The label of a top-bar filter: Live, Movies, Shows. */
internal fun filterLabel(filter: HomeRowFilter): Int = when (filter) {
    HomeRowFilter.LIVE -> R.string.home_filter_live
    HomeRowFilter.SERIES -> R.string.home_filter_series
    else -> R.string.home_filter_movies
}

/** The icon of a top-bar filter, the same ones the side rail uses for these sections. */
internal fun filterIcon(filter: HomeRowFilter): ImageVector = when (filter) {
    HomeRowFilter.LIVE -> Icons.Outlined.LiveTv
    HomeRowFilter.SERIES -> Icons.Outlined.VideoLibrary
    else -> Icons.Outlined.Movie
}

/** The one-line message shown when nothing on Home matches the filter. */
internal fun filterEmptyMessage(filter: HomeRowFilter): Int = when (filter) {
    HomeRowFilter.LIVE -> R.string.home_filter_empty_live
    HomeRowFilter.SERIES -> R.string.home_filter_empty_series
    else -> R.string.home_filter_empty_movies
}

/**
 * The TV Home tab: a top bar (Live / Movies / Shows, then Ask Vesper), then Continue Watching,
 * Tonight, New Episodes, the Watchlist and New from Provider as full-width rows of 100 × 150 dp
 * cards. Every list it shows is already parental-filtered by [HomeViewModel]; channel clicks still
 * go through the PIN gate of the caller.
 *
 * Filtering follows focus: landing on Live, Movies or Shows filters every row to that type at once
 * (rows that cannot hold it are hidden). Down keeps the filter, so its results can be browsed and
 * played. OK on the active filter, or Back, returns to the mixed rows.
 *
 * D-pad: the side rail's Right enters the top bar at Ask Vesper ([entryFocus]), which does not change
 * the filter; Left/Right move across Live ↔ Movies ↔ Shows ↔ Ask Vesper; Left from Live and from
 * the first card of any row returns to the rail; Down from the bar lands on the first card of the
 * first row shown.
 */
@Composable
internal fun TvHomePane(
    tonight: List<TonightPick>,
    home: TvHomeData,
    discovery: HomeDiscovery,
    entryFocus: TrackedFocus,
    restoreKey: String?,
    resumeTick: Int,
    onRestored: () -> Unit,
    onAskVesper: (key: String, query: String) -> Unit,
    onResume: (key: String, WatchHistory) -> Unit,
    onChannel: (key: String, Channel) -> Unit,
    onVod: (key: String, VodItem) -> Unit,
    onEpisode: (key: String, NewEpisodePick) -> Unit,
    onExitLeft: () -> Unit,
    modifier: Modifier = Modifier,
    /** Opens the full Live TV / Movies / Series section for a filter whose Home rows are empty. */
    onOpenSection: (HomeRowFilter) -> Unit = {},
) {
    val colors = LocalNovaPalette.current
    val nowMs = remember(resumeTick, tonight) { System.currentTimeMillis() }
    val exitLeft = Modifier.onPreviewKeyEvent { event ->
        if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
            onExitLeft()
            true
        } else false
    }
    var filter by rememberSaveable { mutableStateOf(HomeRowFilter.ALL) }
    val rows = remember(filter, tonight, home, discovery) { FilteredHome.of(filter, tonight, home, discovery) }
    val firstCard = rememberTrackedFocus()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var barFocused by remember { mutableStateOf(false) }
    // Focus filters only when the viewer moved it with the D-pad inside this pane. Focus that arrives
    // from the side rail, at start-up or from a focus request passes over a pill without filtering.
    var lastPaneKeyAt by remember { mutableLongStateOf(0L) }
    val movedByKey = { android.os.SystemClock.uptimeMillis() - lastPaneKeyAt < KEY_FOCUS_WINDOW_MS }
    // Back with a filter on returns to the mixed rows. From a card (which may not exist in the mixed
    // rows) focus goes back to Ask Vesper, which does not filter.
    BackHandler(enabled = filter != HomeRowFilter.ALL) {
        filter = HomeRowFilter.ALL
        if (!barFocused) {
            scope.launch {
                listState.scrollToItem(0)
                androidx.compose.runtime.withFrameNanos { }
                runCatching { entryFocus.requestFocus() }
            }
        }
    }
    val emptyAction = rememberTrackedFocus()
    val downToContent = Modifier.focusProperties {
        down = if (!rows.isEmpty) firstCard.orDefault else emptyAction.orDefault
    }
    // Which row holds the card that Down from the bar lands on.
    val firstRow = when {
        rows.continueItems.isNotEmpty() -> "continue"
        rows.tonight.isNotEmpty() -> "tonight"
        rows.newEpisodes.isNotEmpty() -> "new_episodes"
        rows.watchlist.isNotEmpty() -> "watchlist"
        else -> "new_from_provider"
    }
    TvLazyColumn(
        modifier = modifier
            .testTag("tv_home")
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.keyCode in DPAD_KEYS) {
                    lastPaneKeyAt = android.os.SystemClock.uptimeMillis()
                }
                false
            },
        state = listState,
        // Overscan-safe: nothing touches the screen edge, and the focus scale has room to grow.
        contentPadding = PaddingValues(start = 8.dp, end = 40.dp, top = 4.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(RowGap),
    ) {
        item(key = "top_bar", contentType = "top_bar") {
            Row(
                Modifier
                    .fillMaxWidth()
                    .onFocusChanged { barFocused = it.hasFocus },
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HomeRowFilter.BUTTONS.forEach { option ->
                    FilterPill(
                        option = option,
                        active = filter == option,
                        onFocused = { if (movedByKey()) filter = option },
                        onClick = { filter = filter.toggle(option) },
                        modifier = downToContent
                            .then(if (option == HomeRowFilter.BUTTONS.first()) exitLeft else Modifier),
                    )
                }
                AskVesperBar(
                    onClick = { onAskVesper(ASK_KEY, "") },
                    modifier = Modifier
                        .weight(1f)
                        .trackedFocusRequester(entryFocus)
                        .then(downToContent)
                        .then(restoreFocus(ASK_KEY, restoreKey, resumeTick, onRestored, entryFocus.requester)),
                )
            }
        }

        // The first card of a row: Down from the bar lands here (in the first row shown), and Left
        // returns to the rail.
        fun firstOf(row: String, first: Boolean): Modifier =
            if (!first) Modifier
            else exitLeft.then(if (row == firstRow) Modifier.trackedFocusRequester(firstCard) else Modifier)

        if (rows.continueItems.isNotEmpty()) {
            item(key = "continue", contentType = "row") {
                HomeRowTitle(stringResource(R.string.tv_home_continue))
                HomeRow(restore = firstRow != "continue") {
                    items(rows.continueItems, key = { "c:" + ContinueWatchingPolicy.keyOf(it.history) + (it as? TvContinueItem.Live)?.channel?.id.orEmpty() }) { item ->
                        val key = "continue:" + ContinueWatchingPolicy.keyOf(item.history)
                        val cardModifier = restoreFocus(key, restoreKey, resumeTick, onRestored)
                            .then(firstOf("continue", item === rows.continueItems.first()))
                        when (item) {
                            is TvContinueItem.Title -> VodCard(
                                title = item.history.title,
                                posterUrl = item.history.posterUrl,
                                progress = item.history.fraction.coerceIn(0f, 1f),
                                label = continueLabel(item.history),
                                onClick = { onResume(key, item.history) },
                                modifier = cardModifier,
                            )
                            is TvContinueItem.Live -> ChannelCard(
                                channel = item.channel,
                                subtitle = item.channel.groupName,
                                label = stringResource(R.string.tv_home_live),
                                onClick = { onChannel(key, item.channel) },
                                modifier = cardModifier,
                            )
                        }
                    }
                }
            }
        }

        if (rows.tonight.isNotEmpty()) {
            item(key = "tonight", contentType = "row") {
                HomeRowTitle(stringResource(R.string.tv_home_tonight), icon = true)
                HomeRow(restore = firstRow != "tonight") {
                    items(rows.tonight, key = { tonightKey(it) }) { pick ->
                        val key = tonightKey(pick)
                        val cardModifier = restoreFocus(key, restoreKey, resumeTick, onRestored)
                            .then(firstOf("tonight", pick === rows.tonight.first()))
                        val reason = stringResource(tonightReasonLabel(pick, nowMs))
                        when (pick) {
                            is TonightPick.Live -> ChannelCard(
                                channel = pick.channel,
                                subtitle = pick.program?.title ?: pick.channel.groupName,
                                label = reason,
                                onClick = { onChannel(key, pick.channel) },
                                modifier = cardModifier,
                            )
                            is TonightPick.Vod -> VodCard(
                                title = pick.vod.title,
                                posterUrl = pick.vod.posterUrl,
                                progress = 0f,
                                label = reason,
                                onClick = { onVod(key, pick.vod) },
                                modifier = cardModifier,
                                posterKey = pick.vod.id,
                            )
                        }
                    }
                }
            }
        }

        if (rows.newEpisodes.isNotEmpty()) {
            item(key = "new_episodes", contentType = "row") {
                HomeRowTitle(stringResource(R.string.home_new_episodes))
                HomeRow(restore = firstRow != "new_episodes") {
                    items(rows.newEpisodes, key = { "e:" + it.series.id }) { pick ->
                        val key = "episodes:" + pick.series.id
                        VodCard(
                            title = pick.series.title,
                            posterUrl = pick.series.posterUrl,
                            progress = 0f,
                            label = stringResource(
                                if (pick.badge == EpisodeBadge.NEW) R.string.home_episode_new else R.string.home_episode_next,
                                pick.code,
                            ),
                            onClick = { onEpisode(key, pick) },
                            modifier = restoreFocus(key, restoreKey, resumeTick, onRestored)
                                .then(firstOf("new_episodes", pick === rows.newEpisodes.first())),
                            posterKey = pick.series.id,
                        )
                    }
                }
            }
        }

        if (rows.watchlist.isNotEmpty()) {
            item(key = "watchlist", contentType = "row") {
                HomeRowTitle(stringResource(R.string.tv_home_watchlist))
                HomeRow(restore = firstRow != "watchlist") {
                    items(rows.watchlist, key = { "w:" + it.id }) { vod ->
                        val key = "watchlist:" + vod.id
                        VodCard(
                            title = vod.title,
                            posterUrl = vod.posterUrl,
                            progress = 0f,
                            label = null,
                            onClick = { onVod(key, vod) },
                            modifier = restoreFocus(key, restoreKey, resumeTick, onRestored)
                                .then(firstOf("watchlist", vod === rows.watchlist.first())),
                            posterKey = vod.id,
                        )
                    }
                }
            }
        }

        if (rows.newFromProvider.isNotEmpty()) {
            item(key = "new_from_provider", contentType = "row") {
                HomeRowTitle(stringResource(R.string.home_new_from_provider))
                HomeRow(restore = firstRow != "new_from_provider") {
                    items(rows.newFromProvider, key = { "n:" + it.id }) { vod ->
                        val key = "new:" + vod.id
                        VodCard(
                            title = vod.title,
                            posterUrl = vod.posterUrl,
                            progress = 0f,
                            label = stringResource(if (vod.kind == VodKind.SERIES) R.string.home_filter_series else R.string.home_filter_movies),
                            onClick = { onVod(key, vod) },
                            modifier = restoreFocus(key, restoreKey, resumeTick, onRestored)
                                .then(firstOf("new_from_provider", vod === rows.newFromProvider.first())),
                            posterKey = vod.id,
                        )
                    }
                }
            }
        }

        if (rows.isEmpty) {
            item(key = "empty", contentType = "empty") {
                Column {
                    Text(
                        stringResource(if (filter == HomeRowFilter.ALL) R.string.tv_home_empty else filterEmptyMessage(filter)),
                        color = colors.muted,
                        fontSize = 15.sp,
                        modifier = Modifier.padding(start = 6.dp, top = 24.dp).testTag("tv_home_empty"),
                    )
                    // Home only lists what you watched or saved; under a filter, offer the whole
                    // section instead of a dead end ("No live channels" with 14,901 in the playlist).
                    if (filter != HomeRowFilter.ALL) {
                        Spacer(Modifier.height(14.dp))
                        FocusButton(
                            stringResource(
                                when (filter) {
                                    HomeRowFilter.LIVE -> R.string.home_filter_browse_live
                                    HomeRowFilter.SERIES -> R.string.home_filter_browse_series
                                    else -> R.string.home_filter_browse_movies
                                },
                            ),
                            onClick = { onOpenSection(filter) },
                            modifier = Modifier.padding(start = 6.dp).trackedFocusRequester(emptyAction).then(exitLeft),
                        )
                    }
                }
            }
        }
    }
}

/**
 * One horizontal row of Home cards. With [restore], focus coming back into the row returns to the
 * card that had it; the first row shown has it off, so Down from the top bar always reaches its
 * first card.
 */
@Composable
private fun HomeRow(restore: Boolean = true, content: LazyListScope.() -> Unit) {
    TvLazyRow(
        modifier = if (restore) Modifier.focusRestorer() else Modifier,
        // Room for the focused card's scale and ring on every side.
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Top,
        content = content,
    )
}

private fun tonightKey(pick: TonightPick): String = when (pick) {
    is TonightPick.Live -> "tonight:live:${pick.channel.id}:${pick.program?.id.orEmpty()}"
    is TonightPick.Vod -> "tonight:vod:${pick.vod.id}"
}

/**
 * Back from the player or the details page: the card that was opened takes focus again, once,
 * after Home resumes.
 */
@Composable
private fun restoreFocus(
    key: String,
    restoreKey: String?,
    resumeTick: Int,
    onRestored: () -> Unit,
    existing: FocusRequester? = null,
): Modifier {
    if (restoreKey != key) return Modifier
    val requester = existing ?: remember { FocusRequester() }
    var landed by remember { mutableStateOf(false) }
    LaunchedEffect(resumeTick) {
        // The screen is still settling after navigation (and the side rail asks for focus too), so
        // keep asking for a moment until focus really lands here.
        repeat(RESTORE_ATTEMPTS) {
            if (landed) return@LaunchedEffect onRestored()
            androidx.compose.runtime.withFrameNanos { }
            runCatching { requester.requestFocus() }
            kotlinx.coroutines.delay(RESTORE_RETRY_MS)
        }
        onRestored()
    }
    val watch = Modifier.onFocusChanged { if (it.isFocused) landed = true }
    return if (existing != null) watch else Modifier.focusRequester(requester).then(watch)
}

private const val RESTORE_ATTEMPTS = 12
private const val RESTORE_RETRY_MS = 60L
private const val ASK_KEY = "ask"
private const val KEY_FOCUS_WINDOW_MS = 400L
private val DPAD_KEYS = setOf(
    KeyEvent.KEYCODE_DPAD_LEFT,
    KeyEvent.KEYCODE_DPAD_RIGHT,
    KeyEvent.KEYCODE_DPAD_UP,
    KeyEvent.KEYCODE_DPAD_DOWN,
)

@Composable
private fun continueLabel(history: WatchHistory): String? {
    val episode = ContinueWatchingPolicy.episodeLabel(history)
    val remaining = when (val r = ContinueWatchingPolicy.remainingMs(history)?.let(ContinueWatchingPolicy::remaining)) {
        null -> null
        ContinueWatchingPolicy.Remaining.LessThanMinute -> stringResource(R.string.mobile_home_left_under_minute)
        is ContinueWatchingPolicy.Remaining.Minutes -> stringResource(R.string.mobile_home_left_minutes, r.minutes)
        is ContinueWatchingPolicy.Remaining.Hours ->
            if (r.minutes == 0) stringResource(R.string.mobile_home_left_hours, r.hours)
            else stringResource(R.string.mobile_home_left_hours_minutes, r.hours, r.minutes)
    }
    return listOfNotNull(episode, remaining).joinToString(" · ").ifBlank { null }
}

@Composable
private fun HomeRowTitle(text: String, icon: Boolean = false) {
    val colors = LocalNovaPalette.current
    Row(
        Modifier.padding(start = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon) {
            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = colors.accent, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, color = colors.onBackground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * One top-bar filter pill (icon + label). Taking focus applies the filter ([onFocused]); OK toggles
 * it ([onClick]: the active filter goes back to all). Active is filled gold.
 */
@Composable
private fun FilterPill(
    option: HomeRowFilter,
    active: Boolean,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalNovaPalette.current
    var focused by remember { mutableStateOf(false) }
    val fill = if (active) colors.accent else colors.surface2
    val content = when {
        active -> inkOn(colors.accent)
        focused -> colors.onBackground
        else -> colors.muted
    }
    Row(
        modifier
            .height(TopBarHeight)
            .testTag("home_filter_${option.name.lowercase()}")
            .semantics { selected = active }
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .focusHighlight(focusedScale = 1.06f, cornerRadius = 50.dp, tint = fill, unfocusedTint = if (active) fill else fill.copy(alpha = 0.6f))
            .border(1.dp, if (active || focused) colors.accent.copy(alpha = 0f) else colors.muted.copy(alpha = 0.25f), RoundedCornerShape(50))
            .dpadClickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(filterIcon(option), contentDescription = null, tint = content, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(7.dp))
        Text(
            stringResource(filterLabel(option)),
            color = content,
            fontSize = 14.sp,
            fontWeight = if (active || focused) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun AskVesperBar(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalNovaPalette.current
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier
            .height(TopBarHeight)
            .testTag("ask_vesper_bar")
            .onFocusChanged { focused = it.isFocused }
            .focusHighlight(
                focusedScale = 1.01f,
                cornerRadius = 12.dp,
                tint = colors.surface2,
                unfocusedTint = colors.surface2.copy(alpha = 0.6f),
            )
            .border(1.dp, if (focused) colors.accent else colors.muted.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
            .dpadClickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Search, contentDescription = null, tint = colors.accent, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(
            stringResource(R.string.ask_vesper_hint),
            color = if (focused) colors.onBackground else colors.muted,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        PrivateTag()
    }
}

/** "On-device · Private": the search and the picks never leave the device. */
@Composable
internal fun PrivateTag(modifier: Modifier = Modifier) {
    val colors = LocalNovaPalette.current
    Row(
        modifier
            .background(colors.accent.copy(alpha = 0.12f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Lock, contentDescription = null, tint = colors.accent, modifier = Modifier.size(12.dp))
        Spacer(Modifier.width(5.dp))
        Text(stringResource(R.string.ask_vesper_private), color = colors.accentText, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

/** A D-pad quick-try chip, used on the TV global search screen. */
@Composable
internal fun AskChip(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalNovaPalette.current
    var focused by remember { mutableStateOf(false) }
    val onTint = inkOn(colors.accent)
    Box(modifier) {
        Box(
            Modifier
                .onFocusChanged { focused = it.isFocused }
                .focusHighlight(
                    focusedScale = 1.06f,
                    cornerRadius = 50.dp,
                    tint = colors.accent,
                    unfocusedTint = colors.surface2.copy(alpha = 0.7f),
                    showBorder = false,
                )
                .border(1.dp, colors.accent.copy(alpha = if (focused) 0f else 0.45f), RoundedCornerShape(50))
                .dpadClickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Text(
                label,
                color = if (focused) onTint else colors.onBackground,
                fontSize = 14.sp,
                fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
            )
        }
    }
}

/** 2:3 poster with the title printed on it and one line of reason or progress below. */
@Composable
private fun VodCard(
    title: String,
    posterUrl: String,
    progress: Float,
    label: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    posterKey: String? = null,
) {
    val colors = LocalNovaPalette.current
    Column(Modifier.width(PosterWidth)) {
        PosterCard(
            title = title,
            year = 0,
            posterUrl = posterUrl,
            progress = progress,
            onClick = onClick,
            modifier = modifier,
            posterWidth = PosterWidth,
            titleOnPoster = true,
            posterKey = posterKey,
        )
        CardLabel(label)
    }
}

@Composable
private fun CardLabel(label: String?) {
    Text(
        label.orEmpty(),
        color = LocalNovaPalette.current.accent,
        fontSize = 11.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(start = 2.dp, top = 3.dp),
    )
}

/**
 * A live channel as a 100 × 150 dp portrait card, the same size as a poster so live and on-demand
 * cards line up: a small LIVE badge, the logo in the middle, the name and one line of programme or
 * group at the bottom, and the reason below like a poster's label.
 */
@Composable
private fun ChannelCard(
    channel: Channel,
    subtitle: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalNovaPalette.current
    Column(Modifier.width(PosterWidth)) {
        Box(
            modifier
                .width(PosterWidth)
                .height(PosterHeight)
                .focusHighlight(focusedScale = 1.05f, cornerRadius = 10.dp, tint = colors.surface2, unfocusedTint = colors.surface2.copy(alpha = 0.55f))
                .dpadClickable(onClick = onClick),
        ) {
            Text(
                stringResource(R.string.home_live_badge),
                color = colors.accentText,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .background(colors.accent.copy(alpha = 0.16f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            )
            LogoTile(
                name = channel.name,
                logoUrl = channel.logoUrl,
                logoText = channel.logoText,
                logoColor = channel.logoColor,
                size = 56.dp,
                modifier = Modifier.align(Alignment.Center).padding(bottom = 22.dp),
            )
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 7.dp),
            ) {
                Text(
                    channel.name,
                    color = colors.onBackground,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    lineHeight = 13.sp,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotBlank()) {
                    Text(subtitle, color = colors.muted, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        CardLabel(label)
    }
}

private val RowGap = 12.dp
private val TopBarHeight = 48.dp
private val PosterHeight = 150.dp
private val PosterWidth = 100.dp
