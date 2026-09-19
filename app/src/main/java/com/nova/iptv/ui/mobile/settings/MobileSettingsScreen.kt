package com.nova.iptv.ui.mobile.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nova.iptv.domain.model.AppSettings
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.ThemeName

@Composable
fun MobileSettingsScreen(
    settings: AppSettings,
    playlists: List<Playlist> = emptyList(),
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onAddPlaylist: () -> Unit = {},
    onRefreshPlaylist: (Playlist) -> Unit = {},
    onDeletePlaylist: (String) -> Unit = {},
    onSetPin: (String) -> Unit = {},
    onClearCaches: () -> Unit = {},
    onClearHistory: () -> Unit = {},
    onExportBackup: (Uri) -> Unit = {},
    onImportBackup: (Uri) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var showPinDialog by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }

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
                        val subText = when {
                            playlist.url.isNotBlank() -> playlist.url
                            else -> playlist.type.name
                        }
                        Text(
                            text = subText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { onRefreshPlaylist(playlist) }) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Refresh Playlist",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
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
