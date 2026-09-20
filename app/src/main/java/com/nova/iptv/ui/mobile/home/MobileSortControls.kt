package com.nova.iptv.ui.mobile.home

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nova.iptv.R
import com.nova.iptv.domain.model.CatalogSort

/**
 * Label for a catalog sort option.
 *
 * [CatalogSort.NEWEST] means different things per catalog: newest *added* VOD (provider "added"
 * timestamp) versus the provider's channel number for live channels — which is why the live case
 * needs its own wording.
 */
@StringRes
fun CatalogSort.mobileSortLabelRes(live: Boolean): Int = when (this) {
    CatalogSort.PROVIDER -> R.string.sort_provider
    CatalogSort.TITLE -> R.string.sort_title_az
    CatalogSort.NEWEST -> if (live) R.string.sort_channel_number else R.string.sort_newest
}

/**
 * Sort chip + dropdown shared by Live, Movies and Series.
 *
 * The value itself lives in [com.nova.iptv.domain.model.AppSettings] (live/movie/series sort), so
 * the choice survives restarts and stays consistent with the TV toolbar.
 */
@Composable
fun MobileSortChip(
    sort: CatalogSort,
    onSortSelected: (CatalogSort) -> Unit,
    live: Boolean,
    modifier: Modifier = Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                .clickable { menuOpen = true }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.Sort,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.sort_posters, stringResource(sort.mobileSortLabelRes(live))),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            CatalogSort.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(stringResource(option.mobileSortLabelRes(live))) },
                    onClick = {
                        menuOpen = false
                        onSortSelected(option)
                    },
                    trailingIcon = {
                        if (option == sort) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                    },
                )
            }
        }
    }
}

/** Screen title with its sort chip on the right — the header layout Live, Movies and Series share. */
@Composable
fun MobileCatalogHeader(
    title: String,
    subtitle: String?,
    sort: CatalogSort,
    onSortSelected: (CatalogSort) -> Unit,
    live: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.padding(
            horizontal = com.nova.iptv.ui.theme.MobileDimens.ScreenPadX,
            vertical = com.nova.iptv.ui.theme.MobileDimens.SpacingSm,
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.foundation.layout.Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        MobileSortChip(sort = sort, onSortSelected = onSortSelected, live = live)
    }
}
