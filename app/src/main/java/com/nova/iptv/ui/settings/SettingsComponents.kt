package com.nova.iptv.ui.settings

import android.net.Uri
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.activity.compose.BackHandler
import androidx.tv.material3.Text
import com.nova.iptv.R
import com.nova.iptv.core.util.TimeFmt
import com.nova.iptv.domain.model.AppSettings
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.EpgSource
import com.nova.iptv.domain.model.ImportProgress
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.PlaylistType
import com.nova.iptv.domain.model.ProviderConnectionLimits
import com.nova.iptv.nav.dpadClickable
import com.nova.iptv.nav.focusHighlight
import com.nova.iptv.nav.TvLazyColumn
import com.nova.iptv.ui.components.ConfirmDialog
import com.nova.iptv.ui.components.FocusButton
import com.nova.iptv.ui.theme.LocalNovaPalette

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
    val uri = remember(source.url) { Uri.parse(source.url) }
    val location = if (uri.scheme.equals("content", ignoreCase = true)) {
        stringResource(R.string.epg_source_local)
    } else {
        buildString {
            append(uri.host.orEmpty())
            uri.path?.takeIf { it.isNotBlank() && it != "/" }?.let(::append)
        }.ifBlank { source.url.substringBefore('?') }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surface2.copy(alpha = 0.30f))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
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
        }
        FocusButton(
            label = stringResource(if (source.enabled) R.string.epg_source_disable else R.string.epg_source_enable),
            onClick = onToggle,
        )
        Spacer(Modifier.width(8.dp))
        FocusButton(label = stringResource(R.string.epg_source_delete), onClick = onDelete)
    }
}

