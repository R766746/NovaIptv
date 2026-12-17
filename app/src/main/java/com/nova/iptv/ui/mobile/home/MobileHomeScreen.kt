package com.nova.iptv.ui.mobile.home

import com.nova.iptv.domain.smart.TonightPick
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.HomeCategory
import com.nova.iptv.domain.model.*
import com.nova.iptv.ui.home.HomeUiState

import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import com.nova.iptv.R
import com.nova.iptv.ui.mobile.components.MobileRatingBadge
import com.nova.iptv.ui.mobile.vod.MobileTrailerOverlay
import com.nova.iptv.ui.theme.MobileDimens
import com.nova.iptv.ui.mobile.rememberMobileHaptics
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Tv
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlin.math.absoluteValue
import com.nova.iptv.domain.model.WatchHistory
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import com.nova.iptv.core.perf.LowRam
import com.nova.iptv.core.util.TimeFmt
import com.nova.iptv.ui.home.HomeHeroKind
import com.nova.iptv.ui.home.HeroTrailerPolicy
import com.nova.iptv.ui.home.HeroTrailerUi
import com.nova.iptv.ui.home.HomeHeroSlide
import com.nova.iptv.ui.home.ContinueWatchingPolicy
import com.nova.iptv.ui.home.HomeDiscovery
import com.nova.iptv.ui.home.filterEmptyMessage
import com.nova.iptv.ui.home.filterIcon
import com.nova.iptv.ui.home.filterLabel
import com.nova.iptv.ui.home.tonightRow
import com.nova.iptv.domain.smart.EpisodeBadge
import com.nova.iptv.domain.smart.HomeRowFilter
import com.nova.iptv.domain.smart.NewEpisodePick
import com.nova.iptv.ui.home.HomeRail
import com.nova.iptv.ui.home.HomeRecording
import com.nova.iptv.ui.home.UpNext
import com.nova.iptv.ui.mobile.parental.MobileParentalPolicy
import com.nova.iptv.ui.mobile.parental.asLockSettings
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged

/** Hero auto-advance interval; only used when the pager holds more than one slide. */
private const val HERO_ADVANCE_MS = 6_000L

/** Channels the live rail asks for EPG in one batch — about one screen of cards. */
private const val RAIL_EPG_PREFETCH = 12

@Composable
fun MobilePillTab(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(50))
            .background(
                if (selected) MaterialTheme.colorScheme.primary 
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            )
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
        )
    }
}

/**
 * Brand + search. Settings lives in the bottom navigation bar, so there is no gear here: the
 * top-right corner stays a single, unambiguous action.
 */
@Composable
fun MobileHomeTopBar(
    onSearchClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(MobileDimens.TopBarHeight),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        // App Logo / Title
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary, // Using accent color for brand
        )
        
        IconButton(
            onClick = onSearchClick,
            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = stringResource(R.string.mobile_search_action),
                tint = MaterialTheme.colorScheme.onBackground,
            )
        }
    }
}

/**
 * Spotlight pager. Slides are resolved by the ViewModel from what the viewer actually did
 * (resume → live → new title); the old single "poster of movies[0]" hero is only kept as the
 * caller-side fallback when no slides could be built yet.
 */
@Composable
fun MobileHomeHeroPager(
    slides: List<HomeHeroSlide>,
    onVodClick: (VodItem) -> Unit,
    onChannelClick: (Channel) -> Unit,
    onHistoryClick: (WatchHistory) -> Unit,
    timeLabel: (HomeHeroSlide) -> String? = { null },
    showTrailer: (HomeHeroSlide) -> Boolean = { false },
    onTrailerClick: (HomeHeroSlide) -> Unit = {},
    paused: Boolean = false,
    modifier: Modifier = Modifier,
) {
    if (slides.isEmpty()) return

    val pagerState = rememberPagerState(pageCount = { slides.size })
    // Auto-advance is a nicety, never a data cost: one slide stays put on low-RAM devices.
    val autoAdvance = slides.size > 1 && !LowRam.isLowRam && !paused
    LaunchedEffect(autoAdvance, pagerState, slides.size) {
        if (!autoAdvance) return@LaunchedEffect
        while (true) {
            delay(HERO_ADVANCE_MS)
            if (!pagerState.isScrollInProgress) {
                pagerState.animateScrollToPage((pagerState.currentPage + 1) % slides.size)
            }
        }
    }

    Column(modifier = modifier) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            val slide = slides[page]
            MobileHomeHeroSlideCard(
                slide = slide,
                timeLabel = timeLabel(slide),
                trailerOffered = showTrailer(slide),
                onTrailerClick = { onTrailerClick(slide) },
                onClick = {
                    when (slide.kind) {
                        HomeHeroKind.RESUME -> slide.history?.let(onHistoryClick)
                        HomeHeroKind.LIVE -> slide.channel?.let(onChannelClick)
                        HomeHeroKind.FEATURED -> slide.vod?.let(onVodClick)
                    }
                },
            )
        }

        if (slides.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                slides.indices.forEach { index ->
                    val selected = pagerState.currentPage == index
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .size(if (selected) 8.dp else 6.dp)
                            .clip(CircleShape)
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.3f)
                            ),
                    )
                }
            }
        }
    }
}

