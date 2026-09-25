package com.nova.iptv.data.local.media

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalMediaRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    suspend fun getVideos(): List<LocalMediaItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<LocalMediaItem>()
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.TITLE,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_MODIFIED,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Video.Media.DATA,
        )

        val sortOrder = "${MediaStore.Video.Media.DATE_MODIFIED} DESC"

        runCatching {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sortOrder,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
                val titleCol = cursor.getColumnIndex(MediaStore.Video.Media.TITLE)
                val mimeCol = cursor.getColumnIndex(MediaStore.Video.Media.MIME_TYPE)
                val durCol = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
                val sizeCol = cursor.getColumnIndex(MediaStore.Video.Media.SIZE)
                val dateCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_MODIFIED)
                val bucketCol = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                    val displayName = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
                    val title = if (titleCol >= 0) cursor.getString(titleCol) ?: displayName else displayName
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol) else null
                    val duration = if (durCol >= 0) cursor.getLong(durCol) else 0L
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                    val dateModified = if (dateCol >= 0) cursor.getLong(dateCol) else 0L
                    val bucket = if (bucketCol >= 0) cursor.getString(bucketCol) else null
                    val data = if (dataCol >= 0) cursor.getString(dataCol) else null

                    items.add(
                        LocalMediaItem(
                            id = id,
                            uri = contentUri.toString(),
                            title = title.ifBlank { displayName }.ifBlank { "Video $id" },
                            displayName = displayName.ifBlank { title }.ifBlank { "Video $id" },
                            mimeType = mime,
                            durationMs = duration,
                            sizeBytes = size,
                            dateModified = dateModified,
                            isVideo = true,
                            bucketName = bucket,
                            filePath = data,
                        ),
                    )
                }
            }
        }
        items
    }

    suspend fun getAudio(): List<LocalMediaItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<LocalMediaItem>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATE_MODIFIED,
            MediaStore.Audio.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Audio.Media.DATA,
        )

        // Filter out short notification sounds (less than 5 seconds)
        val selection = "${MediaStore.Audio.Media.DURATION} >= 5000"
        val sortOrder = "${MediaStore.Audio.Media.TITLE} ASC"

        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                null,
                sortOrder,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                val titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
                val mimeCol = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
                val durCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                val sizeCol = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
                val dateCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_MODIFIED)
                val bucketCol = cursor.getColumnIndex(MediaStore.Audio.Media.BUCKET_DISPLAY_NAME)
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                    val displayName = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
                    var title = if (titleCol >= 0) cursor.getString(titleCol) ?: displayName else displayName
                    val artist = if (artistCol >= 0) cursor.getString(artistCol) else null
                    if (!artist.isNullOrBlank() && artist != "<unknown>") {
                        title = "$artist - $title"
                    }
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol) else null
                    val duration = if (durCol >= 0) cursor.getLong(durCol) else 0L
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                    val dateModified = if (dateCol >= 0) cursor.getLong(dateCol) else 0L
                    val bucket = if (bucketCol >= 0) cursor.getString(bucketCol) else null
                    val data = if (dataCol >= 0) cursor.getString(dataCol) else null

                    items.add(
                        LocalMediaItem(
                            id = id,
                            uri = contentUri.toString(),
                            title = title.ifBlank { displayName }.ifBlank { "Audio $id" },
                            displayName = displayName.ifBlank { title }.ifBlank { "Audio $id" },
                            mimeType = mime,
                            durationMs = duration,
                            sizeBytes = size,
                            dateModified = dateModified,
                            isVideo = false,
                            bucketName = bucket,
                            filePath = data,
                        ),
                    )
                }
            }
        }
        items
    }

    suspend fun getStorageRoots(): List<StorageNodeItem> = withContext(Dispatchers.IO) {
        val roots = mutableListOf<StorageNodeItem>()

        // 1. Primary Internal Storage
        val primaryDir = Environment.getExternalStorageDirectory()
        if (primaryDir != null && primaryDir.exists() && primaryDir.canRead()) {
            roots.add(
                StorageNodeItem(
                    name = "Internal Storage",
                    path = primaryDir.absolutePath,
                    isDirectory = true,
                    itemCount = countAccessibleItems(primaryDir),
                ),
            )
        }

        // 2. Secondary Volumes / USB Storage
        val dirs = ContextCompat.getExternalFilesDirs(context, null)
        for (dir in dirs) {
            if (dir == null) continue
            // Path usually contains: /storage/XXXX-XXXX/Android/data/...
            val path = dir.absolutePath
            val androidIndex = path.indexOf("/Android/data")
            if (androidIndex > 0) {
                val rootPath = path.substring(0, androidIndex)
                if (rootPath != primaryDir?.absolutePath) {
                    val rootFile = File(rootPath)
                    if (rootFile.exists() && rootFile.canRead() && roots.none { it.path == rootPath }) {
                        val name = if (rootFile.name.isNotBlank()) "USB Drive (${rootFile.name})" else "USB Drive"
                        roots.add(
                            StorageNodeItem(
                                name = name,
                                path = rootPath,
                                isDirectory = true,
                                itemCount = countAccessibleItems(rootFile),
                            ),
                        )
                    }
                }
            }
        }

        // 3. Fallback: check /storage directories directly
        val storageBase = File("/storage")
        if (storageBase.exists() && storageBase.canRead()) {
            storageBase.listFiles()?.forEach { file ->
                if (file.isDirectory && !file.name.startsWith(".") && file.name != "emulated" && file.name != "self") {
                    if (roots.none { it.path == file.absolutePath } && file.canRead()) {
                        roots.add(
                            StorageNodeItem(
                                name = "Storage (${file.name})",
                                path = file.absolutePath,
                                isDirectory = true,
                                itemCount = countAccessibleItems(file),
                            ),
                        )
                    }
                }
            }
        }

        roots
    }

    suspend fun getFolderContents(dirPath: String): List<StorageNodeItem> = withContext(Dispatchers.IO) {
        val target = File(dirPath)
        if (!target.exists() || !target.canRead()) return@withContext emptyList()

        val nodes = mutableListOf<StorageNodeItem>()
        val files = target.listFiles() ?: return@withContext emptyList()

        for (file in files) {
            if (file.name.startsWith(".")) continue
            if (file.isDirectory) {
                // Don't dive into Android/data restricted folders
                if (file.name.equals("Android", ignoreCase = true) && target.parent == null) {
                    // skip or allow
                }
                nodes.add(
                    StorageNodeItem(
                        name = file.name,
                        path = file.absolutePath,
                        isDirectory = true,
                        itemCount = countAccessibleItems(file),
                    ),
                )
            } else {
                val ext = file.extension.lowercase(Locale.ROOT)
                val isMedia = ext in MEDIA_EXTENSIONS
                val isPlaylist = ext in PLAYLIST_EXTENSIONS
                if (isMedia || isPlaylist) {
                    nodes.add(
                        StorageNodeItem(
                            name = file.name,
                            path = file.absolutePath,
                            isDirectory = false,
                            isMediaFile = isMedia,
                            isPlaylistFile = isPlaylist,
                            sizeBytes = file.length(),
                            uri = Uri.fromFile(file).toString(),
                        ),
                    )
                }
            }
        }

        // Sort: Directories first, then files alphabetically
        nodes.sortedWith(
            compareByDescending<StorageNodeItem> { it.isDirectory }
                .thenBy { it.name.lowercase(Locale.ROOT) },
        )
    }

    private fun countAccessibleItems(dir: File): Int {
        return runCatching {
            dir.listFiles { f ->
                !f.name.startsWith(".") && (f.isDirectory || isSupportedExtension(f.extension))
            }?.size ?: 0
        }.getOrDefault(0)
    }

    /**
     * Roots for the in-app backup file browser. Android TV has no DocumentsUI, so the restore
     * dialog walks the same storage roots as the local-media browser instead of asking the
     * system for a document picker. The app's own external folder is always readable without any
     * permission, so it is offered even when shared storage is not.
     */
    suspend fun getBackupBrowserRoots(): List<StorageNodeItem> = withContext(Dispatchers.IO) {
        val roots = getStorageRoots().toMutableList()
        val appDir = context.getExternalFilesDir(null)
        if (appDir != null && roots.none { it.path == appDir.absolutePath }) {
            roots.add(
                StorageNodeItem(
                    name = "App Storage",
                    path = appDir.absolutePath,
                    isDirectory = true,
                    itemCount = countAccessibleItems(appDir),
                ),
            )
        }
        roots
    }

    /**
     * Folder listing for the in-app backup file browser: subdirectories plus `.json` files.
     * [getFolderContents] only surfaces media/playlist files, which would hide every backup.
     */
    suspend fun getBackupFolderContents(dirPath: String): List<StorageNodeItem> = withContext(Dispatchers.IO) {
        val target = File(dirPath)
        if (!target.exists() || !target.canRead()) return@withContext emptyList()

        val nodes = mutableListOf<StorageNodeItem>()
        val files = target.listFiles() ?: return@withContext emptyList()

        for (file in files) {
            if (file.name.startsWith(".")) continue
            if (file.isDirectory) {
                nodes.add(
                    StorageNodeItem(
                        name = file.name,
                        path = file.absolutePath,
                        isDirectory = true,
                        itemCount = countAccessibleItems(file),
                    ),
                )
            } else if (file.extension.equals("json", ignoreCase = true)) {
                nodes.add(
                    StorageNodeItem(
                        name = file.name,
                        path = file.absolutePath,
                        isDirectory = false,
                        isBackupFile = true,
                        sizeBytes = file.length(),
                        uri = Uri.fromFile(file).toString(),
                    ),
                )
            }
        }

        nodes.sortedWith(
            compareByDescending<StorageNodeItem> { it.isDirectory }
                .thenBy { it.name.lowercase(Locale.ROOT) },
        )
    }

    suspend fun getBackupDestinations(): List<BackupLocation> = withContext(Dispatchers.IO) {
        val list = mutableListOf<BackupLocation>()

        // 1. Primary Downloads folder
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        if (downloads != null && (downloads.exists() || downloads.mkdirs())) {
            list.add(BackupLocation("Downloads Folder", downloads))
        }

        // 2. Primary Documents folder
        val docs = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
        if (docs != null && (docs.exists() || docs.mkdirs())) {
            list.add(BackupLocation("Documents Folder", docs))
        }

        // 3. Guaranteed-writable app-specific external files directory
        val appBackups = context.getExternalFilesDir("backups") ?: context.getExternalFilesDir(null)
        if (appBackups != null && (appBackups.exists() || appBackups.mkdirs())) {
            list.add(BackupLocation("App Storage", appBackups))
        }

        // 4. Secondary USB Volumes
        val dirs = ContextCompat.getExternalFilesDirs(context, null)
        val primaryPath = Environment.getExternalStorageDirectory()?.absolutePath
        for (dir in dirs) {
            if (dir == null) continue
            val path = dir.absolutePath
            val androidIdx = path.indexOf("/Android/data")
            if (androidIdx > 0) {
                val rootPath = path.substring(0, androidIdx)
                if (rootPath != primaryPath) {
                    val rootFile = File(rootPath)
                    if (rootFile.exists() && rootFile.canWrite() && list.none { it.directory.absolutePath == rootFile.absolutePath }) {
                        val name = if (rootFile.name.isNotBlank()) "USB Drive (${rootFile.name})" else "USB Drive"
                        list.add(BackupLocation(name, rootFile, isRemovable = true))
                    }
                }
            }
        }

        list
    }

    suspend fun scanBackupFiles(): List<BackupFileInfo> = withContext(Dispatchers.IO) {
        val results = mutableListOf<BackupFileInfo>()
        val searchLocations = mutableListOf<Pair<String, File>>()

        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)?.let {
            if (it.exists() && it.canRead()) searchLocations.add("Downloads" to it)
        }
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)?.let {
            if (it.exists() && it.canRead()) searchLocations.add("Documents" to it)
        }
        Environment.getExternalStorageDirectory()?.let {
            if (it.exists() && it.canRead() && searchLocations.none { loc -> loc.second.absolutePath == it.absolutePath }) {
                searchLocations.add("Internal Storage" to it)
            }
        }
        context.getExternalFilesDir("backups")?.let {
            if (it.exists() && it.canRead()) searchLocations.add("App Storage" to it)
        }
        context.getExternalFilesDir(null)?.let {
            if (it.exists() && it.canRead()) searchLocations.add("App Storage" to it)
        }

        // USB drives
        val dirs = ContextCompat.getExternalFilesDirs(context, null)
        val primaryPath = Environment.getExternalStorageDirectory()?.absolutePath
        for (dir in dirs) {
            if (dir == null) continue
            val path = dir.absolutePath
            val androidIdx = path.indexOf("/Android/data")
            if (androidIdx > 0) {
                val rootPath = path.substring(0, androidIdx)
                if (rootPath != primaryPath) {
                    val rootFile = File(rootPath)
                    if (rootFile.exists() && rootFile.canRead() && searchLocations.none { it.second.absolutePath == rootFile.absolutePath }) {
                        val name = if (rootFile.name.isNotBlank()) "USB (${rootFile.name})" else "USB Drive"
                        searchLocations.add(name to rootFile)
                    }
                }
            }
        }

        for ((label, dir) in searchLocations) {
            runCatching {
                dir.listFiles { f ->
                    f.isFile && f.extension.equals("json", ignoreCase = true)
                }?.forEach { file ->
                    if (results.none { it.file.absolutePath == file.absolutePath }) {
                        results.add(
                            BackupFileInfo(
                                name = file.name,
                                file = file,
                                sizeBytes = file.length(),
                                lastModified = file.lastModified(),
                                locationLabel = label,
                            ),
                        )
                    }
                }
            }
        }

        results.sortedByDescending { it.lastModified }
    }

    companion object {
        val MEDIA_EXTENSIONS = setOf(
            "mp4", "mkv", "avi", "mov", "wmv", "flv", "webm", "ts", "m2ts",
            "mp3", "m4a", "aac", "wav", "flac", "ogg", "opus",
        )

        val PLAYLIST_EXTENSIONS = setOf(
            "m3u", "m3u8",
        )

        fun isSupportedExtension(extension: String): Boolean {
            val ext = extension.lowercase(Locale.ROOT)
            return ext in MEDIA_EXTENSIONS || ext in PLAYLIST_EXTENSIONS
        }
    }
}
