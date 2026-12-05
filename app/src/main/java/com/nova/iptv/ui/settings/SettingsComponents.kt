package com.nova.iptv.ui.settings

import androidx.compose.ui.platform.LocalConfiguration
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.nova.iptv.ui.components.GlassPanel
import com.nova.iptv.ui.components.TvTextField
import com.nova.iptv.ui.theme.inkOn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.Icon
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.activity.compose.BackHandler
import androidx.tv.material3.Text
import com.nova.iptv.R
import com.nova.iptv.core.util.TimeFmt
import com.nova.iptv.data.playlist.XtreamUrls
import com.nova.iptv.domain.model.AppSettings
import com.nova.iptv.domain.model.EpgSource
import com.nova.iptv.domain.model.ImportProgress
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.PlaylistLibrary
import com.nova.iptv.domain.model.BrowsingScopeId
import com.nova.iptv.domain.model.PlaylistType
import com.nova.iptv.domain.model.isXtreamLike
import com.nova.iptv.domain.model.ProviderConnectionLimits
import com.nova.iptv.nav.dpadClickable
import com.nova.iptv.nav.focusHighlight
import com.nova.iptv.ui.components.ConfirmDialog
import com.nova.iptv.ui.components.FocusButton
import com.nova.iptv.ui.theme.LocalNovaPalette

data class PlaylistSourceDraft(
    val name: String,
    val url: String,
    val username: String,
    val password: String = "",
    val epgUrl: String,
    val userAgent: String,
    val autoUpdate: Boolean,
    val updateIntervalHours: Int,
    val enabled: Boolean,
)

@Composable
internal fun KindCountRow(label: String, done: Int, total: Int) {
    val colors = LocalNovaPalette.current
    val fraction = if (total > 0) (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                color = colors.onBackground,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            Text(
                "$done / $total",
                color = colors.onBackground,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.height(5.dp))
        Box(Modifier.fillMaxWidth().height(6.dp).background(colors.surface2)) {
            Box(Modifier.fillMaxWidth(fraction).height(6.dp).background(colors.accent))
        }
    }
}

@Composable
internal fun EpgSourceRow(
    source: EpgSource,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    val localSource = remember(source.url) { source.url.startsWith("content://", ignoreCase = true) }
    val location = if (localSource) {
        stringResource(R.string.epg_source_local)
    } else {
        XtreamUrls.safeSourceLabel(source.url)
    }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surface2.copy(alpha = 0.30f))
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(
            source.name.ifBlank { stringResource(R.string.epg_source_default_name) },
            color = colors.onBackground,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            "$location  ·  ${stringResource(if (source.enabled) R.string.state_on else R.string.state_off)}",
            color = colors.muted,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(8.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FocusButton(
                label = stringResource(if (source.enabled) R.string.epg_source_disable else R.string.epg_source_enable),
                onClick = onToggle,
            )
            FocusButton(
                label = stringResource(R.string.epg_source_delete),
                onClick = onDelete,
                destructive = true,
            )
        }
    }
}