// The CTA row can hold three buttons; on a narrow phone the row wraps rather than squeezing a label
// onto a second line (the defect the detail screen's two weighted buttons had).
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MobileHomeHeroSlideCard(
    slide: HomeHeroSlide,
    timeLabel: String?,
    trailerOffered: Boolean,
    onTrailerClick: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val mobileHaptics = rememberMobileHaptics()
    val primaryLabel = when (slide.kind) {
        HomeHeroKind.RESUME -> stringResource(R.string.mobile_home_resume)
        HomeHeroKind.LIVE -> stringResource(R.string.mobile_home_watch_live)
        HomeHeroKind.FEATURED -> stringResource(R.string.mobile_home_play)
    }
    val secondaryLabel = when (slide.kind) {
        HomeHeroKind.LIVE -> null
        else -> stringResource(R.string.mobile_home_details)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 10f)
            .clickable { onClick() }
    ) {
        // Gradients first: a channel slide has a logo, not a backdrop, and a failed image must
        // still leave a readable card instead of an empty box.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.surfaceVariant,
                            MaterialTheme.colorScheme.background,
                        )
                    )
                )
        )

        if (slide.imageUrl.isNotBlank()) {
            AsyncImage(
                model = slide.imageUrl,
                contentDescription = slide.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            MaterialTheme.colorScheme.background.copy(alpha = 0.6f),
                            MaterialTheme.colorScheme.background
                        ),
                        startY = 50f
                    )
                )
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(MobileDimens.ScreenPad),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (slide.badge.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.primary)
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = slide.badge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }

            Text(
                text = slide.title,
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            if (slide.subtitle.isNotBlank()) {
                Text(
                    text = slide.subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.LightGray,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Live slides name the programme window so "Watch live" says what is on right now.
            if (!timeLabel.isNullOrBlank()) {
                Text(
                    text = timeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.75f),
                    maxLines = 1,
                )
            }

            slide.progress?.let { progress ->
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth(0.72f)
                        .height(3.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = Color.White.copy(alpha = 0.3f),
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = {
                        mobileHaptics.confirm()
                        onClick()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = primaryLabel)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(primaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (secondaryLabel != null) {
                    TextButton(onClick = {
                        mobileHaptics.tick()
                        onClick()
                    }) {
                        Text(secondaryLabel, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                // Only while the opt-in is on and the slide names a catalog title.
                if (trailerOffered) {
                    TextButton(onClick = {
                        mobileHaptics.tick()
                        onTrailerClick()
                    }) {
                        Text(
                            text = stringResource(R.string.mobile_home_trailer),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/**
 * "Up next": a single actionable card, not a browse row — the episode that follows the last one the
 * viewer finished. Tapping it plays that episode; the series detail screen is one tap away from the
 * player, so there is no second action here.
 */
@Composable
fun MobileUpNextCard(
    upNext: UpNext,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Providers do not always number their episodes; "Up next · S0E0" would be worse than nothing.
    val numbered = upNext.episode.season > 0 && upNext.episode.episode > 0
    val label = if (numbered) {
        stringResource(R.string.mobile_home_up_next) + " · " +
            stringResource(R.string.mobile_home_season_episode, upNext.episode.season, upNext.episode.episode)
    } else {
        stringResource(R.string.mobile_home_up_next)
    }

    ElevatedCard(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = MobileDimens.ScreenPadX),
        shape = RoundedCornerShape(MobileDimens.CardRadius),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(84.dp)
                    .height(112.dp)
                    .clip(RoundedCornerShape(MobileDimens.CardRadius))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
            ) {
                if (upNext.posterUrl.isNotBlank()) {
                    AsyncImage(
                        model = upNext.posterUrl,
                        contentDescription = upNext.seriesTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = upNext.episode.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = upNext.seriesTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Button(
                    onClick = onClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = stringResource(R.string.mobile_home_play))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.mobile_home_play))
                }
            }
        }
    }
}

/** Shared rail header: one place decides the title style and the "See all" affordance. */
@Composable
private fun MobileHomeRailHeader(
    title: String,
    onSeeAll: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = MobileDimens.ScreenPadX),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
        )
        if (onSeeAll != null) {
            TextButton(onClick = onSeeAll) {
                Text(
                    text = stringResource(R.string.mobile_home_see_all),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/** Hero placeholder: same footprint as a real slide, so the first row never jumps. */
@Composable
private fun MobileHomeHeroSkeleton(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 10f)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        MaterialTheme.colorScheme.background,
                    )
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.mobile_home_loading),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
        )
    }
}

/** First run: Home is reachable with no playlist (e.g. the last source was deleted). */
@Composable
private fun MobileHomeFirstRunCard(
    onAddPlaylist: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = MobileDimens.ScreenPadX)
            .clip(RoundedCornerShape(MobileDimens.CardRadius))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .padding(MobileDimens.ScreenPadY),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.mobile_home_first_run_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = stringResource(R.string.mobile_home_first_run_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f),
        )
        Button(onClick = onAddPlaylist) {
            Text(stringResource(R.string.mobile_home_first_run_add))
        }
    }
}

/**
 * A refresh that failed used to be invisible here (only the settings screen rendered
 * `_syncProgress`), which made a broken provider look like an empty library.
 */
@Composable
private fun MobileHomeSyncBanner(
    progress: ImportProgress,
    onReview: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = MobileDimens.ScreenPadX)
            .clip(RoundedCornerShape(MobileDimens.CardRadius))
            .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.mobile_home_sync_failed),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Text(
                text = progress.message.ifBlank { progress.userMessage() },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        TextButton(onClick = onReview) {
            Text(stringResource(R.string.mobile_home_sync_review), color = MaterialTheme.colorScheme.onErrorContainer)
        }
        IconButton(onClick = onDismiss) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.mobile_home_sync_dismiss),
                tint = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
    }
}

