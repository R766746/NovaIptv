package com.nova.iptv.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Text
import com.nova.iptv.R
import com.nova.iptv.core.util.GroupOrder
import com.nova.iptv.domain.model.ChannelGroupEditorItem
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.nav.TvLazyColumn
import com.nova.iptv.ui.components.FocusButton
import com.nova.iptv.ui.theme.LocalNovaPalette

@Composable
internal fun ChannelGroupManagerDialog(
    playlist: Playlist,
    groups: List<ChannelGroupEditorItem>,
    onRename: (String, String, String) -> Unit,
    onSetPinned: (String, String, Boolean) -> Unit,
    onReorder: (String, List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    var displayed by remember(playlist.id) { mutableStateOf(groups) }
    var renaming by remember { mutableStateOf<ChannelGroupEditorItem?>(null) }
    var renameValue by remember { mutableStateOf("") }

    LaunchedEffect(groups) {
        if (renaming == null) displayed = groups
    }

    fun move(item: ChannelGroupEditorItem, delta: Int) {
        val pinnedIds = displayed.filter(ChannelGroupEditorItem::pinned)
            .mapTo(linkedSetOf()) { "g:${it.name}" }
        val next = GroupOrder.move(
            displayed,
            "g:${item.name}",
            delta,
            pinnedIds,
        ) { "g:${it.name}" }
        if (next != displayed) {
            displayed = next
            onReorder(playlist.id, next.map(ChannelGroupEditorItem::name))
        }
    }

    fun navigateBack() {
        if (renaming != null) renaming = null else onDismiss()
    }

    Dialog(
        onDismissRequest = ::navigateBack,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BackHandler(onBack = ::navigateBack)
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.76f)),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .fillMaxWidth(0.88f)
                    .fillMaxHeight(0.88f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surface2)
                    .padding(24.dp),
            ) {
                val editing = renaming
                if (editing == null) {
                    Text(
                        stringResource(R.string.channel_group_manager_title),
                        color = colors.onBackground,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        stringResource(R.string.channel_group_manager_subtitle, playlist.name),
                        color = colors.muted,
                        fontSize = 13.sp,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.channel_group_manager_refresh_safe),
                        color = colors.muted,
                        fontSize = 12.sp,
                    )
                    Spacer(Modifier.height(12.dp))
                    if (displayed.isEmpty()) {
                        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            Text(stringResource(R.string.channel_group_manager_empty), color = colors.muted)
                        }
                    } else {
                        TvLazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                            items(displayed, key = ChannelGroupEditorItem::name) { item ->
                                val peers = displayed.filter { it.pinned == item.pinned }
                                val peerIndex = peers.indexOfFirst { it.name == item.name }
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colors.background.copy(alpha = 0.46f))
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            item.name,
                                            color = colors.onBackground,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            buildString {
                                                append(stringResource(R.string.channel_group_manager_count, item.count))
                                                if (item.pinned) {
                                                    append(" · ")
                                                    append(stringResource(R.string.channel_group_manager_pinned))
                                                }
                                            },
                                            color = colors.muted,
                                            fontSize = 11.sp,
                                        )
                                    }
                                    FocusButton(
                                        label = stringResource(
                                            if (item.pinned) R.string.channel_group_manager_unpin
                                            else R.string.channel_group_manager_pin,
                                        ),
                                        onClick = {
                                            displayed = GroupOrder.apply(
                                                displayed.map {
                                                    if (it.name == item.name) it.copy(pinned = !item.pinned) else it
                                                },
                                                displayed.map { "g:${it.name}" },
                                                if (item.pinned) {
                                                    displayed.filter { it.pinned && it.name != item.name }
                                                        .mapTo(linkedSetOf()) { "g:${it.name}" }
                                                } else {
                                                    displayed.filter { it.pinned || it.name == item.name }
                                                        .mapTo(linkedSetOf()) { "g:${it.name}" }
                                                },
                                            ) { "g:${it.name}" }
                                            onSetPinned(playlist.id, item.name, !item.pinned)
                                        },
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    FocusButton(
                                        label = stringResource(R.string.channel_editor_rename),
                                        onClick = {
                                            renaming = item
                                            renameValue = item.name
                                        },
                                    )
                                    if (peerIndex > 0) {
                                        Spacer(Modifier.width(6.dp))
                                        FocusButton(
                                            label = stringResource(R.string.channel_group_manager_up),
                                            onClick = { move(item, -1) },
                                        )
                                    }
                                    if (peerIndex in 0 until peers.lastIndex) {
                                        Spacer(Modifier.width(6.dp))
                                        FocusButton(
                                            label = stringResource(R.string.channel_group_manager_down),
                                            onClick = { move(item, 1) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    FocusButton(
                        label = stringResource(R.string.provider_status_close),
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Text(
                        stringResource(R.string.channel_group_manager_rename),
                        color = colors.onBackground,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(editing.name, color = colors.muted, fontSize = 13.sp)
                    Spacer(Modifier.height(18.dp))
                    KeyRow(
                        label = stringResource(R.string.channel_group_manager_name),
                        value = renameValue,
                        onChange = { renameValue = it.take(120) },
                    )
                    Spacer(Modifier.weight(1f))
                    Row(Modifier.fillMaxWidth()) {
                        FocusButton(
                            label = stringResource(R.string.action_save),
                            onClick = {
                                val target = renameValue.trim()
                                if (target.isNotBlank() && target != editing.name) {
                                    val existingTarget = displayed.firstOrNull { it.name == target }
                                    displayed = if (existingTarget == null) {
                                        displayed.map {
                                            if (it.name == editing.name) it.copy(name = target) else it
                                        }
                                    } else {
                                        displayed.mapNotNull {
                                            when (it.name) {
                                                editing.name -> null
                                                target -> it.copy(
                                                    count = it.count + editing.count,
                                                    pinned = it.pinned || editing.pinned,
                                                )
                                                else -> it
                                            }
                                        }
                                    }
                                    onRename(playlist.id, editing.name, target)
                                }
                                renaming = null
                            },
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        FocusButton(
                            label = stringResource(R.string.action_cancel),
                            onClick = { renaming = null },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}
