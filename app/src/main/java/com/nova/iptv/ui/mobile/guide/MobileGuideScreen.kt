package com.nova.iptv.ui.mobile.guide

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nova.iptv.R
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.GuideRow
import com.nova.iptv.domain.model.Program
import com.nova.iptv.ui.guide.GUIDE_GROUP_ALL
import com.nova.iptv.ui.guide.GUIDE_GROUP_FAVORITES
import com.nova.iptv.ui.guide.GuideUiState
import com.nova.iptv.ui.theme.MobileDimens

@Composable
fun MobileGuideScreen(
    state: GuideUiState,
    onBack: () -> Unit = {},
    onGroupSelected: (String) -> Unit = {},
    onProgramClick: (Program) -> Unit = {},
    onChannelClick: (Channel) -> Unit = {},
    onSearchClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(MobileDimens.TopBarHeight)
                    .padding(horizontal = MobileDimens.ScreenPadX),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
                Text(
                    text = stringResource(R.string.sec_tv_guide),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp),
                )
                IconButton(onClick = onSearchClick) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = stringResource(R.string.mobile_search_action),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }

            // Filter Chips for Groups
            if (state.groups.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = com.nova.iptv.ui.theme.MobileDimens.ScreenPadX),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = com.nova.iptv.ui.theme.MobileDimens.SpacingMd),
                ) {
                    item {
                        com.nova.iptv.ui.mobile.home.MobilePillTab(
                            selected = state.selectedGroup == GUIDE_GROUP_ALL,
                            onClick = { onGroupSelected(GUIDE_GROUP_ALL) },
                            label = stringResource(R.string.group_all)
                        )
                    }
                    item {
                        com.nova.iptv.ui.mobile.home.MobilePillTab(
                            selected = state.selectedGroup == GUIDE_GROUP_FAVORITES,
                            onClick = { onGroupSelected(GUIDE_GROUP_FAVORITES) },
                            label = stringResource(R.string.group_favorites)
                        )
                    }
                    items(state.groups) { group ->
                        val label = if (group.startsWith("v:")) {
                            state.virtualGroups.firstOrNull { it.id == group.removePrefix("v:") }?.name ?: group
                        } else group
                        com.nova.iptv.ui.mobile.home.MobilePillTab(
                            selected = state.selectedGroup == group,
                            onClick = { onGroupSelected(group) },
                            label = label
                        )
                    }
                }
            }

            if (state.loading) {
                com.nova.iptv.ui.mobile.components.MobileLoadingState(message = stringResource(R.string.mobile_guide_loading))
            } else if (state.rows.isEmpty()) {
                com.nova.iptv.ui.mobile.components.MobileEmptyState(message = stringResource(R.string.mobile_guide_empty))
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = com.nova.iptv.ui.theme.MobileDimens.ScreenPadX,
                        end = com.nova.iptv.ui.theme.MobileDimens.ScreenPadX,
                        bottom = com.nova.iptv.ui.theme.MobileDimens.ScreenPadY
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(state.rows, key = { it.channel.id }) { row ->
                        MobileGuideRowItem(
                            row = row,
                            nowMs = state.now,
                            onProgramClick = onProgramClick,
                            onChannelClick = onChannelClick,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MobileGuideRowItem(
    row: GuideRow,
    nowMs: Long,
    onProgramClick: (Program) -> Unit,
    onChannelClick: (Channel) -> Unit,
    modifier: Modifier = Modifier,
) {
    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Channel Info Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onChannelClick(row.channel) },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = row.channel.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = row.channel.groupName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Now Playing / Current Program
            val currentProgram = row.now
            if (currentProgram != null) {
                OutlinedCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onProgramClick(currentProgram) },
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "NOW: ${currentProgram.title}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (currentProgram.description.isNotBlank()) {
                            Text(
                                text = currentProgram.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.guide_no_information),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Upcoming Schedule Row
            val upcoming = row.programs.filter { it.startMs > nowMs }
            if (upcoming.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(upcoming, key = { it.id }) { program ->
                        OutlinedCard(
                            modifier = Modifier
                                .width(160.dp)
                                .clickable { onProgramClick(program) },
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text(
                                    text = program.title,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (program.category.isNotBlank()) program.category else stringResource(R.string.mobile_guide_program_fallback),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
