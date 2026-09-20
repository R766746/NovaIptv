package com.nova.iptv.ui.mobile.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import com.nova.iptv.domain.model.VodItem
import com.nova.iptv.ui.home.GroupItem
import com.nova.iptv.ui.theme.MobileDimens

@Composable
fun MobileMoviesScreen(
    movies: LazyPagingItems<VodItem>,
    groups: List<GroupItem>,
    selectedGroupId: String,
    onGroupSelected: (String) -> Unit,
    onVodClick: (VodItem) -> Unit,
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
                text = "Movies",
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

            // Movies Grid Content
            Box(modifier = Modifier.fillMaxSize()) {
                val loadState = movies.loadState.refresh
                when {
                    loadState is androidx.paging.LoadState.Loading && movies.itemCount == 0 -> {
                        com.nova.iptv.ui.mobile.components.MobileLoadingState(message = "Loading movies...")
                    }
                    loadState is androidx.paging.LoadState.Error && movies.itemCount == 0 -> {
                        com.nova.iptv.ui.mobile.components.MobileErrorState(
                            message = loadState.error.localizedMessage ?: "Failed to load movies.",
                            onRetry = { movies.retry() }
                        )
                    }
                    loadState is androidx.paging.LoadState.NotLoading && movies.itemCount == 0 -> {
                        com.nova.iptv.ui.mobile.components.MobileEmptyState(message = "No movies found in this category.")
                    }
                    else -> {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(MobileDimens.PosterWidth),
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
                                count = movies.itemCount,
                                key = movies.itemKey { it.id },
                                contentType = movies.itemContentType { "vod" }
                            ) { index ->
                                val movie = movies[index]
                                if (movie != null) {
                                    MobileVodCard(
                                        vod = movie,
                                        onClick = { onVodClick(movie) },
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
