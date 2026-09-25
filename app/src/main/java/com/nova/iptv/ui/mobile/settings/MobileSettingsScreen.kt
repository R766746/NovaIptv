package com.nova.iptv.ui.mobile.settings

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import com.nova.iptv.core.util.RecordingSettingsPolicy
import com.nova.iptv.core.util.TimeFmt
import com.nova.iptv.domain.model.AppSettings
import com.nova.iptv.domain.model.ImportProgress
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.ThemeName
import com.nova.iptv.ui.mobile.parental.MobilePinDialog
import com.nova.iptv.ui.settings.PlaylistSourceDraft
import com.nova.iptv.ui.settings.RecordingSummary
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
    // Premium plans and purchase restore, on this device.
    onOpenSubscription: () -> Unit = {},
    // Recordings: what is stored, and what is running right now.
    recordingSummary: RecordingSummary = RecordingSummary(),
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

    val parentalHasPin = settings.parentalPinHash.isNotBlank()
    val parentalSectionLocked = settings.parentalEnabled && parentalHasPin && !parentalUnlocked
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
                            onUpdate { s -> s.copy(parentalEnabled = true) }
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

    // --- which source this device browses ------------------------------------------------
    if (sourcePickerOpen) {
        AlertDialog(
            onDismissRequest = { sourcePickerOpen = false },
            title = { Text(stringResource(R.string.mobile_settings_choose_source)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    playlists.forEach { playlist ->
                        val selected = playlist.id == activeSource?.id
                        ListItem(
                            headlineContent = {
                                Text(
                                    text = playlist.name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            },
                            supportingContent = {
                                Text(playlist.type.name, style = MaterialTheme.typography.bodySmall)
                            },
                            leadingContent = {
                                RadioButton(selected = selected, onClick = null)
                            },
                            modifier = Modifier.clickable {
                                sourcePickerOpen = false
                                onSelectPlaylist(playlist.id)
                            },
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { sourcePickerOpen = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    // --- theme chooser --------------------------------------------------------------------
    if (themePickerOpen) {
        AlertDialog(
            onDismissRequest = { themePickerOpen = false },
            title = { Text(stringResource(R.string.mobile_settings_choose_theme)) },
            text = {
                Column {
                    ThemeName.entries.forEach { theme ->
                        ListItem(
                            headlineContent = { Text(themeLabel(theme)) },
                            leadingContent = {
                                RadioButton(
                                    selected = settings.theme == theme,
                                    onClick = null,
                                )
                            },
                            modifier = Modifier.clickable {
                                themePickerOpen = false
                                onUpdate { current -> current.copy(theme = theme) }
                            },
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { themePickerOpen = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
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
        color = MaterialTheme.colorScheme.background,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 16.dp),
        ) {
            item {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            // Playlists & Sources Section
            item {
                SettingsSectionHeader(stringResource(R.string.sec_playlists))
            }

            if (playlists.isNotEmpty()) {
                item {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.mobile_settings_active_source)) },
                        supportingContent = {
                            Text(
                                text = activeSource?.let { source ->
                                    "${source.name} \u00b7 " +
                                        stringResource(R.string.mobile_settings_active_source_summary)
                                }.orEmpty(),
                                maxLines = 2,
                            )
                        },
                        trailingContent = {
                            TextButton(onClick = { sourcePickerOpen = true }) {
                                Text(stringResource(R.string.mobile_settings_choose_source))
                            }
                        },
                        modifier = Modifier.clickable(enabled = playlists.size > 1) {
                            sourcePickerOpen = true
                        },
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = DividerDefaults.color.copy(alpha = 0.5f))
                }
            }

            item {
                ListItem(
                    headlineContent = {
                        Text(
                            text = stringResource(R.string.mobile_settings_add_playlist),
                            fontWeight = FontWeight.SemiBold,
                        )
                    },
                    supportingContent = { Text(stringResource(R.string.mobile_settings_add_playlist_summary)) },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(R.string.mobile_settings_add_playlist),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    },
                    modifier = Modifier.clickable { onAddPlaylist() },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = DividerDefaults.color.copy(alpha = 0.5f))
            }

            if (playlistSync != null) {
                item {
                    PlaylistSyncCard(playlistSync, refreshLabel)
                }
            }

            items(playlists, key = { it.id }) { playlist ->
                ListItem(
                    headlineContent = {
                        Text(
                            text = playlist.name,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    supportingContent = {
                        Column {
                            val subText = when {
                                playlist.url.isNotBlank() -> playlist.url
                                else -> playlist.type.name
                            }
                            Text(
                                text = subText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            // The TV pane has always shown this; without it a resync on mobile had
                            // no visible outcome at all.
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
                                style = MaterialTheme.typography.bodySmall,
                                color = if (playlist.lastUpdate > 0L) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.outline
                                },
                            )
                        }
                    },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { editingSource = playlist }) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = stringResource(R.string.mobile_settings_edit_source),
                                    tint = MaterialTheme.colorScheme.primary,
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
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = stringResource(R.string.action_refresh),
                                        tint = MaterialTheme.colorScheme.primary,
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
                    },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = DividerDefaults.color.copy(alpha = 0.3f))
            }

            // General / Display Section
            item {
                SettingsSectionHeader(stringResource(R.string.sec_general))
            }

            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.clock_24h)) },
                    supportingContent = { Text(stringResource(R.string.mobile_settings_clock_summary)) },
                    trailingContent = {
                        Switch(
                            checked = settings.clock24h,
                            onCheckedChange = { checked ->
                                onUpdate { s -> s.copy(clock24h = checked) }
                            },
                        )
                    },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = DividerDefaults.color.copy(alpha = 0.5f))
            }

            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.mobile_settings_channel_numbers)) },
                    supportingContent = {
                        Text(stringResource(R.string.mobile_settings_channel_numbers_summary))
                    },
                    trailingContent = {
                        Switch(
                            checked = settings.showNumbers,
                            onCheckedChange = { checked ->
                                onUpdate { s -> s.copy(showNumbers = checked) }
                            },
                        )
                    },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = DividerDefaults.color.copy(alpha = 0.5f))
            }

            item {
                val currentScale = settings.fontScale
                ListItem(
                    headlineContent = { Text(stringResource(R.string.mobile_settings_text_size)) },
                    supportingContent = { Text(stringResource(R.string.mobile_settings_text_size_summary)) },
                    trailingContent = {
                        Text(
                            text = "${(currentScale * 100).toInt()}%",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                    },
                    modifier = Modifier.clickable {
                        val index = MOBILE_FONT_SCALES.indexOfFirst { kotlin.math.abs(it - currentScale) < 0.001f }
                        val next = MOBILE_FONT_SCALES[(if (index < 0) 1 else index + 1) % MOBILE_FONT_SCALES.size]
                        onUpdate { s -> s.copy(fontScale = next) }
                    },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = DividerDefaults.color.copy(alpha = 0.5f))
            }

            item {
                // A switch cannot represent four themes, and the old one silently rewrote DARK or
                // CINEMA to MIDNIGHT when it was toggled. The value that is set is the value shown.
                ListItem(
                    headlineContent = { Text(stringResource(R.string.appearance_theme)) },
                    supportingContent = { Text(stringResource(R.string.mobile_settings_theme_summary)) },
                    trailingContent = {
                        Text(
                            text = themeLabel(settings.theme),
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                    },
                    modifier = Modifier.clickable { themePickerOpen = true },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = DividerDefaults.color.copy(alpha = 0.5f))
            }

            // Playback Section
            item {
                SettingsSectionHeader(stringResource(R.string.sec_player))
            }

            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.mobile_settings_autoplay_next)) },
                    supportingContent = {
                        Text(stringResource(R.string.mobile_settings_autoplay_next_summary))
                    },
                    trailingContent = {
                        Switch(
                            checked = settings.autoPlayNextEpisode,
                            onCheckedChange = { checked ->
                                onUpdate { s -> s.copy(autoPlayNextEpisode = checked) }
                            },
                        )
                    },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = DividerDefaults.color.copy(alpha = 0.5f))
            }

            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.mobile_settings_tunneling)) },
                    supportingContent = {
                        Text(stringResource(R.string.mobile_settings_tunneling_summary))
                    },
                    trailingContent = {
                        Switch(
                            checked = settings.liveTunneling,
                            onCheckedChange = { checked ->
                                onUpdate { s -> s.copy(liveTunneling = checked) }
                            },
                        )
                    },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = DividerDefaults.color.copy(alpha = 0.5f))
            }

            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.mobile_settings_hero_trailers)) },
                    supportingContent = {
                        Text(stringResource(R.string.mobile_settings_hero_trailers_summary))
                    },
                    trailingContent = {
                        Switch(
                            checked = settings.heroTrailers,
                            onCheckedChange = { checked ->
                                onUpdate { s -> s.copy(heroTrailers = checked) }
                            },
                        )
                    },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = DividerDefaults.color.copy(alpha = 0.5f))
            }

            // Parental Controls Section
            item {
                SettingsSectionHeader(stringResource(R.string.sec_parental))
            }

            if (parentalSectionLocked) {
                // Locked the same way the TV pane is: with a PIN set, the section cannot be changed
                // until the PIN is entered, so the device a child is holding cannot be unlocked by
                // simply walking into Settings and switching the controls off.
                item {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.mobile_settings_parental_locked)) },
                        supportingContent = { Text(stringResource(R.string.mobile_settings_parental_locked_summary)) },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        },
                        trailingContent = {
                            TextButton(onClick = { pinPrompt = MobilePinPrompt.UNLOCK_PARENTAL }) {
                                Text(stringResource(R.string.mobile_settings_parental_unlock))
                            }
                        },
                        modifier = Modifier.clickable { pinPrompt = MobilePinPrompt.UNLOCK_PARENTAL },
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = DividerDefaults.color.copy(alpha = 0.5f))
                }
            } else {
                item {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.mobile_settings_parental_enabled)) },
                        supportingContent = {
                            Text(
                                stringResource(
                                    if (settings.parentalPinHash.isBlank()) {
                                        R.string.mobile_settings_pin_missing
                                    } else {
                                        R.string.mobile_settings_pin_active
                                    },
                                ),
                            )
                        },
                        trailingContent = {
                            Switch(
                                checked = settings.parentalEnabled,
                                onCheckedChange = { enabled ->
                                    if (enabled && settings.parentalPinHash.isBlank()) {
                                        showPinDialog = true
                                    } else {
                                        onUpdate { s -> s.copy(parentalEnabled = enabled) }
                                    }
                                },
                            )
                        },
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = DividerDefaults.color.copy(alpha = 0.5f))
                }

                item {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.parental_change)) },
                        supportingContent = { Text(stringResource(R.string.mobile_settings_pin_summary)) },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = stringResource(R.string.parental_change),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        },
                        modifier = Modifier.clickable {
                            // Changing a PIN is itself protected: the current one is required first.
                            if (parentalHasPin) {
                                pinPrompt = MobilePinPrompt.CHANGE_PIN
                            } else {
                                showPinDialog = true
                            }
                        },
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = DividerDefaults.color.copy(alpha = 0.5f))
                }

                if (settings.parentalEnabled) {
                    item {
                        Text(
                            text = stringResource(R.string.mobile_settings_parental_groups_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                    item {
                        Text(
                            text = stringResource(R.string.parental_locked_groups),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                        )
                    }
                    items(channelGroups, key = { it }) { group ->
                        val groupLocked = group in settings.lockedGroups
                        ListItem(
                            headlineContent = {
                                Text(text = group, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            trailingContent = {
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
                    item {
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = DividerDefaults.color.copy(alpha = 0.5f))
                    }
                }
            }

            // Recordings Section. The phone has no Recordings screen, so the controls that decide
            // whether a capture is kept, how many may run, and where it lands live here.
            item {
                SettingsSectionHeader(stringResource(R.string.sec_recordings))
            }

            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.rec_folder)) },
                    supportingContent = {
                        Text(
                            when {
                                folderPickerUnavailable -> stringResource(R.string.mobile_rec_folder_picker_unavailable)
                                settings.recTreeUri.isNotBlank() -> stringResource(R.string.rec_external_folder_selected)
                                else -> stringResource(R.string.rec_app_folder_selected)
                            }
                        )
                    },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Default.Folder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    },
                    trailingContent = {
                        TextButton(
                            onClick = {
                                // A device without a folder picker must not crash the screen.
                                runCatching { recordingFolderLauncher.launch(null) }
                                    .onFailure { folderPickerUnavailable = true }
                            }
                        ) {
                            Text(stringResource(R.string.rec_pick_folder))
                        }
                    },
                )
                if (settings.recTreeUri.isNotBlank()) {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.rec_use_app_folder)) },
                        supportingContent = { Text(stringResource(R.string.mobile_rec_use_app_summary)) },
                        modifier = Modifier.clickable { onUpdate { s -> s.copy(recTreeUri = "") } },
                    )
                }
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = DividerDefaults.color.copy(alpha = 0.5f))
            }

            item {
                val limit = RecordingSettingsPolicy.concurrent(settings.recConcurrentLimit)
                val runningNow = when {
                    recordingSummary.active > 0 -> stringResource(R.string.mobile_rec_running_now, recordingSummary.active)
                    recordingSummary.scheduled > 0 -> stringResource(R.string.mobile_rec_scheduled_count, recordingSummary.scheduled)
                    else -> stringResource(R.string.mobile_rec_none_running)
                }
                ListItem(
                    headlineContent = { Text(stringResource(R.string.mobile_rec_concurrent_title)) },
                    supportingContent = { Text(runningNow) },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Default.Videocam,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    },
                    trailingContent = {
                        Text(
                            text = stringResource(R.string.mobile_rec_at_once_value, limit),
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                    },
                    modifier = Modifier.clickable {
                        onUpdate { s ->
                            s.copy(
                                recConcurrentLimit = RecordingSettingsPolicy.nextChoice(
                                    s.recConcurrentLimit,
                                    RecordingSettingsPolicy.CONCURRENT_CHOICES,
                                )
                            )
                        }
                    },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = DividerDefaults.color.copy(alpha = 0.5f))
            }

            item {
                val padding = RecordingSettingsPolicy.paddingMinutes(settings.recPaddingMin)
                ListItem(
                    headlineContent = { Text(stringResource(R.string.rec_padding)) },
                    supportingContent = {
                        Text(
                            if (padding == 0) stringResource(R.string.mobile_rec_padding_none)
                            else stringResource(R.string.mobile_rec_padding_summary, padding)
                        )
                    },
                    trailingContent = {
                        Text(
                            text = padding.toString(),
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                    },
                    modifier = Modifier.clickable {
                        onUpdate { s ->
                            s.copy(
                                recPaddingMin = RecordingSettingsPolicy.nextChoice(
                                    s.recPaddingMin,
                                    RecordingSettingsPolicy.PADDING_CHOICES_MIN,
                                )
                            )
                        }
                    },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = DividerDefaults.color.copy(alpha = 0.5f))
            }

            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.rec_delete_watched)) },
                    supportingContent = { Text(stringResource(R.string.rec_delete_watched_summary)) },
                    trailingContent = {
                        Switch(
                            checked = settings.recDeleteWatched,
                            onCheckedChange = { checked ->
                                onUpdate { s -> s.copy(recDeleteWatched = checked) }
                            },
                        )
                    },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = DividerDefaults.color.copy(alpha = 0.5f))
            }

            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.mobile_rec_storage_title)) },
                    supportingContent = {
                        val stored = if (recordingSummary.count == 0) {
                            stringResource(R.string.mobile_rec_nothing_stored)
                        } else {
                            stringResource(
                                R.string.mobile_rec_storage_summary,
                                RecordingSettingsPolicy.formatBytes(recordingSummary.bytes),
                                recordingSummary.count,
                            )
                        }
                        val free = recordingSummary.freeBytes?.let {
                            stringResource(R.string.mobile_rec_free_space, RecordingSettingsPolicy.formatBytes(it))
                        }
                        val freeBytes = recordingSummary.freeBytes
                        val usedRatio = if (freeBytes != null && freeBytes >= 0L) {
                            val total = recordingSummary.bytes + freeBytes
                            if (total > 0L) {
                                (recordingSummary.bytes.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                            } else {
                                0f
                            }
                        } else {
                            0f
                        }
                        Column(Modifier.fillMaxWidth()) {
                            Text(listOfNotNull(stored, free).joinToString(" · "))
                            if (freeBytes != null) {
                                Spacer(Modifier.height(8.dp))
                                LinearProgressIndicator(
                                    progress = { usedRatio },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                )
                            }
                        }
                    },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = null,
                            tint = if (recordingSummary.count == 0) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.error,
                        )
                    },
                    modifier = Modifier.clickable(enabled = recordingSummary.count > 0) {
                        confirmDeleteRecordings = true
                    },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = DividerDefaults.color.copy(alpha = 0.5f))
            }

            // Data & Storage Section
            item {
                SettingsSectionHeader(stringResource(R.string.mobile_settings_sec_data))
            }

            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.clear_cache)) },
                    supportingContent = {
                        Text(stringResource(R.string.mobile_settings_clear_cache_summary))
                    },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Default.CleaningServices,
                            contentDescription = stringResource(R.string.clear_cache),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    },
                    modifier = Modifier.clickable { pendingConfirm = MobileConfirm.CLEAR_CACHES },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = DividerDefaults.color.copy(alpha = 0.5f))
            }

            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.clear_history)) },
                    supportingContent = {
                        Text(stringResource(R.string.mobile_settings_clear_history_summary))
                    },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = stringResource(R.string.clear_history),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    },
                    modifier = Modifier.clickable { pendingConfirm = MobileConfirm.CLEAR_HISTORY },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = DividerDefaults.color.copy(alpha = 0.5f))
            }

            item {
                // The phone shows favorites in My List and in the Guide's Favorites tab, so it has to
                // be able to clear them too - the TV has had this row all along.
                ListItem(
                    headlineContent = { Text(stringResource(R.string.mobile_settings_clear_favorites)) },
                    supportingContent = { Text(stringResource(R.string.mobile_settings_clear_favorites_summary)) },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    },
                    modifier = Modifier.clickable { pendingConfirm = MobileConfirm.CLEAR_FAVORITES },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = DividerDefaults.color.copy(alpha = 0.5f))
            }

            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.backup_export)) },
                    supportingContent = { Text(stringResource(R.string.mobile_settings_export_summary)) },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Default.FileUpload,
                            contentDescription = stringResource(R.string.backup_export),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    },
                    modifier = Modifier.clickable { exportLauncher.launch("nova_backup.json") },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = DividerDefaults.color.copy(alpha = 0.5f))
            }

            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.backup_import)) },
                    supportingContent = { Text(stringResource(R.string.mobile_settings_import_summary)) },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Default.FileDownload,
                            contentDescription = stringResource(R.string.backup_import),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    },
                    modifier = Modifier.clickable { importLauncher.launch(arrayOf("application/json", "*/*")) },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = DividerDefaults.color.copy(alpha = 0.5f))
            }

            // Subscription lives here as well as on the TV: whichever device the viewer picked up can
            // show the plans and restore a purchase.
            item {
                SettingsSectionHeader(stringResource(R.string.sec_subscription))
            }

            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.subscription_title)) },
                    supportingContent = { Text(stringResource(R.string.mobile_settings_subscription_summary)) },
                    modifier = Modifier.clickable { onOpenSubscription() },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = DividerDefaults.color.copy(alpha = 0.5f))
            }

            item {
                SettingsSectionHeader(stringResource(R.string.sec_about))
            }

            item {
                SettingsSectionHeaderText(
                    stringResource(R.string.about_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                )
                Text(
                    text = stringResource(R.string.about_player_only),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.about_privacy)) },
                    modifier = Modifier.clickable { openUrl(context, R.string.privacy_url) },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = DividerDefaults.color.copy(alpha = 0.5f))
            }

            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.about_feedback)) },
                    modifier = Modifier.clickable { openUrl(context, R.string.feedback_url) },
                )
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
