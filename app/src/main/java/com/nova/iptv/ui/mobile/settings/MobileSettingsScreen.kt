package com.nova.iptv.ui.mobile.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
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
import com.nova.iptv.R
import com.nova.iptv.core.util.RecordingSettingsPolicy
import com.nova.iptv.core.util.TimeFmt
import com.nova.iptv.domain.model.AppSettings
import com.nova.iptv.domain.model.ImportProgress
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.ThemeName
import com.nova.iptv.ui.settings.RecordingSummary

@Composable
fun MobileSettingsScreen(
    settings: AppSettings,
    playlists: List<Playlist> = emptyList(),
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
    onSetPin: (String) -> Unit = {},
    onClearCaches: () -> Unit = {},
    onClearHistory: () -> Unit = {},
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

    val context = LocalContext.current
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
                    text = "Set Parental PIN",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column {
                    Text(
                        text = "Enter a numeric PIN to protect mature content and parental settings.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { if (it.length <= 8) pinInput = it.filter(Char::isDigit) },
                        label = { Text("4-8 Digit PIN") },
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
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showPinDialog = false
                        pinInput = ""
                    },
                ) {
                    Text("Cancel")
                }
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
                    text = "Settings",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            // Playlists & Sources Section
            item {
                SettingsSectionHeader("Playlists & Sources")
            }

            item {
                ListItem(
                    headlineContent = { Text("Add Playlist", fontWeight = FontWeight.SemiBold) },
                    supportingContent = { Text("Add M3U, Xtream, or Stalker portal") },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Add Playlist",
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
                            IconButton(onClick = { onDeletePlaylist(playlist.id) }) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Delete Playlist",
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
                SettingsSectionHeader("General & Display")
            }

            item {
                ListItem(
                    headlineContent = { Text("24-Hour Clock") },
                    supportingContent = { Text("Show time in 24-hour format") },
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
                    headlineContent = { Text("Channel Numbers") },
                    supportingContent = { Text("Display numeric channel indices in listings") },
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
                ListItem(
                    headlineContent = { Text("Dark Theme") },
                    supportingContent = { Text(if (settings.theme == ThemeName.LIGHT) "Light Theme" else "Dark/Midnight Theme") },
                    trailingContent = {
                        Switch(
                            checked = settings.theme != ThemeName.LIGHT,
                            onCheckedChange = { isDark ->
                                onUpdate { s ->
                                    s.copy(theme = if (isDark) ThemeName.MIDNIGHT else ThemeName.LIGHT)
                                }
                            },
                        )
                    },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = DividerDefaults.color.copy(alpha = 0.5f))
            }

            // Playback Section
            item {
                SettingsSectionHeader("Playback")
            }

            item {
                ListItem(
                    headlineContent = { Text("Autoplay Next Episode") },
                    supportingContent = { Text("Automatically play subsequent episodes in series") },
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
                    headlineContent = { Text("Video Tunneling") },
                    supportingContent = { Text("Hardware-accelerated live video pipeline") },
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
                SettingsSectionHeader("Parental Controls")
            }

            item {
                ListItem(
                    headlineContent = { Text("Parental Controls Enabled") },
                    supportingContent = {
                        Text(
                            if (settings.parentalPinHash.isBlank()) "PIN not configured"
                            else "PIN protection active",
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
                    headlineContent = { Text("Change PIN") },
                    supportingContent = { Text("Set or update your parental control security PIN") },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Change PIN",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    },
                    modifier = Modifier.clickable { showPinDialog = true },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = DividerDefaults.color.copy(alpha = 0.5f))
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
                        Text(listOfNotNull(stored, free).joinToString(" \u00b7 "))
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
                SettingsSectionHeader("Data & Storage")
            }

            item {
                ListItem(
                    headlineContent = { Text("Clear Image Caches") },
                    supportingContent = { Text("Clear cached channel logos and movie artwork") },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Default.CleaningServices,
                            contentDescription = "Clear Caches",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    },
                    modifier = Modifier.clickable { onClearCaches() },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = DividerDefaults.color.copy(alpha = 0.5f))
            }

            item {
                ListItem(
                    headlineContent = { Text("Clear Watch History") },
                    supportingContent = { Text("Clear resume points and recently watched items") },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = "Clear History",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    },
                    modifier = Modifier.clickable { onClearHistory() },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = DividerDefaults.color.copy(alpha = 0.5f))
            }

            item {
                ListItem(
                    headlineContent = { Text("Export Backup") },
                    supportingContent = { Text("Export playlists, groups, and settings to JSON file") },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Default.FileUpload,
                            contentDescription = "Export Backup",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    },
                    modifier = Modifier.clickable { exportLauncher.launch("nova_backup.json") },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = DividerDefaults.color.copy(alpha = 0.5f))
            }

            item {
                ListItem(
                    headlineContent = { Text("Import Backup") },
                    supportingContent = { Text("Restore playlists, groups, and settings from JSON file") },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Default.FileDownload,
                            contentDescription = "Import Backup",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    },
                    modifier = Modifier.clickable { importLauncher.launch(arrayOf("application/json", "*/*")) },
                )
            }
        }
    }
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
