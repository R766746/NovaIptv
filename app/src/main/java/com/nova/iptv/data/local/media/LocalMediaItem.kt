package com.nova.iptv.data.local.media

import java.util.Locale

data class LocalMediaItem(
    val id: Long,
    val uri: String,
    val title: String,
    val displayName: String,
    val mimeType: String? = null,
    val durationMs: Long = 0L,
    val sizeBytes: Long = 0L,
    val dateModified: Long = 0L,
    val isVideo: Boolean = true,
    val bucketName: String? = null,
    val filePath: String? = null,
) {
    val formattedDuration: String get() = formatMediaDuration(durationMs)
    val formattedSize: String get() = formatFileSize(sizeBytes)
}

data class StorageNodeItem(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val isMediaFile: Boolean = false,
    val isPlaylistFile: Boolean = false,
    val isBackupFile: Boolean = false,
    val sizeBytes: Long = 0L,
    val itemCount: Int = 0,
    val uri: String = "",
) {
    val formattedSize: String get() = if (isDirectory) "$itemCount items" else formatFileSize(sizeBytes)
}

data class BackupLocation(
    val name: String,
    val directory: java.io.File,
    val isRemovable: Boolean = false,
)

data class BackupFileInfo(
    val name: String,
    val file: java.io.File,
    val sizeBytes: Long,
    val lastModified: Long,
    val locationLabel: String,
) {
    val formattedSize: String get() = formatFileSize(sizeBytes)
}

fun formatMediaDuration(durationMs: Long): String {
    if (durationMs <= 0L) return "00:00"
    val totalSeconds = durationMs / 1000
    val seconds = totalSeconds % 60
    val minutes = (totalSeconds / 60) % 60
    val hours = totalSeconds / 3600
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var size = bytes.toDouble()
    var unitIndex = 0
    while (size >= 1024.0 && unitIndex < units.lastIndex) {
        size /= 1024.0
        unitIndex++
    }
    return if (unitIndex == 0) {
        "${size.toLong()} ${units[unitIndex]}"
    } else {
        String.format(Locale.US, "%.1f %s", size, units[unitIndex])
    }
}
