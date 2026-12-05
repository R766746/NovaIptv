package com.nova.iptv.ui.mobile.settings

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.nova.iptv.core.util.formatBytes
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Warning
import androidx.compose.ui.graphics.Color
import com.nova.iptv.ui.theme.novaColors
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nova.iptv.BuildConfig
import com.nova.iptv.R
import com.nova.iptv.core.network.CellularStreamingPolicy
import com.nova.iptv.core.util.RecordingSettingsPolicy
import com.nova.iptv.core.util.TimeFmt
import com.nova.iptv.data.local.ParentalSettingsPolicy
import com.nova.iptv.data.playlist.XtreamUrls
import com.nova.iptv.domain.model.AppSettings
import com.nova.iptv.domain.model.ImportProgress
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.ThemeName
import com.nova.iptv.ui.mobile.parental.MobilePinDialog
import com.nova.iptv.ui.settings.PlaylistSourceDraft
import com.nova.iptv.ui.settings.RecordingSummary
import com.nova.iptv.ui.settings.playlistTypeLabel
import kotlinx.coroutines.launch

/** Destructive rows that must ask first. Deleting a source is the one with real consequences. */
private enum class MobileConfirm { DELETE_SOURCE, CLEAR_HISTORY, CLEAR_CACHES, CLEAR_FAVORITES }

/** Which action is waiting on the parental PIN. */
private enum class MobilePinPrompt { UNLOCK_PARENTAL, CHANGE_PIN }

/** Font scales the phone offers; the TV allows the same set. */
private val MOBILE_FONT_SCALES = listOf(0.9f, 1.0f, 1.1f, 1.25f)

