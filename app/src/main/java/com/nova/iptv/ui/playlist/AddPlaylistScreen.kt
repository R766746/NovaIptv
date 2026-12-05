package com.nova.iptv.ui.playlist

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import com.nova.iptv.ui.components.TvTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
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
import com.nova.iptv.data.playlist.PlaylistUrlNormalizer
import com.nova.iptv.core.util.cancellableRunCatching
import com.nova.iptv.data.playlist.stalker.StalkerPortalClient
import com.nova.iptv.domain.model.ImportProgress
import com.nova.iptv.nav.PlayTarget
import com.nova.iptv.nav.dpadClickable
import com.nova.iptv.nav.focusHighlight
import com.nova.iptv.nav.glowBorderOnFocus
import com.nova.iptv.nav.scaleOnFocus
import com.nova.iptv.ui.components.FocusButton
import com.nova.iptv.ui.components.GlassPanel
import com.nova.iptv.ui.settings.BackupRestoreDialog
import com.nova.iptv.ui.theme.LocalNovaPalette
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

enum class AddMode {
    PICK,
    SMART,
    LOCAL_MEDIA,
    MOBILE_LOGIN,
}

@HiltViewModel
class AddPlaylistViewModel @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val appContext: Context,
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
                onSuccess = { result ->
                    val playlists = repo.playlists().firstOrNull().orEmpty()
                    settings.update { s ->
                        s.copy(
                            firstRunDone = true,
                            lastPlaylistId = playlists.firstOrNull()?.id ?: s.lastPlaylistId,
                        )
                    }
                    if (result.playlistsRequiringPassword.isNotEmpty()) {
                        val names = result.playlistsRequiringPassword.joinToString(", ")
                        val msg = appContext.getString(R.string.backup_restore_password_required, names)
                        android.widget.Toast.makeText(appContext, msg, android.widget.Toast.LENGTH_LONG).show()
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

    // One folder listing in flight at a time. Opening a folder and pressing Back used to start two
    // independent loads; on a slow USB drive the older one could finish last and show a
    // subfolder's files under the parent's path.
    private var folderJob: Job? = null

    private fun showFolder(path: String?) {
        folderJob?.cancel()
        isMediaLoading = true
        folderJob = viewModelScope.launch {
            val nodes = cancellableRunCatching {
                if (path == null) localMedia.getStorageRoots() else localMedia.getFolderContents(path)
            }
            // Publish only for the folder still on screen.
            if (path == currentFolderPath) {
                nodes.onSuccess { folderNodes = it }
                isMediaLoading = false
            }
        }
    }

    fun loadLocalMedia() {
        viewModelScope.launch {
            isMediaLoading = true
            cancellableRunCatching {
                localVideos = localMedia.getVideos()
                localAudio = localMedia.getAudio()
            }
            showFolder(currentFolderPath)
        }
    }

    fun openFolder(path: String, name: String) {
        folderHistory.add(currentFolderPath to currentFolderName)
        currentFolderPath = path
        currentFolderName = name
        showFolder(path)
    }

    fun navigateUpFolder() {
        val (prevPath, prevName) = folderHistory.removeLastOrNull() ?: (null to null)
        currentFolderPath = prevPath
        currentFolderName = prevName
        showFolder(prevPath)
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
    var mobileServerCode by mutableStateOf<String?>(null)
    var mobileServerQr by mutableStateOf<ImageBitmap?>(null)
    var isMobileServerRunning by mutableStateOf(false)
    var mobileSetupMessage by mutableStateOf<String?>(null)
    /**
     * Name of the playlist the phone sent. The setup server stops itself right after a successful
     * send (single-use pairing), and without this the screen fell back to its "no network" state
     * while the import was still running.
     */
    var mobileSetupReceived by mutableStateOf<String?>(null)
    private var mobileServer: MobileSetupServer? = null

    fun startMobileSetup(context: Context, onDone: () -> Unit, onPlayTarget: ((PlayTarget) -> Unit)?) {
        if (mobileServer != null && isMobileServerRunning) return
        mobileSetupMessage = null
        mobileSetupReceived = null
        val server = MobileSetupServer(context) { payload ->
            viewModelScope.launch {
                // A single stream plays straight away; only playlist imports get the "adding" state.
                if (payload.type != MobileSourceType.SINGLE_STREAM) {
                    mobileSetupReceived = payload.name.ifBlank { payload.type.name }
                }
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
        var lockedOut = false
        server.onLockedOut = {
            lockedOut = true
            viewModelScope.launch {
                mobileSetupMessage = context.getString(R.string.mobile_setup_locked_out)
            }
        }
        server.onStopped = {
            viewModelScope.launch {
                stopMobileSetup(keepMessage = lockedOut, keepReceived = mobileSetupReceived != null)
            }
        }
        val url = server.start()
        if (url != null) {
            val code = server.pairingCode
            val qrUrl = if (!code.isNullOrBlank()) "$url?code=$code" else url
            mobileServer = server
            mobileServerUrl = url
            mobileServerCode = code
            mobileServerQr = QrCodeGenerator.generateQrBitmap(qrUrl, size = 512, darkColor = Color.Black, lightColor = Color.White)
            isMobileServerRunning = true
        } else {
            mobileServer = null
            mobileServerUrl = null
            mobileServerCode = null
            mobileServerQr = null
            isMobileServerRunning = false
        }
    }

    fun stopMobileSetup(keepMessage: Boolean = false, keepReceived: Boolean = false) {
        val currentServer = mobileServer
        mobileServer = null
        currentServer?.onStopped = null
        currentServer?.stop()
        mobileServerUrl = null
        mobileServerCode = null
        mobileServerQr = null
        isMobileServerRunning = false
        if (!keepMessage) {
            mobileSetupMessage = null
        }
        if (!keepReceived) {
            mobileSetupReceived = null
        }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddPlaylistRoute(
    onDone: () -> Unit,
    onBack: () -> Unit,
    onPlayTarget: ((PlayTarget) -> Unit)? = null,
    onListPlaylists: (() -> Unit)? = null,
    initialMode: AddMode = AddMode.PICK,
    vm: AddPlaylistViewModel = hiltViewModel(),
) {
    val colors = LocalNovaPalette.current
    var mode by rememberSaveable { mutableStateOf(initialMode) }
    var showBackupRestoreDialog by remember { mutableStateOf(false) }

    val busy = vm.isRestoring || vm.progress?.active == true
    val backAction = AddPlaylistBackPolicy.resolve(
        currentMode = mode,
        initialMode = initialMode,
        isInSubfolder = vm.currentFolderPath != null,
        isBusy = busy,
    )
    BackHandler(enabled = backAction != AddPlaylistBackAction.DELEGATE_OUTER_BACK) {
        when (backAction) {
            AddPlaylistBackAction.NAVIGATE_UP_FOLDER -> vm.navigateUpFolder()
            AddPlaylistBackAction.RETURN_TO_CHOOSER -> {
                if (mode == AddMode.MOBILE_LOGIN) {
                    vm.stopMobileSetup()
                }
                vm.error = null
                mode = AddMode.PICK
            }
            AddPlaylistBackAction.DELEGATE_OUTER_BACK -> onBack()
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
            // Header. Title and buttons share one line when they fit (TV); on a narrow phone the
            // buttons move to their own line instead of squeezing "LIST PLAYLISTS" (or the title)
            // until it breaks mid-word.
            FlowRow(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.padding(end = 12.dp)) {
                    Text(
                        stringResource(R.string.app_mark),
                        color = colors.accentText,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 5.sp,
                    )
                    // Each sub-page names itself; "Choose playlist type" stayed on top of the forms.
                    Text(
                        when (mode) {
                            AddMode.PICK -> stringResource(R.string.choose_playlist_type)
                            AddMode.SMART -> stringResource(R.string.add_playlist).uppercase()
                            AddMode.LOCAL_MEDIA -> stringResource(R.string.playlist_type_local_short).uppercase()
                            AddMode.MOBILE_LOGIN -> stringResource(R.string.playlist_type_mobile_short).uppercase()
                        },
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
                                onSmart = { mode = AddMode.SMART },
                                onLocalMedia = { mode = AddMode.LOCAL_MEDIA },
                                onRestoreBackup = { showBackupRestoreDialog = true },
                                onMobileLogin = { mode = AddMode.MOBILE_LOGIN },
                            )
                        }

                        AddMode.SMART -> SmartForm(
                            vm = vm,
                            onDone = onDone,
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
                            color = colors.accentText,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                    }
                    vm.progress?.let { p ->
                        Text(
                            p.userMessage(),
                            color = colors.muted,
                            modifier = Modifier.padding(top = 12.dp, bottom = 12.dp),
                        )
                        
                        // Calculate fraction using (liveDone + moviesDone + seriesDone) / (liveTotal + moviesTotal + seriesTotal)
                        val totalDone = p.liveDone + p.moviesDone + p.seriesDone
                        val totalCount = p.liveTotal + p.moviesTotal + p.seriesTotal
                        
                        val progressFraction = if (totalCount > 0) {
                            totalDone.toFloat() / totalCount.toFloat()
                        } else if (p.downloadedKb > 0 && p.total > 0) {
                            (p.downloadedKb.toFloat() / p.total.toFloat()).coerceIn(0f, 1f)
                        } else if (p.downloadedKb > 0) {
                            0.1f // Indeterminate fallback
                        } else {
                            0f
                        }
                        
                        com.nova.iptv.ui.components.ProgressBar(
                            progress = progressFraction,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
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
    onSmart: () -> Unit,
    onLocalMedia: () -> Unit,
    onRestoreBackup: () -> Unit,
    onMobileLogin: () -> Unit,
) {
    val firstTileRequester = remember { FocusRequester() }
    val showMobileSetup = com.nova.iptv.core.util.isTvDevice(LocalContext.current)
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { firstTileRequester.requestFocus() }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val isCompact = maxWidth < 760.dp
        if (isCompact) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ModeTile(
                        label = stringResource(R.string.add_playlist),
                        subtitle = stringResource(R.string.playlist_desc_smart),
                        icon = Icons.Default.Dns,
                        modifier = Modifier.weight(1f).focusRequester(firstTileRequester),
                        onClick = onSmart,
                    )
                    ModeTile(
                        label = stringResource(R.string.playlist_type_local_short),
                        subtitle = stringResource(R.string.playlist_desc_local),
                        icon = Icons.Default.Folder,
                        modifier = Modifier.weight(1f),
                        onClick = onLocalMedia,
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
                    // Mobile setup shows a QR code for a phone to scan; it is pointless on the phone itself.
                    if (showMobileSetup) {
                        ModeTile(
                            label = stringResource(R.string.playlist_type_mobile_short),
                            subtitle = stringResource(R.string.playlist_desc_mobile),
                            icon = Icons.Default.QrCode,
                            modifier = Modifier.weight(1f),
                            onClick = onMobileLogin,
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        } else {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ModeTile(
                    label = stringResource(R.string.add_playlist),
                    subtitle = stringResource(R.string.playlist_desc_smart),
                    icon = Icons.Default.Dns,
                    modifier = Modifier.weight(1f).focusRequester(firstTileRequester),
                    onClick = onSmart,
                )
                ModeTile(
                    label = stringResource(R.string.playlist_type_local_short),
                    subtitle = stringResource(R.string.playlist_desc_local),
                    icon = Icons.Default.Folder,
                    modifier = Modifier.weight(1f),
                    onClick = onLocalMedia,
                )
                ModeTile(
                    label = stringResource(R.string.playlist_type_backup_short),
                    subtitle = stringResource(R.string.playlist_desc_backup),
                    icon = Icons.Default.Restore,
                    modifier = Modifier.weight(1f),
                    onClick = onRestoreBackup,
                )
                if (showMobileSetup) {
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
            .scaleOnFocus()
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
                color = if (isFocused) colors.accentText else colors.onBackground,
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
            .scaleOnFocus()
            .glowBorderOnFocus(radius = 20.dp)
            .dpadClickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.cd_back),
            tint = colors.muted,
            modifier = Modifier.size(16.dp),
        )
        Text(
            stringResource(R.string.cd_back),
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
            .scaleOnFocus()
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
            maxLines = 1,
            softWrap = false,
        )
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            tint = colors.muted,
            modifier = Modifier.size(14.dp),
        )
    }
}

@Composable
private fun SmartForm(
    vm: AddPlaylistViewModel,
    onDone: () -> Unit,
    onBack: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var url by rememberSaveable { mutableStateOf("") }
    var user by rememberSaveable { mutableStateOf("") }
    var pass by rememberSaveable { mutableStateOf("") }
    var mac by rememberSaveable { mutableStateOf("") }
    var epg by rememberSaveable { mutableStateOf("") }
    var ua by rememberSaveable { mutableStateOf("") }
    var forceType by rememberSaveable { mutableStateOf<String?>(null) }
    // A pasted get.php / player_api.php link is shortened to its address and its username and
    // password move to their own fields. The full link is kept so that choosing M3U still sends
    // every query parameter the provider needs (type, output, …).
    var pastedLink by rememberSaveable { mutableStateOf<String?>(null) }
    var showAdvanced by rememberSaveable { mutableStateOf(false) }
    var attemptedSubmit by rememberSaveable { mutableStateOf(false) }
    val colors = LocalNovaPalette.current
    val nameFocus = remember { FocusRequester() }
    val submitFocus = remember { FocusRequester() }
    // Override is a small button at the left under a full-width field, so geometric focus search
    // jumped from the URL field straight past it. Wire it into the vertical order explicitly.
    val overrideFocus = remember { FocusRequester() }
    val belowOverride = Modifier.focusProperties { up = overrideFocus }
    // Land focus on the first field: a TV form that opens with nothing focused looks dead until
    // the user presses a direction key.
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { nameFocus.requestFocus() }
    }

    val lowerUrl = url.trim().lowercase()
    val detectedType = forceType ?: when {
        lowerUrl.contains("player_api.php") || lowerUrl.contains("get.php") -> "XTREAM"
        lowerUrl.endsWith("/c/") || lowerUrl.endsWith("/c") || lowerUrl.contains("stalker") || lowerUrl.contains("portal.php") -> "STALKER"
        lowerUrl.contains("1stream") -> "1STREAM"
        else -> "M3U"
    }
    val normalizedUrl = PlaylistUrlNormalizer.normalize(url)
    // The M3U address: the pasted link with the current username and password, while the URL
    // field still holds the address it was shortened to; otherwise what is in the field.
    val m3uUrl = pastedLink
        ?.takeIf { it.substringBefore('?') == url.trim() }
        ?.let { AddPlaylistLinks.withCredentials(it, user, pass) }
        ?.let(PlaylistUrlNormalizer::normalize)
        ?: normalizedUrl
    val normalizedPortalUrl = PlaylistUrlNormalizer.normalizePortal(url)
    val normalizedEpgUrl = if (epg.isBlank()) "" else PlaylistUrlNormalizer.normalize(epg)
    val needsCredentials = detectedType == "XTREAM" || detectedType == "1STREAM"
    val invalidUrl = normalizedUrl == null || (needsCredentials && normalizedPortalUrl.isNullOrBlank())
    val normalizedMac = StalkerPortalClient.normalizeMac(mac)
    val validMac = normalizedMac.matches(Regex("^[0-9A-F]{2}(:[0-9A-F]{2}){5}$"))
    val validationIssue = when {
        invalidUrl -> if (url.isBlank()) R.string.playlist_validation_url_required else R.string.playlist_validation_url_invalid
        needsCredentials && user.isBlank() -> R.string.playlist_validation_username_required
        needsCredentials && pass.isBlank() -> R.string.playlist_validation_password_required
        detectedType == "STALKER" && !validMac -> R.string.playlist_validation_mac_invalid
        detectedType == "M3U" && epg.isNotBlank() && normalizedEpgUrl == null -> R.string.playlist_validation_epg_invalid
        else -> null
    }
    val validationMessage = validationIssue.takeIf { attemptedSubmit }

    LaunchedEffect(url) {
        val trimmed = url.trim()
        if (trimmed.contains("get.php?", ignoreCase = true) || trimmed.contains("player_api.php?", ignoreCase = true)) {
            runCatching {
                val parsed = android.net.Uri.parse(trimmed)
                val u = parsed.getQueryParameter("username") ?: parsed.getQueryParameter("user")
                val p = parsed.getQueryParameter("password") ?: parsed.getQueryParameter("pass")
                if (!u.isNullOrBlank()) user = u
                if (!p.isNullOrBlank()) pass = p
                val cleanUrl = trimmed.substringBefore('?')
                if (cleanUrl != trimmed && cleanUrl.isNotBlank()) {
                    pastedLink = trimmed
                    url = cleanUrl
                }
            }
        }
    }

    Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            stringResource(R.string.add_playlist),
            color = colors.onBackground,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
        )

        Field(
            label = stringResource(R.string.field_name),
            value = name,
            modifier = Modifier.focusRequester(nameFocus),
        ) { name = it }
        Field(
            stringResource(R.string.field_url),
            url,
            isError = attemptedSubmit && invalidUrl,
            fieldModifier = Modifier.focusProperties { down = overrideFocus },
        ) { url = it }

        Row(
            Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Nothing is detected from an empty field, but a format chosen with Override is always
            // shown (Xtream and 1Stream have identical fields), and announced when it changes.
            val typeName = when (detectedType) {
                "XTREAM" -> stringResource(R.string.playlist_format_xtream)
                "STALKER" -> stringResource(R.string.playlist_format_stalker)
                "1STREAM" -> stringResource(R.string.playlist_format_1stream)
                else -> stringResource(R.string.playlist_format_m3u)
            }
            if (forceType != null || url.isNotBlank()) {
                Text(
                    if (forceType != null) {
                        stringResource(R.string.playlist_chosen_format, typeName)
                    } else {
                        stringResource(R.string.playlist_detected_format, typeName)
                    },
                    color = colors.accentText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            FocusButton(stringResource(R.string.playlist_format_override), modifier = Modifier.focusRequester(overrideFocus), onClick = {
                forceType = when (detectedType) {
                    "M3U" -> "XTREAM"
                    "XTREAM" -> "STALKER"
                    "STALKER" -> "1STREAM"
                    else -> "M3U"
                }
            })
        }

        if (detectedType == "XTREAM" || detectedType == "1STREAM") {
            Field(
                stringResource(R.string.field_username),
                user,
                isError = attemptedSubmit && user.isBlank(),
                fieldModifier = belowOverride,
            ) { user = it }
            Field(
                stringResource(R.string.field_password),
                pass,
                secret = true,
                isError = attemptedSubmit && pass.isBlank(),
            ) { pass = it }
        } else if (detectedType == "STALKER") {
            Field(
                stringResource(R.string.field_mac_address),
                mac,
                isError = attemptedSubmit && !validMac,
                fieldModifier = belowOverride,
            ) { mac = it }
        } else {
            // M3U advanced. This row used to be a bare dpadClickable Text: focus moved onto it
            // with no visual change at all, so on a TV it looked like focus had been lost.
            var advancedFocused by remember { mutableStateOf(false) }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surface2)
                    .border(1.dp, colors.muted.copy(alpha = 0.2f), RoundedCornerShape(10.dp))
                    .then(belowOverride)
                    .onFocusChanged { advancedFocused = it.isFocused }
                    .focusHighlight(
                        cornerRadius = 10.dp,
                        tint = colors.accent.copy(alpha = 0.12f),
                    )
                    .dpadClickable { showAdvanced = !showAdvanced }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    stringResource(R.string.playlist_advanced_settings),
                    color = if (advancedFocused) colors.accentText else colors.onBackground,
                    fontSize = 12.sp,
                    fontWeight = if (advancedFocused) FontWeight.SemiBold else FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = if (showAdvanced) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = if (advancedFocused) colors.accent else colors.muted,
                    modifier = Modifier.size(18.dp),
                )
            }
            if (showAdvanced) {
                Field(
                    stringResource(R.string.field_epg_url),
                    epg,
                    isError = attemptedSubmit && epg.isNotBlank() && normalizedEpgUrl == null,
                ) { epg = it }
                Field(stringResource(R.string.field_user_agent), ua) { ua = it }
            }
        }

        validationMessage?.let { messageRes ->
            Text(
                stringResource(messageRes),
                color = colors.danger,
                fontSize = 12.sp,
                maxLines = 2,
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
            )
        }
        Spacer(Modifier.height(8.dp))

        Row(
            Modifier
                .fillMaxWidth()
                // Moving down from a full-width field picks the nearest button by geometry,
                // which was Cancel. Entering the action row from above always lands on the
                // primary action instead.
                .focusProperties {
                    onEnter = {
                        if (requestedFocusDirection == FocusDirection.Down) submitFocus.requestFocus()
                    }
                }
                .focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FocusButton(
                label = stringResource(R.string.add_playlist),
                modifier = Modifier.focusRequester(submitFocus),
                onClick = {
                    attemptedSubmit = true
                    if (validationIssue == null && normalizedUrl != null) {
                        when (detectedType) {
                            "XTREAM" -> vm.importXtream(name, normalizedPortalUrl.orEmpty(), user, pass, onDone)
                            "1STREAM" -> vm.import1Stream(name, normalizedPortalUrl.orEmpty(), user, pass, onDone)
                            "STALKER" -> vm.importStalker(name, normalizedUrl, normalizedMac, onDone)
                            else -> vm.importM3u(name, m3uUrl ?: normalizedUrl, normalizedEpgUrl.orEmpty(), ua, onDone)
                        }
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
            val isPortrait = LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT

            // Declared with an explicit type rather than `= @Composable { ... }`: the type is what
            // makes the lambda composable, and it keeps the annotation off a bare expression.
            val innerContent: @Composable () -> Unit = {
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

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.surface2, RoundedCornerShape(10.dp))
                        .border(1.dp, colors.accent.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        url,
                        color = colors.accentText,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    )
                    vm.mobileServerCode?.let { code ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                stringResource(R.string.mobile_setup_pairing_code) + ":",
                                color = colors.muted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                code,
                                color = colors.accentText,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 2.sp,
                            )
                        }
                    }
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
                        color = if (vm.mobileSetupMessage != null) colors.accentText else colors.onBackground,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            if (isPortrait) {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(24.dp),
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
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        innerContent()
                    }
                }
            } else {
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
                        innerContent()
                    }
                }
            }
        } else if (vm.mobileSetupReceived != null) {
            // The phone's playlist arrived and the single-use setup server has closed: say so while
            // the import runs (its progress shows below), instead of a "no network" message.
            val importFailed = vm.error != null
            val importing = vm.progress?.active == true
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
                        imageVector = if (importFailed) Icons.Default.Wifi else Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = if (importFailed) colors.danger else colors.accent,
                        modifier = Modifier.size(32.dp),
                    )
                }
                Text(
                    stringResource(
                        if (importFailed) R.string.mobile_setup_import_failed else R.string.mobile_setup_received,
                        vm.mobileSetupReceived.orEmpty(),
                    ),
                    color = colors.onBackground,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
                // Hidden while the import runs, so a second send cannot start a parallel import.
                if (!importing) {
                    FocusButton(
                        label = stringResource(
                            if (importFailed) R.string.mobile_setup_send_again else R.string.mobile_setup_again,
                        ),
                        onClick = {
                            vm.error = null
                            vm.startMobileSetup(context, onDone, onPlayTarget)
                        },
                    )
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
                    vm.mobileSetupMessage ?: stringResource(R.string.mobile_setup_wifi_required),
                    color = if (vm.mobileSetupMessage != null) colors.danger else colors.muted,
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

        // While the QR code waits for the phone there is nothing else to press: start on Cancel so
        // the remote's OK does something useful instead of focus resting nowhere.
        val cancelFocus = remember { FocusRequester() }
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { cancelFocus.requestFocus() }
        }
        FocusButton(
            label = stringResource(R.string.action_cancel),
            onClick = onBack,
            modifier = Modifier.focusRequester(cancelFocus),
        )
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    secret: Boolean = false,
    isError: Boolean = false,
    fieldModifier: Modifier = Modifier,
    onChange: (String) -> Unit,
) {
    val colors = LocalNovaPalette.current
    var focused by rememberSaveable { mutableStateOf(false) }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            label,
            color = when {
                isError -> colors.danger
                focused -> colors.accent
                else -> colors.muted
            },
            fontSize = 11.sp,
            letterSpacing = 1.2.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TvTextField(
                value = value,
                onValueChange = onChange,
                modifier = Modifier
                    .weight(1f)
                    .then(fieldModifier)
                    .onFocusChanged { focused = it.isFocused }
                    .background(colors.surface2, RoundedCornerShape(10.dp))
                    .border(
                        width = if (focused || isError) 2.dp else 1.dp,
                        color = when {
                            isError -> colors.danger
                            focused -> colors.accent
                            else -> colors.muted.copy(alpha = 0.28f)
                        },
                        shape = RoundedCornerShape(10.dp),
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                textStyle = TextStyle(color = colors.onBackground, fontSize = 14.sp),
                cursorBrush = SolidColor(colors.accent),
                visualTransformation = if (secret && !passwordVisible) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
                singleLine = true,
            )
            if (secret) {
                var eyeFocused by rememberSaveable { mutableStateOf(false) }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (eyeFocused) colors.accent.copy(alpha = 0.15f) else colors.surface2)
                        .border(
                            width = if (eyeFocused) 2.dp else 1.dp,
                            color = if (eyeFocused) colors.accent else colors.muted.copy(alpha = 0.28f),
                            shape = RoundedCornerShape(10.dp),
                        )
                        .onFocusChanged { eyeFocused = it.isFocused }
                        .dpadClickable { passwordVisible = !passwordVisible },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = stringResource(
                            if (passwordVisible) R.string.action_hide_password else R.string.action_show_password
                        ),
                        tint = if (eyeFocused) colors.accent else colors.muted,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

internal enum class AddPlaylistBackAction {
    NAVIGATE_UP_FOLDER,
    RETURN_TO_CHOOSER,
    DELEGATE_OUTER_BACK,
}

internal object AddPlaylistBackPolicy {
    fun resolve(
        currentMode: AddMode,
        initialMode: AddMode,
        isInSubfolder: Boolean,
        isBusy: Boolean,
    ): AddPlaylistBackAction = when {
        isBusy -> AddPlaylistBackAction.DELEGATE_OUTER_BACK
        currentMode == AddMode.LOCAL_MEDIA && isInSubfolder -> AddPlaylistBackAction.NAVIGATE_UP_FOLDER
        currentMode != AddMode.PICK && initialMode == AddMode.PICK -> AddPlaylistBackAction.RETURN_TO_CHOOSER
        else -> AddPlaylistBackAction.DELEGATE_OUTER_BACK
    }
}

/** Link helpers for the Add playlist form. */
internal object AddPlaylistLinks {
    /**
     * [link] with its username/password (or user/pass) query values replaced by [user] and [pass],
     * so edits made in the form after pasting still reach the M3U request. Other parameters and
     * their order are kept; a link without those parameters is returned unchanged.
     */
    fun withCredentials(link: String, user: String, pass: String): String {
        val base = link.substringBefore('?')
        val query = link.substringAfter('?', "")
        if (query.isEmpty()) return link
        val parts = query.split('&').map { part ->
            when (part.substringBefore('=').lowercase()) {
                "username", "user" -> part.substringBefore('=') + "=" + java.net.URLEncoder.encode(user, "UTF-8")
                "password", "pass" -> part.substringBefore('=') + "=" + java.net.URLEncoder.encode(pass, "UTF-8")
                else -> part
            }
        }
        return base + "?" + parts.joinToString("&")
    }
}