@Composable
internal fun PlaylistsPane(
    playlists: List<Playlist>,
    libraries: List<PlaylistLibrary>,
    activePlaylistId: String,
    playlistSync: ImportProgress?,
    refreshingIds: Set<String> = emptySet(),
    deletingIds: Set<String> = emptySet(),
    refreshLabel: String = "",
    clock24h: Boolean,
    providerConnectionLimits: ProviderConnectionLimits,
    onAdd: () -> Unit,
    onRefresh: (Playlist) -> Unit,
    onCancelRefresh: (String) -> Unit = {},
    onDelete: (String) -> Unit,
    onSaveSource: (Playlist, PlaylistSourceDraft) -> Unit,
    onMoveSource: (String, Int) -> Unit,
    onSaveLibrary: (PlaylistLibrary?, String, List<String>) -> Unit,
    onDeleteLibrary: (String) -> Unit,
    onSelect: (String) -> Unit,
    onProviderStatus: (Playlist) -> Unit,
    onChannelEditor: (Playlist) -> Unit,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
) {
    val colors = LocalNovaPalette.current
    var pendingDelete by remember { mutableStateOf<Playlist?>(null) }
    var editingSource by remember { mutableStateOf<Playlist?>(null) }
    var editingLibrary by remember { mutableStateOf<PlaylistLibrary?>(null) }
    var creatingLibrary by remember { mutableStateOf(false) }
    var pendingLibraryDelete by remember { mutableStateOf<PlaylistLibrary?>(null) }
    FocusButton(label = stringResource(R.string.playlists_add), onClick = onAdd)
    Spacer(Modifier.height(12.dp))
    if (playlistSync != null) {
        Row(
            Modifier.fillMaxWidth().padding(bottom = 12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            if (playlistSync.active) {
                com.nova.iptv.ui.components.CenteredProgressIndicator(Modifier.size(26.dp))
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    playlistSync.userMessage(),
                    color = if (playlistSync.active) colors.accentText else if (playlistSync.stage == ImportProgress.Stage.ERROR) colors.danger else colors.muted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
                if (playlistSync.hasKindCounts && playlistSync.active) {
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.playlist_progress_live, playlistSync.liveDone, playlistSync.liveTotal), color = colors.onBackground, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.playlist_progress_movies, playlistSync.moviesDone, playlistSync.moviesTotal), color = colors.onBackground, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.playlist_progress_series, playlistSync.seriesDone, playlistSync.seriesTotal), color = colors.onBackground, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    playlists.forEach { pl ->
        val active = pl.id == activePlaylistId
        Column(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 5.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surface2.copy(alpha = 0.30f))
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                Text(
                    pl.name,
                    color = colors.onBackground,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${pl.type}  ·  ${XtreamUrls.safeSourceLabel(pl.url)}  ·  " +
                        stringResource(if (pl.enabled) R.string.playlist_source_enabled else R.string.playlist_source_disabled),
                    color = colors.muted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (pl.lastUpdate > 0L) {
                        stringResource(R.string.playlist_updated, TimeFmt.dateTime(pl.lastUpdate, clock24h))
                    } else {
                        stringResource(R.string.playlist_never_updated)
                    },
                    color = if (pl.lastUpdate > 0L) colors.onBackground else colors.muted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
                if (pl.type.isXtreamLike) {
                    val limit = providerConnectionLimits.effectiveFor(pl.id)
                    Text(
                        if (limit == null) {
                            stringResource(R.string.provider_limit_unknown)
                        } else {
                            stringResource(
                                if (providerConnectionLimits.manualFor(pl.id) != null) {
                                    R.string.provider_limit_manual
                                } else {
                                    R.string.provider_limit_reported
                                },
                                limit,
                            )
                        },
                        color = colors.muted,
                        fontSize = 11.sp,
                        maxLines = 1,
                    )
                }
                }
                if (active) {
                    Text(
                        stringResource(R.string.playlist_active),
                        color = colors.accentText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                } else if (pl.enabled) {
                    FocusButton(label = stringResource(R.string.playlist_use), onClick = { onSelect(pl.id) })
                }
            }
            Spacer(Modifier.height(10.dp))
            if (pl.id in deletingIds) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    com.nova.iptv.ui.components.CenteredProgressIndicator(Modifier.size(18.dp))
                    Text(
                        stringResource(R.string.playlists_delete) + "…",
                        color = colors.danger,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    FlowRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (pl.id in refreshingIds) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                com.nova.iptv.ui.components.CenteredProgressIndicator(Modifier.size(18.dp))
                                Text(
                                    stringResource(R.string.playlist_updating),
                                    color = colors.accentText,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                FocusButton(
                                    label = stringResource(R.string.action_cancel),
                                    onClick = { onCancelRefresh(pl.id) },
                                )
                            }
                        } else {
                            FocusButton(label = stringResource(R.string.playlists_update_now), onClick = { onRefresh(pl) })
                        }
                        FocusButton(label = stringResource(R.string.playlist_source_edit), onClick = { editingSource = pl })
                        FocusButton(label = stringResource(R.string.channel_editor_action), onClick = { onChannelEditor(pl) })
                        if (pl.type.isXtreamLike || pl.type == PlaylistType.STALKER) {
                            FocusButton(label = stringResource(R.string.provider_status_action), onClick = { onProviderStatus(pl) })
                        }
                    }
                    Spacer(Modifier.width(24.dp))
                    // Kept apart from the everyday actions; it still asks for confirmation.
                    FocusButton(
                        label = stringResource(R.string.playlists_delete),
                        onClick = { pendingDelete = pl },
                        destructive = true,
                    )
                }
            }
        }
    }
    editingSource?.let { playlist ->
        PlaylistSourceDialog(
            playlist = playlist,
            onSave = { draft ->
                editingSource = null
                onSaveSource(playlist, draft)
            },
            onMove = { direction -> onMoveSource(playlist.id, direction) },
            onDismiss = { editingSource = null },
        )
    }
    pendingDelete?.let { playlist ->
        ConfirmDialog(
            title = stringResource(R.string.playlist_delete_title),
            body = stringResource(R.string.playlist_delete_body, playlist.name),
            confirmLabel = stringResource(R.string.playlists_delete),
            onConfirm = {
                pendingDelete = null
                onDelete(playlist.id)
            },
            onDismiss = { pendingDelete = null },
        )
    }
    // Combining needs two sources; with one playlist the section only offered an empty dialog.
    if (playlists.size >= 2 || libraries.isNotEmpty()) {
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.playlist_libraries_title),
                color = colors.onBackground,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            FocusButton(
                label = stringResource(R.string.playlist_library_create),
                onClick = { creatingLibrary = true },
            )
        }
        Text(stringResource(R.string.playlist_libraries_hint), color = colors.muted, fontSize = 12.sp)
        libraries.forEach { library ->
            val scopeId = BrowsingScopeId.library(library.id)
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surface2.copy(alpha = 0.30f))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(library.name, color = colors.onBackground, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text(
                            stringResource(R.string.playlist_library_source_count, library.playlistIds.size),
                            color = colors.muted,
                            fontSize = 12.sp,
                        )
                    }
                    if (activePlaylistId == scopeId) {
                        Text(stringResource(R.string.playlist_active), color = colors.accentText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (activePlaylistId != scopeId) {
                        FocusButton(stringResource(R.string.playlist_use), { onSelect(scopeId) })
                    }
                    FocusButton(stringResource(R.string.playlist_source_edit), { editingLibrary = library })
                    FocusButton(stringResource(R.string.playlists_delete), { pendingLibraryDelete = library }, destructive = true)
                }
            }
        }
        // Keeps the hint's last line clear of the pane's bottom edge.
        Spacer(Modifier.height(16.dp))
    }
    if (creatingLibrary || editingLibrary != null) {
        PlaylistLibraryDialog(
            library = editingLibrary,
            playlists = playlists,
            onSave = { name, ids ->
                onSaveLibrary(editingLibrary, name, ids)
                creatingLibrary = false
                editingLibrary = null
            },
            onDismiss = {
                creatingLibrary = false
                editingLibrary = null
            },
        )
    }
    pendingLibraryDelete?.let { library ->
        ConfirmDialog(
            title = stringResource(R.string.playlist_library_delete_title),
            body = stringResource(R.string.playlist_library_delete_body, library.name),
            confirmLabel = stringResource(R.string.playlists_delete),
            onConfirm = {
                pendingLibraryDelete = null
                onDeleteLibrary(library.id)
            },
            onDismiss = { pendingLibraryDelete = null },
        )
    }
}

