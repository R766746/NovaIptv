package com.nova.iptv.ui.playlist

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Tv
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.nova.iptv.R
import com.nova.iptv.core.util.UserErrorPolicy
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.data.playlist.ImportException
import com.nova.iptv.data.playlist.PlaylistImporter
import com.nova.iptv.data.playlist.PlaylistRepository
import com.nova.iptv.data.playlist.stalker.StalkerPortalClient
import com.nova.iptv.domain.model.ImportProgress
import com.nova.iptv.nav.PlayTarget
import com.nova.iptv.nav.dpadClickable
import com.nova.iptv.nav.glowBorderOnFocus
import com.nova.iptv.nav.scaleOnFocus
import com.nova.iptv.ui.components.FocusButton
import com.nova.iptv.ui.components.GlassPanel
import com.nova.iptv.ui.theme.LocalNovaPalette
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class AddMode {
    PICK,
    M3U,
    XTREAM,
    LOCAL_MEDIA,
    SINGLE_STREAM,
    ONE_STREAM,
    STALKER,
    MOBILE_LOGIN,
}

@HiltViewModel
class AddPlaylistViewModel @Inject constructor(
    private val importer: PlaylistImporter,
    private val settings: SettingsRepository,
    private val repo: PlaylistRepository,
) : ViewModel() {
    var progress by mutableStateOf<ImportProgress?>(null)
    var error by mutableStateOf<String?>(null)

    fun importM3u(name: String, url: String, epg: String, ua: String, onDone: () -> Unit) {
        viewModelScope.launch {
            error = null
            importer.importRemoteM3u(name, url, epg, ua) { progress = it }
                .onSuccess {
                    settings.update { s -> s.copy(firstRunDone = true, lastPlaylistId = it.id) }
                    onDone()
                }
                .onFailure { error = map(it) }
        }
    }

    fun importXtream(name: String, portal: String, user: String, pass: String, onDone: () -> Unit) {
        viewModelScope.launch {
            error = null
            importer.importXtream(name, portal, user, pass, onProgress = { progress = it })
                .onSuccess {
                    settings.update { s -> s.copy(firstRunDone = true, lastPlaylistId = it.id) }
                    onDone()
                }
                .onFailure { error = map(it) }
        }
    }

    fun import1Stream(name: String, portal: String, user: String, pass: String, onDone: () -> Unit) {
        viewModelScope.launch {
            error = null
            importer.import1Stream(name, portal, user, pass) { progress = it }
                .onSuccess {
                    settings.update { s -> s.copy(firstRunDone = true, lastPlaylistId = it.id) }
                    onDone()
                }
                .onFailure { error = map(it) }
        }
    }

    fun importStalker(name: String, portal: String, mac: String, onDone: () -> Unit) {
        viewModelScope.launch {
            error = null
            importer.importStalker(name, portal, mac) { progress = it }
                .onSuccess {
                    settings.update { s -> s.copy(firstRunDone = true, lastPlaylistId = it.id) }
                    onDone()
                }
                .onFailure { error = map(it) }
        }
    }

    fun importFile(name: String, uri: String, onDone: () -> Unit) {
        viewModelScope.launch {
            error = null
            importer.importLocalFile(name, uri) { progress = it }
                .onSuccess {
                    settings.update { s -> s.copy(firstRunDone = true, lastPlaylistId = it.id) }
                    onDone()
                }
                .onFailure { error = map(it) }
        }
    }

    private fun map(t: Throwable): String {
        val imported = (t as? ImportException)?.message.orEmpty()
        return imported.takeIf { it in SAFE_IMPORT_CODES } ?: UserErrorPolicy.classify(t).code
    }

    private companion object {
        val SAFE_IMPORT_CODES = setOf(
            "unknown_host", "unauthorized", "empty", "ssl", "timeout",
            "network", "file_access", "provider", "cancelled", "unknown",
        )
    }
}

