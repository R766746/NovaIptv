package com.nova.iptv.ui.mobile.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nova.iptv.domain.model.AppSettings
import com.nova.iptv.domain.model.ThemeName

@Composable
fun MobileSettingsScreen(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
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
                                onUpdate { s -> s.copy(parentalEnabled = enabled) }
                            },
                        )
                    },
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