@Composable
internal fun PlaylistLibraryDialog(
    library: PlaylistLibrary?,
    playlists: List<Playlist>,
    onSave: (String, List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    var name by remember(library?.id) { mutableStateOf(library?.name.orEmpty()) }
    var selectedIds by remember(library?.id) { mutableStateOf(library?.playlistIds.orEmpty()) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BackHandler(onBack = onDismiss)
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.68f)),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .width(680.dp)
                    .heightIn(max = 680.dp)
                    .verticalScroll(rememberScrollState())
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surface2)
                    .padding(24.dp),
            ) {
                Text(
                    stringResource(if (library == null) R.string.playlist_library_create_title else R.string.playlist_library_edit_title),
                    color = colors.onBackground,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(10.dp))
                KeyRow(stringResource(R.string.field_name), name, { name = it })
                Text(stringResource(R.string.playlist_library_sources_label), color = colors.muted, fontSize = 12.sp)
                playlists.forEach { playlist ->
                    val selected = playlist.id in selectedIds
                    val selectedIndex = selectedIds.indexOf(playlist.id)
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(playlist.name, color = colors.onBackground, fontSize = 14.sp)
                            Text(
                                stringResource(if (playlist.enabled) R.string.playlist_source_enabled else R.string.playlist_source_disabled),
                                color = colors.muted,
                                fontSize = 11.sp,
                            )
                        }
                        if (selected) {
                            FocusButton(stringResource(R.string.playlist_source_move_up), {
                                if (selectedIndex > 0) {
                                    selectedIds = selectedIds.toMutableList().apply {
                                        add(selectedIndex - 1, removeAt(selectedIndex))
                                    }
                                }
                            })
                            Spacer(Modifier.width(6.dp))
                            FocusButton(stringResource(R.string.playlist_source_move_down), {
                                if (selectedIndex in 0 until selectedIds.lastIndex) {
                                    selectedIds = selectedIds.toMutableList().apply {
                                        add(selectedIndex + 1, removeAt(selectedIndex))
                                    }
                                }
                            })
                            Spacer(Modifier.width(6.dp))
                        }
                        FocusButton(
                            stringResource(if (selected) R.string.playlist_library_remove else R.string.playlist_library_include),
                            {
                                selectedIds = if (selected) selectedIds - playlist.id else selectedIds + playlist.id
                            },
                        )
                    }
                }
                if (selectedIds.isEmpty()) {
                    Text(stringResource(R.string.playlist_library_source_required), color = colors.danger, fontSize = 12.sp)
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth()) {
                    Spacer(Modifier.weight(1f))
                    FocusButton(stringResource(R.string.action_cancel), onDismiss)
                    Spacer(Modifier.width(8.dp))
                    FocusButton(stringResource(R.string.action_save), {
                        if (name.isNotBlank() && selectedIds.isNotEmpty()) onSave(name, selectedIds)
                    })
                }
            }
        }
    }
}