@Composable
fun AddPlaylistRoute(
    onDone: () -> Unit,
    onBack: () -> Unit,
    onPlayTarget: ((PlayTarget) -> Unit)? = null,
    onListPlaylists: (() -> Unit)? = null,
    vm: AddPlaylistViewModel = hiltViewModel(),
) {
    val colors = LocalNovaPalette.current
    val context = LocalContext.current
    var mode by rememberSaveable { mutableStateOf(AddMode.PICK) }
    val filePlaylistName = stringResource(R.string.playlist_file_default_name)

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    it,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            vm.importFile(filePlaylistName, it.toString(), onDone)
        }
    }

    val localMediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    it,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val path = it.lastPathSegment ?: "Media"
            if (onPlayTarget != null) {
                onPlayTarget(PlayTarget.localMedia(it.toString(), path))
            } else {
                vm.importFile(path, it.toString(), onDone)
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        colors.background,
                        colors.surface2.copy(alpha = 0.85f),
                        colors.background,
                    ),
                ),
            ),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .widthIn(max = 1180.dp)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Header
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        stringResource(R.string.app_mark),
                        color = colors.accent,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 6.sp,
                    )
                    Text(
                        stringResource(R.string.choose_playlist_type),
                        color = colors.onBackground,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }

                if (onListPlaylists != null && mode == AddMode.PICK) {
                    ListPlaylistsButton(onClick = onListPlaylists)
                }
            }

            GlassPanel(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    when (mode) {
                        AddMode.PICK -> {
                            ChooserGrid(
                                onM3u = { mode = AddMode.M3U },
                                onXtream = { mode = AddMode.XTREAM },
                                onLocalMedia = {
                                    localMediaPicker.launch(
                                        arrayOf("video/*", "audio/*", "application/vnd.apple.mpegurl", "audio/x-mpegurl", "*/*")
                                    )
                                },
                                onSingleStream = { mode = AddMode.SINGLE_STREAM },
                                onOneStream = { mode = AddMode.ONE_STREAM },
                                onStalker = { mode = AddMode.STALKER },
                            )

                            Spacer(Modifier.height(20.dp))

                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (onListPlaylists != null) {
                                    FocusButton(
                                        label = stringResource(R.string.action_list_playlists),
                                        onClick = onListPlaylists,
                                        modifier = Modifier.padding(end = 12.dp),
                                    )
                                }
                                FocusButton(
                                    label = stringResource(R.string.login_through_mobile),
                                    onClick = { mode = AddMode.MOBILE_LOGIN },
                                    modifier = Modifier.padding(end = 12.dp),
                                )
                                FocusButton(
                                    label = stringResource(R.string.action_cancel),
                                    onClick = onBack,
                                )
                            }
                        }

                        AddMode.M3U -> M3uForm(
                            vm = vm,
                            onDone = onDone,
                            onPickFile = {
                                filePicker.launch(
                                    arrayOf("audio/x-mpegurl", "application/vnd.apple.mpegurl", "text/plain", "*/*")
                                )
                            },
                            onMobileLogin = { mode = AddMode.MOBILE_LOGIN },
                            onListPlaylists = onListPlaylists,
                            onBack = { mode = AddMode.PICK },
                        )

                        AddMode.XTREAM -> XtreamForm(
                            vm = vm,
                            onDone = onDone,
                            onMobileLogin = { mode = AddMode.MOBILE_LOGIN },
                            onListPlaylists = onListPlaylists,
                            onBack = { mode = AddMode.PICK },
                        )

                        AddMode.ONE_STREAM -> OneStreamForm(
                            vm = vm,
                            onDone = onDone,
                            onBack = { mode = AddMode.PICK },
                        )

                        AddMode.STALKER -> StalkerForm(
                            vm = vm,
                            onDone = onDone,
                            onBack = { mode = AddMode.PICK },
                        )

                        AddMode.SINGLE_STREAM -> SingleStreamForm(
                            onPlay = { url, title ->
                                if (onPlayTarget != null) {
                                    onPlayTarget(PlayTarget.stream(url, title))
                                }
                            },
                            onBack = { mode = AddMode.PICK },
                        )

                        AddMode.LOCAL_MEDIA -> mode = AddMode.SINGLE_STREAM

                        AddMode.MOBILE_LOGIN -> MobileLoginForm(
                            onBack = { mode = AddMode.PICK },
                        )
                    }

                    // Progress display
                    vm.progress?.let { p ->
                        Text(
                            p.userMessage(),
                            color = colors.muted,
                            modifier = Modifier.padding(top = 18.dp),
                        )
                        if (p.hasKindCounts) {
                            Text(
                                stringResource(
                                    R.string.playlist_progress_summary,
                                    p.liveDone,
                                    p.liveTotal,
                                    p.moviesDone,
                                    p.moviesTotal,
                                    p.seriesDone,
                                    p.seriesTotal,
                                ),
                                color = colors.onBackground,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                    }

                    // Error display
                    vm.error?.let { err ->
                        val mapped = when (err) {
                            "unknown_host" -> stringResource(R.string.error_unknown_host)
                            "unauthorized" -> stringResource(R.string.error_unauthorized)
                            "empty" -> stringResource(R.string.error_empty_playlist)
                            "ssl" -> stringResource(R.string.error_ssl)
                            "timeout" -> stringResource(R.string.error_timeout)
                            "network" -> stringResource(R.string.error_network)
                            "file_access" -> stringResource(R.string.error_file_access)
                            "provider" -> stringResource(R.string.error_provider_unavailable)
                            "cancelled" -> stringResource(R.string.action_cancelled)
                            else -> stringResource(R.string.error_generic_safe)
                        }
                        Text(mapped, color = colors.danger, modifier = Modifier.padding(top = 18.dp))
                    }

                    Spacer(Modifier.height(14.dp))
                    Text(
                        stringResource(R.string.terms_of_service_agree),
                        color = colors.muted.copy(alpha = 0.7f),
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ChooserGrid(
    onM3u: () -> Unit,
    onXtream: () -> Unit,
    onLocalMedia: () -> Unit,
    onSingleStream: () -> Unit,
    onOneStream: () -> Unit,
    onStalker: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val isCompact = maxWidth < 760.dp
        if (isCompact) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ModeTile(
                    label = stringResource(R.string.playlist_type_m3u),
                    icon = Icons.Default.List,
                    onClick = onM3u,
                )
                ModeTile(
                    label = stringResource(R.string.playlist_type_xtream),
                    icon = Icons.Default.Dns,
                    onClick = onXtream,
                )
                ModeTile(
                    label = stringResource(R.string.playlist_type_local),
                    icon = Icons.Default.Folder,
                    onClick = onLocalMedia,
                )
                ModeTile(
                    label = stringResource(R.string.playlist_type_single_stream),
                    icon = Icons.Default.PlayCircleOutline,
                    onClick = onSingleStream,
                )
                ModeTile(
                    label = stringResource(R.string.playlist_type_1stream),
                    icon = Icons.Default.Cast,
                    onClick = onOneStream,
                )
                ModeTile(
                    label = stringResource(R.string.playlist_type_stalker),
                    icon = Icons.Default.Tv,
                    onClick = onStalker,
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    ModeTile(
                        label = stringResource(R.string.playlist_type_m3u),
                        icon = Icons.Default.List,
                        modifier = Modifier.weight(1f),
                        onClick = onM3u,
                    )
                    ModeTile(
                        label = stringResource(R.string.playlist_type_xtream),
                        icon = Icons.Default.Dns,
                        modifier = Modifier.weight(1f),
                        onClick = onXtream,
                    )
                    ModeTile(
                        label = stringResource(R.string.playlist_type_local),
                        icon = Icons.Default.Folder,
                        modifier = Modifier.weight(1f),
                        onClick = onLocalMedia,
                    )
                }

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    ModeTile(
                        label = stringResource(R.string.playlist_type_single_stream),
                        icon = Icons.Default.PlayCircleOutline,
                        modifier = Modifier.weight(1f),
                        onClick = onSingleStream,
                    )
                    ModeTile(
                        label = stringResource(R.string.playlist_type_1stream),
                        icon = Icons.Default.Cast,
                        modifier = Modifier.weight(1f),
                        onClick = onOneStream,
                    )
                    ModeTile(
                        label = stringResource(R.string.playlist_type_stalker),
                        icon = Icons.Default.Tv,
                        modifier = Modifier.weight(1f),
                        onClick = onStalker,
                    )
                }
            }
        }
    }
}

