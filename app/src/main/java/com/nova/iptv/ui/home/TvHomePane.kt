package com.nova.iptv.ui.home

import android.view.KeyEvent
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.nova.iptv.R
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.VodItem
import com.nova.iptv.domain.model.WatchHistory
import com.nova.iptv.domain.model.fraction
import com.nova.iptv.domain.smart.TonightPick
import com.nova.iptv.domain.smart.TonightReason
import com.nova.iptv.nav.TvLazyColumn
import com.nova.iptv.nav.TvLazyRow
import com.nova.iptv.nav.dpadClickable
import com.nova.iptv.nav.focusHighlight
import com.nova.iptv.ui.components.LogoTile
import com.nova.iptv.ui.components.PosterCard
import com.nova.iptv.ui.theme.LocalNovaPalette
import com.nova.iptv.ui.theme.inkOn

/** The four quick-try queries shown by both global search screens when the box is empty. */
internal val AskVesperChips = listOf(
    R.string.ask_chip_90s_movies,
    R.string.ask_chip_comedy_series,
    R.string.ask_chip_live_sports,
    R.string.ask_chip_kids,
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

/**
 * The TV Home tab: Ask Vesper search, Continue Watching, Tonight and the Watchlist. Every list it
 * shows is already parental-filtered by [HomeViewModel]; channel clicks still go through the PIN
 * gate of the caller.
 *
 * Sized for a 960 × 540 dp TV screen (1080p at 320 dpi): the search bar, both the Continue
 * Watching and Tonight rows and the Watchlist heading fit on the first screen.
 *
 * @param entryFocus focus target for the search bar; the side rail moves Right into it.
 * @param onExitLeft Left from the first card of any row (or from the search bar) returns to the rail.
 */
@Composable
internal fun TvHomePane(
    tonight: List<TonightPick>,
    home: TvHomeData,
    entryFocus: FocusRequester,
    restoreKey: String?,
    resumeTick: Int,
    onRestored: () -> Unit,
    onAskVesper: (key: String, query: String) -> Unit,
    onResume: (key: String, WatchHistory) -> Unit,
    onChannel: (key: String, Channel) -> Unit,
    onVod: (key: String, VodItem) -> Unit,
    onExitLeft: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalNovaPalette.current
    val nowMs = remember(resumeTick, tonight) { System.currentTimeMillis() }
    val exitLeft = Modifier.onPreviewKeyEvent { event ->
        if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
            onExitLeft()
            true
        } else false
    }
    TvLazyColumn(
        modifier = modifier.testTag("tv_home"),
        // Overscan-safe: nothing touches the screen edge, and the focus scale has room to grow.
        contentPadding = PaddingValues(start = 8.dp, end = 40.dp, top = 4.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(RowGap),
    ) {
        item(key = "ask", contentType = "ask") {
            AskVesperBar(
                onClick = { onAskVesper(ASK_KEY, "") },
                modifier = Modifier.focusRequester(entryFocus)
                    .then(restoreFocus(ASK_KEY, restoreKey, resumeTick, onRestored, entryFocus))
                    .then(exitLeft),
            )
        }

        if (home.continueItems.isNotEmpty()) {
            item(key = "continue", contentType = "row") {
                HomeRowTitle(stringResource(R.string.tv_home_continue))
                HomeRow {
                    items(home.continueItems, key = { "c:" + ContinueWatchingPolicy.keyOf(it.history) + (it as? TvContinueItem.Live)?.channel?.id.orEmpty() }) { item ->
                        val key = "continue:" + ContinueWatchingPolicy.keyOf(item.history)
                        val first = item === home.continueItems.first()
                        val cardModifier = restoreFocus(key, restoreKey, resumeTick, onRestored)
                            .then(if (first) exitLeft else Modifier)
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

        if (tonight.isNotEmpty()) {
            item(key = "tonight", contentType = "row") {
                HomeRowTitle(stringResource(R.string.tv_home_tonight), icon = true)
                HomeRow {
                    items(tonight, key = { tonightKey(it) }) { pick ->
                        val key = tonightKey(pick)
                        val cardModifier = restoreFocus(key, restoreKey, resumeTick, onRestored)
                            .then(if (pick === tonight.first()) exitLeft else Modifier)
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

        if (home.watchlist.isNotEmpty()) {
            item(key = "watchlist", contentType = "row") {
                HomeRowTitle(stringResource(R.string.tv_home_watchlist))
                HomeRow {
                    items(home.watchlist, key = { "w:" + it.id }) { vod ->
                        val key = "watchlist:" + vod.id
                        VodCard(
                            title = vod.title,
                            posterUrl = vod.posterUrl,
                            progress = 0f,
                            label = null,
                            onClick = { onVod(key, vod) },
                            modifier = restoreFocus(key, restoreKey, resumeTick, onRestored)
                                .then(if (vod === home.watchlist.first()) exitLeft else Modifier),
                            posterKey = vod.id,
                        )
                    }
                }
            }
        }

        if (home.continueItems.isEmpty() && tonight.isEmpty() && home.watchlist.isEmpty()) {
            item(key = "empty", contentType = "empty") {
                Text(
                    stringResource(R.string.tv_home_empty),
                    color = colors.muted,
                    fontSize = 15.sp,
                    modifier = Modifier.padding(start = 6.dp, top = 24.dp),
                )
            }
        }
    }
}

/** One horizontal row of Home cards; focus comes back to the card that had it. */
@Composable
private fun HomeRow(content: LazyListScope.() -> Unit) {
    TvLazyRow(
        modifier = Modifier.focusRestorer(),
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

@Composable
private fun AskVesperBar(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalNovaPalette.current
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier
            .fillMaxWidth()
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
            .padding(horizontal = 16.dp, vertical = 10.dp),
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
        Text(stringResource(R.string.ask_vesper_private), color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Medium)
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
        Text(
            label.orEmpty(),
            color = colors.accent,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 2.dp, top = 3.dp),
        )
    }
}

/** 16:9 landscape channel card: logo in the frame, name and "reason · subtitle" below. */
@Composable
private fun ChannelCard(
    channel: Channel,
    subtitle: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalNovaPalette.current
    Column(Modifier.width(ChannelCardWidth)) {
        Box(
            modifier
                .width(ChannelCardWidth)
                .height(ChannelCardHeight)
                .focusHighlight(focusedScale = 1.05f, cornerRadius = 10.dp, tint = colors.surface2, unfocusedTint = colors.surface2.copy(alpha = 0.55f))
                .dpadClickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            LogoTile(
                name = channel.name,
                logoUrl = channel.logoUrl,
                logoText = channel.logoText,
                logoColor = channel.logoColor,
                size = 64.dp,
            )
        }
        Spacer(Modifier.height(5.dp))
        Text(channel.name, color = colors.onBackground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = colors.accent, fontSize = 11.sp, maxLines = 1)
            if (subtitle.isNotBlank()) {
                Text(
                    " · $subtitle",
                    color = colors.muted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private val RowGap = 12.dp
private val PosterWidth = 100.dp
private val ChannelCardWidth = 196.dp
private val ChannelCardHeight = 110.dp
