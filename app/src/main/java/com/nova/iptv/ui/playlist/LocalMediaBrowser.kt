package com.nova.iptv.ui.playlist

import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.ui.platform.LocalConfiguration
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.nova.iptv.ui.components.TvTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.nova.iptv.R
import com.nova.iptv.data.local.media.LocalMediaItem
import com.nova.iptv.data.local.media.StorageNodeItem
import com.nova.iptv.nav.dpadClickable
import com.nova.iptv.nav.focusHighlight
import com.nova.iptv.nav.TvLazyVerticalGrid
import com.nova.iptv.nav.glowBorderOnFocus
import com.nova.iptv.nav.scaleOnFocus
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.nova.iptv.ui.components.GlassPanel
import com.nova.iptv.ui.components.FocusButton
import com.nova.iptv.ui.theme.LocalNovaPalette
import java.util.Locale

enum class LocalMediaTab {
    VIDEOS,
    AUDIO,
    FOLDERS,
}

@Composable
fun LocalMediaBrowser(
    vm: AddPlaylistViewModel,
    onPlay: (uri: String, title: String) -> Unit,
    onImportPlaylist: (uri: String, title: String) -> Unit,
    onBack: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    val context = LocalContext.current

    // Android 13+ split storage access by media type: without these, MediaStore returns no other
    // app's videos or audio and the browser shows empty folders.
    val requiredPermissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_AUDIO,
        )
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    var hasPermission by remember {
        mutableStateOf(
            requiredPermissions.all {
                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
            },
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        hasPermission = results.values.any { it } || requiredPermissions.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
        if (hasPermission) {
            vm.loadLocalMedia()
        }
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission) {
            vm.loadLocalMedia()
        }
    }

    // The add-playlist screen hosts this inside a vertically scrolling column, where fillMaxSize
    // has no height to fill and the file grids (weight(1f)) collapse to nothing: the counts showed
    // but no files were listed. A fixed share of the screen gives the grids real space to scroll.
    val browserHeight = (LocalConfiguration.current.screenHeightDp * 0.78f).dp
    val grantFocus = remember { FocusRequester() }
    Column(
        Modifier
            .fillMaxWidth()
            .height(browserHeight)
            .padding(horizontal = 24.dp, vertical = 16.dp),
    ) {
        // Header
        Row(
            Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FocusIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_cancel),
                    onClick = onBack,
                    // The back arrow sits top-left and the permission buttons are centred, so a
                    // plain focus search found nothing below it: Down did nothing on TV.
                    modifier = if (!hasPermission) {
                        Modifier.focusProperties { down = grantFocus }
                    } else {
                        Modifier
                    },
                )

                Column {
                    Text(
                        stringResource(R.string.local_media_title),
                        color = colors.onBackground,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                    )
                    if (hasPermission && vm.currentFolderName != null) {
                        Text(
                            vm.currentFolderName.orEmpty(),
                            color = colors.accentText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            if (hasPermission) {
                FocusIconButton(
                    icon = Icons.Default.Refresh,
                    contentDescription = stringResource(R.string.action_refresh),
                    onClick = { vm.loadLocalMedia() },
                )
            }
        }

        if (!hasPermission) {
            PermissionRequiredCard(
                onGrant = { permissionLauncher.launch(requiredPermissions) },
                onBack = onBack,
                grantFocus = grantFocus,
            )
        } else {
            // Tabs Row
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TabButton(
                    label = "${stringResource(R.string.local_media_videos)} (${vm.localVideos.size})",
                    icon = Icons.Default.Videocam,
                    selected = vm.localMediaTab == LocalMediaTab.VIDEOS,
                    onClick = { vm.setMediaTab(LocalMediaTab.VIDEOS) },
                )
                TabButton(
                    label = "${stringResource(R.string.local_media_audio)} (${vm.localAudio.size})",
                    icon = Icons.Default.Audiotrack,
                    selected = vm.localMediaTab == LocalMediaTab.AUDIO,
                    onClick = { vm.setMediaTab(LocalMediaTab.AUDIO) },
                )
                TabButton(
                    label = stringResource(R.string.local_media_folders),
                    icon = Icons.Default.FolderOpen,
                    selected = vm.localMediaTab == LocalMediaTab.FOLDERS,
                    onClick = { vm.setMediaTab(LocalMediaTab.FOLDERS) },
                )
            }

            // Search Bar
            SearchField(
                query = vm.mediaSearchQuery,
                onQueryChange = { vm.setMediaSearch(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
            )

            // Content Grid
            val query = vm.mediaSearchQuery.trim().lowercase(Locale.ROOT)
            when (vm.localMediaTab) {
                LocalMediaTab.VIDEOS -> {
                    val filtered = if (query.isEmpty()) {
                        vm.localVideos
                    } else {
                        vm.localVideos.filter {
                            it.title.lowercase(Locale.ROOT).contains(query) ||
                                it.displayName.lowercase(Locale.ROOT).contains(query) ||
                                (it.bucketName?.lowercase(Locale.ROOT)?.contains(query) == true)
                        }
                    }

                    if (filtered.isEmpty()) {
                        EmptyMediaState(
                            message = stringResource(R.string.local_media_empty),
                            subtitle = stringResource(R.string.local_media_empty_desc),
                        )
                    } else {
                        TvLazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 240.dp),
                            contentPadding = PaddingValues(vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            items(filtered, key = { "v_${it.id}" }) { item ->
                                VideoCard(
                                    item = item,
                                    onClick = { onPlay(item.uri, item.title) },
                                )
                            }
                        }
                    }
                }

                LocalMediaTab.AUDIO -> {
                    val filtered = if (query.isEmpty()) {
                        vm.localAudio
                    } else {
                        vm.localAudio.filter {
                            it.title.lowercase(Locale.ROOT).contains(query) ||
                                it.displayName.lowercase(Locale.ROOT).contains(query)
                        }
                    }

                    if (filtered.isEmpty()) {
                        EmptyMediaState(
                            message = stringResource(R.string.local_media_empty),
                            subtitle = stringResource(R.string.local_media_empty_desc),
                        )
                    } else {
                        TvLazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 240.dp),
                            contentPadding = PaddingValues(vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            items(filtered, key = { "a_${it.id}" }) { item ->
                                AudioCard(
                                    item = item,
                                    onClick = { onPlay(item.uri, item.title) },
                                )
                            }
                        }
                    }
                }

                LocalMediaTab.FOLDERS -> {
                    val nodes = if (query.isEmpty()) {
                        vm.folderNodes
                    } else {
                        vm.folderNodes.filter { it.name.lowercase(Locale.ROOT).contains(query) }
                    }

                    TvLazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 220.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        if (vm.currentFolderPath != null) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                UpDirectoryCard(
                                    onClick = { vm.navigateUpFolder() },
                                )
                            }
                        }

                        if (nodes.isEmpty() && vm.currentFolderPath != null) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                EmptyMediaState(
                                    message = stringResource(R.string.local_media_folder_empty),
                                    subtitle = stringResource(R.string.local_media_folder_empty_desc),
                                )
                            }
                        } else {
                            items(nodes, key = { "node_${it.path}" }) { node ->
                                StorageNodeCard(
                                    node = node,
                                    onClick = {
                                        if (node.isDirectory) {
                                            vm.openFolder(node.path, node.name)
                                        } else if (node.isPlaylistFile) {
                                            onImportPlaylist(node.uri, node.name)
                                        } else {
                                            onPlay(node.uri, node.name)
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
}

@Composable
private fun VideoCard(
    item: LocalMediaItem,
    onClick: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    GlassPanel(
        Modifier
            .fillMaxWidth()
            .height(115.dp)
            .focusHighlight(cornerRadius = 12.dp, tint = colors.surface2.copy(alpha = 0.5f))
            .dpadClickable(onClick = onClick),
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.accent.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.PlayCircleOutline,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(32.dp),
                )
            }

            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    item.title,
                    color = colors.onBackground,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (!item.bucketName.isNullOrBlank()) {
                        Text(
                            item.bucketName,
                            color = colors.muted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text("•", color = colors.muted, fontSize = 11.sp)
                    }
                    if (item.durationMs > 0L) {
                        Text(
                            item.formattedDuration,
                            color = colors.accentText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text("•", color = colors.muted, fontSize = 11.sp)
                    }
                    Text(
                        item.formattedSize,
                        color = colors.muted,
                        fontSize = 11.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioCard(
    item: LocalMediaItem,
    onClick: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    GlassPanel(
        Modifier
            .fillMaxWidth()
            .height(95.dp)
            .focusHighlight(cornerRadius = 12.dp, tint = colors.surface2.copy(alpha = 0.5f))
            .dpadClickable(onClick = onClick),
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.accent.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.Audiotrack,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(26.dp),
                )
            }

            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    item.title,
                    color = colors.onBackground,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (item.durationMs > 0L) {
                        Text(
                            item.formattedDuration,
                            color = colors.accentText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text("•", color = colors.muted, fontSize = 11.sp)
                    }
                    Text(
                        item.formattedSize,
                        color = colors.muted,
                        fontSize = 11.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun StorageNodeCard(
    node: StorageNodeItem,
    onClick: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    val icon = when {
        node.isDirectory -> {
            if (node.name.contains("USB", ignoreCase = true)) Icons.Default.Usb
            else if (node.name.contains("Internal", ignoreCase = true)) Icons.Default.Storage
            else Icons.Default.Folder
        }
        node.isPlaylistFile -> Icons.Default.List
        node.isMediaFile -> Icons.Default.PlayCircleOutline
        else -> Icons.Default.Folder
    }

    GlassPanel(
        Modifier
            .fillMaxWidth()
            .height(90.dp)
            .focusHighlight(cornerRadius = 12.dp, tint = colors.surface2.copy(alpha = 0.5f))
            .dpadClickable(onClick = onClick),
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.accent.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(26.dp),
                )
            }

            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    node.name,
                    color = colors.onBackground,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (node.isPlaylistFile) {
                        "${stringResource(R.string.local_media_import_playlist)} • ${node.formattedSize}"
                    } else {
                        node.formattedSize
                    },
                    color = if (node.isPlaylistFile) colors.accentText else colors.muted,
                    fontSize = 11.sp,
                )
            }
        }
    }
}

@Composable
private fun UpDirectoryCard(onClick: () -> Unit) {
    val colors = LocalNovaPalette.current
    GlassPanel(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .focusHighlight(cornerRadius = 10.dp, tint = colors.surface2.copy(alpha = 0.5f))
            .dpadClickable(onClick = onClick),
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Default.ArrowUpward,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(20.dp),
            )
            Text(
                stringResource(R.string.local_media_up_directory),
                color = colors.onBackground,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun TabButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    val tint = if (selected) colors.accent.copy(alpha = 0.25f) else colors.surface2
    Row(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(tint)
            .border(
                1.dp,
                if (selected) colors.accent else colors.muted.copy(alpha = 0.2f),
                RoundedCornerShape(10.dp),
            )
            .focusHighlight(cornerRadius = 10.dp, tint = tint)
            .dpadClickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) colors.accent else colors.muted,
            modifier = Modifier.size(16.dp),
        )
        Text(
            label,
            color = if (selected) colors.accentText else colors.onBackground,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        )
    }
}

@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalNovaPalette.current
    var focused by rememberSaveable { mutableStateOf(false) }

    Row(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surface2)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) colors.accent else colors.muted.copy(alpha = 0.25f),
                shape = RoundedCornerShape(10.dp),
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Default.Search,
            contentDescription = null,
            tint = if (focused) colors.accent else colors.muted,
            modifier = Modifier.size(18.dp),
        )
        TvTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier
                .weight(1f)
                .onFocusChanged { focused = it.isFocused },
            textStyle = TextStyle(color = colors.onBackground, fontSize = 13.sp),
            cursorBrush = SolidColor(colors.accent),
            singleLine = true,
            decorationBox = { innerTextField ->
                if (query.isEmpty()) {
                    Text(
                        stringResource(R.string.local_media_search_placeholder),
                        color = colors.muted.copy(alpha = 0.6f),
                        fontSize = 13.sp,
                    )
                }
                innerTextField()
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PermissionRequiredCard(
    onGrant: () -> Unit,
    onBack: () -> Unit,
    grantFocus: FocusRequester,
) {
    val colors = LocalNovaPalette.current
    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        // At most 480 dp, but never wider than the screen: a fixed 480 dp ran past a phone's
        // edge and cut off Cancel.
        GlassPanel(
            Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .padding(vertical = 20.dp),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(colors.accent.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Folder,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(36.dp),
                    )
                }

                Text(
                    stringResource(R.string.local_media_permission_title),
                    color = colors.onBackground,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )

                Text(
                    stringResource(R.string.local_media_permission_desc),
                    color = colors.muted,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                )

                Spacer(Modifier.height(8.dp))

                // Side by side when they fit, stacked on a narrow phone.
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FocusButton(
                        label = stringResource(R.string.local_media_grant_permission),
                        onClick = onGrant,
                        modifier = Modifier.focusRequester(grantFocus),
                    )
                    FocusButton(
                        label = stringResource(R.string.action_cancel),
                        onClick = onBack,
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyMediaState(
    message: String,
    subtitle: String,
) {
    val colors = LocalNovaPalette.current
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Default.FolderOpen,
            contentDescription = null,
            tint = colors.muted.copy(alpha = 0.5f),
            modifier = Modifier.size(48.dp),
        )
        Text(
            message,
            color = colors.onBackground,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            subtitle,
            color = colors.muted,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun FocusIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalNovaPalette.current
    Box(
        modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(colors.surface2)
            .border(1.dp, colors.muted.copy(alpha = 0.2f), CircleShape)
            .scaleOnFocus(1.1f)
            .glowBorderOnFocus(radius = 24.dp)
            .dpadClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = colors.onBackground,
            modifier = Modifier.size(18.dp),
        )
    }
}