@Composable
private fun ModeTile(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    GlassPanel(
        modifier
            .height(130.dp)
            .scaleOnFocus(1.04f)
            .glowBorderOnFocus(radius = 12.dp)
            .dpadClickable(onClick = onClick),
    ) {
        Column(
            Modifier.fillMaxSize().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = colors.accent,
                modifier = Modifier.size(36.dp),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                label,
                color = colors.onBackground,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun ListPlaylistsButton(onClick: () -> Unit) {
    val colors = LocalNovaPalette.current
    Row(
        Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(colors.surface2)
            .border(1.dp, colors.accent.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
            .scaleOnFocus(1.05f)
            .glowBorderOnFocus(radius = 20.dp)
            .dpadClickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Default.List,
            contentDescription = null,
            tint = colors.accent,
            modifier = Modifier.size(18.dp),
        )
        Text(
            stringResource(R.string.action_list_playlists),
            color = colors.onBackground,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Icon(
            imageVector = Icons.Default.ArrowForward,
            contentDescription = null,
            tint = colors.muted,
            modifier = Modifier.size(14.dp),
        )
    }
}

@Composable
private fun M3uForm(
    vm: AddPlaylistViewModel,
    onDone: () -> Unit,
    onPickFile: () -> Unit,
    onMobileLogin: () -> Unit,
    onListPlaylists: (() -> Unit)?,
    onBack: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var url by rememberSaveable { mutableStateOf("") }
    var epg by rememberSaveable { mutableStateOf("") }
    var ua by rememberSaveable { mutableStateOf("") }
    var isFileMode by rememberSaveable { mutableStateOf(false) }
    val colors = LocalNovaPalette.current

    Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            stringResource(R.string.playlist_type_m3u),
            color = colors.onBackground,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
        )

        Field(stringResource(R.string.field_name), name) { name = it }

        // Playlist Type Selector: FILE or M3U URL
        Row(
            Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.playlist_type_label), color = colors.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.toggleable(value = !isFileMode, role = Role.RadioButton) { isFileMode = false },
            ) {
                Box(
                    Modifier
                        .size(18.dp)
                        .border(2.dp, if (!isFileMode) colors.accent else colors.muted, CircleShape)
                        .padding(3.dp)
                        .background(if (!isFileMode) colors.accent else Color.Transparent, CircleShape),
                )
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.playlist_m3u_url), color = colors.onBackground, fontSize = 14.sp)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.toggleable(value = isFileMode, role = Role.RadioButton) { isFileMode = true },
            ) {
                Box(
                    Modifier
                        .size(18.dp)
                        .border(2.dp, if (isFileMode) colors.accent else colors.muted, CircleShape)
                        .padding(3.dp)
                        .background(if (isFileMode) colors.accent else Color.Transparent, CircleShape),
                )
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.playlist_file_label), color = colors.onBackground, fontSize = 14.sp)
            }
        }

        if (isFileMode) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FocusButton(
                    label = stringResource(R.string.action_browse_file),
                    onClick = onPickFile,
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            Field(stringResource(R.string.field_url), url) { url = it }
            Field(stringResource(R.string.field_epg_url), epg) { epg = it }
            Field(stringResource(R.string.field_user_agent), ua) { ua = it }
        }

        Spacer(Modifier.height(8.dp))

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!isFileMode) {
                FocusButton(
                    label = stringResource(R.string.add_playlist),
                    onClick = { vm.importM3u(name, url, epg, ua, onDone) },
                )
            }
            FocusButton(
                label = stringResource(R.string.login_through_mobile),
                onClick = onMobileLogin,
            )
            if (onListPlaylists != null) {
                FocusButton(
                    label = stringResource(R.string.action_list_playlists),
                    onClick = onListPlaylists,
                )
            }
            FocusButton(
                label = stringResource(R.string.action_cancel),
                onClick = onBack,
            )
        }
    }
}

