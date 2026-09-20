package com.nova.iptv.ui.mobile.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.ui.home.GroupItem
import com.nova.iptv.ui.home.HomeUiState
import com.nova.iptv.ui.theme.MobileDimens

@Composable
fun MobileLiveScreen(
    state: HomeUiState,
    liveChannels: LazyPagingItems<Channel>,
    groups: List<GroupItem>,
    selectedGroupId: String,
    onGroupSelected: (String) -> Unit,
    onChannelClick: (Channel) -> Unit,
    onSearchClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            MobileHomeTopBar(
                onSearchClick = onSearchClick,
                onSettingsClick = onSettingsClick,
                modifier = Modifier.padding(horizontal = MobileDimens.ScreenPadX)
            )

            // Screen Title
            Text(
                text = "Live TV",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = MobileDimens.ScreenPadX, vertical = MobileDimens.SpacingSm)
            )

            // Provider Groups
            if (groups.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = MobileDimens.ScreenPadX),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = MobileDimens.SpacingMd)
                ) {
                    items(groups, key = { it.id }) { group ->
                        val labelText = if (group.count > 0) "${group.label} (${group.count})" else group.label
                        MobilePillTab(
                            selected = selectedGroupId == group.id,
                            onClick = { onGroupSelected(group.id) },
                            label = labelText
                        )
                    }
                }
            }

            // Channels Grid Content
            androidx.compose.foundation.layout.Box(modifier = Modifier.fillMaxSize()) {
                val loadState = liveChannels.loadState.refresh
                when {
                    loadState is androidx.paging.LoadState.Loading && liveChannels.itemCount == 0 -> {
                        com.nova.iptv.ui.mobile.components.MobileLoadingState(message = "Loading channels...")
                    }
                    loadState is androidx.paging.LoadState.Error && liveChannels.itemCount == 0 -> {
                        com.nova.iptv.ui.mobile.components.MobileErrorState(
                            message = loadState.error.localizedMessage ?: "Failed to load channels.",
                            onRetry = { liveChannels.retry() }
                        )
                    }
                    loadState is androidx.paging.LoadState.NotLoading && liveChannels.itemCount == 0 -> {
                        com.nova.iptv.ui.mobile.components.MobileEmptyState(message = "No live channels found in this category.")
                    }
                    else -> {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(MobileDimens.ChannelCardWidth),
                            contentPadding = PaddingValues(
                                start = MobileDimens.ScreenPadX,
                                end = MobileDimens.ScreenPadX,
                                bottom = MobileDimens.ScreenPadY
                            ),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(
                                count = liveChannels.itemCount,
                                key = liveChannels.itemKey { it.id },
                                contentType = liveChannels.itemContentType { "channel" }
                            ) { index ->
                                val channel = liveChannels[index]
                                if (channel != null) {
                                    val epgKey = channel.epgId.ifEmpty { channel.id }
                                    val nowProgram = state.nowNext[epgKey]?.now
                                    MobileChannelCard(
                                        channel = channel,
                                        now = nowProgram,
                                        onClick = { onChannelClick(channel) },
                                        modifier = Modifier.fillMaxWidth()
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
