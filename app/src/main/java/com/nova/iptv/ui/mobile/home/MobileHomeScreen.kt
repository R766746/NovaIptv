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
import androidx.compose.material3.FilterChip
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
import com.nova.iptv.domain.model.VodItem
import com.nova.iptv.ui.home.HomeUiState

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
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            item {
                Text(
                    text = "Browse",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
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
                        FilterChip(
                            selected = state.category == cat,
                            onClick = { onCategorySelected(cat) },
                            label = { Text(label) },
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
                            FilterChip(
                                selected = state.groupId == group.id,
                                onClick = { onGroupSelected(group.id) },
                                label = {
                                    Text(
                                        if (group.count > 0) "${group.label} (${group.count})"
                                        else group.label
                                    )
                                },
                            )
                        }
                    }
                }
            }

            // Live Channels row
            item {
                Column {
                    Text(
                        text = "Live Channels",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(
                            count = liveChannels.itemCount,
                            key = liveChannels.itemKey { it.id },
                            contentType = liveChannels.itemContentType { "channel" },
                        ) { index ->
                            val channel = liveChannels[index]
                            if (channel != null) {
                                MobileChannelCard(
                                    channel = channel,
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
                        text = "Movies",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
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
                        text = "Series",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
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

@Composable
private fun MobileChannelCard(
    channel: Channel,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    ElevatedCard(
        onClick = onClick,
        modifier = modifier
            .width(140.dp)
            .height(90.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = channel.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = channel.groupName,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MobileVodCard(
    vod: VodItem,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    ElevatedCard(
        onClick = onClick,
        modifier = modifier
            .width(130.dp)
            .height(180.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = vod.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (vod.year > 0) {
                Text(
                    text = vod.year.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
