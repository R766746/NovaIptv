package com.nova.iptv.ui.mobile.settings

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nova.iptv.R
import com.nova.iptv.core.util.formatBytes
import com.nova.iptv.data.playlist.XtreamUrls
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.ThemeName
import com.nova.iptv.ui.settings.RecordingSummary
import com.nova.iptv.ui.settings.playlistTypeLabel
import com.nova.iptv.ui.settings.themeLabel
import com.nova.iptv.ui.theme.novaColors

/**
 * Modern grouped container card for mobile settings (One UI / iOS 18 style).
 * Replaces monolithic 40-item flat lists with clean, rounded structural sections.
 */
@Composable
fun MobileSettingsGroup(
    title: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        if (!title.isNullOrBlank()) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp,
                    fontSize = 11.sp,
                ),
                color = novaColors().accent,
                modifier = Modifier.padding(start = 8.dp, bottom = 6.dp, top = 8.dp),
            )
        }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF14121A),
            border = BorderStroke(1.dp, Color(0x1FFFFFFF)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(),
                content = content,
            )
        }
    }
}

/**
 * Standard tactile row inside a [MobileSettingsGroup].
 */
@Composable
fun MobileSettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = novaColors().accent,
    iconBg: Color = iconTint.copy(alpha = 0.14f),
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    /** Lines of summary before it is cut with an ellipsis; info rows pass more to show it all. */
    summaryMaxLines: Int = 2,
) {
    val rowModifier = if (onClick != null) {
        modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    } else {
        modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp)
    }

    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                ),
                color = novaColors().onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!summary.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    ),
                    color = novaColors().muted,
                    maxLines = summaryMaxLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (trailing != null) {
            Spacer(modifier = Modifier.width(10.dp))
            trailing()
        } else if (onClick != null) {
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = novaColors().muted.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * Inset divider for rows inside a [MobileSettingsGroup].
 */
@Composable
fun MobileSettingsDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier.padding(start = 58.dp, end = 14.dp),
        thickness = 0.6.dp,
        color = Color(0x18FFFFFF),
    )
}

/**
 * Value badge chip (e.g., "90%", "Cinema", "2 at once").
 */
@Composable
fun MobileSettingsValueBadge(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = novaColors().accent,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(0.8.dp, color.copy(alpha = 0.4f)),
        modifier = modifier,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
            ),
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

/**
 * Visual storage and DVR status widget with color breakdown bar.
 */
@Composable
fun MobileStorageWidget(
    folderLabel: String,
    recordingSummary: RecordingSummary,
    onPickFolder: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = novaColors()
    val usedBytes = recordingSummary.bytes
    val hasFree = recordingSummary.freeBytes != null && (recordingSummary.freeBytes ?: 0L) >= 0L
    val freeBytes = recordingSummary.freeBytes ?: 0L
    val totalBytes = usedBytes + freeBytes
    val usedRatio = if (hasFree && totalBytes > 0L) {
        (usedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Storage,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = stringResource(R.string.mobile_rec_storage_title),
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                        ),
                        color = colors.onBackground,
                    )
                    Text(
                        text = folderLabel,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = colors.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            TextButton(
                onClick = onPickFolder,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(
                    text = stringResource(R.string.rec_pick_folder),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.accent,
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Multi-segment storage bar
        val trackColor = if (hasFree) Color(0xFF5A5868) else Color(0xFF262432)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(trackColor),
        ) {
            if (usedRatio > 0.005f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction = usedRatio.coerceAtLeast(0.04f))
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(colors.accent),
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(colors.accent),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "${stringResource(R.string.sec_recordings)}: ${formatBytes(usedBytes)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = colors.onBackground,
                )
            }

            if (recordingSummary.freeBytes != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF5A5868)),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.rec_storage_free, formatBytes(freeBytes)),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = colors.muted,
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.rec_storage_free_unknown),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = colors.muted,
                )
            }
        }
    }
}

/**
 * Modal bottom sheet with visual theme swatches.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MobileThemePickerSheet(
    currentTheme: ThemeName,
    onSelectTheme: (ThemeName) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState()
    val colors = novaColors()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF14121A),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Text(
                text = stringResource(R.string.mobile_settings_choose_theme),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.onBackground,
                modifier = Modifier.padding(bottom = 16.dp),
            )

            ThemeName.entries.forEach { theme ->
                val selected = theme == currentTheme
                val (previewBg, previewSurface) = when (theme) {
                    ThemeName.MIDNIGHT -> Color(0xFF08070C) to Color(0xFF110F18)
                    ThemeName.DARK -> Color(0xFF121212) to Color(0xFF1C1C1E)
                    ThemeName.CINEMA -> Color(0xFF000000) to Color(0xFF0A0A0A)
                    ThemeName.LIGHT -> Color(0xFFF4F6FA) to Color(0xFFFFFFFF)
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) colors.accent.copy(alpha = 0.12f) else Color(0xFF1B1924),
                    border = BorderStroke(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) colors.accent else Color(0x1AFFFFFF),
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp)
                        .clickable(
                            role = Role.Button,
                            onClick = { onSelectTheme(theme) },
                        ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Color preview swatches
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(8.dp)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .background(previewBg),
                            )
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .background(previewSurface),
                            )
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .background(colors.accent),
                            )
                        }

                        Spacer(modifier = Modifier.width(16.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = themeLabel(theme),
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = colors.onBackground,
                            )
                        }

                        if (selected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(28.dp))
        }
    }
}

/**
 * Modal bottom sheet for choosing the active playlist source.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MobileSourcePickerSheet(
    playlists: List<Playlist>,
    activePlaylistId: String?,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState()
    val colors = novaColors()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF14121A),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Text(
                text = stringResource(R.string.mobile_settings_choose_source),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.onBackground,
                modifier = Modifier.padding(bottom = 16.dp),
            )

            playlists.forEach { playlist ->
                val selected = playlist.id == activePlaylistId
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) colors.accent.copy(alpha = 0.12f) else Color(0xFF1B1924),
                    border = BorderStroke(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) colors.accent else Color(0x1AFFFFFF),
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp)
                        .clickable(
                            role = Role.Button,
                            onClick = { onSelect(playlist.id) },
                        ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = playlist.name,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = colors.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                MobileSettingsValueBadge(
                                    text = playlistTypeLabel(playlist.type),
                                    color = if (selected) colors.accent else colors.muted,
                                )
                            }
                            if (playlist.url.isNotBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = XtreamUrls.safeSourceLabel(playlist.url),
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                    color = colors.muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        if (selected) {
                            Spacer(modifier = Modifier.width(10.dp))
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(28.dp))
        }
    }
}

/**
 * Premium VIP / Subscription card in Settings.
 */
@Composable
fun MobileVipCard(
    onOpenSubscription: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = novaColors()
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF18151F),
        border = BorderStroke(1.dp, Brush.horizontalGradient(listOf(colors.accent.copy(alpha = 0.6f), Color(0x1FFFFFFF)))),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clickable(
                role = Role.Button,
                onClick = onOpenSubscription,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(colors.accent, colors.accent.copy(alpha = 0.4f)),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.Star,
                    contentDescription = null,
                    tint = Color.Black,
                    modifier = Modifier.size(24.dp),
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.subscription_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.onBackground,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    MobileSettingsValueBadge(text = "PRO", color = colors.accent)
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.mobile_settings_subscription_summary),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = colors.muted,
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.muted.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
