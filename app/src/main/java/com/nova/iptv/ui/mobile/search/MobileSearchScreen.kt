package com.nova.iptv.ui.mobile.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nova.iptv.R
import com.nova.iptv.domain.model.SearchHit
import com.nova.iptv.ui.mobile.components.MobileEmptyState
import com.nova.iptv.ui.mobile.components.MobileLoadingState

/**
 * Mobile catalog search: one horizontal rail per category.
 *
 * The screen is stateless. Everything it renders arrives in [state], already split per
 * category, so composition never filters lists and never triggers queries. Categories render
 * as soon as their lanes return (the repository emits Live TV first), which is what makes the
 * screen feel instant even while Movies/Series are still resolving.
 */
@Composable
fun MobileSearchScreen(
    state: SearchUiState,
    onQueryChange: (String) -> Unit,
    onHitClick: (SearchHit) -> Unit,
    onMoreClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
) {
    val focusManager = LocalFocusManager.current

    Surface(
        modifier = modifier.fillMaxSize().imePadding(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 12.dp)) {
                // Search is opened from Home, not a bottom tab, so it needs its own way back.
                if (onBack != null) {
                    androidx.compose.material3.IconButton(onClick = onBack, modifier = Modifier.padding(end = 4.dp)) {
                        Icon(
                            androidx.compose.material.icons.Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.mobile_search_back),
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.mobile_search_title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            OutlinedTextField(
                value = state.query,
                onValueChange = onQueryChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.ask_vesper_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = stringResource(R.string.mobile_search_action),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                },
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(
                                Icons.Default.Clear,
                                contentDescription = stringResource(R.string.mobile_search_clear),
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                ),
            )

            Spacer(modifier = Modifier.height(16.dp))

            when {
                !state.hasQuery -> Column(Modifier.weight(1f)) {
                    AskVesperSuggestions(onPick = onQueryChange)
                    MobileEmptyState(
                        modifier = Modifier.weight(1f),
                        message = stringResource(R.string.mobile_search_idle),
                        icon = Icons.Default.Search,
                    )
                }

                state.tooShort -> MobileEmptyState(
                    modifier = Modifier.weight(1f),
                    message = stringResource(R.string.mobile_search_too_short),
                    icon = Icons.Default.Search,
                )

                state.isEmpty && state.searching -> MobileLoadingState(
                    modifier = Modifier.weight(1f),
                    message = stringResource(R.string.mobile_search_searching),
                )

                state.isEmpty -> MobileEmptyState(
                    modifier = Modifier.weight(1f),
                    message = stringResource(R.string.mobile_search_no_results, state.query.trim()),
                    icon = Icons.Default.Search,
                )

                else -> SearchCategoryFeed(
                    state = state,
                    onHitClick = onHitClick,
                    onMoreClick = onMoreClick,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun SearchCategoryFeed(
    state: SearchUiState,
    onHitClick: (SearchHit) -> Unit,
    onMoreClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val titleLive = stringResource(R.string.cat_live)
    val titleMovies = stringResource(R.string.cat_movies)
    val titleSeries = stringResource(R.string.cat_series)

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        searchRail(
            sectionKey = KIND_LIVE,
            title = titleLive,
            hits = state.live,
            isPoster = false,
            onHitClick = onHitClick,
            onMoreClick = onMoreClick,
        )
        searchRail(
            sectionKey = KIND_MOVIE,
            title = titleMovies,
            hits = state.movies,
            isPoster = true,
            onHitClick = onHitClick,
            onMoreClick = onMoreClick,
        )
        searchRail(
            sectionKey = KIND_SERIES,
            title = titleSeries,
            hits = state.series,
            isPoster = true,
            onHitClick = onHitClick,
            onMoreClick = onMoreClick,
        )
    }
}

private fun LazyListScope.searchRail(
    sectionKey: String,
    title: String,
    hits: List<SearchHit>,
    isPoster: Boolean,
    onHitClick: (SearchHit) -> Unit,
    onMoreClick: (String) -> Unit,
) {
    if (hits.isEmpty()) return

    item(key = "search-header-$sectionKey", contentType = "search-header") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { onMoreClick(sectionKey) }) {
                Text(stringResource(R.string.mobile_search_see_all))
            }
        }
    }
    item(key = "search-rail-$sectionKey", contentType = "search-rail") {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(end = 16.dp),
        ) {
            items(
                items = hits,
                key = { hit -> hit.kind + hit.id },
                contentType = { if (isPoster) "poster" else "channel" },
            ) { hit ->
                if (isPoster) {
                    MobileSearchPosterCard(hit, onClick = { onHitClick(hit) })
                } else {
                    MobileSearchChannelCard(hit, onClick = { onHitClick(hit) })
                }
            }
        }
    }
}

@Composable
fun MobileSearchPosterCard(
    hit: SearchHit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .width(110.dp)
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            // The icon sits under the image, so artwork that fails to load still leaves a placeholder
            // instead of an empty dark box.
            Icon(
                imageVector = Icons.Default.Movie,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.align(Alignment.Center).size(32.dp)
            )
            if (hit.artwork.isNotEmpty()) {
                AsyncImage(
                    model = hit.artwork,
                    contentDescription = hit.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = hit.title,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun MobileSearchChannelCard(
    hit: SearchHit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .width(110.dp)
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            if (hit.artwork.isNotEmpty()) {
                AsyncImage(
                    model = hit.artwork,
                    contentDescription = hit.title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(8.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Tv,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.align(Alignment.Center).size(32.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = hit.title,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (hit.subtitle.isNotBlank()) {
            Text(
                text = hit.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Quick-try queries and the "On-device · Private" note under an empty search box. */
@Composable
private fun AskVesperSuggestions(onPick: (String) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            com.nova.iptv.ui.home.AskVesperChips.forEach { chip ->
                val label = stringResource(chip)
                SuggestionChip(onClick = { onPick(label) }, label = { Text(label) })
            }
        }
        Row(
            Modifier.padding(top = 6.dp, start = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Default.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                stringResource(R.string.ask_vesper_private),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
