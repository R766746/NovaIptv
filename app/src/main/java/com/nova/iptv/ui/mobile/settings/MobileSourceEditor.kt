package com.nova.iptv.ui.mobile.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.nova.iptv.R
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.PlaylistType
import com.nova.iptv.domain.model.isXtreamLike
import com.nova.iptv.ui.settings.PlaylistSourceDraft

/**
 * Editing a source, on a phone.
 *
 * The TV has had this for a while (`SettingsScreen.savePlaylistSource`); the phone could only add,
 * refresh and delete, which meant a typo'd URL or a portal that moved could only be fixed by deleting
 * the source and importing the whole catalogue again.
 *
 * The fields shown follow the source type, because the shape of the credentials differs: an M3U needs
 * a URL (and optionally an EPG URL), Xtream and 1Stream need URL + username + password, Stalker needs
 * portal + MAC address (kept in the username field, as the importer expects). `updateIntervalHours` is
 * clamped to the same 1–168 window the ViewModel enforces.
 */
@Composable
fun MobileSourceEditor(
    playlist: Playlist,
    passwordKnown: Boolean,
    onSave: (PlaylistSourceDraft) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember(playlist.id) { mutableStateOf(playlist.name) }
    var url by remember(playlist.id) { mutableStateOf(playlist.url) }
    var username by remember(playlist.id) {
        mutableStateOf(if (playlist.type == PlaylistType.STALKER) playlist.resolvedMac.ifBlank { playlist.username } else playlist.username)
    }
    var password by remember(playlist.id) { mutableStateOf("") }
    var epgUrl by remember(playlist.id) { mutableStateOf(playlist.epgUrl) }
    var userAgent by remember(playlist.id) { mutableStateOf(playlist.userAgent) }
    var autoUpdate by remember(playlist.id) { mutableStateOf(playlist.autoUpdate) }
    var intervalHours by remember(playlist.id) { mutableStateOf(playlist.updateIntervalHours.toString()) }
    var enabled by remember(playlist.id) { mutableStateOf(playlist.enabled) }

    val xtreamLike = playlist.type.isXtreamLike
    val stalker = playlist.type == PlaylistType.STALKER
    val canSave = name.isNotBlank() && (playlist.type == PlaylistType.FILE || url.isNotBlank())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.mobile_settings_edit_source)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.mobile_settings_edit_source_summary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.mobile_settings_source_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it.trim() },
                    label = {
                        Text(
                            stringResource(
                                if (stalker) R.string.mobile_settings_source_portal
                                else R.string.mobile_settings_source_url,
                            ),
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (stalker) {
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it.trim() },
                        label = { Text(stringResource(R.string.mobile_settings_source_mac)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else if (xtreamLike) {
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it.trim() },
                        label = { Text(stringResource(R.string.mobile_settings_source_username)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(stringResource(R.string.mobile_settings_source_password)) },
                        supportingText = {
                            Text(
                                stringResource(
                                    if (passwordKnown) R.string.mobile_settings_source_password_keep
                                    else R.string.mobile_settings_source_password_missing,
                                ),
                            )
                        },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (!xtreamLike) {
                    OutlinedTextField(
                        value = epgUrl,
                        onValueChange = { epgUrl = it.trim() },
                        label = { Text(stringResource(R.string.mobile_settings_source_epg)) },
                        supportingText = { Text(stringResource(R.string.mobile_settings_source_epg_hint)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                OutlinedTextField(
                    value = userAgent,
                    onValueChange = { userAgent = it },
                    label = { Text(stringResource(R.string.mobile_settings_source_ua)) },
                    supportingText = { Text(stringResource(R.string.mobile_settings_source_ua_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.mobile_settings_source_auto_update))
                        Text(
                            text = stringResource(R.string.mobile_settings_source_auto_update_summary),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = autoUpdate, onCheckedChange = { autoUpdate = it })
                }
                OutlinedTextField(
                    value = intervalHours,
                    onValueChange = { typed -> intervalHours = typed.filter(Char::isDigit).take(3) },
                    label = { Text(stringResource(R.string.mobile_settings_source_interval)) },
                    supportingText = { Text(stringResource(R.string.mobile_settings_source_interval_hint)) },
                    singleLine = true,
                    enabled = autoUpdate,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.mobile_settings_source_enabled))
                        Text(
                            text = stringResource(R.string.mobile_settings_source_enabled_summary),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        PlaylistSourceDraft(
                            name = name.trim(),
                            url = url.trim(),
                            username = username.trim(),
                            password = password,
                            epgUrl = epgUrl.trim(),
                            userAgent = userAgent.trim(),
                            autoUpdate = autoUpdate,
                            updateIntervalHours = intervalHours.toIntOrNull()?.coerceIn(1, 168)
                                ?: playlist.updateIntervalHours.coerceIn(1, 168),
                            enabled = enabled,
                        ),
                    )
                },
                enabled = canSave,
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
