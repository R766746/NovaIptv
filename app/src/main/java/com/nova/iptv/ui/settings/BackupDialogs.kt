package com.nova.iptv.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Usb
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.nova.iptv.R
import com.nova.iptv.core.util.DocumentPickerAvailability
import com.nova.iptv.core.util.isTvDevice
import com.nova.iptv.data.local.media.BackupFileInfo
import com.nova.iptv.data.local.media.BackupLocation
import com.nova.iptv.data.local.media.LocalMediaRepository
import com.nova.iptv.data.local.media.StorageNodeItem
import com.nova.iptv.nav.dpadClickable
import com.nova.iptv.nav.glowBorderOnFocus
import com.nova.iptv.nav.scaleOnFocus
import com.nova.iptv.ui.components.FocusButton
import com.nova.iptv.ui.components.GlassPanel
import com.nova.iptv.ui.theme.LocalNovaPalette
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BackupExportDialog(
    localMedia: LocalMediaRepository,
    onExportFile: (File) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var destinations by remember { mutableStateOf<List<BackupLocation>>(emptyList()) }
    var selectedIndex by remember { mutableStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    // Android 11+ blocks direct writes into Downloads/Documents, and Android TV has no document
    // picker to hand back a SAF uri. Without all-files access only "App Storage" is writable, so
    // offer the system grant page instead of failing silently.
    var needsAllFilesAccess by remember(context) { mutableStateOf(requiresAllFilesAccess(context)) }
    val allFilesAccessLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        needsAllFilesAccess = requiresAllFilesAccess(context)
        if (!needsAllFilesAccess) {
            isLoading = true
            coroutineScope.launch {
                destinations = localMedia.getBackupDestinations()
                isLoading = false
            }
        }
    }
    val firstDestinationFocus = remember { FocusRequester() }
    val exportButtonFocus = remember { FocusRequester() }

    val defaultFileName = remember {
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        "vesper-backup-$dateStr.json"
    }

    val requiredPermissions = remember {
        when {
            Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q -> {
                arrayOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                )
            }
            Build.VERSION.SDK_INT <= 32 -> {
                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
            else -> emptyArray()
        }
    }

    var hasPermission by remember {
        mutableStateOf(
            requiredPermissions.isEmpty() || requiredPermissions.all {
                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
            },
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        hasPermission = requiredPermissions.isEmpty() || requiredPermissions.all {
            results[it] == true || ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
        if (hasPermission) {
            isLoading = true
            coroutineScope.launch {
                destinations = localMedia.getBackupDestinations()
                isLoading = false
            }
        }
    }

    LaunchedEffect(Unit) {
        if (!hasPermission && requiredPermissions.isNotEmpty()) {
            permissionLauncher.launch(requiredPermissions)
        }
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission) {
            isLoading = true
            destinations = localMedia.getBackupDestinations()
            isLoading = false
        }
    }

    // Same rule as the restore dialog: never open a TV dialog with nothing focused.
    LaunchedEffect(hasPermission, isLoading, destinations.size, needsAllFilesAccess) {
        if (!hasPermission) return@LaunchedEffect
        withFrameNanos { }
        runCatching {
            if (destinations.isEmpty()) {
                exportButtonFocus.requestFocus()
            } else {
                firstDestinationFocus.requestFocus()
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BackHandler(onBack = onDismiss)
        Box(
            Modifier
                .fillMaxWidth()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            GlassPanel(
                Modifier
                    .widthIn(min = 460.dp, max = 560.dp)
                    .padding(24.dp),
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // Header
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(colors.accent.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Save,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        Column {
                            Text(
                                stringResource(R.string.backup_export_dialog_title),
                                color = colors.onBackground,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                defaultFileName,
                                color = colors.accentText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    if (!hasPermission) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                stringResource(R.string.backup_permission_title),
                                color = colors.onBackground,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                stringResource(R.string.backup_permission_desc),
                                color = colors.muted,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                FocusButton(
                                    label = stringResource(R.string.backup_permission_grant),
                                    onClick = { permissionLauncher.launch(requiredPermissions) },
                                )
                                FocusButton(
                                    label = stringResource(R.string.action_cancel),
                                    onClick = onDismiss,
                                )
                            }
                        }
                    } else {
                        if (needsAllFilesAccess) {
                            AllFilesAccessCard(
                                onGrant = {
                                    runCatching {
                                        allFilesAccessLauncher.launch(
                                            allFilesAccessIntent(context),
                                        )
                                    }.onFailure { needsAllFilesAccess = false }
                                },
                            )
                        }
                        Text(
                            stringResource(R.string.backup_export_scope_desc),
                            color = colors.muted,
                            fontSize = 12.sp,
                        )
                        Text(
                            stringResource(R.string.backup_export_destination_prompt),
                            color = colors.muted,
                            fontSize = 13.sp,
                        )

                        // Destination Locations List
                        if (isLoading) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(120.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(stringResource(R.string.backup_detecting_storage), color = colors.muted, fontSize = 13.sp)
                            }
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 240.dp),
                            ) {
                                items(destinations.indices.toList(), key = { it }) { idx ->
                                    val dest = destinations[idx]
                                    val isSelected = idx == selectedIndex
                                    DestinationCard(
                                        location = dest,
                                        selected = isSelected,
                                        modifier = if (idx == 0) {
                                            Modifier.focusRequester(firstDestinationFocus)
                                        } else {
                                            Modifier
                                        },
                                        onClick = { selectedIndex = idx },
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))

                        // Buttons
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FocusButton(
                                label = stringResource(R.string.action_cancel),
                                onClick = onDismiss,
                                modifier = Modifier.padding(end = 12.dp),
                            )
                            FocusButton(
                                label = stringResource(R.string.backup_export),
                                modifier = Modifier.focusRequester(exportButtonFocus),
                                onClick = {
                                    if (destinations.isNotEmpty() && selectedIndex in destinations.indices) {
                                        val targetDir = destinations[selectedIndex].directory
                                        val targetFile = File(targetDir, defaultFileName)
                                        onExportFile(targetFile)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DestinationCard(
    location: BackupLocation,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    val icon = if (location.isRemovable) Icons.Default.Usb else Icons.Default.Folder

    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) colors.accent.copy(alpha = 0.22f) else colors.surface2)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) colors.accent else colors.muted.copy(alpha = 0.2f),
                shape = RoundedCornerShape(10.dp),
            )
            .scaleOnFocus()
            .glowBorderOnFocus(radius = 10.dp)
            .dpadClickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) colors.accent else colors.muted,
            modifier = Modifier.size(24.dp),
        )

        Column(Modifier.weight(1f)) {
            Text(
                location.name,
                color = if (selected) colors.accentText else colors.onBackground,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                location.directory.absolutePath,
                color = colors.muted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (selected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = stringResource(R.string.cd_selected),
                tint = colors.accent,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
fun BackupRestoreDialog(
    localMedia: LocalMediaRepository,
    onRestoreFile: (File) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var backups by remember { mutableStateOf<List<BackupFileInfo>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var pendingFile by remember { mutableStateOf<BackupFileInfo?>(null) }
    var pickerFailed by remember { mutableStateOf(false) }
    // Android TV resolves ACTION_OPEN_DOCUMENT to a framework stub that only raises the
    // "You don't have an app that can do this" toast, so the system picker is never launched
    // there: the dialog browses storage itself instead. See DocumentPickerAvailability.
    val hasSystemPicker = remember(context) { DocumentPickerAvailability.hasOpenDocumentPicker(context) }
    var browsing by remember { mutableStateOf(false) }
    var browserPath by remember { mutableStateOf<String?>(null) }
    var browserNodes by remember { mutableStateOf<List<StorageNodeItem>>(emptyList()) }
    var browserLoading by remember { mutableStateOf(false) }
    // Android 11+ blocks direct reads of Downloads/Documents and there is no SAF picker on TV,
    // so backups outside the app's own folder are unreachable until all-files access is granted.
    var needsAllFilesAccess by remember(context) { mutableStateOf(requiresAllFilesAccess(context)) }
    val allFilesAccessLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        needsAllFilesAccess = requiresAllFilesAccess(context)
        if (!needsAllFilesAccess) {
            isLoading = true
            coroutineScope.launch {
                backups = localMedia.scanBackupFiles()
                isLoading = false
            }
        }
    }
    val firstCardFocus = remember { FocusRequester() }
    val browseButtonFocus = remember { FocusRequester() }
    val confirmFocus = remember { FocusRequester() }

    val requiredPermissions = remember {
        if (Build.VERSION.SDK_INT <= 32) {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        } else {
            emptyArray()
        }
    }

    var hasPermission by remember {
        mutableStateOf(
            requiredPermissions.isEmpty() || requiredPermissions.all {
                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
            },
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        hasPermission = requiredPermissions.isEmpty() || requiredPermissions.all {
            results[it] == true || ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
        if (hasPermission) {
            isLoading = true
            coroutineScope.launch {
                backups = localMedia.scanBackupFiles()
                isLoading = false
            }
        }
    }

    LaunchedEffect(Unit) {
        if (!hasPermission && requiredPermissions.isNotEmpty()) {
            permissionLauncher.launch(requiredPermissions)
        }
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission) {
            isLoading = true
            backups = localMedia.scanBackupFiles()
            isLoading = false
        }
    }

    LaunchedEffect(browsing, browserPath) {
        if (!browsing) return@LaunchedEffect
        browserLoading = true
        browserNodes = if (browserPath == null) {
            localMedia.getBackupBrowserRoots()
        } else {
            localMedia.getBackupFolderContents(browserPath.orEmpty())
        }
        browserLoading = false
    }

    // A TV dialog that opens with nothing focused looks broken until a direction key is pressed,
    // so keep focus on the first useful row of whichever pane is showing.
    LaunchedEffect(hasPermission, isLoading, backups.size, browsing, pendingFile) {
        if (!hasPermission) return@LaunchedEffect
        withFrameNanos { }
        runCatching {
            when {
                pendingFile != null -> confirmFocus.requestFocus()
                browsing || backups.isEmpty() -> browseButtonFocus.requestFocus()
                else -> firstCardFocus.requestFocus()
            }
        }
    }

    val selectedFileLabel = stringResource(R.string.backup_selected_file)

    val filePickerLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pickerFailed = false
            coroutineScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                val tempFile = java.io.File(context.cacheDir, "imported_backup.json")
                // Cleared first: the destination is one fixed path, so a copy that fails must not
                // leave the previous pick behind for the confirm step to restore.
                runCatching { tempFile.delete() }
                val copied = runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        tempFile.outputStream().use { output -> input.copyTo(output) }
                    } != null
                }.getOrDefault(false)
                if (copied && tempFile.length() > 0L) {
                    pendingFile = BackupFileInfo(
                        name = tempFile.name,
                        file = tempFile,
                        sizeBytes = tempFile.length(),
                        lastModified = tempFile.lastModified(),
                        locationLabel = context.getString(R.string.backup_selected_file)
                    )
                } else {
                    runCatching { tempFile.delete() }
                    pickerFailed = true
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BackHandler(onBack = onDismiss)
        Box(
            Modifier
                .fillMaxWidth()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            GlassPanel(
                Modifier
                    .widthIn(min = 480.dp, max = 580.dp)
                    .padding(24.dp),
            ) {
                if (!hasPermission) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(colors.accent.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Folder,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                        Text(
                            stringResource(R.string.backup_permission_title),
                            color = colors.onBackground,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            stringResource(R.string.backup_permission_desc),
                            color = colors.muted,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FocusButton(
                                label = stringResource(R.string.backup_permission_grant),
                                onClick = { permissionLauncher.launch(requiredPermissions) },
                            )
                            FocusButton(
                                label = stringResource(R.string.action_cancel),
                                onClick = onDismiss,
                            )
                        }
                    }
                } else if (pendingFile == null) {
                    // Scrollable: the grant card plus a 240dp list overflows a 720p TV window
                    // (540dp) otherwise.
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        // Header
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(colors.accent.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Restore,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                            Column {
                                Text(
                                    stringResource(R.string.backup_import_dialog_title),
                                    color = colors.onBackground,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    stringResource(R.string.backup_import_select_file),
                                    color = colors.muted,
                                    fontSize = 12.sp,
                                )
                                Text(
                                    stringResource(R.string.backup_export_scope_desc),
                                    color = colors.muted,
                                    fontSize = 12.sp,
                                )
                            }
                        }

                        if (needsAllFilesAccess) {
                            AllFilesAccessCard(
                                onGrant = {
                                    runCatching {
                                        allFilesAccessLauncher.launch(
                                            allFilesAccessIntent(context),
                                        )
                                    }.onFailure { needsAllFilesAccess = false }
                                },
                            )
                        }

                        if (browsing) {
                            Text(
                                stringResource(R.string.backup_import_browse_title),
                                color = colors.muted,
                                fontSize = 12.sp,
                            )
                            if (browserLoading) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(140.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        stringResource(R.string.backup_scanning),
                                        color = colors.muted,
                                        fontSize = 13.sp,
                                    )
                                }
                            } else if (browserNodes.isEmpty()) {
                                Text(
                                    stringResource(R.string.backup_import_no_backups_desc),
                                    color = colors.muted,
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 20.dp),
                                )
                            } else {
                                LazyColumn(
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    contentPadding = PaddingValues(vertical = 4.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(240.dp),
                                ) {
                                    if (browserPath != null) {
                                        item(key = "backup_browser_up") {
                                            BackupBrowserUpCard(
                                                onClick = {
                                                    browserPath = java.io.File(browserPath.orEmpty()).parent
                                                },
                                            )
                                        }
                                    }
                                    items(browserNodes, key = { it.path }) { node ->
                                        BackupBrowserCard(
                                            node = node,
                                            onClick = {
                                                if (node.isDirectory) {
                                                    browserPath = node.path
                                                } else {
                                                    val target = java.io.File(node.path)
                                                    pendingFile = BackupFileInfo(
                                                        name = node.name,
                                                        file = target,
                                                        sizeBytes = node.sizeBytes,
                                                        lastModified = target.lastModified(),
                                                        locationLabel = selectedFileLabel,
                                                    )
                                                    browsing = false
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        } else if (isLoading) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(140.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(stringResource(R.string.backup_scanning), color = colors.muted, fontSize = 13.sp)
                            }
                        } else if (backups.isEmpty()) {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Storage,
                                    contentDescription = null,
                                    tint = colors.muted.copy(alpha = 0.5f),
                                    modifier = Modifier.size(40.dp),
                                )
                                Text(
                                    stringResource(R.string.backup_import_no_backups),
                                    color = colors.onBackground,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    stringResource(R.string.backup_import_no_backups_desc),
                                    color = colors.muted,
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(vertical = 4.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(240.dp),
                            ) {
                                itemsIndexed(backups, key = { _, item -> item.file.absolutePath }) { index, item ->
                                    BackupFileCard(
                                        item = item,
                                        modifier = if (index == 0) {
                                            Modifier.focusRequester(firstCardFocus)
                                        } else {
                                            Modifier
                                        },
                                        onClick = { pendingFile = item },
                                    )
                                }
                            }
                        }

                        if (pickerFailed) {
                            Text(
                                stringResource(R.string.backup_import_pick_failed),
                                color = colors.accentText,
                                fontSize = 12.sp,
                            )
                        }

                        // Footer
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            FocusButton(
                                label = stringResource(
                                    if (hasSystemPicker) {
                                        R.string.action_browse_file
                                    } else {
                                        R.string.backup_import_browse_storage
                                    }
                                ),
                                modifier = Modifier.focusRequester(browseButtonFocus),
                                onClick = {
                                    if (hasSystemPicker) {
                                        // Only reached where a real picker exists; the stub that
                                        // raises "You don't have an app that can do this" is
                                        // filtered out by DocumentPickerAvailability.
                                        runCatching {
                                            filePickerLauncher.launch(arrayOf("application/json", "*/*"))
                                        }.onFailure { pickerFailed = true }
                                    } else {
                                        pickerFailed = false
                                        browsing = true
                                        browserPath = null
                                    }
                                },
                            )
                            FocusButton(
                                label = stringResource(R.string.action_cancel),
                                onClick = onDismiss,
                            )
                        }
                    }
                } else {
                    // Confirmation View
                    Column(
                        Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(colors.accent.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Restore,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(32.dp),
                            )
                        }

                        Text(
                            stringResource(R.string.backup_import_confirm_title),
                            color = colors.onBackground,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                        )

                        Text(
                            stringResource(R.string.backup_import_confirm_desc, pendingFile?.name.orEmpty()),
                            color = colors.muted,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                        )

                        Spacer(Modifier.height(8.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FocusButton(
                                label = stringResource(R.string.backup_import),
                                modifier = Modifier.focusRequester(confirmFocus),
                                onClick = {
                                    pendingFile?.let { onRestoreFile(it.file) }
                                },
                            )
                            FocusButton(
                                label = stringResource(R.string.action_cancel),
                                onClick = { pendingFile = null },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** True when direct file access to shared storage is still missing and the system grant page can help (TV only). */
private fun requiresAllFilesAccess(context: android.content.Context): Boolean =
    isTvDevice(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()

/**
 * Per-app "All files access" settings page, falling back to the global list when the OEM hides the
 * per-app one. Callers wrap the launch in runCatching for the rare build that has neither.
 */
private fun allFilesAccessIntent(context: android.content.Context): android.content.Intent {
    val perApp = android.content.Intent(
        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
        Uri.parse("package:${context.packageName}"),
    )
    val resolvable = runCatching {
        context.packageManager.queryIntentActivities(perApp, 0).isNotEmpty()
    }.getOrDefault(false)
    return if (resolvable) {
        perApp
    } else {
        android.content.Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
    }
}

@Composable
private fun BackupFileCard(
    item: BackupFileInfo,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    val dateStr = remember(item.lastModified) {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(item.lastModified))
    }

    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surface2)
            .border(1.dp, colors.muted.copy(alpha = 0.2f), RoundedCornerShape(10.dp))
            .scaleOnFocus()
            .glowBorderOnFocus(radius = 10.dp)
            .dpadClickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = Icons.Default.Description,
            contentDescription = null,
            tint = colors.accent,
            modifier = Modifier.size(24.dp),
        )

        Column(Modifier.weight(1f)) {
            Text(
                item.name,
                color = colors.onBackground,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    item.locationLabel,
                    color = colors.accentText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text("•", color = colors.muted, fontSize = 11.sp)
                Text(item.formattedSize, color = colors.muted, fontSize = 11.sp)
                Text("•", color = colors.muted, fontSize = 11.sp)
                Text(dateStr, color = colors.muted, fontSize = 11.sp)
            }
        }
    }
}

/**
 * Android 11+ needs "All files access" before Vesper can read a backup the user copied into
 * Downloads / Documents, and Android TV has no SAF picker to fall back on. Offer the system grant
 * page instead of silently showing an empty list.
 */
@Composable
private fun AllFilesAccessCard(onGrant: () -> Unit) {
    val colors = LocalNovaPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.accent.copy(alpha = 0.10f))
            .border(1.dp, colors.accent.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.backup_all_files_title),
                color = colors.onBackground,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                stringResource(R.string.backup_all_files_desc),
                color = colors.muted,
                fontSize = 11.sp,
            )
        }
        FocusButton(
            label = stringResource(R.string.backup_permission_grant),
            onClick = onGrant,
        )
    }
}

/** One row of the in-app backup storage browser (folder or `.json` file). */
@Composable
private fun BackupBrowserCard(
    node: StorageNodeItem,
    onClick: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surface2)
            .border(1.dp, colors.muted.copy(alpha = 0.2f), RoundedCornerShape(10.dp))
            .scaleOnFocus()
            .glowBorderOnFocus(radius = 10.dp)
            .dpadClickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = if (node.isDirectory) Icons.Default.Folder else Icons.Default.Description,
            contentDescription = null,
            tint = if (node.isBackupFile) colors.accent else colors.muted,
            modifier = Modifier.size(22.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(
                node.name,
                color = colors.onBackground,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                node.formattedSize,
                color = colors.muted,
                fontSize = 11.sp,
            )
        }
    }
}

@Composable
private fun BackupBrowserUpCard(onClick: () -> Unit) {
    val colors = LocalNovaPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surface2)
            .border(1.dp, colors.muted.copy(alpha = 0.2f), RoundedCornerShape(10.dp))
            .scaleOnFocus()
            .glowBorderOnFocus(radius = 10.dp)
            .dpadClickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = Icons.Default.ArrowUpward,
            contentDescription = null,
            tint = colors.accent,
            modifier = Modifier.size(18.dp),
        )
        Text(
            stringResource(R.string.local_media_up_directory),
            color = colors.onBackground,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