@Composable
fun MobileSettingsScreen(
    settings: AppSettings,
    playlists: List<Playlist> = emptyList(),
    // Channel group names of the active source, for the parental lock list.
    channelGroups: List<String> = emptyList(),
    // Live resync progress; non-null from the moment a source update starts until the next one.
    playlistSync: ImportProgress? = null,
    // Ids currently resyncing, so each source row can show its own spinner.
    refreshingIds: Set<String> = emptySet(),
    // Name of the source being resynced, so progress and errors can name it.
    refreshLabel: String = "",
    vaultFallback: Boolean = false,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onAddPlaylist: () -> Unit = {},
    onRefreshPlaylist: (Playlist) -> Unit = {},
    // Stops a resync that is wedged or no longer wanted.
    onCancelRefreshPlaylist: (String) -> Unit = {},
    onDeletePlaylist: (String) -> Unit = {},
    // Editing a source that already exists: URL, EPG address, user agent, auto-update, enabled.
    onSaveSource: (Playlist, PlaylistSourceDraft) -> Unit = { _, _ -> },
    // Which source this device browses. Each device keeps its own choice.
    onSelectPlaylist: (String) -> Unit = {},
    onSetPin: (String) -> Unit = {},
    // Verifies the PIN the user types before a protected action is allowed through.
    onVerifyPin: suspend (String) -> Boolean = { false },
    onClearCaches: () -> Unit = {},
    onClearHistory: () -> Unit = {},
    onClearFavorites: () -> Unit = {},
    // Optional tips / donation links.
    onOpenSupport: () -> Unit = {},
    // Recordings: what is stored, and what is running right now.
    recordingSummary: RecordingSummary = RecordingSummary(),
    onOpenRecordings: () -> Unit = {},
    onDeleteAllRecordings: () -> Unit = {},
    onExportBackup: (Uri) -> Unit = {},
    onImportBackup: (Uri) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var showPinDialog by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var confirmDeleteRecordings by remember { mutableStateOf(false) }
    var folderPickerUnavailable by remember { mutableStateOf(false) }
    var pendingConfirm by remember { mutableStateOf<MobileConfirm?>(null) }
    var pendingDeleteSource by remember { mutableStateOf<Playlist?>(null) }
    var themePickerOpen by remember { mutableStateOf(false) }
    var sourcePickerOpen by remember { mutableStateOf(false) }
    var editingSource by remember { mutableStateOf<Playlist?>(null) }
    // Unlocked for this visit only: leaving Settings re-locks the parental section.
    var parentalUnlocked by remember { mutableStateOf(false) }
    var pinPrompt by remember { mutableStateOf<MobilePinPrompt?>(null) }
    var pinPromptError by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Every fire-and-forget action ends in a message; a tap that does something must say so.
    val announce: (Int) -> Unit = { messageRes ->
        Toast.makeText(context, context.getString(messageRes), Toast.LENGTH_SHORT).show()
    }

    val parentalHasPin = ParentalSettingsPolicy.requiresPin(settings)
    val parentalSectionLocked = parentalHasPin && !parentalUnlocked
    var showParentalCategoriesDialog by remember { mutableStateOf(false) }
    var parentalCategoriesQuery by remember { mutableStateOf("") }
    val activeSource = playlists.firstOrNull { it.id == settings.lastPlaylistId }
        ?: playlists.firstOrNull()
    val recordingFolderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        uri?.let { picked ->
            // Persist the grant, or the folder stops being writable the next time the app starts and
            // recordings begin failing with a storage-permission error.
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    picked,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            onUpdate { s -> s.copy(recTreeUri = picked.toString()) }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        uri?.let { onExportBackup(it) }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        uri?.let { onImportBackup(it) }
    }

    if (showParentalCategoriesDialog) {
        val filteredCategories = remember(channelGroups, parentalCategoriesQuery) {
            val q = parentalCategoriesQuery.trim()
            if (q.isEmpty()) channelGroups
            else channelGroups.filter { it.contains(q, ignoreCase = true) }
        }
        AlertDialog(
            onDismissRequest = { showParentalCategoriesDialog = false },
            title = { Text(stringResource(R.string.parental_manage_categories)) },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = parentalCategoriesQuery,
                        onValueChange = { parentalCategoriesQuery = it },
                        label = { Text(stringResource(R.string.parental_filter_groups)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp)) {
                        items(filteredCategories, key = { "dlg_cat:$it" }) { group ->
                            val groupLocked = group in settings.lockedGroups
                            MobileSettingsRow(
                                title = group,
                                trailing = {
                                    Switch(
                                        checked = groupLocked,
                                        onCheckedChange = { lock ->
                                            onUpdate { current ->
                                                current.copy(
                                                    lockedGroups = if (lock) current.lockedGroups + group
                                                    else current.lockedGroups - group,
                                                )
                                            }
                                        },
                                    )
                                },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showParentalCategoriesDialog = false }) {
                    Text(stringResource(R.string.action_done))
                }
            },
        )
    }

    if (confirmDeleteRecordings) {
        AlertDialog(
            onDismissRequest = { confirmDeleteRecordings = false },
            title = {
                Text(
                    text = stringResource(R.string.mobile_rec_delete_all),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.mobile_rec_delete_all_summary),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDeleteRecordings = false
                        onDeleteAllRecordings()
                    }
                ) {
                    Text(stringResource(R.string.mobile_rec_delete_all_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteRecordings = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showPinDialog) {
        AlertDialog(
            onDismissRequest = {
                showPinDialog = false
                pinInput = ""
            },
            title = {
                Text(
                    text = stringResource(
                        if (parentalHasPin) R.string.parental_change else R.string.parental_set,
                    ),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column {
                    Text(
                        text = stringResource(R.string.mobile_settings_pin_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { if (it.length <= 8) pinInput = it.filter(Char::isDigit) },
                        label = { Text(stringResource(R.string.mobile_pin_label)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (pinInput.isNotBlank()) {
                            onSetPin(pinInput)
                            parentalUnlocked = true
                            showPinDialog = false
                            pinInput = ""
                        }
                    },
                    enabled = pinInput.length >= 4,
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showPinDialog = false
                        pinInput = ""
                    },
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    // --- confirmations for the rows that destroy data -------------------------------------
    pendingConfirm?.let { confirm ->
        val source = pendingDeleteSource
        val (titleRes, bodyRes) = when (confirm) {
            MobileConfirm.DELETE_SOURCE ->
                R.string.mobile_settings_confirm_delete_source_title to
                    R.string.mobile_settings_confirm_delete_source_body
            MobileConfirm.CLEAR_HISTORY ->
                R.string.mobile_settings_confirm_clear_history_title to
                    R.string.mobile_settings_confirm_clear_history_body
            MobileConfirm.CLEAR_CACHES ->
                R.string.mobile_settings_confirm_clear_caches_title to
                    R.string.mobile_settings_confirm_clear_caches_body
            MobileConfirm.CLEAR_FAVORITES ->
                R.string.mobile_settings_confirm_clear_favorites_title to
                    R.string.mobile_settings_confirm_clear_favorites_body
        }
        AlertDialog(
            onDismissRequest = {
                pendingConfirm = null
                pendingDeleteSource = null
            },
            title = { Text(stringResource(titleRes)) },
            text = {
                Text(
                    // The source name is part of the warning: "delete this source?" is not enough when
                    // a device holds three of them.
                    text = if (confirm == MobileConfirm.DELETE_SOURCE && source != null) {
                        stringResource(bodyRes, source.name)
                    } else {
                        stringResource(bodyRes)
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingConfirm = null
                        when (confirm) {
                            MobileConfirm.DELETE_SOURCE -> {
                                val target = pendingDeleteSource
                                pendingDeleteSource = null
                                if (target != null) {
                                    onDeletePlaylist(target.id)
                                    announce(R.string.mobile_settings_source_deleted)
                                }
                            }
                            MobileConfirm.CLEAR_HISTORY -> {
                                onClearHistory()
                                announce(R.string.mobile_settings_history_cleared)
                            }
                            MobileConfirm.CLEAR_CACHES -> {
                                onClearCaches()
                                announce(R.string.mobile_settings_caches_cleared)
                            }
                            MobileConfirm.CLEAR_FAVORITES -> {
                                onClearFavorites()
                                announce(R.string.mobile_settings_favorites_cleared)
                            }
                        }
                    },
                ) {
                    Text(stringResource(R.string.mobile_rec_delete_all_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingConfirm = null
                        pendingDeleteSource = null
                    },
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    // --- which source this device browses (modern bottom sheet) --------------------------
    if (sourcePickerOpen) {
        MobileSourcePickerSheet(
            playlists = playlists,
            activePlaylistId = activeSource?.id,
            onSelect = { selectedId ->
                sourcePickerOpen = false
                onSelectPlaylist(selectedId)
            },
            onDismiss = { sourcePickerOpen = false },
        )
    }

    // --- theme chooser (modern bottom sheet) ----------------------------------------------
    if (themePickerOpen) {
        MobileThemePickerSheet(
            currentTheme = settings.theme,
            onSelectTheme = { theme ->
                themePickerOpen = false
                onUpdate { current -> current.copy(theme = theme) }
            },
            onDismiss = { themePickerOpen = false },
        )
    }

    // --- editing one source ---------------------------------------------------------------
    editingSource?.let { source ->
        MobileSourceEditor(
            playlist = source,
            passwordKnown = source.resolvedPassword.isNotBlank(),
            onSave = { draft ->
                editingSource = null
                onSaveSource(source, draft)
                announce(R.string.mobile_settings_source_saved)
            },
            onDismiss = { editingSource = null },
        )
    }

    // --- parental PIN prompts -------------------------------------------------------------
    pinPrompt?.let { prompt ->
        MobilePinDialog(
            title = stringResource(
                if (prompt == MobilePinPrompt.UNLOCK_PARENTAL) {
                    R.string.mobile_settings_parental_unlock
                } else {
                    R.string.mobile_settings_parental_current
                },
            ),
            error = pinPromptError,
            onSubmit = { pin ->
                scope.launch {
                    if (onVerifyPin(pin)) {
                        pinPromptError = false
                        when (prompt) {
                            MobilePinPrompt.UNLOCK_PARENTAL -> parentalUnlocked = true
                            MobilePinPrompt.CHANGE_PIN -> showPinDialog = true
                        }
                        pinPrompt = null
                    } else {
                        pinPromptError = true
                    }
                }
            },
            onDismiss = {
                pinPrompt = null
                pinPromptError = false
            },
        )
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = novaColors().background,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 16.dp, bottom = 32.dp),
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 28.sp,
                        ),
                        color = novaColors().onBackground,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.mobile_settings_tagline),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = novaColors().accent,
                    )
                }
            }

            // --- 1. PLAYLISTS & SOURCES ---
            item {
                MobileSettingsGroup(title = stringResource(R.string.sec_playlists)) {
                    if (playlists.isNotEmpty()) {
                        MobileSettingsRow(
                            title = stringResource(R.string.mobile_settings_active_source),
                            summary = activeSource?.let { "${it.name} (${playlistTypeLabel(it.type)})" }
                                ?: stringResource(R.string.mobile_settings_active_source_summary),
                            icon = Icons.Default.Dns,
                            iconTint = novaColors().accent,
                            onClick = if (playlists.size > 1) { { sourcePickerOpen = true } } else null,
                            trailing = {
                                activeSource?.let {
                                    MobileSettingsValueBadge(text = it.name)
                                }
                            },
                        )
                        MobileSettingsDivider()
                    }

                    MobileSettingsRow(
                        title = stringResource(R.string.mobile_settings_add_playlist),
                        summary = stringResource(R.string.mobile_settings_add_playlist_summary),
                        icon = Icons.Default.Add,
                        iconTint = novaColors().accent,
                        onClick = { onAddPlaylist() },
                    )

                    if (playlistSync != null) {
                        MobileSettingsDivider()
                        PlaylistSyncCard(playlistSync, refreshLabel)
                    }

                    playlists.forEach { playlist ->
                        MobileSettingsDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = playlist.name,
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 15.sp,
                                        ),
                                        color = novaColors().onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    MobileSettingsValueBadge(
                                        text = playlistTypeLabel(playlist.type),
                                        color = if (playlist.id == activeSource?.id) novaColors().accent else novaColors().muted,
                                    )
                                }
                                val subText = when {
                                    playlist.url.isNotBlank() -> XtreamUrls.safeSourceLabel(playlist.url)
                                    else -> playlistTypeLabel(playlist.type)
                                }
                                Text(
                                    text = subText,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                    color = novaColors().muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (playlist.lastUpdate > 0L) {
                                        stringResource(
                                            R.string.playlist_updated,
                                            TimeFmt.dateTime(playlist.lastUpdate, settings.clock24h),
                                        )
                                    } else {
                                        stringResource(R.string.playlist_never_updated)
                                    },
                                    maxLines = 1,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                    color = if (playlist.lastUpdate > 0L) novaColors().muted else MaterialTheme.colorScheme.outline,
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { editingSource = playlist }) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = stringResource(R.string.mobile_settings_edit_source),
                                        tint = novaColors().accent,
                                    )
                                }
                                IconButton(
                                    onClick = { onRefreshPlaylist(playlist) },
                                    enabled = playlist.id !in refreshingIds,
                                ) {
                                    if (playlist.id in refreshingIds) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            strokeWidth = 2.dp,
                                            color = novaColors().accent,
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = stringResource(R.string.action_refresh),
                                            tint = novaColors().accent,
                                        )
                                    }
                                }
                                if (playlist.id in refreshingIds) {
                                    IconButton(onClick = { onCancelRefreshPlaylist(playlist.id) }) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = stringResource(R.string.action_cancel),
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        pendingDeleteSource = playlist
                                        pendingConfirm = MobileConfirm.DELETE_SOURCE
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = stringResource(R.string.mobile_settings_confirm_delete_source_title),
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // --- 2. APPEARANCE & DISPLAY ---
            item {
                MobileSettingsGroup(title = stringResource(R.string.sec_appearance)) {
                    MobileSettingsRow(
                        title = stringResource(R.string.appearance_theme),
                        summary = stringResource(R.string.mobile_settings_theme_summary),
                        icon = Icons.Default.Palette,
                        iconTint = Color(0xFF6C5CE7),
                        onClick = { themePickerOpen = true },
                        trailing = {
                            MobileSettingsValueBadge(text = themeLabel(settings.theme))
                        },
                    )
                    MobileSettingsDivider()

                    val currentScale = settings.fontScale
                    MobileSettingsRow(
                        title = stringResource(R.string.mobile_settings_text_size),
                        summary = stringResource(R.string.mobile_settings_text_size_summary),
                        icon = Icons.Default.FormatSize,
                        iconTint = Color(0xFF00D2A0),
                        onClick = {
                            val index = MOBILE_FONT_SCALES.indexOfFirst { kotlin.math.abs(it - currentScale) < 0.001f }
                            val next = MOBILE_FONT_SCALES[(if (index < 0) 1 else index + 1) % MOBILE_FONT_SCALES.size]
                            onUpdate { s -> s.copy(fontScale = next) }
                        },
                        trailing = {
                            MobileSettingsValueBadge(text = "${(currentScale * 100).toInt()}%")
                        },
                    )
                    MobileSettingsDivider()

                    MobileSettingsRow(
                        title = stringResource(R.string.clock_24h),
                        summary = stringResource(R.string.mobile_settings_clock_summary),
                        icon = Icons.Default.Schedule,
                        iconTint = Color(0xFF29B6F6),
                        trailing = {
                            Switch(
                                checked = settings.clock24h,
                                onCheckedChange = { checked ->
                                    onUpdate { s -> s.copy(clock24h = checked) }
                                },
                            )
                        },
                    )
                    MobileSettingsDivider()

                    MobileSettingsRow(
                        title = stringResource(R.string.mobile_settings_channel_numbers),
                        summary = stringResource(R.string.mobile_settings_channel_numbers_summary),
                        icon = Icons.Default.Tag,
                        iconTint = Color(0xFFFFB020),
                        trailing = {
                            Switch(
                                checked = settings.showNumbers,
                                onCheckedChange = { checked ->
                                    onUpdate { s -> s.copy(showNumbers = checked) }
                                },
                            )
                        },
                    )
                }
            }

            // --- 3. PLAYBACK ENGINE ---
            item {
                MobileSettingsGroup(title = stringResource(R.string.sec_player)) {
                    MobileSettingsRow(
                        title = stringResource(R.string.mobile_settings_autoplay_next),
                        summary = stringResource(R.string.mobile_settings_autoplay_next_summary),
                        icon = Icons.Default.PlayCircle,
                        iconTint = Color(0xFFFF6B6B),
                        trailing = {
                            Switch(
                                checked = settings.autoPlayNextEpisode,
                                onCheckedChange = { checked ->
                                    onUpdate { s -> s.copy(autoPlayNextEpisode = checked) }
                                },
                            )
                        },
                    )
                    MobileSettingsDivider()

                    MobileSettingsRow(
                        title = stringResource(R.string.mobile_settings_tunneling),
                        summary = stringResource(R.string.mobile_settings_tunneling_summary),
                        icon = Icons.Default.Bolt,
                        iconTint = Color(0xFF3D8BFD),
                        trailing = {
                            Switch(
                                checked = settings.liveTunneling,
                                onCheckedChange = { checked ->
                                    onUpdate { s -> s.copy(liveTunneling = checked) }
                                },
                            )
                        },
                    )
                    MobileSettingsDivider()

                    MobileSettingsRow(
                        title = stringResource(R.string.mobile_settings_hero_trailers),
                        summary = stringResource(R.string.mobile_settings_hero_trailers_summary),
                        icon = Icons.Default.Movie,
                        iconTint = Color(0xFFFF4D8D),
                        trailing = {
                            Switch(
                                checked = settings.heroTrailers,
                                onCheckedChange = { checked ->
                                    onUpdate { s -> s.copy(heroTrailers = checked) }
                                },
                            )
                        },
                    )
                    MobileSettingsDivider()

                    MobileSettingsRow(
                        title = stringResource(R.string.mobile_settings_cellular_warn),
                        summary = stringResource(R.string.mobile_settings_cellular_warn_summary),
                        icon = Icons.Default.Warning,
                        iconTint = Color(0xFFFFB020),
                        trailing = {
                            Switch(
                                checked = settings.warnOnCellular,
                                onCheckedChange = { checked ->
                                    onUpdate { s -> s.copy(warnOnCellular = checked) }
                                },
                            )
                        },
                    )
                    MobileSettingsDivider()

                    val cellularQualityLabel = when (CellularStreamingPolicy.normalizeBitrateKbps(settings.cellularMaxBitrateKbps)) {
                        CellularStreamingPolicy.BITRATE_DATA_SAVER_720P_KBPS -> stringResource(R.string.mobile_cellular_quality_720p)
                        CellularStreamingPolicy.BITRATE_BALANCED_1080P_KBPS -> stringResource(R.string.mobile_cellular_quality_1080p)
                        else -> stringResource(R.string.mobile_cellular_quality_unlimited)
                    }
                    MobileSettingsRow(
                        title = stringResource(R.string.mobile_settings_cellular_quality),
                        summary = stringResource(R.string.mobile_settings_cellular_quality_summary),
                        icon = Icons.Default.Dns,
                        iconTint = Color(0xFF00D2A0),
                        onClick = {
                            onUpdate { s ->
                                s.copy(
                                    cellularMaxBitrateKbps = CellularStreamingPolicy.nextBitrateChoiceKbps(
                                        s.cellularMaxBitrateKbps,
                                    ),
                                )
                            }
                        },
                        trailing = {
                            MobileSettingsValueBadge(text = cellularQualityLabel)
                        },
                    )
                }
            }

            // --- 4. RECORDINGS & STORAGE ---
            item {
                MobileSettingsGroup(title = stringResource(R.string.sec_recordings)) {
                    val folderLabel = when {
                        folderPickerUnavailable -> stringResource(R.string.mobile_rec_folder_picker_unavailable)
                        settings.recTreeUri.isNotBlank() -> stringResource(R.string.rec_external_folder_selected)
                        else -> stringResource(R.string.rec_app_folder_selected)
                    }
                    MobileStorageWidget(
                        folderLabel = folderLabel,
                        recordingSummary = recordingSummary,
                        onPickFolder = {
                            runCatching { recordingFolderLauncher.launch(null) }
                                .onFailure { folderPickerUnavailable = true }
                        },
                    )

                    if (settings.recTreeUri.isNotBlank()) {
                        MobileSettingsDivider()
                        MobileSettingsRow(
                            title = stringResource(R.string.rec_use_app_folder),
                            summary = stringResource(R.string.mobile_rec_use_app_summary),
                            icon = Icons.Default.Folder,
                            onClick = { onUpdate { s -> s.copy(recTreeUri = "") } },
                        )
                    }

                    MobileSettingsDivider()
                    val limit = RecordingSettingsPolicy.concurrent(settings.recConcurrentLimit)
                    val runningNow = when {
                        recordingSummary.active > 0 -> stringResource(R.string.mobile_rec_running_now, recordingSummary.active)
                        recordingSummary.scheduled > 0 -> stringResource(R.string.mobile_rec_scheduled_count, recordingSummary.scheduled)
                        else -> stringResource(R.string.mobile_rec_none_running)
                    }
                    MobileSettingsRow(
                        title = stringResource(R.string.mobile_rec_concurrent_title),
                        summary = runningNow,
                        icon = Icons.Default.Videocam,
                        iconTint = novaColors().accent,
                        onClick = {
                            onUpdate { s ->
                                s.copy(
                                    recConcurrentLimit = RecordingSettingsPolicy.nextChoice(
                                        s.recConcurrentLimit,
                                        RecordingSettingsPolicy.CONCURRENT_CHOICES,
                                    )
                                )
                            }
                        },
                        trailing = {
                            MobileSettingsValueBadge(text = stringResource(R.string.mobile_rec_at_once_value, limit))
                        },
                    )

                    MobileSettingsDivider()
                    val padding = RecordingSettingsPolicy.paddingMinutes(settings.recPaddingMin)
                    MobileSettingsRow(
                        title = stringResource(R.string.rec_padding),
                        summary = if (padding == 0) stringResource(R.string.mobile_rec_padding_none)
                            else stringResource(R.string.mobile_rec_padding_summary, padding),
                        icon = Icons.Default.Timer,
                        iconTint = Color(0xFF29B6F6),
                        onClick = {
                            onUpdate { s ->
                                s.copy(
                                    recPaddingMin = RecordingSettingsPolicy.nextChoice(
                                        s.recPaddingMin,
                                        RecordingSettingsPolicy.PADDING_CHOICES_MIN,
                                    )
                                )
                            }
                        },
                        trailing = {
                            MobileSettingsValueBadge(text = stringResource(R.string.runtime_min, padding))
                        },
                    )

                    MobileSettingsDivider()
                    MobileSettingsRow(
                        title = stringResource(R.string.rec_delete_watched),
                        summary = stringResource(R.string.rec_delete_watched_summary),
                        icon = Icons.Default.DeleteSweep,
                        iconTint = Color(0xFFFFB020),
                        trailing = {
                            Switch(
                                checked = settings.recDeleteWatched,
                                onCheckedChange = { checked ->
                                    onUpdate { s -> s.copy(recDeleteWatched = checked) }
                                },
                            )
                        },
                    )

                    MobileSettingsDivider()
                    MobileSettingsRow(
                        title = stringResource(R.string.sec_recordings),
                        summary = if (recordingSummary.count > 0) {
                            stringResource(
                                R.string.mobile_rec_storage_summary,
                                formatBytes(recordingSummary.bytes),
                                recordingSummary.count,
                            )
                        } else {
                            stringResource(R.string.mobile_rec_nothing_stored)
                        },
                        icon = Icons.Default.Videocam,
                        iconTint = novaColors().accent,
                        onClick = onOpenRecordings,
                    )

                    if (recordingSummary.count > 0) {
                        MobileSettingsDivider()
                        MobileSettingsRow(
                            title = stringResource(R.string.mobile_rec_delete_all),
                            summary = stringResource(R.string.mobile_rec_delete_all_summary),
                            icon = Icons.Default.Delete,
                            iconTint = MaterialTheme.colorScheme.error,
                            onClick = { confirmDeleteRecordings = true },
                        )
                    }
                }
            }

            // --- 5. SECURITY & PARENTAL ---
            item {
                val vaultFallbackTitle = stringResource(R.string.mobile_settings_vault_fallback_title)
                val vaultFallbackSummary = stringResource(R.string.mobile_settings_vault_fallback_summary)
                MobileSettingsGroup(title = stringResource(R.string.sec_parental)) {
                    if (vaultFallback) {
                        MobileSettingsRow(
                            title = vaultFallbackTitle,
                            summary = vaultFallbackSummary,
                            icon = Icons.Default.Warning,
                            iconTint = MaterialTheme.colorScheme.error,
                        )
                        MobileSettingsDivider()
                    }
                    if (parentalSectionLocked) {
                        MobileSettingsRow(
                            title = stringResource(R.string.mobile_settings_parental_locked),
                            summary = stringResource(R.string.mobile_settings_parental_locked_summary),
                            icon = Icons.Default.Lock,
                            iconTint = novaColors().accent,
                            onClick = { pinPrompt = MobilePinPrompt.UNLOCK_PARENTAL },
                        )
                    } else {
                        MobileSettingsRow(
                            title = stringResource(R.string.mobile_settings_parental_enabled),
                            summary = stringResource(
                                if (settings.parentalPinHash.isBlank()) {
                                    R.string.mobile_settings_pin_missing
                                } else {
                                    R.string.mobile_settings_pin_active
                                },
                            ),
                            icon = Icons.Default.Shield,
                            iconTint = Color(0xFF00D2A0),
                            trailing = {
                                Switch(
                                    checked = settings.parentalEnabled,
                                    onCheckedChange = { enabled ->
                                        if (enabled && !parentalHasPin) {
                                            showPinDialog = true
                                        } else {
                                            onUpdate { s -> s.copy(parentalEnabled = enabled) }
                                        }
                                    },
                                )
                            },
                        )

                        if (settings.parentalEnabled) {
                            MobileSettingsDivider()
                            MobileSettingsRow(
                                title = stringResource(
                                    if (parentalHasPin) R.string.parental_change else R.string.parental_set,
                                ),
                                summary = stringResource(R.string.mobile_settings_pin_body),
                                icon = Icons.Default.Password,
                                iconTint = novaColors().accent,
                                onClick = {
                                    if (parentalHasPin) {
                                        pinPrompt = MobilePinPrompt.CHANGE_PIN
                                    } else {
                                        showPinDialog = true
                                    }
                                },
                            )

                            if (channelGroups.isNotEmpty()) {
                                MobileSettingsDivider()
                                Column(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.parental_locked_groups),
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = novaColors().accent,
                                    )
                                    Text(
                                        text = stringResource(R.string.mobile_settings_parental_groups_hint),
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                        color = novaColors().muted,
                                    )
                                }
                                if (channelGroups.size <= 25) {
                                    channelGroups.forEach { group ->
                                        val groupLocked = group in settings.lockedGroups
                                        MobileSettingsRow(
                                            title = group,
                                            trailing = {
                                                Switch(
                                                    checked = groupLocked,
                                                    onCheckedChange = { lock ->
                                                        onUpdate { current ->
                                                            current.copy(
                                                                lockedGroups = if (lock) {
                                                                    current.lockedGroups + group
                                                                } else {
                                                                    current.lockedGroups - group
                                                                },
                                                            )
                                                        }
                                                    },
                                                )
                                            },
                                        )
                                    }
                                } else {
                                    val lockedInScope = remember(channelGroups, settings.lockedGroups) {
                                        channelGroups.filter { it in settings.lockedGroups }
                                    }
                                    MobileSettingsRow(
                                        title = stringResource(R.string.parental_manage_categories),
                                        summary = stringResource(
                                            R.string.parental_manage_categories_summary,
                                            lockedInScope.size,
                                            channelGroups.size,
                                        ),
                                        icon = Icons.Default.Lock,
                                        iconTint = novaColors().accent,
                                        onClick = { showParentalCategoriesDialog = true },
                                    )
                                    lockedInScope.take(8).forEach { group ->
                                        MobileSettingsRow(
                                            title = group,
                                            trailing = {
                                                Switch(
                                                    checked = true,
                                                    onCheckedChange = { lock ->
                                                        if (!lock) {
                                                            onUpdate { current ->
                                                                current.copy(lockedGroups = current.lockedGroups - group)
                                                            }
                                                        }
                                                    },
                                                )
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // --- 6. DATA & SYSTEM BACKUP ---
            item {
                MobileSettingsGroup(title = stringResource(R.string.mobile_settings_sec_data)) {
                    MobileSettingsRow(
                        title = stringResource(R.string.clear_cache),
                        summary = stringResource(R.string.mobile_settings_clear_cache_summary),
                        icon = Icons.Default.CleaningServices,
                        iconTint = Color(0xFF29B6F6),
                        onClick = { pendingConfirm = MobileConfirm.CLEAR_CACHES },
                    )
                    MobileSettingsDivider()

                    MobileSettingsRow(
                        title = stringResource(R.string.clear_history),
                        summary = stringResource(R.string.mobile_settings_clear_history_summary),
                        icon = Icons.Default.History,
                        iconTint = Color(0xFFFFB020),
                        onClick = { pendingConfirm = MobileConfirm.CLEAR_HISTORY },
                    )
                    MobileSettingsDivider()

                    MobileSettingsRow(
                        title = stringResource(R.string.mobile_settings_clear_favorites),
                        summary = stringResource(R.string.mobile_settings_clear_favorites_summary),
                        icon = Icons.Default.Favorite,
                        iconTint = Color(0xFFFF4D8D),
                        onClick = { pendingConfirm = MobileConfirm.CLEAR_FAVORITES },
                    )
                    MobileSettingsDivider()

                    MobileSettingsRow(
                        title = stringResource(R.string.backup_export),
                        summary = stringResource(R.string.mobile_settings_export_summary),
                        icon = Icons.Default.FileUpload,
                        iconTint = Color(0xFF6C5CE7),
                        onClick = { exportLauncher.launch("nova_backup.json") },
                    )
                    MobileSettingsDivider()

                    MobileSettingsRow(
                        title = stringResource(R.string.backup_import),
                        summary = stringResource(R.string.mobile_settings_import_summary),
                        icon = Icons.Default.FileDownload,
                        iconTint = Color(0xFF00D2A0),
                        onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                    )
                }
            }

            // --- 7. SUPPORT VESPER (optional tips) ---
            item {
                MobileSupportCard(onOpenSupport = onOpenSupport)
            }

            // --- 8. ABOUT & SUPPORT ---
            item {
                MobileSettingsGroup(title = stringResource(R.string.sec_about)) {
                    MobileSettingsRow(
                        title = "Vesper v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        summary = stringResource(R.string.about_player_only),
                        icon = Icons.Default.Info,
                        iconTint = novaColors().muted,
                    )
                    MobileSettingsDivider()

                    MobileSettingsRow(
                        title = stringResource(R.string.about_privacy),
                        summary = stringResource(R.string.privacy_url),
                        icon = Icons.Default.Policy,
                        iconTint = novaColors().muted,
                        onClick = { openUrl(context, R.string.privacy_url) },
                    )
                    MobileSettingsDivider()

                    MobileSettingsRow(
                        title = stringResource(R.string.about_feedback),
                        summary = stringResource(R.string.feedback_url),
                        icon = Icons.Default.MailOutline,
                        iconTint = novaColors().muted,
                        onClick = { openUrl(context, R.string.feedback_url) },
                    )
                }
            }

            // --- 9. ON-DEVICE SMART FEATURES: information only, at the very end of the list ---
            item {
                MobileSettingsGroup(title = stringResource(R.string.smart_features_title)) {
                    Text(
                        text = stringResource(R.string.smart_features_privacy),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                    listOf(
                        Triple(R.string.smart_search_title, R.string.smart_search_desc, Icons.Default.Search),
                        Triple(R.string.smart_guide_title, R.string.smart_guide_desc, Icons.Default.Schedule),
                        Triple(R.string.smart_backup_title, R.string.smart_backup_desc, Icons.Default.Refresh),
                        Triple(R.string.smart_tonight_title, R.string.smart_tonight_desc, Icons.Default.Star),
                    ).forEachIndexed { index, (titleRes, descRes, icon) ->
                        if (index > 0) MobileSettingsDivider()
                        MobileSettingsRow(
                            title = stringResource(titleRes),
                            summary = stringResource(descRes),
                            icon = icon,
                            summaryMaxLines = Int.MAX_VALUE,
                        )
                    }
                }
            }
        }
    }
}

/** Opens a link from settings without taking the app down when no browser answers. */
private fun openUrl(context: android.content.Context, urlRes: Int) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(context.getString(urlRes))),
        )
    }
}

/** The stored theme as its own name; the old boolean could not tell CINEMA from MIDNIGHT. */
@Composable
private fun themeLabel(theme: ThemeName): String = stringResource(
    when (theme) {
        ThemeName.MIDNIGHT -> R.string.theme_midnight
        ThemeName.DARK -> R.string.theme_dark
        ThemeName.CINEMA -> R.string.theme_cinema
        ThemeName.LIGHT -> R.string.theme_light
    },
)

/** A plain headline for a value (the About version line), not a tappable row. */
@Composable
private fun SettingsSectionHeaderText(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
    )
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
    )
}

/**
 * Resync status for the sources list.
 *
 * Sits above the list, stays after completion so the outcome is readable ("Live TV 812  Movies
 * 4310  Series 1204"), and turns red on failure — a resync that fails must never look like a tap
 * that did nothing.
 */
@Composable
private fun PlaylistSyncCard(
    sync: ImportProgress,
    sourceName: String,
) {
    val failed = sync.stage == ImportProgress.Stage.ERROR
    val busy = sync.active
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        color = if (failed) {
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        },
        shape = MaterialTheme.shapes.medium,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            if (busy) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Spacer(Modifier.size(10.dp))
            }
            Column(Modifier.fillMaxWidth()) {
                Text(
                    text = sync.userMessage(),
                    fontWeight = FontWeight.Medium,
                    color = if (failed) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
                if (sourceName.isNotBlank() && (busy || failed)) {
                    Text(
                        text = if (failed) sourceName else stringResource(R.string.playlist_updating) + " · " + sourceName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (sync.hasKindCounts) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.playlist_progress_live, sync.liveDone, sync.liveTotal),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.playlist_progress_movies, sync.moviesDone, sync.moviesTotal),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.playlist_progress_series, sync.seriesDone, sync.seriesTotal),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}
