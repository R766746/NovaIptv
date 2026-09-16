package com.nova.iptv.ui.playlist

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.nova.iptv.data.network.mobilesetup.MobileSetupPayload
import com.nova.iptv.data.network.mobilesetup.MobileSetupServer
import com.nova.iptv.data.network.mobilesetup.MobileSourceType
import com.nova.iptv.data.network.mobilesetup.QrCodeGenerator
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.nova.iptv.R
import com.nova.iptv.core.util.UserErrorPolicy
import com.nova.iptv.data.backup.BackupManager
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.data.local.media.LocalMediaItem
import com.nova.iptv.data.local.media.LocalMediaRepository
import com.nova.iptv.data.local.media.StorageNodeItem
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
import com.nova.iptv.ui.settings.BackupRestoreDialog
import com.nova.iptv.ui.theme.LocalNovaPalette
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import java.io.File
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
    val localMedia: LocalMediaRepository,
    private val backup: BackupManager,
) : ViewModel() {
    var progress by mutableStateOf<ImportProgress?>(null)
    var error by mutableStateOf<String?>(null)
    var isRestoring by mutableStateOf(false)

    fun restoreBackup(file: File, onDone: () -> Unit) {
        viewModelScope.launch {
            isRestoring = true
            error = null
            backup.restore(file).fold(
                onSuccess = {
                    val playlists = repo.playlists().firstOrNull().orEmpty()
                    settings.update { s ->
                        s.copy(
                            firstRunDone = true,
                            lastPlaylistId = playlists.firstOrNull()?.id ?: s.lastPlaylistId,
                        )
                    }
                    isRestoring = false
                    onDone()
                },
                onFailure = { err ->
                    isRestoring = false
                    error = when (err.message) {
                        "backup_too_large" -> "backup_too_large"
                        "unsupported_backup_version" -> "unsupported_backup_version"
                        else -> "restore_failed"
                    }
                },
            )
        }
    }

    var localMediaTab by mutableStateOf(LocalMediaTab.VIDEOS)
    var localVideos by mutableStateOf<List<LocalMediaItem>>(emptyList())
    var localAudio by mutableStateOf<List<LocalMediaItem>>(emptyList())
    var folderNodes by mutableStateOf<List<StorageNodeItem>>(emptyList())
    var currentFolderPath by mutableStateOf<String?>(null)
    var currentFolderName by mutableStateOf<String?>(null)
    private val folderHistory = mutableListOf<Pair<String?, String?>>()
    var isMediaLoading by mutableStateOf(false)
    var mediaSearchQuery by mutableStateOf("")

    fun setMediaTab(tab: LocalMediaTab) {
        localMediaTab = tab
    }

    fun setMediaSearch(query: String) {
        mediaSearchQuery = query
    }

    fun loadLocalMedia() {
        viewModelScope.launch {
            isMediaLoading = true
            runCatching {
                localVideos = localMedia.getVideos()
                localAudio = localMedia.getAudio()
                folderNodes = if (currentFolderPath == null) {
                    localMedia.getStorageRoots()
                } else {
                    localMedia.getFolderContents(currentFolderPath!!)
                }
            }
            isMediaLoading = false
        }
    }

    fun openFolder(path: String, name: String) {
        viewModelScope.launch {
            isMediaLoading = true
            folderHistory.add(currentFolderPath to currentFolderName)
            currentFolderPath = path
            currentFolderName = name
            runCatching {
                folderNodes = localMedia.getFolderContents(path)
            }
            isMediaLoading = false
        }
    }

    fun navigateUpFolder() {
        viewModelScope.launch {
            if (folderHistory.isNotEmpty()) {
                val (prevPath, prevName) = folderHistory.removeAt(folderHistory.lastIndex)
                currentFolderPath = prevPath
                currentFolderName = prevName
                isMediaLoading = true
                runCatching {
                    folderNodes = if (prevPath == null) {
                        localMedia.getStorageRoots()
                    } else {
                        localMedia.getFolderContents(prevPath)
                    }
                }
                isMediaLoading = false
            } else {
                currentFolderPath = null
                currentFolderName = null
                isMediaLoading = true
                runCatching {
                    folderNodes = localMedia.getStorageRoots()
                }
                isMediaLoading = false
            }
        }
    }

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

    var mobileServerUrl by mutableStateOf<String?>(null)
    var mobileServerQr by mutableStateOf<ImageBitmap?>(null)
    var isMobileServerRunning by mutableStateOf(false)
    var mobileSetupMessage by mutableStateOf<String?>(null)
    private var mobileServer: MobileSetupServer? = null

    fun startMobileSetup(context: Context, onDone: () -> Unit, onPlayTarget: ((PlayTarget) -> Unit)?) {
        if (mobileServer != null && isMobileServerRunning) return
        mobileSetupMessage = null
        val server = MobileSetupServer(context) { payload ->
            viewModelScope.launch {
                mobileSetupMessage = "Received: ${payload.name.ifBlank { payload.type.name }}"
                when (payload.type) {
                    MobileSourceType.M3U -> {
                        importM3u(payload.name, payload.url, payload.epgUrl, payload.userAgent, onDone)
                    }
                    MobileSourceType.XTREAM -> {
                        importXtream(payload.name, payload.server, payload.username, payload.password, onDone)
                    }
                    MobileSourceType.ONE_STREAM -> {
                        import1Stream(payload.name, payload.server, payload.username, payload.password, onDone)
                    }
                    MobileSourceType.STALKER -> {
                        importStalker(payload.name, payload.server, payload.macAddress, onDone)
                    }
                    MobileSourceType.SINGLE_STREAM -> {
                        if (onPlayTarget != null) {
                            onPlayTarget(PlayTarget.stream(payload.url, payload.title.ifBlank { null }))
                        }
                    }
                }
            }
        }
        val url = server.start()
        if (url != null) {
            mobileServer = server
            mobileServerUrl = url
            mobileServerQr = QrCodeGenerator.generateQrBitmap(url, size = 512, darkColor = Color.Black, lightColor = Color.White)
            isMobileServerRunning = true
        } else {
            mobileServer = null
            mobileServerUrl = null
            mobileServerQr = null
            isMobileServerRunning = false
        }
    }

    fun stopMobileSetup() {
        mobileServer?.stop()
        mobileServer = null
        mobileServerUrl = null
        mobileServerQr = null
        isMobileServerRunning = false
        mobileSetupMessage = null
    }

    override fun onCleared() {
        super.onCleared()
        stopMobileSetup()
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
    var showBackupRestoreDialog by remember { mutableStateOf(false) }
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
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Header
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        stringResource(R.string.app_mark),
                        color = colors.accent,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 5.sp,
                    )
                    Text(
                        stringResource(R.string.choose_playlist_type),
                        color = colors.onBackground,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }

                if (mode == AddMode.PICK) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (onListPlaylists != null) {
                            ListPlaylistsButton(onClick = onListPlaylists)
                        }
                        HeaderBackButton(onClick = onBack)
                    }
                }
            }

            GlassPanel(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    when (mode) {
                        AddMode.PICK -> {
                            ChooserGrid(
                                onM3u = { mode = AddMode.M3U },
                                onXtream = { mode = AddMode.XTREAM },
                                on1Stream = { mode = AddMode.ONE_STREAM },
                                onStalker = { mode = AddMode.STALKER },
                                onLocalMedia = { mode = AddMode.LOCAL_MEDIA },
                                onSingleStream = { mode = AddMode.SINGLE_STREAM },
                                onRestoreBackup = { showBackupRestoreDialog = true },
                                onMobileLogin = { mode = AddMode.MOBILE_LOGIN },
                            )
                        }

                        AddMode.M3U -> M3uForm(
                            vm = vm,
                            onDone = onDone,
                            onPickFile = {
                                filePicker.launch(
                                    arrayOf("audio/x-mpegurl", "application/vnd.apple.mpegurl", "text/plain", "*/*")
                                )
                            },
                            onBack = { mode = AddMode.PICK },
                        )

                        AddMode.XTREAM -> XtreamForm(
                            vm = vm,
                            onDone = onDone,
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

                        AddMode.LOCAL_MEDIA -> LocalMediaBrowser(
                            vm = vm,
                            onPlay = { uri, title ->
                                if (onPlayTarget != null) {
                                    onPlayTarget(PlayTarget.localMedia(uri, title))
                                } else {
                                    vm.importFile(title, uri, onDone)
                                }
                            },
                            onImportPlaylist = { uri, title ->
                                vm.importFile(title, uri, onDone)
                            },
                            onBack = { mode = AddMode.PICK },
                        )

                        AddMode.MOBILE_LOGIN -> MobileLoginForm(
                            vm = vm,
                            onDone = onDone,
                            onPlayTarget = onPlayTarget,
                            onBack = { mode = AddMode.PICK },
                        )
                    }

                    // Progress display
                    if (vm.isRestoring) {
                        Text(
                            stringResource(R.string.backup_restoring),
                            color = colors.accent,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                    }
                    vm.progress?.let { p ->
                        Text(
                            p.userMessage(),
                            color = colors.muted,
                            modifier = Modifier.padding(top = 12.dp),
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
                                modifier = Modifier.padding(top = 4.dp),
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
                            "backup_too_large" -> stringResource(R.string.backup_restore_too_large)
                            "unsupported_backup_version" -> stringResource(R.string.backup_restore_unsupported)
                            "restore_failed" -> stringResource(R.string.backup_restore_failed)
                            else -> stringResource(R.string.error_generic_safe)
                        }
                        Text(mapped, color = colors.danger, modifier = Modifier.padding(top = 12.dp))
                    }

                    Spacer(Modifier.height(10.dp))
                    Text(
                        stringResource(R.string.terms_of_service_agree),
                        color = colors.muted.copy(alpha = 0.6f),
                        fontSize = 10.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    )
                }
            }
        }

        if (showBackupRestoreDialog) {
            BackupRestoreDialog(
                localMedia = vm.localMedia,
                onRestoreFile = { file ->
                    showBackupRestoreDialog = false
                    vm.restoreBackup(file, onDone)
                },
                onDismiss = { showBackupRestoreDialog = false },
            )
        }
    }
}

