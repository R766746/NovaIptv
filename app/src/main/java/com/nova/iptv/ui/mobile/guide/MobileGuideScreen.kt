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
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nova.iptv.R
import com.nova.iptv.core.util.TimeFmt
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.GuideRow
import com.nova.iptv.domain.model.Program
import com.nova.iptv.ui.guide.GUIDE_GROUP_ALL
import com.nova.iptv.ui.guide.GUIDE_GROUP_FAVORITES
import com.nova.iptv.ui.guide.GuideUiState
import com.nova.iptv.ui.mobile.components.MobileEmptyState
import com.nova.iptv.ui.mobile.components.MobileLoadingState
import com.nova.iptv.ui.mobile.home.MobilePillTab
import com.nova.iptv.ui.theme.MobileDimens

internal enum class GuideProgramTapAction {
    TUNE_LIVE,
    PLAY_CATCHUP,
    OPEN_FUTURE_SHEET,
}

internal fun resolveGuideProgramTap(
    program: Program,
    channel: Channel,
    nowMs: Long,
): GuideProgramTapAction = when {
    program.startMs > nowMs -> GuideProgramTapAction.OPEN_FUTURE_SHEET
    program.endMs <= nowMs && (channel.catchup || channel.catchupWindowDays > 0) -> GuideProgramTapAction.PLAY_CATCHUP
    else -> GuideProgramTapAction.TUNE_LIVE
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MobileGuideScreen(
    state: GuideUiState,
    onBack: () -> Unit = {},
    onGroupSelected: (String) -> Unit = {},
    onProgramClick: (Program) -> Unit = {},
    onCatchupProgramClick: (Channel, Program) -> Unit = { _, program -> onProgramClick(program) },
    onRemindProgram: (Channel, Program) -> Unit = { _, _ -> },
    onRecordProgram: (Channel, Program) -> Unit = { _, _ -> },
    onChannelClick: (Channel) -> Unit = {},
    onSearchClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var futureSelection by remember { mutableStateOf<Pair<Channel, Program>?>(null) }
    val clock24h = state.settings.clock24h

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
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                ) {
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
                IconButton(
                    onClick = onSearchClick,
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                ) {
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
                    contentPadding = PaddingValues(horizontal = MobileDimens.ScreenPadX),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = MobileDimens.SpacingMd),
                ) {
                    item {
                        MobilePillTab(
                            selected = state.selectedGroup == GUIDE_GROUP_ALL,
                            onClick = { onGroupSelected(GUIDE_GROUP_ALL) },
                            label = stringResource(R.string.group_all),
                        )
                    }
                    item {
                        MobilePillTab(
                            selected = state.selectedGroup == GUIDE_GROUP_FAVORITES,
                            onClick = { onGroupSelected(GUIDE_GROUP_FAVORITES) },
                            label = stringResource(R.string.group_favorites),
                        )
                    }
                    items(state.groups) { group ->
                        val label = if (group.startsWith("v:")) {
                            state.virtualGroups.firstOrNull { it.id == group.removePrefix("v:") }?.name ?: group
                        } else group
                        MobilePillTab(
                            selected = state.selectedGroup == group,
                            onClick = { onGroupSelected(group) },
                            label = label,
                        )
                    }
                }
            }

            if (state.loading) {
                MobileLoadingState(message = stringResource(R.string.mobile_guide_loading))
            } else if (state.rows.isEmpty()) {
                MobileEmptyState(message = stringResource(R.string.mobile_guide_empty))
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = MobileDimens.ScreenPadX,
                        end = MobileDimens.ScreenPadX,
                        bottom = MobileDimens.ScreenPadY,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(state.rows, key = { it.channel.id }) { row ->
                        MobileGuideRowItem(
                            row = row,
                            nowMs = state.now,
                            clock24h = clock24h,
                            onProgramTap = { channel, program ->
                                when (resolveGuideProgramTap(program, channel, state.now)) {
                                    GuideProgramTapAction.TUNE_LIVE -> onProgramClick(program)
                                    GuideProgramTapAction.PLAY_CATCHUP -> onCatchupProgramClick(channel, program)
                                    GuideProgramTapAction.OPEN_FUTURE_SHEET -> futureSelection = channel to program
                                }
                            },
                            onChannelClick = onChannelClick,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }

    futureSelection?.let { (channel, program) ->
        ModalBottomSheet(
            onDismissRequest = { futureSelection = null },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = program.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "${channel.name}  ·  ${TimeFmt.range(program.startMs, program.endMs, clock24h)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (program.category.isNotBlank()) {
                    Text(
                        text = program.category,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (program.description.isNotBlank()) {
                    Text(
                        text = program.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = {
                        onRemindProgram(channel, program)
                        futureSelection = null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .sizeIn(minHeight = 48.dp),
                ) {
                    Icon(Icons.Default.Notifications, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.mobile_guide_set_reminder))
                }
                OutlinedButton(
                    onClick = {
                        onRecordProgram(channel, program)
                        futureSelection = null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .sizeIn(minHeight = 48.dp),
                ) {
                    Icon(Icons.Default.Videocam, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.mobile_guide_schedule_recording))
                }
                TextButton(
                    onClick = {
                        futureSelection = null
                        onChannelClick(channel)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .sizeIn(minHeight = 48.dp),
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.mobile_guide_watch_channel_live))
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun MobileGuideRowItem(
    row: GuideRow,
    nowMs: Long,
    clock24h: Boolean,
    onProgramTap: (Channel, Program) -> Unit,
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
            // Channel Info Header (48dp touch height)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .sizeIn(minHeight = 48.dp)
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
                        .sizeIn(minHeight = 48.dp)
                        .clickable { onProgramTap(row.channel, currentProgram) },
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "${stringResource(R.string.mobile_guide_now_badge)}  ·  ${TimeFmt.range(currentProgram.startMs, currentProgram.endMs, clock24h)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = currentProgram.title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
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

            // Recent Catchup + Upcoming Schedule Row
            val timelinePrograms = remember(row.programs, row.channel.catchup, row.channel.catchupDays, row.channel.timeshift, nowMs) {
                val hasCatchup = row.channel.catchup || row.channel.catchupWindowDays > 0
                row.programs.filter { prog ->
                    prog.startMs > nowMs || (hasCatchup && prog.endMs <= nowMs)
                }
            }
            if (timelinePrograms.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(timelinePrograms, key = { it.id }) { program ->
                        OutlinedCard(
                            modifier = Modifier
                                .width(180.dp)
                                .sizeIn(minHeight = 56.dp)
                                .clickable { onProgramTap(row.channel, program) },
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = TimeFmt.range(program.startMs, program.endMs, clock24h),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                )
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