@Composable
private fun XtreamForm(
    vm: AddPlaylistViewModel,
    onDone: () -> Unit,
    onMobileLogin: () -> Unit,
    onListPlaylists: (() -> Unit)?,
    onBack: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var portal by rememberSaveable { mutableStateOf("") }
    var user by rememberSaveable { mutableStateOf("") }
    var pass by rememberSaveable { mutableStateOf("") }
    val colors = LocalNovaPalette.current

    Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            stringResource(R.string.playlist_type_xtream),
            color = colors.onBackground,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
        )
        Field(stringResource(R.string.field_name), name) { name = it }
        Field(stringResource(R.string.field_portal), portal) { portal = it }
        Field(stringResource(R.string.field_username), user) { user = it }
        Field(stringResource(R.string.field_password), pass, secret = true) { pass = it }

        Spacer(Modifier.height(8.dp))

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FocusButton(
                label = stringResource(R.string.add_playlist),
                onClick = { vm.importXtream(name, portal, user, pass, onDone) },
            )
            FocusButton(
                label = stringResource(R.string.login_through_mobile),
                onClick = onMobileLogin,
            )
            if (onListPlaylists != null) {
                FocusButton(
                    label = stringResource(R.string.action_list_playlists),
                    onClick = onListPlaylists,
                )
            }
            FocusButton(
                label = stringResource(R.string.action_cancel),
                onClick = onBack,
            )
        }
    }
}

