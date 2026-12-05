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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import com.nova.iptv.R
import com.nova.iptv.domain.model.CatalogSort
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
    sort: CatalogSort,
    onSortSelected: (CatalogSort) -> Unit,
    onSearchClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {

            MobileCatalogHeader(
                title = stringResource(R.string.cat_movies),
                subtitle = null,
                sort = sort,
                onSortSelected = onSortSelected,
                live = false,
                onSearchClick = onSearchClick,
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
                        com.nova.iptv.ui.mobile.components.MobileLoadingState(message = stringResource(R.string.mobile_movies_loading))
                    }
                    loadState is androidx.paging.LoadState.Error && movies.itemCount == 0 -> {
                        com.nova.iptv.ui.mobile.components.MobileErrorState(
                            message = loadState.error.localizedMessage ?: stringResource(R.string.mobile_catalog_load_failed),
                            onRetry = { movies.retry() }
                        )
                    }
                    loadState is androidx.paging.LoadState.NotLoading && movies.itemCount == 0 -> {
                        com.nova.iptv.ui.mobile.components.MobileEmptyState(message = stringResource(R.string.mobile_movies_empty))
                    }
                    else -> {
                        val configuration = androidx.compose.ui.platform.LocalConfiguration.current
                        val isLandscape = configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
                        val gridColumns = if (isLandscape) GridCells.Adaptive(110.dp) else GridCells.Fixed(3)

                        LazyVerticalGrid(
                            columns = gridColumns,
                            contentPadding = PaddingValues(
                                start = MobileDimens.ScreenPadX,
                                end = MobileDimens.ScreenPadX,
                                bottom = MobileDimens.ScreenPadY
                            ),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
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
                                        modifier = Modifier.fillMaxWidth(),
                                        showTitle = true,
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
