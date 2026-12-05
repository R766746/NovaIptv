package com.nova.iptv.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemKey
import androidx.tv.material3.Text
import com.nova.iptv.R
import com.nova.iptv.domain.model.ChannelEditorItem
import com.nova.iptv.domain.model.ChannelEditorFilter
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.nav.TvLazyColumn
import com.nova.iptv.ui.components.FocusButton
import com.nova.iptv.ui.theme.LocalNovaPalette
import kotlinx.coroutines.launch

private enum class ChannelEditField { NAME, GROUP, NUMBER }

@Composable
internal fun ChannelEditorDialog(
    playlist: Playlist,
    channels: LazyPagingItems<ChannelEditorItem>,
    query: String,
    onQueryChange: (String) -> Unit,
    filter: ChannelEditorFilter,
    onFilterChange: (ChannelEditorFilter) -> Unit,
    onRename: (String, String) -> Unit,
    onSetChannelNumber: (String, Int?) -> Unit = { _, _ -> },
    onMoveToGroup: (String, String) -> Unit,
    onClearOverrides: (String) -> Unit,
    onSetHidden: (String, Boolean) -> Unit,
    getMatchingChannelIds: suspend () -> Set<String>,
    onBulkFavorite: (Set<String>, Boolean) -> Unit,
    onBulkHidden: (Set<String>, Boolean) -> Unit,
    onBulkLocked: (Set<String>, Boolean) -> Unit,
    onBulkMoveToGroup: (Set<String>, String) -> Unit,
    onManageGroups: () -> Unit,
    onUnhideAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    val coroutineScope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<ChannelEditorItem?>(null) }
    var editingField by remember { mutableStateOf(ChannelEditField.NAME) }
    var editValue by remember { mutableStateOf("") }
    var selectedChannelIds by remember(playlist.id) { mutableStateOf(emptySet<String>()) }
    var bulkActionsOpen by remember { mutableStateOf(false) }
    var bulkMoveOpen by remember { mutableStateOf(false) }
    var bulkGroupValue by remember { mutableStateOf("") }

    fun beginEdit(item: ChannelEditorItem, field: ChannelEditField) {
        editing = item
        editingField = field
        editValue = when (field) {
            ChannelEditField.NAME -> item.channel.name
            ChannelEditField.GROUP -> item.channel.groupName
            ChannelEditField.NUMBER -> item.channel.number.toString()
        }
    }

    fun finishBulkAction() {
        selectedChannelIds = emptySet()
        bulkActionsOpen = false
        bulkMoveOpen = false
        bulkGroupValue = ""
    }

    fun navigateBack() {
        when {
            bulkMoveOpen -> bulkMoveOpen = false
            bulkActionsOpen -> bulkActionsOpen = false
            editing != null -> editing = null
            selectedChannelIds.isNotEmpty() -> selectedChannelIds = emptySet()
            else -> onDismiss()
        }
    }

    Dialog(
        onDismissRequest = ::navigateBack,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BackHandler(onBack = ::navigateBack)
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .fillMaxWidth(0.94f)
                    .fillMaxHeight(0.92f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surface2)
                    .padding(24.dp),
            ) {
                val item = editing
                when {
                    bulkMoveOpen -> BulkMovePane(
                        selectedCount = selectedChannelIds.size,
                        groupValue = bulkGroupValue,
                        onGroupValueChange = { bulkGroupValue = it.take(120) },
                        onMove = {
                            onBulkMoveToGroup(selectedChannelIds, bulkGroupValue)
                            finishBulkAction()
                        },
                        onRestoreProviderGroups = {
                            onBulkMoveToGroup(selectedChannelIds, "")
                            finishBulkAction()
                        },
                        onBack = { bulkMoveOpen = false },
                    )
                    bulkActionsOpen -> BulkActionsPane(
                        selectedCount = selectedChannelIds.size,
                        onFavorite = {
                            onBulkFavorite(selectedChannelIds, it)
                            finishBulkAction()
                        },
                        onHidden = {
                            onBulkHidden(selectedChannelIds, it)
                            finishBulkAction()
                        },
                        onLocked = {
                            onBulkLocked(selectedChannelIds, it)
                            finishBulkAction()
                        },
                        onMove = {
                            bulkGroupValue = ""
                            bulkMoveOpen = true
                        },
                        onCancel = { bulkActionsOpen = false },
                    )
                    item == null -> {
                    val shownIds = channels.itemSnapshotList.items.mapTo(linkedSetOf()) { it.channel.id }
                    val allShownSelected = shownIds.isNotEmpty() && shownIds.all(selectedChannelIds::contains)
                    Text(
                        stringResource(R.string.channel_editor_title),
                        color = colors.onBackground,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        stringResource(R.string.channel_editor_subtitle, playlist.name),
                        color = colors.muted,
                        fontSize = 13.sp,
                    )
                    Spacer(Modifier.height(10.dp))
                    KeyRow(
                        label = stringResource(R.string.channel_editor_search),
                        value = query,
                        onChange = onQueryChange,
                    )
                    Row(Modifier.fillMaxWidth()) {
                        ChannelEditorFilter.entries.forEach { option ->
                            val optionLabel = stringResource(
                                when (option) {
                                    ChannelEditorFilter.ALL -> R.string.channel_editor_filter_all
                                    ChannelEditorFilter.VISIBLE -> R.string.channel_editor_filter_visible
                                    ChannelEditorFilter.HIDDEN -> R.string.channel_editor_filter_hidden
                                },
                            )
                            FocusButton(
                                label = if (filter == option) {
                                    stringResource(R.string.channel_editor_filter_selected, optionLabel)
                                } else {
                                    optionLabel
                                },
                                onClick = {
                                    selectedChannelIds = emptySet()
                                    onFilterChange(option)
                                },
                                modifier = Modifier.weight(1f),
                            )
                            if (option != ChannelEditorFilter.HIDDEN) Spacer(Modifier.width(8.dp))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (selectedChannelIds.isEmpty()) {
                                stringResource(R.string.channel_editor_refresh_safe)
                            } else {
                                pluralStringResource(
                                    R.plurals.channel_editor_selected_count,
                                    selectedChannelIds.size,
                                    selectedChannelIds.size,
                                )
                            },
                            color = colors.muted,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f),
                        )
                        if (shownIds.isNotEmpty()) {
                            FocusButton(
                                label = stringResource(
                                    if (allShownSelected) R.string.channel_editor_unselect_shown
                                    else R.string.channel_editor_select_shown,
                                ),
                                onClick = {
                                    if (allShownSelected) {
                                        selectedChannelIds = selectedChannelIds - shownIds
                                    } else {
                                        coroutineScope.launch {
                                            selectedChannelIds = selectedChannelIds + getMatchingChannelIds()
                                        }
                                    }
                                },
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        if (selectedChannelIds.isNotEmpty()) {
                            FocusButton(
                                label = stringResource(R.string.channel_editor_bulk_actions),
                                onClick = { bulkActionsOpen = true },
                            )
                            Spacer(Modifier.width(8.dp))
                            FocusButton(
                                label = stringResource(R.string.channel_editor_clear_selection),
                                onClick = { selectedChannelIds = emptySet() },
                            )
                        } else {
                            FocusButton(
                                label = stringResource(R.string.channel_group_manager_action),
                                onClick = onManageGroups,
                            )
                            Spacer(Modifier.width(8.dp))
                            FocusButton(
                                label = stringResource(R.string.hidden_channels_restore_all),
                                onClick = onUnhideAll,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    when {
                        channels.loadState.refresh is LoadState.Loading -> {
                            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                                com.nova.iptv.ui.components.CenteredProgressIndicator()
                            }
                        }
                        channels.itemCount == 0 -> {
                            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                                Text(stringResource(R.string.channel_editor_empty), color = colors.muted)
                            }
                        }
                        else -> TvLazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                            items(
                                count = channels.itemCount,
                                key = channels.itemKey { it.channel.id },
                                contentType = { "channel-editor-row" },
                            ) { index ->
                                val row = channels[index] ?: return@items
                                ChannelEditorRow(
                                    item = row,
                                    selected = row.channel.id in selectedChannelIds,
                                    onToggleSelected = {
                                        selectedChannelIds = if (row.channel.id in selectedChannelIds) {
                                            selectedChannelIds - row.channel.id
                                        } else {
                                            selectedChannelIds + row.channel.id
                                        }
                                    },
                                    onEditNumber = { beginEdit(row, ChannelEditField.NUMBER) },
                                    onRename = { beginEdit(row, ChannelEditField.NAME) },
                                    onMove = { beginEdit(row, ChannelEditField.GROUP) },
                                    onSetHidden = { onSetHidden(row.channel.id, it) },
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    FocusButton(
                        label = stringResource(R.string.provider_status_close),
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    }
                    else -> {
                    val editingName = editingField == ChannelEditField.NAME
                    val editingNumber = editingField == ChannelEditField.NUMBER
                    Text(
                        stringResource(
                            when {
                                editingName -> R.string.channel_editor_rename_title
                                editingNumber -> R.string.channel_editor_number_title
                                else -> R.string.channel_editor_group_title
                            },
                        ),
                        color = colors.onBackground,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(item.channel.name, color = colors.muted, fontSize = 13.sp)
                    Spacer(Modifier.height(18.dp))
                    KeyRow(
                        label = stringResource(
                            when {
                                editingName -> R.string.channel_editor_name_label
                                editingNumber -> R.string.channel_editor_number
                                else -> R.string.channel_editor_group_label
                            },
                        ),
                        value = editValue,
                        onChange = { input ->
                            editValue = if (editingNumber) input.filter { it.isDigit() }.take(6) else input.take(120)
                        },
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (editingNumber) {
                            stringResource(R.string.channel_editor_number_hint, item.providerNumber)
                        } else {
                            stringResource(
                                R.string.channel_editor_provider_value,
                                if (editingName) item.providerName else item.providerGroupName,
                            )
                        },
                        color = colors.muted,
                        fontSize = 12.sp,
                    )
                    if (!editingName && !editingNumber) {
                        Text(
                            stringResource(R.string.channel_editor_custom_group_hint),
                            color = colors.muted,
                            fontSize = 12.sp,
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                    Row(Modifier.fillMaxWidth()) {
                        FocusButton(
                            label = stringResource(R.string.action_save),
                            onClick = {
                                when {
                                    editingName -> onRename(item.channel.id, editValue)
                                    editingNumber -> onSetChannelNumber(item.channel.id, editValue.toIntOrNull())
                                    else -> onMoveToGroup(item.channel.id, editValue)
                                }
                                editing = null
                            },
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        FocusButton(
                            label = stringResource(
                                if (editingNumber) R.string.channel_editor_restore_number
                                else R.string.channel_editor_restore_provider,
                            ),
                            onClick = {
                                when {
                                    editingName -> onRename(item.channel.id, "")
                                    editingNumber -> onSetChannelNumber(item.channel.id, null)
                                    else -> onMoveToGroup(item.channel.id, "")
                                }
                                editing = null
                            },
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        FocusButton(
                            label = stringResource(R.string.channel_editor_reset_both),
                            onClick = {
                                onClearOverrides(item.channel.id)
                                editing = null
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    FocusButton(
                        label = stringResource(R.string.action_cancel),
                        onClick = { editing = null },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
}

@Composable
private fun BulkActionsPane(
    selectedCount: Int,
    onFavorite: (Boolean) -> Unit,
    onHidden: (Boolean) -> Unit,
    onLocked: (Boolean) -> Unit,
    onMove: () -> Unit,
    onCancel: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    Column(Modifier.fillMaxSize()) {
        Text(
            stringResource(R.string.channel_editor_bulk_title),
            color = colors.onBackground,
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            pluralStringResource(R.plurals.channel_editor_selected_count, selectedCount, selectedCount),
            color = colors.muted,
            fontSize = 13.sp,
        )
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth()) {
            FocusButton(
                label = stringResource(R.string.channel_editor_add_favorite),
                onClick = { onFavorite(true) },
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            FocusButton(
                label = stringResource(R.string.channel_editor_remove_favorite),
                onClick = { onFavorite(false) },
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            FocusButton(
                label = stringResource(R.string.channel_editor_hide_selected),
                onClick = { onHidden(true) },
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            FocusButton(
                label = stringResource(R.string.channel_editor_restore_selected),
                onClick = { onHidden(false) },
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            FocusButton(
                label = stringResource(R.string.channel_editor_lock_selected),
                onClick = { onLocked(true) },
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            FocusButton(
                label = stringResource(R.string.channel_editor_unlock_selected),
                onClick = { onLocked(false) },
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(10.dp))
        FocusButton(
            label = stringResource(R.string.channel_editor_move_selected),
            onClick = onMove,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.weight(1f))
        FocusButton(
            label = stringResource(R.string.action_cancel),
            onClick = onCancel,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun BulkMovePane(
    selectedCount: Int,
    groupValue: String,
    onGroupValueChange: (String) -> Unit,
    onMove: () -> Unit,
    onRestoreProviderGroups: () -> Unit,
    onBack: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    Column(Modifier.fillMaxSize()) {
        Text(
            stringResource(R.string.channel_editor_bulk_group_title),
            color = colors.onBackground,
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            pluralStringResource(R.plurals.channel_editor_selected_count, selectedCount, selectedCount),
            color = colors.muted,
            fontSize = 13.sp,
        )
        Spacer(Modifier.height(18.dp))
        KeyRow(
            label = stringResource(R.string.channel_editor_group_label),
            value = groupValue,
            onChange = onGroupValueChange,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.channel_editor_custom_group_hint),
            color = colors.muted,
            fontSize = 12.sp,
        )
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth()) {
            FocusButton(
                label = stringResource(R.string.channel_editor_move_selected),
                onClick = onMove,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            FocusButton(
                label = stringResource(R.string.channel_editor_restore_groups),
                onClick = onRestoreProviderGroups,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.weight(1f))
        FocusButton(
            label = stringResource(R.string.action_cancel),
            onClick = onBack,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ChannelEditorRow(
    item: ChannelEditorItem,
    selected: Boolean,
    onToggleSelected: () -> Unit,
    onEditNumber: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onSetHidden: (Boolean) -> Unit,
) {
    val colors = LocalNovaPalette.current
    val channel = item.channel
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (selected) colors.accent.copy(alpha = 0.22f)
                else colors.background.copy(alpha = 0.46f),
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(if (item.numberOverridden) colors.accent.copy(alpha = 0.25f) else colors.surface2)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "#${channel.number}",
                color = if (item.numberOverridden) colors.accentText else colors.onBackground,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                channel.name,
                color = colors.onBackground,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                buildString {
                    append(channel.groupName.ifBlank { stringResource(R.string.all_channels) })
                    if (channel.hidden) append(" · ").append(stringResource(R.string.channel_editor_hidden))
                    if (channel.favorite) append(" · ").append(stringResource(R.string.channel_editor_favorite))
                    if (channel.locked) append(" · ").append(stringResource(R.string.channel_editor_locked))
                    if (item.nameOverridden || item.groupOverridden || item.numberOverridden) {
                        append(" · ").append(stringResource(R.string.channel_editor_customized))
                    }
                },
                color = colors.muted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        FocusButton(
            label = stringResource(
                if (selected) R.string.channel_editor_selected else R.string.channel_editor_select,
            ),
            onClick = onToggleSelected,
        )
        Spacer(Modifier.width(6.dp))
        FocusButton(label = stringResource(R.string.channel_editor_number), onClick = onEditNumber)
        Spacer(Modifier.width(6.dp))
        FocusButton(label = stringResource(R.string.channel_editor_rename), onClick = onRename)
        Spacer(Modifier.width(6.dp))
        FocusButton(label = stringResource(R.string.channel_editor_change_group), onClick = onMove)
        Spacer(Modifier.width(6.dp))
        FocusButton(
            label = stringResource(
                if (channel.hidden) R.string.hidden_channels_restore else R.string.channel_editor_hide,
            ),
            onClick = { onSetHidden(!channel.hidden) },
        )
    }
}