@Composable
private fun OneStreamForm(
    vm: AddPlaylistViewModel,
    onDone: () -> Unit,
    onBack: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var portal by rememberSaveable { mutableStateOf("") }
    var user by rememberSaveable { mutableStateOf("") }
    var pass by rememberSaveable { mutableStateOf("") }
    val colors = LocalNovaPalette.current

    Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            stringResource(R.string.playlist_type_1stream),
            color = colors.onBackground,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
        )
        Field(stringResource(R.string.field_name), name) { name = it }
        Field(stringResource(R.string.field_1stream_server), portal) { portal = it }
        Field(stringResource(R.string.field_username), user) { user = it }
        Field(stringResource(R.string.field_password), pass, secret = true) { pass = it }

        Spacer(Modifier.height(8.dp))

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FocusButton(
                label = stringResource(R.string.add_playlist),
                onClick = { vm.import1Stream(name, portal, user, pass, onDone) },
            )
            FocusButton(
                label = stringResource(R.string.action_cancel),
                onClick = onBack,
            )
        }
    }
}

@Composable
private fun StalkerForm(
    vm: AddPlaylistViewModel,
    onDone: () -> Unit,
    onBack: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var portal by rememberSaveable { mutableStateOf("") }
    var mac by rememberSaveable { mutableStateOf(StalkerPortalClient.generateMagMac()) }
    val colors = LocalNovaPalette.current

    Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            stringResource(R.string.playlist_type_stalker),
            color = colors.onBackground,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
        )
        Field(stringResource(R.string.field_name), name) { name = it }
        Field(stringResource(R.string.field_stalker_portal_hint), portal) { portal = it }
        Field(stringResource(R.string.field_mac_address), mac) { mac = it }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FocusButton(
                label = stringResource(R.string.generate_mac),
                onClick = { mac = StalkerPortalClient.generateMagMac() },
            )
        }

        Spacer(Modifier.height(8.dp))

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FocusButton(
                label = stringResource(R.string.add_playlist),
                onClick = { vm.importStalker(name, portal, mac, onDone) },
            )
            FocusButton(
                label = stringResource(R.string.action_cancel),
                onClick = onBack,
            )
        }
    }
}

@Composable
private fun SingleStreamForm(
    onPlay: (url: String, title: String?) -> Unit,
    onBack: () -> Unit,
) {
    var streamUrl by rememberSaveable { mutableStateOf("") }
    var streamName by rememberSaveable { mutableStateOf("") }
    val colors = LocalNovaPalette.current

    Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            stringResource(R.string.play_single_stream_title),
            color = colors.onBackground,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            stringResource(R.string.play_single_stream_desc),
            color = colors.muted,
            fontSize = 13.sp,
        )
        Field(stringResource(R.string.field_stream_url_hint), streamUrl) { streamUrl = it }
        Field(stringResource(R.string.field_stream_title_optional), streamName) { streamName = it }

        Spacer(Modifier.height(8.dp))

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FocusButton(
                label = stringResource(R.string.play_now),
                onClick = {
                    if (streamUrl.isNotBlank()) {
                        onPlay(streamUrl.trim(), streamName.ifBlank { null })
                    }
                },
            )
            FocusButton(
                label = stringResource(R.string.action_cancel),
                onClick = onBack,
            )
        }
    }
}

@Composable
private fun MobileLoginForm(onBack: () -> Unit) {
    val colors = LocalNovaPalette.current
    Column(
        Modifier.fillMaxWidth().padding(top = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            stringResource(R.string.login_through_mobile),
            color = colors.onBackground,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            stringResource(R.string.mobile_login_desc),
            color = colors.muted,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp),
        )

        Box(
            Modifier
                .size(160.dp)
                .background(colors.surface2, RoundedCornerShape(16.dp))
                .border(2.dp, colors.accent.copy(alpha = 0.6f), RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Default.QrCode,
                contentDescription = stringResource(R.string.mobile_login_coming_soon),
                tint = colors.accent,
                modifier = Modifier.size(100.dp),
            )
        }

        Text(
            stringResource(R.string.mobile_login_coming_soon),
            color = colors.accent,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )

        Spacer(Modifier.height(8.dp))

        FocusButton(
            label = stringResource(R.string.action_cancel),
            onClick = onBack,
        )
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    secret: Boolean = false,
    onChange: (String) -> Unit,
) {
    val colors = LocalNovaPalette.current
    var focused by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = colors.muted, fontSize = 11.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.SemiBold)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focused = it.isFocused }
                .background(colors.surface2, RoundedCornerShape(10.dp))
                .border(
                    width = if (focused) 2.dp else 1.dp,
                    color = if (focused) colors.accent else colors.muted.copy(alpha = 0.28f),
                    shape = RoundedCornerShape(10.dp),
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
            textStyle = TextStyle(color = colors.onBackground, fontSize = 14.sp),
            cursorBrush = SolidColor(colors.accent),
            visualTransformation = if (secret) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            singleLine = true,
        )
    }
}
