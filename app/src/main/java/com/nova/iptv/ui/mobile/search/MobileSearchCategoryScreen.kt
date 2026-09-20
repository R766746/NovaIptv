package com.nova.iptv.ui.mobile.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import com.nova.iptv.R
import com.nova.iptv.domain.model.SearchHit
import com.nova.iptv.ui.mobile.components.MobileEmptyState
import com.nova.iptv.ui.mobile.components.MobileErrorState
import com.nova.iptv.ui.mobile.components.MobileLoadingState

/**
 * Paged results for a single search category. Renders [results] straight from Paging 3, so
 * scrolling deeper loads 30-row pages from the same FTS lane the preview rail used.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MobileSearchCategoryScreen(
    kind: String,
    query: String,
    results: LazyPagingItems<SearchHit>,
    onBack: () -> Unit,
    onHitClick: (SearchHit) -> Unit,
) {
    val title = when (kind) {
        KIND_LIVE -> stringResource(R.string.mobile_search_results_live)
        KIND_MOVIE -> stringResource(R.string.mobile_search_results_movies)
        KIND_SERIES -> stringResource(R.string.mobile_search_results_series)
        else -> stringResource(R.string.mobile_search_results_all)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.mobile_search_back),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                )
            )
        }
    ) { innerPadding ->
        Surface(
            modifier = Modifier.fillMaxSize().padding(innerPadding).imePadding(),
            color = MaterialTheme.colorScheme.background,
        ) {
            val loadState = results.loadState.refresh
            when {
                query.length < MIN_SEARCH_LENGTH -> MobileEmptyState(
                    modifier = Modifier.fillMaxSize(),
                    message = stringResource(R.string.mobile_search_min_chars, MIN_SEARCH_LENGTH),
                )

                loadState is LoadState.Loading && results.itemCount == 0 -> MobileLoadingState(
                    modifier = Modifier.fillMaxSize(),
                    message = stringResource(R.string.mobile_search_searching),
                )

                loadState is LoadState.Error && results.itemCount == 0 -> MobileErrorState(
                    modifier = Modifier.fillMaxSize(),
                    message = loadState.error.localizedMessage ?: stringResource(R.string.mobile_search_failed),
                    onRetry = { results.retry() },
                )

                loadState is LoadState.NotLoading && results.itemCount == 0 -> MobileEmptyState(
                    modifier = Modifier.fillMaxSize(),
                    message = stringResource(R.string.mobile_search_no_results, query),
                )

                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 110.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(
                        count = results.itemCount,
                        key = results.itemKey { it.kind + it.id },
                        contentType = results.itemContentType { "search-hit" },
                    ) { index ->
                        val hit = results[index] ?: return@items
                        if (kind == KIND_LIVE) {
                            MobileSearchChannelCard(hit = hit, onClick = { onHitClick(hit) })
                        } else {
                            MobileSearchPosterCard(hit = hit, onClick = { onHitClick(hit) })
                        }
                    }
                }
            }
        }
    }
}