@Composable
internal fun PlaylistSourceDialog(
    playlist: Playlist,
    onSave: (PlaylistSourceDraft) -> Unit,
    onMove: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    var name by remember(playlist.id) { mutableStateOf(playlist.name) }
    var url by remember(playlist.id) { mutableStateOf(playlist.url) }
    var username by remember(playlist.id) {
        mutableStateOf(if (playlist.type == PlaylistType.STALKER) playlist.resolvedMac.ifBlank { playlist.username } else playlist.username)
    }
    var password by remember(playlist.id) { mutableStateOf("") }
    var epgUrl by remember(playlist.id) { mutableStateOf(playlist.epgUrl) }
    var userAgent by remember(playlist.id) { mutableStateOf(playlist.userAgent) }
    var autoUpdate by remember(playlist.id) { mutableStateOf(playlist.autoUpdate) }
    var interval by remember(playlist.id) { mutableStateOf(playlist.updateIntervalHours.coerceIn(1, 168)) }
    var enabled by remember(playlist.id) { mutableStateOf(playlist.enabled) }
    val intervalOptions = remember(interval) {
        (listOf(1, 3, 6, 12, 24, 48, 72, 168) + interval).distinct().sorted()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BackHandler(onBack = onDismiss)
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.68f)),
            contentAlignment = Alignment.Center,
        ) {
            // Taller than a 1080p TV screen (540 dp): without a height cap and scrolling, the rows
            // below "Auto-update interval" and the Cancel / Save buttons were laid out off-screen
            // and the remote could not reach them. A focused row is scrolled into view.
            Column(
                Modifier
                    .width(680.dp)
                    .heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.92f).dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surface2)
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
            ) {
                Text(
                    stringResource(R.string.playlist_source_edit_title),
                    color = colors.onBackground,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(playlist.type.name, color = colors.muted, fontSize = 12.sp)
                Spacer(Modifier.height(12.dp))
                KeyRow(stringResource(R.string.field_name), name, { name = it })
                when (playlist.type) {
                    PlaylistType.M3U -> {
                        KeyRow(stringResource(R.string.field_url), url, { url = it })
                        KeyRow(stringResource(R.string.field_epg_url), epgUrl, { epgUrl = it })
                        KeyRow(stringResource(R.string.field_user_agent), userAgent, { userAgent = it })
                    }
                    PlaylistType.XTREAM,
                    PlaylistType.ONE_STREAM -> {
                        KeyRow(stringResource(R.string.field_portal), url, { url = it })
                        KeyRow(stringResource(R.string.field_username), username, { username = it })
                        KeyRow(
                            stringResource(R.string.field_password),
                            password,
                            { password = it },
                            placeholder = stringResource(R.string.playlist_password_unchanged),
                            secret = true,
                        )
                    }
                    PlaylistType.STALKER -> {
                        KeyRow(stringResource(R.string.field_portal), url, { url = it })
                        KeyRow(stringResource(R.string.field_mac_address), username, { username = it })
                    }
                    PlaylistType.FILE -> Text(
                        XtreamUrls.safeSourceLabel(playlist.url),
                        color = colors.muted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                ToggleRow(stringResource(R.string.playlist_source_browsing), enabled) { enabled = it }
                ToggleRow(stringResource(R.string.playlist_source_auto_update), autoUpdate) { autoUpdate = it }
                if (autoUpdate) {
                    CycleRow(
                        stringResource(R.string.playlists_interval),
                        intervalOptions,
                        interval,
                        onChange = { interval = it },
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth()) {
                    FocusButton(stringResource(R.string.playlist_source_move_up), { onMove(-1) })
                    Spacer(Modifier.width(8.dp))
                    FocusButton(stringResource(R.string.playlist_source_move_down), { onMove(1) })
                    Spacer(Modifier.weight(1f))
                    FocusButton(stringResource(R.string.action_cancel), onDismiss)
                    Spacer(Modifier.width(8.dp))
                    FocusButton(
                        stringResource(R.string.action_save),
                        {
                            onSave(
                                PlaylistSourceDraft(
                                    name = name,
                                    url = url,
                                    username = username,
                                    password = password,
                                    epgUrl = epgUrl,
                                    userAgent = userAgent,
                                    autoUpdate = autoUpdate,
                                    updateIntervalHours = interval,
                                    enabled = enabled,
                                ),
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun ProviderStatusDialog(
    ui: ProviderStatusUi,
    limits: ProviderConnectionLimits,
    activeStreams: Int = 0,
    clock24h: Boolean,
    onRetry: () -> Unit,
    onSetManualLimit: (Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    val playlist = ui.playlist ?: return
    val colors = LocalNovaPalette.current
    val manualOptions = listOf(0, 1, 2, 3, 4, 5, 6, 8, 10)
    val manualLimit = limits.manualFor(playlist.id) ?: 0
    val unknown = stringResource(R.string.provider_value_unknown)
    val automatic = stringResource(R.string.provider_limit_automatic)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BackHandler(onBack = onDismiss)
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.68f)),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .width(560.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surface2)
                    .padding(26.dp),
            ) {
                Text(
                    stringResource(R.string.provider_status_title),
                    color = colors.onBackground,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(playlist.name, color = colors.muted, fontSize = 13.sp)
                Spacer(Modifier.height(16.dp))
                when {
                    ui.loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                        com.nova.iptv.ui.components.CenteredProgressIndicator(Modifier.size(30.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(R.string.provider_status_checking), color = colors.onBackground)
                    }
                    ui.error.isNotBlank() -> Text(
                        stringResource(R.string.provider_status_failed, ui.error),
                        color = colors.danger,
                        fontSize = 14.sp,
                    )
                    ui.status != null -> {
                        val status = ui.status
                        DiagRow(stringResource(R.string.provider_account_status), status.accountStatus)
                        val days = status.daysUntilExpiration
                        val exp = status.expiresAtMs
                        val expiryText = when {
                            exp == null -> unknown
                            status.isExpired -> stringResource(R.string.provider_account_expired_badge)
                            days != null && days <= 7 -> stringResource(R.string.provider_account_expiring_soon, days)
                            else -> TimeFmt.dateTime(exp, clock24h)
                        }
                        DiagRow(stringResource(R.string.provider_account_expires), expiryText)
                        val connText = buildString {
                            if (activeStreams > 0) {
                                append(stringResource(R.string.provider_active_local_streams, activeStreams))
                                if (status.maxConnections != null) {
                                    append(" / max ${status.maxConnections}")
                                }
                            } else if (status.maxConnections != null) {
                                append("${status.activeConnections ?: 0} / ${status.maxConnections}")
                            } else {
                                append(status.activeConnections?.toString() ?: unknown)
                            }
                            if (manualLimit > 0) {
                                append(" (limit: $manualLimit)")
                            }
                        }
                        DiagRow(stringResource(R.string.provider_account_connections), connText)
                        DiagRow(
                            stringResource(R.string.provider_account_trial),
                            when (status.trial) {
                                true -> stringResource(R.string.provider_value_yes)
                                false -> stringResource(R.string.provider_value_no)
                                null -> unknown
                            },
                        )
                        DiagRow(
                            stringResource(R.string.provider_account_formats),
                            status.allowedFormats.joinToString().ifBlank { unknown },
                        )
                        DiagRow(
                            stringResource(R.string.provider_account_timezone),
                            status.serverTimezone.ifBlank { unknown },
                        )
                        DiagRow(stringResource(R.string.provider_account_latency), "${status.latencyMs} ms")
                    }
                }
                Spacer(Modifier.height(16.dp))
                CycleRow(
                    label = stringResource(R.string.provider_limit_setting),
                    options = manualOptions,
                    value = manualLimit,
                    display = { value ->
                        if (value == 0) automatic else value.toString()
                    },
                    onChange = { value -> onSetManualLimit(value.takeIf { it > 0 }) },
                )
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth()) {
                    FocusButton(
                        label = stringResource(R.string.provider_status_retry),
                        onClick = onRetry,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(10.dp))
                    FocusButton(
                        label = stringResource(R.string.provider_status_close),
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/**
 * The frame every setting row shares: one height, one focus look, OK and Right both act.
 * (Left is left alone so it still moves focus back to the section list.)
 */
@Composable
private fun SettingRowFrame(
    onFocusChange: (Boolean) -> Unit,
    onActivate: () -> Unit,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    val colors = LocalNovaPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .onFocusChanged { onFocusChange(it.isFocused) }
            .focusHighlight(
                focusedScale = 1.0f,
                cornerRadius = 10.dp,
                tint = colors.accent.copy(alpha = 0.18f),
                unfocusedTint = colors.surface2.copy(alpha = 0.30f),
            )
            .clip(RoundedCornerShape(10.dp))
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionRight) {
                    onActivate()
                    true
                } else {
                    false
                }
            }
            .dpadClickable(onClick = onActivate)
            .heightIn(min = 56.dp)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun SettingLabel(label: String, modifier: Modifier = Modifier) {
    val colors = LocalNovaPalette.current
    Text(
        label,
        color = colors.onBackground,
        fontSize = 16.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** The current value; "›" says OK or Right moves to the next choice. Solid when the row is focused. */
@Composable
private fun ValueChip(text: String, focused: Boolean) {
    val colors = LocalNovaPalette.current
    val onTint = inkOn(colors.accent)
    Row(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (focused) colors.accent else colors.accent.copy(alpha = 0.14f))
            .padding(start = 14.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            color = if (focused) onTint else colors.accentText,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
        Spacer(Modifier.width(8.dp))
        Text("›", color = if (focused) onTint else colors.accent.copy(alpha = 0.7f), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun <T> CycleRow(
    label: String,
    options: List<T>,
    value: T,
    display: @Composable (T) -> String = { it.toString() },
    onFocus: (() -> Unit)? = null,
    onChange: (T) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    SettingRowFrame(
        onFocusChange = {
            focused = it
            if (it) onFocus?.invoke()
        },
        onActivate = {
            val i = options.indexOf(value).let { if (it < 0) 0 else it }
            onChange(options[(i + 1) % options.size])
        },
    ) {
        SettingLabel(label, Modifier.weight(1f))
        Spacer(Modifier.width(16.dp))
        ValueChip(display(value), focused)
    }
}

/** On/Off as a switch, with the word next to it so the state reads at a distance too. */
@Composable
internal fun ToggleRow(
    label: String,
    value: Boolean,
    onFocus: (() -> Unit)? = null,
    onChange: (Boolean) -> Unit,
) {
    val colors = LocalNovaPalette.current
    val on = stringResource(R.string.state_on)
    val off = stringResource(R.string.state_off)
    var focused by remember { mutableStateOf(false) }
    SettingRowFrame(
        onFocusChange = {
            focused = it
            if (it) onFocus?.invoke()
        },
        onActivate = { onChange(!value) },
    ) {
        SettingLabel(label, Modifier.weight(1f))
        Spacer(Modifier.width(16.dp))
        Text(
            if (value) on else off,
            color = if (value) colors.accentText else colors.muted,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier
                .width(46.dp)
                .height(26.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(if (value) colors.accent else colors.onBackground.copy(alpha = 0.18f))
                .border(
                    width = if (focused) 2.dp else 0.dp,
                    color = if (focused) colors.onBackground else Color.Transparent,
                    shape = RoundedCornerShape(13.dp),
                ),
            contentAlignment = if (value) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Box(
                Modifier
                    .padding(horizontal = 3.dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(if (value) inkOn(colors.accent) else colors.onBackground.copy(alpha = 0.75f)),
            )
        }
    }
}

@Composable
internal fun KeyRow(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    secret: Boolean = false,
    placeholder: String = "",
    onFocus: (() -> Unit)? = null,
) {
    val colors = LocalNovaPalette.current
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surface2.copy(alpha = 0.30f))
            .heightIn(min = 56.dp)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SettingLabel(label, Modifier.weight(1f))
        
        TvTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = TextStyle(color = colors.onBackground, fontSize = 14.sp),
            cursorBrush = SolidColor(colors.accent),
            visualTransformation = if (secret && !passwordVisible) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
            modifier = Modifier
                .widthIn(min = 220.dp, max = if (secret) 260.dp else 300.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(colors.background.copy(alpha = 0.55f))
                .onFocusChanged { if (it.isFocused) onFocus?.invoke() }
                .focusHighlight(
                    focusedScale = 1.0f,
                    cornerRadius = 0.dp,
                    tint = colors.accent.copy(alpha = 0.18f),
                    unfocusedTint = Color.Transparent,
                )
                .padding(horizontal = 10.dp, vertical = 8.dp),
            decorationBox = { innerTextField ->
                androidx.compose.foundation.layout.Box {
                    if (value.isBlank()) {
                        Text(
                            placeholder.ifBlank { stringResource(R.string.key_press_ok) },
                            color = colors.muted,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    innerTextField()
                }
            }
        )
        if (secret) {
            var eyeFocused by rememberSaveable { mutableStateOf(false) }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (eyeFocused) colors.accent.copy(alpha = 0.15f) else colors.background.copy(alpha = 0.55f))
                    .border(
                        width = if (eyeFocused) 1.5.dp else 0.dp,
                        color = if (eyeFocused) colors.accent else Color.Transparent,
                        shape = RoundedCornerShape(8.dp),
                    )
                    .onFocusChanged { eyeFocused = it.isFocused }
                    .dpadClickable { passwordVisible = !passwordVisible },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = stringResource(
                        if (passwordVisible) R.string.action_hide_password else R.string.action_show_password
                    ),
                    tint = if (eyeFocused) colors.accent else colors.muted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/** Title of a group of settings; the same style on every page. */
@Composable
internal fun SettingsGroupHeader(text: String, modifier: Modifier = Modifier) {
    val colors = LocalNovaPalette.current
    Text(
        text.uppercase(),
        color = colors.accentText,
        fontSize = 12.sp,
        letterSpacing = 1.3.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier.padding(start = 4.dp, top = 10.dp, bottom = 6.dp),
    )
}

data class SettingHelp(
    val title: String,
    val description: String,
    val category: String? = null,
    val recommendation: String? = null,
)

@Composable
internal fun SettingsInspectorPane(
    help: SettingHelp?,
    modifier: Modifier = Modifier,
) {
    val colors = LocalNovaPalette.current
    GlassPanel(modifier = modifier) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(colors.accent),
                )
                Text(
                    text = (help?.category ?: stringResource(R.string.settings_inspector_title)).uppercase(),
                    color = colors.accentText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.4.sp,
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = help?.title ?: stringResource(R.string.settings_inspector_title),
                color = colors.onBackground,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier
                    .width(32.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(colors.accent.copy(alpha = 0.6f)),
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = help?.description.orEmpty(),
                color = colors.onBackground.copy(alpha = 0.85f),
                fontSize = 14.sp,
                lineHeight = 22.sp,
            )
            if (!help?.recommendation.isNullOrBlank()) {
                Spacer(Modifier.height(20.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surface2.copy(alpha = 0.45f))
                        .border(1.dp, colors.accent.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                        .padding(14.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_recommendation).uppercase(),
                        color = colors.accentText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = help.recommendation.orEmpty(),
                        color = colors.onBackground,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                }
            }
        }
    }
}

@Composable
internal fun SettingsCard(
    title: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = LocalNovaPalette.current
    Column(modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        if (!title.isNullOrBlank()) SettingsGroupHeader(title)
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surface2.copy(alpha = 0.20f))
                .border(1.dp, colors.onBackground.copy(alpha = 0.05f), RoundedCornerShape(12.dp))
                .padding(8.dp),
        ) {
            content()
        }
    }
}

@Composable
internal fun SettingsActionTile(
    title: String,
    subtitle: String? = null,
    badge: String? = null,
    isDanger: Boolean = false,
    onClick: () -> Unit,
    onFocus: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LocalNovaPalette.current
    var focused by remember { mutableStateOf(false) }
    val onTint = inkOn(if (isDanger) colors.danger else colors.accent)
    Row(
        modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocus?.invoke()
            }
            .focusHighlight(
                focusedScale = 1.0f,
                cornerRadius = 10.dp,
                tint = if (isDanger) colors.danger else colors.accent,
                unfocusedTint = if (isDanger) colors.danger.copy(alpha = 0.12f) else colors.surface2.copy(alpha = 0.30f),
                showBorder = false,
            )
            .clip(RoundedCornerShape(10.dp))
            .dpadClickable(onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = if (focused) onTint else if (isDanger) colors.danger else colors.onBackground,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    color = if (focused) onTint.copy(alpha = 0.85f) else colors.muted,
                    fontSize = 13.sp,
                    // Two lines cut the smart-feature descriptions mid-word.
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (!badge.isNullOrBlank()) {
            Spacer(Modifier.width(12.dp))
            Box(
                Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (focused) onTint.copy(alpha = 0.2f) else if (isDanger) colors.danger.copy(alpha = 0.2f) else colors.accent.copy(alpha = 0.16f))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Text(
                    badge,
                    color = if (focused) onTint else if (isDanger) colors.danger else colors.accentText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
internal fun DiagRow(label: String, value: String) {
    val colors = LocalNovaPalette.current
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = colors.muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text(value, color = colors.onBackground, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}


