package com.nova.iptv.ui.mobile.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.HomeCategory
import com.nova.iptv.domain.model.*
import com.nova.iptv.ui.home.HomeUiState

import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import com.nova.iptv.R
import com.nova.iptv.ui.mobile.components.MobileRatingBadge
import com.nova.iptv.ui.theme.MobileDimens
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.nova.iptv.domain.model.WatchHistory
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip

@Composable
fun MobilePillTab(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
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
        
        IconButton(onClick = onSearchClick) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = stringResource(R.string.mobile_search_action),
                tint = MaterialTheme.colorScheme.onBackground,
            )
        }
    }
}

@Composable
fun MobileHomeHero(
    vod: VodItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val imageUrl = vod.backdropUrl.ifEmpty { vod.posterUrl }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 10f)
            .clickable { onClick() }
    ) {
        AsyncImage(
            model = imageUrl,
            contentDescription = vod.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            MaterialTheme.colorScheme.background.copy(alpha = 0.5f),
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
            Text(
                text = vod.title,
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            if (vod.genres.isNotEmpty()) {
                Text(
                    text = vod.genres.take(3).joinToString(" • "),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.LightGray,
                )
            }

            Button(
                onClick = onClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White
                )
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = "Play")
                Spacer(modifier = Modifier.width(4.dp))
                Text("Play")
            }
        }
    }
}

@Composable
fun MobileContinueWatchingRail(
    historyItems: List<WatchHistory>,
    onClick: (WatchHistory) -> Unit,
    modifier: Modifier = Modifier
) {
    if (historyItems.isEmpty()) return

    Column(modifier = modifier) {
        Text(
            text = "Continue Watching",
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
            items(historyItems, key = { it.id }) { item ->
                MobileContinueWatchingCard(
                    history = item,
                    onClick = { onClick(item) }
                )
            }
        }
    }
}

@Composable
fun MobileContinueWatchingCard(
    history: WatchHistory,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        onClick = onClick,
        modifier = modifier
            .width(160.dp)
            .height(100.dp),
        shape = RoundedCornerShape(MobileDimens.CardRadius)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = history.posterUrl,
                contentDescription = history.title,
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
                if (history.subtitle.isNotBlank()) {
                    Text(
                        text = history.subtitle,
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

@Composable
fun MobileHomeScreen(
    state: HomeUiState,
    liveChannels: LazyPagingItems<Channel>,
    movies: LazyPagingItems<VodItem>,
    series: LazyPagingItems<VodItem>,
    onGroupSelected: (String) -> Unit = {},
    onCategorySelected: (HomeCategory) -> Unit = {},
    onChannelClick: (Channel) -> Unit = {},
    onVodClick: (VodItem) -> Unit = {},
    onHistoryClick: (WatchHistory) -> Unit = {},
    onSearchClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Persistent Top Bar
            MobileHomeTopBar(
                onSearchClick = onSearchClick,
                modifier = Modifier.padding(horizontal = MobileDimens.ScreenPadX)
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize().weight(1f),
                contentPadding = PaddingValues(bottom = MobileDimens.ScreenPadY),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                // Hero Section
                if (movies.itemCount > 0) {
                    val heroVod = movies[0]
                    if (heroVod != null) {
                        item {
                            MobileHomeHero(
                                vod = heroVod,
                                onClick = { onVodClick(heroVod) },
                                modifier = Modifier.padding(bottom = MobileDimens.SpacingSm)
                            )
                        }
                    }
                }

                // Continue Watching
                val continueCandidates = state.history.filter { it.isContinueCandidate() }
                if (continueCandidates.isNotEmpty()) {
                    item {
                        MobileContinueWatchingRail(
                            historyItems = continueCandidates,
                            onClick = onHistoryClick
                        )
                    }
                }

            // Categories horizontal feed
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val categories = listOf(
                        HomeCategory.LIVE to "Live TV",
                        HomeCategory.MOVIES to "Movies",
                        HomeCategory.SERIES to "Series",
                    )
                    items(categories) { (cat, label) ->
                        MobilePillTab(
                            selected = state.category == cat,
                            onClick = { onCategorySelected(cat) },
                            label = label
                        )
                    }
                }
            }

            // Provider groups
            if (state.groups.isNotEmpty()) {
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(state.groups, key = { it.id }) { group ->
                            val labelText = if (group.count > 0) "${group.label} (${group.count})" else group.label
                            MobilePillTab(
                                selected = state.groupId == group.id,
                                onClick = { onGroupSelected(group.id) },
                                label = labelText
                            )
                        }
                    }
                }
            }

            // Live Channels row
            item {
                Column {
                    Text(
                        text = "Live Now",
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
                        items(
                            count = liveChannels.itemCount,
                            key = liveChannels.itemKey { it.id },
                            contentType = liveChannels.itemContentType { "channel" },
                        ) { index ->
                            val channel = liveChannels[index]
                            if (channel != null) {
                                val epgKey = channel.epgId.ifEmpty { channel.id }
                                val nowProgram = state.nowNext[epgKey]?.now
                                MobileChannelCard(
                                    channel = channel,
                                    now = nowProgram,
                                    onClick = { onChannelClick(channel) },
                                )
                            }
                        }
                    }
                }
            }

            // Movies / VOD row
            item {
                Column {
                    Text(
                        text = "Trending Movies",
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
                        items(
                            count = movies.itemCount,
                            key = movies.itemKey { it.id },
                            contentType = movies.itemContentType { "vod" },
                        ) { index ->
                            val movie = movies[index]
                            if (movie != null) {
                                MobileVodCard(
                                    vod = movie,
                                    onClick = { onVodClick(movie) },
                                )
                            }
                        }
                    }
                }
            }
            
            // Series / VOD row
            item {
                Column {
                    Text(
                        text = "Trending Series",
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
                        items(
                            count = series.itemCount,
                            key = series.itemKey { it.id },
                            contentType = series.itemContentType { "series" },
                        ) { index ->
                            val item = series[index]
                            if (item != null) {
                                MobileVodCard(
                                    vod = item,
                                    onClick = { onVodClick(item) },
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

@Composable
fun MobileChannelCard(
    channel: Channel,
    now: com.nova.iptv.domain.model.Program?,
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
        }
    }
}

@Composable
fun MobileVodCard(
    vod: VodItem,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .width(MobileDimens.PosterWidth)
            .height(MobileDimens.PosterHeight)
    ) {
        ElevatedCard(
            onClick = onClick,
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(MobileDimens.CardRadius)
        ) {
            val imageUrl = vod.posterUrl.ifEmpty { vod.backdropUrl }
            if (imageUrl.isNotEmpty()) {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = vod.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = vod.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        }

        // Provider score, only when the playlist entry or the artwork lookup supplied one.
        MobileRatingBadge(
            rating = vod.rating,
            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
        )
    }
}
