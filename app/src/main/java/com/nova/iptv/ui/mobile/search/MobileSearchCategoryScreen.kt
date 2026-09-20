package com.nova.iptv.ui.mobile.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nova.iptv.domain.model.SearchHit
import com.nova.iptv.ui.mobile.components.MobileEmptyState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MobileSearchCategoryScreen(
    kind: String,
    query: String,
    results: List<SearchHit>,
    onBack: () -> Unit,
    onHitClick: (SearchHit) -> Unit,
) {
    val title = when (kind) {
        "channel" -> "Live TV Results"
        "movie" -> "Movie Results"
        "series" -> "TV Show Results"
        else -> "Search Results"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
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
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
            ) {
                if (results.isEmpty()) {
                    MobileEmptyState(
                        modifier = Modifier.weight(1f),
                        message = "No more results found for \"$query\"",
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 110.dp),
                        contentPadding = PaddingValues(top = 16.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    ) {
                        items(results, key = { it.kind + it.id }) { hit ->
                            if (kind == "channel") {
                                MobileSearchChannelCard(
                                    hit = hit,
                                    onClick = { onHitClick(hit) },
                                )
                            } else {
                                MobileSearchPosterCard(
                                    hit = hit,
                                    onClick = { onHitClick(hit) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