@Composable
private fun ChooserGrid(
    onM3u: () -> Unit,
    onXtream: () -> Unit,
    on1Stream: () -> Unit,
    onStalker: () -> Unit,
    onLocalMedia: () -> Unit,
    onSingleStream: () -> Unit,
    onRestoreBackup: () -> Unit,
    onMobileLogin: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val isCompact = maxWidth < 760.dp
        if (isCompact) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ModeTile(
                        label = stringResource(R.string.playlist_type_m3u),
                        subtitle = stringResource(R.string.playlist_desc_m3u),
                        icon = Icons.Default.List,
                        modifier = Modifier.weight(1f),
                        onClick = onM3u,
                    )
                    ModeTile(
                        label = stringResource(R.string.playlist_type_xtream),
                        subtitle = stringResource(R.string.playlist_desc_xtream),
                        icon = Icons.Default.Dns,
                        modifier = Modifier.weight(1f),
                        onClick = onXtream,
                    )
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ModeTile(
                        label = stringResource(R.string.playlist_type_1stream),
                        subtitle = stringResource(R.string.playlist_desc_1stream),
                        icon = Icons.Default.Cast,
                        modifier = Modifier.weight(1f),
                        onClick = on1Stream,
                    )
                    ModeTile(
                        label = stringResource(R.string.playlist_type_stalker),
                        subtitle = stringResource(R.string.playlist_desc_stalker),
                        icon = Icons.Default.Tv,
                        modifier = Modifier.weight(1f),
                        onClick = onStalker,
                    )
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ModeTile(
                        label = stringResource(R.string.playlist_type_local_short),
                        subtitle = stringResource(R.string.playlist_desc_local),
                        icon = Icons.Default.Folder,
                        modifier = Modifier.weight(1f),
                        onClick = onLocalMedia,
                    )
                    ModeTile(
                        label = stringResource(R.string.playlist_type_single_stream_short),
                        subtitle = stringResource(R.string.playlist_desc_single_stream),
                        icon = Icons.Default.PlayCircleOutline,
                        modifier = Modifier.weight(1f),
                        onClick = onSingleStream,
                    )
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ModeTile(
                        label = stringResource(R.string.playlist_type_backup_short),
                        subtitle = stringResource(R.string.playlist_desc_backup),
                        icon = Icons.Default.Restore,
                        modifier = Modifier.weight(1f),
                        onClick = onRestoreBackup,
                    )
                    ModeTile(
                        label = stringResource(R.string.playlist_type_mobile_short),
                        subtitle = stringResource(R.string.playlist_desc_mobile),
                        icon = Icons.Default.QrCode,
                        modifier = Modifier.weight(1f),
                        onClick = onMobileLogin,
                    )
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ModeTile(
                        label = stringResource(R.string.playlist_type_m3u),
                        subtitle = stringResource(R.string.playlist_desc_m3u),
                        icon = Icons.Default.List,
                        modifier = Modifier.weight(1f),
                        onClick = onM3u,
                    )
                    ModeTile(
                        label = stringResource(R.string.playlist_type_xtream),
                        subtitle = stringResource(R.string.playlist_desc_xtream),
                        icon = Icons.Default.Dns,
                        modifier = Modifier.weight(1f),
                        onClick = onXtream,
                    )
                    ModeTile(
                        label = stringResource(R.string.playlist_type_1stream),
                        subtitle = stringResource(R.string.playlist_desc_1stream),
                        icon = Icons.Default.Cast,
                        modifier = Modifier.weight(1f),
                        onClick = on1Stream,
                    )
                    ModeTile(
                        label = stringResource(R.string.playlist_type_stalker),
                        subtitle = stringResource(R.string.playlist_desc_stalker),
                        icon = Icons.Default.Tv,
                        modifier = Modifier.weight(1f),
                        onClick = onStalker,
                    )
                }

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ModeTile(
                        label = stringResource(R.string.playlist_type_local_short),
                        subtitle = stringResource(R.string.playlist_desc_local),
                        icon = Icons.Default.Folder,
                        modifier = Modifier.weight(1f),
                        onClick = onLocalMedia,
                    )
                    ModeTile(
                        label = stringResource(R.string.playlist_type_single_stream_short),
                        subtitle = stringResource(R.string.playlist_desc_single_stream),
                        icon = Icons.Default.PlayCircleOutline,
                        modifier = Modifier.weight(1f),
                        onClick = onSingleStream,
                    )
                    ModeTile(
                        label = stringResource(R.string.playlist_type_backup_short),
                        subtitle = stringResource(R.string.playlist_desc_backup),
                        icon = Icons.Default.Restore,
                        modifier = Modifier.weight(1f),
                        onClick = onRestoreBackup,
                    )
                    ModeTile(
                        label = stringResource(R.string.playlist_type_mobile_short),
                        subtitle = stringResource(R.string.playlist_desc_mobile),
                        icon = Icons.Default.QrCode,
                        modifier = Modifier.weight(1f),
                        onClick = onMobileLogin,
                    )
                }
            }
        }
    }
}