@Composable
fun MobileContinueWatchingRail(
    historyItems: List<WatchHistory>,
    onClick: (WatchHistory) -> Unit,
    onRemove: (WatchHistory) -> Unit = {},
    modifier: Modifier = Modifier,
    /** The Home filter: Live shows [liveChannels], Movies / Shows the titles of that kind. */
    filter: HomeRowFilter = HomeRowFilter.ALL,
    liveChannels: List<Channel> = emptyList(),
    liveCard: @Composable (Channel) -> Unit = {},
) {
    val titles = if (filter == HomeRowFilter.LIVE) emptyList() else historyItems.filter { filter.matches(it) }
    val live = if (filter == HomeRowFilter.LIVE) liveChannels else emptyList()
    if (titles.isEmpty() && live.isEmpty()) return

    // Long press opens this; the card itself is a swipe-hostile place for the gesture (the rail is a
    // horizontal scroller, so a horizontal drag belongs to the row, not the card).
    val pendingRemoval = remember { mutableStateOf<WatchHistory?>(null) }

    Column(modifier = modifier) {
        Text(
            text = stringResource(R.string.mobile_home_continue_watching),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = MobileDimens.ScreenPadX),
        )
        Spacer(modifier = Modifier.height(10.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = MobileDimens.ScreenPadX),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(live, key = { "live:" + it.id }) { channel -> liveCard(channel) }
            items(titles, key = { it.id }) { item ->
                MobileContinueWatchingCard(
                    history = item,
                    onClick = { onClick(item) },
                    onLongClick = { pendingRemoval.value = item }
                )
            }
        }
    }

    val removal = pendingRemoval.value
    if (removal != null) {
        AlertDialog(
            onDismissRequest = { pendingRemoval.value = null },
            title = {
                Text(
                    text = stringResource(R.string.mobile_home_continue_remove_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.mobile_home_continue_remove_message, removal.title),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingRemoval.value = null
                        onRemove(removal)
                    }
                ) {
                    Text(stringResource(R.string.mobile_home_continue_remove_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemoval.value = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
/**
 * The Home filter bar: Live / Movies / Shows (icon + label). Tapping one filters every section
 * below it; tapping the selected one again shows everything.
 */
@Composable
fun MobileHomeFilterBar(selected: HomeRowFilter, onSelect: (HomeRowFilter) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.padding(horizontal = MobileDimens.ScreenPadX),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        HomeRowFilter.BUTTONS.forEach { option ->
            val label = stringResource(filterLabel(option))
            androidx.compose.material3.FilterChip(
                selected = selected == option,
                onClick = { onSelect(selected.toggle(option)) },
                label = { Text(label, maxLines = 1) },
                leadingIcon = {
                    Icon(filterIcon(option), contentDescription = null, modifier = Modifier.size(18.dp))
                },
                modifier = Modifier.testTag("mobile_filter_${option.name.lowercase()}"),
            )
        }
    }
}

/** A "New Episodes" card: the series poster with "New · S02E05" / "Next · S02E05" under it. */
@Composable
fun MobileNewEpisodeCard(pick: NewEpisodePick, onClick: () -> Unit) {
    Column(modifier = Modifier.width(MobileDimens.PosterWidth)) {
        MobileVodCard(vod = pick.series, onClick = onClick)
        Text(
            text = stringResource(
                if (pick.badge == EpisodeBadge.NEW) R.string.home_episode_new else R.string.home_episode_next,
                pick.code,
            ),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
fun MobileContinueWatchingCard(
    history: WatchHistory,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    // "S2E5 · 12 min left" for an episode, "12 min left" for a film, empty when the row knows
    // neither — the endpoint, not the raw progress, is what a viewer decides with.
    val episode = ContinueWatchingPolicy.episodeLabel(history)
    val remainingText = when (val remaining = ContinueWatchingPolicy.remainingMs(history)?.let(ContinueWatchingPolicy::remaining)) {
        null -> null
        ContinueWatchingPolicy.Remaining.LessThanMinute -> stringResource(R.string.mobile_home_left_under_minute)
        is ContinueWatchingPolicy.Remaining.Minutes -> stringResource(R.string.mobile_home_left_minutes, remaining.minutes)
        is ContinueWatchingPolicy.Remaining.Hours ->
            if (remaining.minutes == 0) stringResource(R.string.mobile_home_left_hours, remaining.hours)
            else stringResource(R.string.mobile_home_left_hours_minutes, remaining.hours, remaining.minutes)
    }
    val detail = listOfNotNull(episode, remainingText).joinToString(" · ")

    ElevatedCard(
        modifier = modifier
            .width(160.dp)
            .height(100.dp)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = RoundedCornerShape(MobileDimens.CardRadius)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = history.posterUrl,
                contentDescription = if (detail.isBlank()) history.title else "${history.title}, $detail",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.9f)),
                            startY = 50f
                        )
                    )
            )

            LinearProgressIndicator(
                progress = { history.fraction },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(3.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = Color.White.copy(alpha = 0.3f),
            )
            
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp)
                    .padding(bottom = 2.dp)
            ) {
                Text(
                    text = history.title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (detail.isNotBlank()) {
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.LightGray,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * True while a gated rail has nothing to show *yet*: its gate is still shut, or its page is in
 * flight. A settled rail with no items is genuinely empty and stays hidden, exactly as before.
 */
private fun railPending(items: LazyPagingItems<*>, open: Boolean): Boolean =
    items.itemCount == 0 && (!open || items.loadState.refresh is LoadState.Loading)

/**
 * The strip a rail shows while its page is not there yet. Reserving it is not cosmetic: a rail that
 * is not composed never reports itself visible, so hiding a not-yet-collected rail would keep its own
 * data gate shut for good.
 */
@Composable
private fun MobileRailPlaceholder(cardWidth: Dp, cardHeight: Dp) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = MobileDimens.ScreenPadX),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        repeat(3) {
            Box(
                modifier = Modifier
                    .width(cardWidth)
                    .height(cardHeight)
                    .clip(RoundedCornerShape(12.dp))
                    .border(BorderStroke(1.dp, Color(0x1FFFFFFF)), RoundedCornerShape(12.dp))
            ) {
                MobilePosterShimmer()
            }
        }
    }
}

@Composable
fun MobileHomeScreen(
    state: HomeUiState,
    liveChannels: LazyPagingItems<Channel>,
    movies: LazyPagingItems<VodItem>,
    series: LazyPagingItems<VodItem>,
    myList: LazyPagingItems<VodItem>,
    genreMovies: LazyPagingItems<VodItem>,
    genreSeries: LazyPagingItems<VodItem>,
    playlistSync: ImportProgress? = null,
    /** "New Episodes" and "New from Provider" (local data only, parental-filtered). */
    discovery: HomeDiscovery = HomeDiscovery(),
    /** Recently watched live channels, for the Live TV filter on Continue Watching. */
    continueLive: List<Channel> = emptyList(),
    /** Saved titles (both kinds), for My List under the Movies / Shows filter. */
    watchlist: List<VodItem> = emptyList(),
    onNewEpisodeClick: (NewEpisodePick) -> Unit = {},
    onChannelClick: (Channel) -> Unit = {},
    onVodClick: (VodItem) -> Unit = {},
    onHistoryClick: (WatchHistory) -> Unit = {},
    onRemoveHistory: (WatchHistory) -> Unit = {},
    onRailsVisible: (Collection<String>) -> Unit = {},
    onRecordingClick: (HomeRecording) -> Unit = {},
    onOpenRecordings: () -> Unit = {},
    onSearchClick: () -> Unit = {},
    onSeeAll: (HomeCategory) -> Unit = {},
    onAddPlaylist: () -> Unit = {},
    onUpNextClick: (UpNext) -> Unit = {},
    onReviewSync: () -> Unit = {},
    onDismissSync: () -> Unit = {},
    onPrefetchEpg: (List<String>) -> Unit = {},
    onRequestPersonalisedRails: () -> Unit = {},
    // Spotlight trailer (opt-in): the source being played, or the results page fallback.
    heroTrailer: HeroTrailerUi = HeroTrailerUi(),
    onHeroTrailer: (HomeHeroSlide) -> Unit = {},
    onHeroTrailerFailed: () -> Unit = {},
    onCloseHeroTrailer: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        // The trailer overlay is a full-screen sibling of the scrolling column, exactly how the
        // detail screen hosts it, so both entry points behave the same way.
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Persistent Top Bar
                MobileHomeTopBar(
                    onSearchClick = onSearchClick,
                    modifier = Modifier.padding(horizontal = MobileDimens.ScreenPadX)
                )

                // The spotlight and the personalised rails are resolved only when a phone Home exists,
                // so the shared (TV) ViewModel never pays for them.
                LaunchedEffect(Unit) { onRequestPersonalisedRails() }

                // Rails are collected only when they come near the viewport. The list is the only thing
                // that knows what "near" means, so it reports the keys it can see and the ViewModel
                // latches them open; a rail that never opens stays a strip, never a query.
                val listState = rememberLazyListState()
                LaunchedEffect(listState, onRailsVisible) {
                    snapshotFlow { listState.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? String } }
                        .distinctUntilChanged()
                        .collect { keys -> onRailsVisible(keys) }
                }

                // Live / Movies / Shows: one filter for every section below the spotlight.
                var homeFilter by rememberSaveable { mutableStateOf(HomeRowFilter.ALL) }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().weight(1f),
                    contentPadding = PaddingValues(bottom = MobileDimens.ScreenPadY),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    if (state.firstRun) {
                        item(key = "first-run") {
                            MobileHomeFirstRunCard(onAddPlaylist = onAddPlaylist)
                        }
                    }

                    if (playlistSync != null && playlistSync.stage == ImportProgress.Stage.ERROR) {
                        item(key = "sync-error") {
                            MobileHomeSyncBanner(
                                progress = playlistSync,
                                onReview = onReviewSync,
                                onDismiss = onDismissSync,
                            )
                        }
                    }

                    // Spotlight. `movies[0]` survives only as the fallback for libraries whose hero
                    // could not be resolved yet, so the screen never loses its top card.
                    val lockSettings = state.settings.asLockSettings()
                    val heroSlides = MobileParentalPolicy.filterHeroSlides(state.heroSlides, lockSettings)
                    val fallbackHero = if (movies.itemCount > 0) {
                        movies[0]?.takeIf { !lockSettings.parentalEnabled || !MobileParentalPolicy.isVodLocked(it, lockSettings) }?.let { vod ->
                            listOf(
                                HomeHeroSlide(
                                    id = "fallback:${vod.id}",
                                    kind = HomeHeroKind.FEATURED,
                                    title = vod.title,
                                    subtitle = vod.genres.take(2).joinToString(", "),
                                    imageUrl = vod.backdropUrl.ifEmpty { vod.posterUrl },
                                    vod = vod,
                                ),
                            )
                        }
                    } else null
                    val slides = if (heroSlides.isNotEmpty()) heroSlides else fallbackHero.orEmpty()
                    when {
                        slides.isNotEmpty() -> item(key = "hero") {
                            MobileHomeHeroPager(
                                slides = slides,
                                onVodClick = onVodClick,
                                onChannelClick = onChannelClick,
                                onHistoryClick = onHistoryClick,
                                timeLabel = { slide ->
                                    slide.channel
                                        ?.let { channel -> state.nowNext[channel.id]?.now }
                                        ?.let { program ->
                                            val start = TimeFmt.clock(program.startMs, state.settings.clock24h)
                                            val end = TimeFmt.clock(program.endMs, state.settings.clock24h)
                                            "$start – $end"
                                        }
                                },
                                showTrailer = { slide ->
                                    HeroTrailerPolicy.offered(slide, state.settings.heroTrailers)
                                },
                                onTrailerClick = onHeroTrailer,
                                paused = heroTrailer.visible,
                                modifier = Modifier.padding(bottom = MobileDimens.SpacingSm),
                            )
                        }
                        state.isLoading -> item(key = "hero-skeleton") { MobileHomeHeroSkeleton() }
                    }

                    if (!state.firstRun) {
                        item(key = "home-filter") {
                            MobileHomeFilterBar(
                                selected = homeFilter,
                                onSelect = { homeFilter = it },
                                modifier = Modifier.padding(bottom = MobileDimens.SpacingSm),
                            )
                        }
                    }

                    // Continue Watching — the first row after the spotlight, never below the rails.
                    // Newest row per series, so an evening of episodes is one card with the episode it
                    // points at, not three cards for the same series.
                    val continueRail = ContinueWatchingPolicy.rail(
                        MobileParentalPolicy.filterHistory(state.history, lockSettings)
                    )
                    val continueShown = if (homeFilter == HomeRowFilter.LIVE) continueLive.isNotEmpty()
                    else continueRail.any { homeFilter.matches(it) }
                    if (continueShown) {
                        item(key = "continue") {
                            MobileContinueWatchingRail(
                                historyItems = continueRail,
                                onClick = onHistoryClick,
                                onRemove = onRemoveHistory,
                                filter = homeFilter,
                                liveChannels = continueLive,
                                liveCard = { channel ->
                                    MobileChannelCard(
                                        channel = channel,
                                        now = state.nowNext[channel.id]?.now,
                                        clock24h = state.settings.clock24h,
                                        onClick = { onChannelClick(channel) },
                                    )
                                },
                            )
                        }
                    }

                    // Up next — one row, immediately after Continue Watching: after finishing an
                    // episode this is the only thing the viewer wants to do.
                    state.upNext?.takeIf { homeFilter.includesSeries }?.let { upNext ->
                        item(key = "up-next") {
                            MobileUpNextCard(upNext = upNext, onClick = { onUpNextClick(upNext) })
                        }
                    }

                    // New Episodes: the next unwatched episode of series this viewer follows, from
                    // local data only. Already parental-filtered.
                    if (!state.firstRun && homeFilter.includesSeries && discovery.newEpisodes.isNotEmpty()) {
                        item(key = "new-episodes") {
                            Column {
                                MobileHomeRailHeader(title = stringResource(R.string.home_new_episodes))
                                Spacer(modifier = Modifier.height(10.dp))
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = MobileDimens.ScreenPadX),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(discovery.newEpisodes, key = { it.series.id }) { pick ->
                                        MobileNewEpisodeCard(pick = pick, onClick = { onNewEpisodeClick(pick) })
                                    }
                                }
                            }
                        }
                    }

                    // My List — movies and series in one rail, since the watchlist is one list.
                    val myListPending = railPending(myList, HomeRail.MY_LIST in state.openRails)
                    val savedOfKind = watchlist.filter { homeFilter.matches(it.kind) }
                    if (!state.firstRun && (homeFilter == HomeRowFilter.MOVIES || homeFilter == HomeRowFilter.SERIES) && savedOfKind.isNotEmpty()) {
                        item(key = "my-list-filtered") {
                            Column {
                                MobileHomeRailHeader(title = stringResource(R.string.mobile_home_my_list))
                                Spacer(modifier = Modifier.height(10.dp))
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = MobileDimens.ScreenPadX),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(savedOfKind, key = { it.id }) { item ->
                                        MobileVodCard(vod = item, onClick = { onVodClick(item) })
                                    }
                                }
                            }
                        }
                    }
                    // Reserve the placeholder only when the watchlist has titles: an empty watchlist otherwise
                    // showed three blank cards under "My List".
                    if (!state.firstRun && homeFilter == HomeRowFilter.ALL && (myList.itemCount > 0 || (myListPending && watchlist.isNotEmpty()))) {
                        item(key = "my-list") {
                            Column {
                                MobileHomeRailHeader(
                                    title = stringResource(R.string.mobile_home_my_list),
                                    onSeeAll = { onSeeAll(HomeCategory.MOVIES) },
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                if (myList.itemCount == 0) {
                                    MobileRailPlaceholder(
                                        cardWidth = MobileDimens.PosterWidth,
                                        cardHeight = MobileDimens.PosterHeight,
                                    )
                                }
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = MobileDimens.ScreenPadX),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(
                                        count = myList.itemCount,
                                        key = myList.itemKey { it.id },
                                        contentType = myList.itemContentType { "vod" },
                                    ) { index ->
                                        val item = myList[index]
                                        if (item != null) {
                                            MobileVodCard(vod = item, onClick = { onVodClick(item) })
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Live Now. A rail whose page has arrived and is empty is hidden rather than shown
                    // as a bare header; a rail that has not been collected yet keeps its strip.
                    val livePending = railPending(liveChannels, HomeRail.LIVE in state.openRails)
                    if (!state.firstRun && homeFilter.includesLive && (liveChannels.itemCount > 0 || livePending)) {
                    item(key = "live") {
                        Column {
                            MobileHomeRailHeader(
                                title = stringResource(R.string.mobile_home_live_now),
                                onSeeAll = { onSeeAll(HomeCategory.LIVE) },
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            if (liveChannels.itemCount == 0) {
                                MobileRailPlaceholder(
                                    cardWidth = MobileDimens.ChannelCardWidth,
                                    cardHeight = MobileDimens.ChannelCardHeight,
                                )
                            }
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = MobileDimens.ScreenPadX),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(
                                    count = liveChannels.itemCount,
                                    key = liveChannels.itemKey { it.id },
                                    contentType = liveChannels.itemContentType { "channel" },
                                ) { index ->
                                    val channel = liveChannels[index]
                                    if (channel != null) {
                                        // Keyed by channel id: that is how `nowNext` is filled and how the
                                        // TV panes read it. Looking it up by `epgId` silently missed every
                                        // channel whose guide id differs from its own id.
                                        val nowProgram = state.nowNext[channel.id]?.now
                                        MobileChannelCard(
                                            channel = channel,
                                            now = nowProgram,
                                            recording = nowProgram != null &&
                                                nowProgram.id in state.activeRecordingProgramIds,
                                            clock24h = state.settings.clock24h,
                                            onClick = { onChannelClick(channel) },
                                        )
                                    }
                                }
                            }
                            // The phone has no focus events to drive EPG lookups (TV uses them), so the
                            // rail asks for its first cards in one batch while it is on screen.
                            LaunchedEffect(liveChannels.itemCount, state.playlistId) {
                                val ids = (0 until minOf(liveChannels.itemCount, RAIL_EPG_PREFETCH))
                                    .mapNotNull { index -> liveChannels.peek(index)?.id }
                                if (ids.isNotEmpty()) onPrefetchEpg(ids)
                            }
                        }
                    }
                    }

                    // "Tonight for you": on-device picks from the guide and the catalogue, ranked by this
                    // viewer's history. Already parental-filtered; hidden when there is nothing to show.
                    // My List (shown under All) already lists saved titles; Tonight should not repeat them.
                    val savedIds = if (homeFilter == HomeRowFilter.ALL) watchlist.mapTo(HashSet()) { it.id } else emptySet()
                    val picks = tonightRow(
                        state.tonight.filterNot { it is TonightPick.Vod && it.vod.id in savedIds },
                        homeFilter,
                    )
                    if (!state.firstRun && picks.isNotEmpty()) {
                        item(key = "tonight") {
                            Column {
                                MobileHomeRailHeader(title = stringResource(R.string.mobile_home_tonight))
                                Spacer(modifier = Modifier.height(10.dp))
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = MobileDimens.ScreenPadX),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(
                                        picks,
                                        key = { pick ->
                                            when (pick) {
                                                is TonightPick.Live -> "live:${pick.channel.id}:${pick.program?.id.orEmpty()}"
                                                is TonightPick.Vod -> "vod:${pick.vod.id}"
                                            }
                                        },
                                    ) { pick ->
                                        when (pick) {
                                            is TonightPick.Live -> MobileChannelCard(
                                                channel = pick.channel,
                                                now = pick.program,
                                                recording = pick.program?.id?.let { it in state.activeRecordingProgramIds } == true,
                                                clock24h = state.settings.clock24h,
                                                onClick = { onChannelClick(pick.channel) },
                                            )
                                            is TonightPick.Vod -> MobileVodCard(vod = pick.vod, onClick = { onVodClick(pick.vod) })
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // "Because you watched …" — the row names its seed so the reason is visible.
                    val because = state.becauseYouWatched
                    val becauseItems = because?.items.orEmpty().filter { homeFilter.matches(it.kind) }
                    if (because != null && becauseItems.isNotEmpty()) {
                        item(key = "because") {
                            Column {
                                MobileHomeRailHeader(
                                    title = stringResource(
                                        R.string.mobile_home_because_you_watched,
                                        because.seedTitle,
                                    ),
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = MobileDimens.ScreenPadX),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(becauseItems, key = { it.id }) { item ->
                                        MobileVodCard(vod = item, onClick = { onVodClick(item) })
                                    }
                                }
                            }
                        }
                    }

                    // New from Provider: the newest movies and series, newest first. A first import's
                    // shared timestamp is ignored, so an M3U library is not "all new". Parental-filtered.
                    val newTitles = discovery.newFromProvider.filter { homeFilter.matches(it.kind) }
                    if (!state.firstRun && newTitles.isNotEmpty()) {
                        item(key = "new-on-provider") {
                            Column {
                                MobileHomeRailHeader(title = stringResource(R.string.home_new_from_provider))
                                Spacer(modifier = Modifier.height(10.dp))
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = MobileDimens.ScreenPadX),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(newTitles, key = { it.id }) { vod ->
                                        MobileVodCard(vod = vod, onClick = { onVodClick(vod) })
                                    }
                                }
                            }
                        }
                    }

                    // Movies
                    val moviesPending = railPending(movies, HomeRail.MOVIES in state.openRails)
                    if (!state.firstRun && homeFilter.includesMovies && (movies.itemCount > 0 || moviesPending)) {
                    item(key = "movies") {
                        Column {
                            MobileHomeRailHeader(
                                title = stringResource(R.string.cat_movies),
                                onSeeAll = { onSeeAll(HomeCategory.MOVIES) },
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            if (movies.itemCount == 0) {
                                MobileRailPlaceholder(
                                    cardWidth = MobileDimens.PosterWidth,
                                    cardHeight = MobileDimens.PosterHeight,
                                )
                            }
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = MobileDimens.ScreenPadX),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(
                                    count = movies.itemCount,
                                    key = movies.itemKey { it.id },
                                    contentType = movies.itemContentType { "vod" },
                                ) { index ->
                                    val movie = movies[index]
                                    if (movie != null) {
                                        MobileVodCard(vod = movie, onClick = { onVodClick(movie) })
                                    }
                                }
                            }
                        }
                    }
                    }

                    // Series
                    val seriesPending = railPending(series, HomeRail.SERIES in state.openRails)
                    if (!state.firstRun && homeFilter.includesSeries && (series.itemCount > 0 || seriesPending)) {
                    item(key = "series") {
                        Column {
                            MobileHomeRailHeader(
                                title = stringResource(R.string.cat_series),
                                onSeeAll = { onSeeAll(HomeCategory.SERIES) },
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            if (series.itemCount == 0) {
                                MobileRailPlaceholder(
                                    cardWidth = MobileDimens.PosterWidth,
                                    cardHeight = MobileDimens.PosterHeight,
                                )
                            }
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = MobileDimens.ScreenPadX),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(
                                    count = series.itemCount,
                                    key = series.itemKey { it.id },
                                    contentType = series.itemContentType { "vod" },
                                ) { index ->
                                    val show = series[index]
                                    if (show != null) {
                                        MobileVodCard(vod = show, onClick = { onVodClick(show) })
                                    }
                                }
                            }
                        }
                    }
                    }

                    // Genre rotation, one rail per kind: a different genre each day, always one the
                    // provider carries enough of to fill the row. Gated like every other rail.
                    state.genreMovieRail?.let { genre ->
                        val genreMoviesPending = railPending(genreMovies, HomeRail.GENRE_MOVIES in state.openRails)
                        if (!state.firstRun && homeFilter.includesMovies && (genreMovies.itemCount > 0 || genreMoviesPending)) {
                            item(key = "genre-movies") {
                                Column {
                                    MobileHomeRailHeader(
                                        title = stringResource(R.string.mobile_home_genre_movies, genre),
                                        onSeeAll = { onSeeAll(HomeCategory.MOVIES) },
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    if (genreMovies.itemCount == 0) {
                                        MobileRailPlaceholder(
                                            cardWidth = MobileDimens.PosterWidth,
                                            cardHeight = MobileDimens.PosterHeight,
                                        )
                                    }
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = MobileDimens.ScreenPadX),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        items(
                                            count = genreMovies.itemCount,
                                            key = genreMovies.itemKey { it.id },
                                            contentType = genreMovies.itemContentType { "vod" },
                                        ) { index ->
                                            val item = genreMovies[index]
                                            if (item != null) {
                                                MobileVodCard(vod = item, onClick = { onVodClick(item) })
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    state.genreSeriesRail?.let { genre ->
                        val genreSeriesPending = railPending(genreSeries, HomeRail.GENRE_SERIES in state.openRails)
                        if (!state.firstRun && homeFilter.includesSeries && (genreSeries.itemCount > 0 || genreSeriesPending)) {
                            item(key = "genre-series") {
                                Column {
                                    MobileHomeRailHeader(
                                        title = stringResource(R.string.mobile_home_genre_series, genre),
                                        onSeeAll = { onSeeAll(HomeCategory.SERIES) },
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    if (genreSeries.itemCount == 0) {
                                        MobileRailPlaceholder(
                                            cardWidth = MobileDimens.PosterWidth,
                                            cardHeight = MobileDimens.PosterHeight,
                                        )
                                    }
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = MobileDimens.ScreenPadX),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        items(
                                            count = genreSeries.itemCount,
                                            key = genreSeries.itemKey { it.id },
                                            contentType = genreSeries.itemContentType { "vod" },
                                        ) { index ->
                                            val item = genreSeries[index]
                                            if (item != null) {
                                                MobileVodCard(vod = item, onClick = { onVodClick(item) })
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Recordings — only while something is recording or scheduled, and not gated: the
                    // rows come from the same flow the recording badges already read.
                    val anythingShown = when (homeFilter) {
                        HomeRowFilter.ALL -> true
                        HomeRowFilter.LIVE -> continueShown || picks.isNotEmpty() || liveChannels.itemCount > 0 || state.recordings.isNotEmpty()
                        HomeRowFilter.MOVIES -> continueShown || picks.isNotEmpty() || savedOfKind.isNotEmpty() || becauseItems.isNotEmpty() ||
                            newTitles.isNotEmpty() || movies.itemCount > 0 || genreMovies.itemCount > 0
                        HomeRowFilter.SERIES -> continueShown || picks.isNotEmpty() || savedOfKind.isNotEmpty() || becauseItems.isNotEmpty() ||
                            newTitles.isNotEmpty() || series.itemCount > 0 || genreSeries.itemCount > 0 ||
                            discovery.newEpisodes.isNotEmpty() || state.upNext != null
                    }
                    if (!state.firstRun && !anythingShown) {
                        item(key = "filter-empty") {
                            Text(
                                text = stringResource(filterEmptyMessage(homeFilter)),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = MobileDimens.ScreenPadX, vertical = 16.dp),
                            )
                        }
                    }

                    if (homeFilter.includesLive && state.recordings.isNotEmpty()) {
                        item(key = "recordings") {
                            Column {
                                MobileHomeRailHeader(
                                    title = stringResource(R.string.mobile_home_recordings),
                                    onSeeAll = onOpenRecordings,
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = MobileDimens.ScreenPadX),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(state.recordings, key = { it.id }) { recording ->
                                        MobileRecordingCard(
                                            recording = recording,
                                            clock24h = state.settings.clock24h,
                                            onClick = { onRecordingClick(recording) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (heroTrailer.visible) {
                MobileTrailerOverlay(
                    source = heroTrailer.source,
                    searchUrl = heroTrailer.searchUrl,
                    onClose = onCloseHeroTrailer,
                    onFailed = onHeroTrailerFailed,
                )
            }
        }
    }
}

@Composable
fun MobileChannelCard(
    channel: Channel,
    now: com.nova.iptv.domain.model.Program?,
    recording: Boolean = false,
    clock24h: Boolean = true,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    ElevatedCard(
        onClick = onClick,
        modifier = modifier
            .width(MobileDimens.ChannelCardWidth)
            .height(MobileDimens.ChannelCardHeight),
        shape = RoundedCornerShape(MobileDimens.CardRadius)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = channel.name,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = now?.title ?: channel.groupName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (now != null) {
                val currentTime = System.currentTimeMillis()
                val progress = if (now.endMs > now.startMs) {
                    ((currentTime - now.startMs).toFloat() / (now.endMs - now.startMs).toFloat()).coerceIn(0f, 1f)
                } else 0f

                Text(
                    text = stringResource(R.string.mobile_home_ends_at, TimeFmt.clock(now.endMs, clock24h)),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.75f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 6.dp, bottom = 5.dp),
                )

                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = Color.Transparent,
                )
            }

            if (recording) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.error),
                )
            }
        }
    }
}

@Composable
fun MobilePosterShimmer(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "poster_shimmer")
    val translateAnim by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = 1200,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_offset"
    )
    val shimmerColors = listOf(
        Color(0xFF191822),
        Color(0xFF282736),
        Color(0xFF191822)
    )
    val brush = Brush.linearGradient(
        colors = shimmerColors,
        start = Offset(translateAnim - 400f, translateAnim - 400f),
        end = Offset(translateAnim, translateAnim)
    )
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(brush)
    )
}

@Composable
fun MobilePosterFallback(
    title: String,
    isSeries: Boolean,
    modifier: Modifier = Modifier,
) {
    val gradientColors = remember(title) {
        val palette = listOf(
            listOf(Color(0xFF1A182E), Color(0xFF352052)),
            listOf(Color(0xFF0F1E29), Color(0xFF1D3B52)),
            listOf(Color(0xFF26122E), Color(0xFF4E1C40)),
            listOf(Color(0xFF132024), Color(0xFF234446)),
            listOf(Color(0xFF1A1826), Color(0xFF2E2C42)),
            listOf(Color(0xFF251912), Color(0xFF4E331B)),
        )
        val index = (title.hashCode().absoluteValue) % palette.size
        palette[index]
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(gradientColors))
    ) {
        Icon(
            imageVector = if (isSeries) Icons.Default.Tv else Icons.Default.Movie,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.09f),
            modifier = Modifier
                .size(68.dp)
                .align(Alignment.Center)
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0x33000000),
                            Color(0xEE0E0E14)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 7.dp, vertical = 8.dp)
        ) {
            Surface(
                color = Color.White.copy(alpha = 0.15f),
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.padding(bottom = 3.dp)
            ) {
                Text(
                    text = if (isSeries) "SERIES" else "MOVIE",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp
                    ),
                    color = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    lineHeight = 14.sp
                ),
                color = Color.White,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun MobileVodCard(
    vod: VodItem,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier.width(MobileDimens.PosterWidth),
    showTitle: Boolean = false,
) {
    // Grids show the title under the poster: language versions of one film share the same artwork,
    // and non-Latin posters are unreadable for many users.
    Column(modifier = modifier) {
    Box(
        modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f)
    ) {
        androidx.compose.material3.Card(
            onClick = onClick,
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, Color(0x1FFFFFFF)),
            colors = androidx.compose.material3.CardDefaults.cardColors(
                containerColor = Color(0xFF14131A)
            )
        ) {
            val imageUrl = vod.posterUrl.ifBlank { vod.backdropUrl }
            Box(modifier = Modifier.fillMaxSize()) {
                MobilePosterFallback(
                    title = vod.title,
                    isSeries = vod.kind == VodKind.SERIES,
                    modifier = Modifier.fillMaxSize()
                )
                if (imageUrl.isNotBlank()) {
                    AsyncImage(
                        model = imageUrl,
                        contentDescription = vod.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        MobileRatingBadge(
            rating = vod.rating,
            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
        )
    }
    if (showTitle) {
        Text(
            text = vod.title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp),
        )
    }
    }
}

/**
 * One recording or scheduled capture. There is no artwork on a recording row, and the useful facts are
 * "is it running" and "when", so the card is text with the status line colour-coded.
 */
@Composable
fun MobileRecordingCard(
    recording: HomeRecording,
    clock24h: Boolean = true,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    ElevatedCard(
        onClick = onClick,
        modifier = modifier
            .width(200.dp)
            .height(84.dp),
        shape = RoundedCornerShape(MobileDimens.CardRadius)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = if (recording.recording) stringResource(R.string.mobile_home_recording_now)
                else if (recording.completed) stringResource(R.string.rec_play_partial)
                else stringResource(R.string.mobile_home_recording_starts, TimeFmt.clock(recording.startMs, clock24h)),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (recording.recording) MaterialTheme.colorScheme.error
                else if (recording.completed) MaterialTheme.colorScheme.secondary
                else MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = recording.title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