@Composable
internal fun PlaylistsPane(
    playlists: List<Playlist>,
    playlistSync: ImportProgress?,
    clock24h: Boolean,
    providerConnectionLimits: ProviderConnectionLimits,
    onAdd: () -> Unit,
    onRefresh: (Playlist) -> Unit,
    onDelete: (String) -> Unit,
    onProviderStatus: (Playlist) -> Unit,
    onHiddenChannels: (Playlist) -> Unit,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
) {
    val colors = LocalNovaPalette.current
    var pendingDelete by remember { mutableStateOf<Playlist?>(null) }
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
                    color = if (playlistSync.active) colors.accent else if (playlistSync.stage == ImportProgress.Stage.ERROR) colors.danger else colors.muted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
                if (playlistSync.hasKindCounts) {
                    Spacer(Modifier.height(4.dp))
                    Text("Live TVs  ${playlistSync.liveDone}/${playlistSync.liveTotal}", color = colors.onBackground, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text("Movies  ${playlistSync.moviesDone}/${playlistSync.moviesTotal}", color = colors.onBackground, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text("Series  ${playlistSync.seriesDone}/${playlistSync.seriesTotal}", color = colors.onBackground, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    playlists.forEach { pl ->
        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 5.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surface2.copy(alpha = 0.30f))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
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
                    "${pl.type}  ·  ${pl.url.take(48)}",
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
                if (pl.type == PlaylistType.XTREAM) {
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
            FocusButton(label = stringResource(R.string.hidden_channels_action), onClick = { onHiddenChannels(pl) })
            Spacer(Modifier.width(8.dp))
            if (pl.type == PlaylistType.XTREAM) {
                FocusButton(label = stringResource(R.string.provider_status_action), onClick = { onProviderStatus(pl) })
                Spacer(Modifier.width(8.dp))
            }
            FocusButton(label = stringResource(R.string.playlists_update_now), onClick = { onRefresh(pl) })
            Spacer(Modifier.width(8.dp))
            FocusButton(label = stringResource(R.string.playlists_delete), onClick = { pendingDelete = pl })
        }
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
}

@Composable
internal fun HiddenChannelsDialog(
    playlist: Playlist,
    channels: List<Channel>,
    onUnhide: (String) -> Unit,
    onUnhideAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalNovaPalette.current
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
                    .width(680.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surface2)
                    .padding(26.dp),
            ) {
                Text(
                    stringResource(R.string.hidden_channels_title),
                    color = colors.onBackground,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    stringResource(R.string.hidden_channels_subtitle, playlist.name, channels.size),
                    color = colors.muted,
                    fontSize = 13.sp,
                )
                Spacer(Modifier.height(14.dp))
                if (channels.isEmpty()) {
                    Text(stringResource(R.string.hidden_channels_empty), color = colors.muted, fontSize = 14.sp)
                    Spacer(Modifier.height(16.dp))
                } else {
                    FocusButton(
                        label = stringResource(R.string.hidden_channels_restore_all),
                        onClick = onUnhideAll,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    TvLazyColumn(Modifier.fillMaxWidth().height(390.dp)) {
                        items(channels, key = { it.id }, contentType = { "hidden-channel" }) { channel ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.background.copy(alpha = 0.46f))
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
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
                                        channel.groupName.ifBlank { stringResource(R.string.all_channels) },
                                        color = colors.muted,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                FocusButton(
                                    label = stringResource(R.string.hidden_channels_restore),
                                    onClick = { onUnhide(channel.id) },
                                )
                            }
                        }
                    }
                }
                FocusButton(
                    label = stringResource(R.string.provider_status_close),
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
internal fun ProviderStatusDialog(
    ui: ProviderStatusUi,
    limits: ProviderConnectionLimits,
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
                        DiagRow(
                            stringResource(R.string.provider_account_expires),
                            status.expiresAtMs?.let { TimeFmt.dateTime(it, clock24h) } ?: unknown,
                        )
                        DiagRow(
                            stringResource(R.string.provider_account_connections),
                            if (status.maxConnections == null) {
                                status.activeConnections?.toString() ?: unknown
                            } else {
                                "${status.activeConnections ?: 0} / ${status.maxConnections}"
                            },
                        )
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

@Composable
internal fun <T> CycleRow(
    label: String,
    options: List<T>,
    value: T,
    display: (T) -> String = { it.toString() },
    onChange: (T) -> Unit,
) {
    val colors = LocalNovaPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .focusHighlight(
                focusedScale = 1.0f,
                cornerRadius = 0.dp,
                tint = colors.accent.copy(alpha = 0.16f),
                unfocusedTint = colors.surface2.copy(alpha = 0.30f),
            )
            .clip(RoundedCornerShape(0.dp))
            .dpadClickable {
                val i = options.indexOf(value).let { if (it < 0) 0 else it }
                onChange(options[(i + 1) % options.size])
            }
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = colors.onBackground,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
            maxLines = 1,
        )
        Box(
            Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(colors.accent.copy(alpha = 0.16f))
                .padding(horizontal = 12.dp, vertical = 4.dp),
        ) {
            Text(
                display(value),
                color = colors.accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
internal fun ToggleRow(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    val on = stringResource(R.string.state_on)
    val off = stringResource(R.string.state_off)
    CycleRow(label, listOf(false, true), value, display = { if (it) on else off }, onChange = onChange)
}

@Composable
internal fun KeyRow(label: String, value: String, onChange: (String) -> Unit) {
    val colors = LocalNovaPalette.current
    val keyboard = LocalSoftwareKeyboardController.current
    var editing by remember { mutableStateOf(false) }
    var fieldWasFocused by remember { mutableStateOf(false) }
    val fieldFocus = remember { FocusRequester() }
    LaunchedEffect(editing) {
        if (editing) {
            fieldWasFocused = false
            withFrameNanos { }
            runCatching { fieldFocus.requestFocus() }
            keyboard?.show()
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surface2.copy(alpha = 0.30f))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = colors.onBackground, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        if (!editing) {
            Box(
                Modifier
                    .width(320.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.background.copy(alpha = 0.55f))
                    .focusHighlight(
                        focusedScale = 1.0f,
                        cornerRadius = 0.dp,
                        tint = colors.accent.copy(alpha = 0.18f),
                        unfocusedTint = Color.Transparent,
                    )
                    .dpadClickable { editing = true }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Text(
                    value.ifBlank { stringResource(R.string.key_press_ok) },
                    color = if (value.isBlank()) colors.muted else colors.onBackground,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(color = colors.onBackground, fontSize = 14.sp),
                cursorBrush = SolidColor(colors.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = {
                        editing = false
                        keyboard?.hide()
                    },
                ),
                modifier = Modifier
                    .width(320.dp)
                    .focusRequester(fieldFocus)
                    .onFocusChanged { state ->
                        if (state.isFocused) {
                            fieldWasFocused = true
                        } else if (fieldWasFocused) {
                            editing = false
                            fieldWasFocused = false
                            keyboard?.hide()
                        }
                    }
                    .onPreviewKeyEvent { event ->
                        if (event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_BACK &&
                            event.type == KeyEventType.KeyDown
                        ) {
                            editing = false
                            keyboard?.hide()
                            true
                        } else false
                    }
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.background.copy(alpha = 0.55f))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            )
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