@Composable
private fun ModeTile(
    label: String,
    subtitle: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    var isFocused by remember { mutableStateOf(false) }

    GlassPanel(
        modifier
            .height(108.dp)
            .onFocusChanged { isFocused = it.isFocused }
            .scaleOnFocus(1.04f)
            .glowBorderOnFocus(radius = 12.dp)
            .dpadClickable(onClick = onClick),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(
                        color = if (isFocused) colors.accent.copy(alpha = 0.25f) else colors.accent.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(10.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = label,
                color = if (isFocused) colors.accent else colors.onBackground,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = colors.muted,
                fontSize = 10.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun HeaderBackButton(onClick: () -> Unit) {
    val colors = LocalNovaPalette.current
    Row(
        Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(colors.surface2)
            .border(1.dp, colors.accent.copy(alpha = 0.3f), RoundedCornerShape(20.dp))
            .scaleOnFocus(1.05f)
            .glowBorderOnFocus(radius = 20.dp)
            .dpadClickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = Icons.Default.Close,
            contentDescription = stringResource(R.string.action_cancel),
            tint = colors.muted,
            modifier = Modifier.size(16.dp),
        )
        Text(
            stringResource(R.string.action_cancel),
            color = colors.onBackground,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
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
            imageVector = androidx.compose.material.icons.automirrored.filled.ArrowForward,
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
private fun MobileLoginForm(
    vm: AddPlaylistViewModel,
    onDone: () -> Unit,
    onPlayTarget: ((PlayTarget) -> Unit)?,
    onBack: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    val context = LocalContext.current

    DisposableEffect(Unit) {
        vm.startMobileSetup(context, onDone, onPlayTarget)
        onDispose {
            vm.stopMobileSetup()
        }
    }

    Column(
        Modifier.fillMaxWidth().padding(top = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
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

        val qr = vm.mobileServerQr
        val url = vm.mobileServerUrl
        if (vm.isMobileServerRunning && qr != null && url != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(210.dp)
                        .background(Color.White, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        bitmap = qr,
                        contentDescription = stringResource(R.string.login_through_mobile),
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                Spacer(Modifier.width(36.dp))

                Column(
                    modifier = Modifier.widthIn(max = 440.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Wifi,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            stringResource(R.string.mobile_setup_same_wifi),
                            color = colors.muted,
                            fontSize = 13.sp,
                        )
                    }

                    Text(
                        stringResource(R.string.mobile_setup_browser_hint),
                        color = colors.muted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )

                    Box(
                        Modifier
                            .fillMaxWidth()
                            .background(colors.surface2, RoundedCornerShape(10.dp))
                            .border(1.dp, colors.accent.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Text(
                            url,
                            color = colors.accent,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            Modifier
                                .size(10.dp)
                                .background(
                                    if (vm.mobileSetupMessage != null) colors.accent else Color(0xFF4CAF50),
                                    CircleShape,
                                ),
                        )
                        Text(
                            vm.mobileSetupMessage ?: stringResource(R.string.mobile_setup_waiting),
                            color = if (vm.mobileSetupMessage != null) colors.accent else colors.onBackground,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        } else {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier
                        .size(64.dp)
                        .background(colors.surface2, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Wifi,
                        contentDescription = null,
                        tint = colors.muted,
                        modifier = Modifier.size(32.dp),
                    )
                }
                Text(
                    stringResource(R.string.mobile_setup_wifi_required),
                    color = colors.muted,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
                FocusButton(
                    label = stringResource(R.string.mobile_setup_retry),
                    onClick = {
                        vm.startMobileSetup(context, onDone, onPlayTarget)
                    },
                )
            }
        }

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
