package com.nova.iptv.data.backup

import com.nova.iptv.data.player.TrackLanguages

import android.content.Context
import androidx.room.withTransaction
import com.nova.iptv.core.util.cancellableRunCatching
import com.nova.iptv.data.local.NovaDatabase
import android.net.Uri
import com.nova.iptv.data.local.PasswordVault
import com.nova.iptv.data.local.PendingPlaylistRestoreFlags
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.data.local.entity.ChannelGroupPositionEntity
import com.nova.iptv.data.local.entity.ChannelOverrideEntity
import com.nova.iptv.data.local.entity.VirtualGroupEntity
import com.nova.iptv.data.local.entity.VirtualGroupChannelEntity
import com.nova.iptv.data.playlist.PlaylistRepository
import com.nova.iptv.data.playlist.PlaylistImporter
import com.nova.iptv.data.playlist.stalker.StalkerPortalClient
import com.nova.iptv.domain.model.PlaylistType
import com.nova.iptv.domain.model.isXtreamLike
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.ByteArrayOutputStream
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

@JsonClass(generateAdapter = true)
data class BackupPayload(
    val version: Int = 8,
    val settingsSchemaVersion: Int = 1,
    val playlists: List<BackupPlaylist> = emptyList(),
    val libraries: List<BackupLibrary> = emptyList(),
    val favorites: List<String> = emptyList(),
    val watchlist: List<String> = emptyList(),
    val channelOverrides: List<BackupChannelOverride> = emptyList(),
    val channelStates: List<BackupChannelState> = emptyList(),
    val channelPositions: List<BackupChannelPosition> = emptyList(),
    val virtualGroups: List<BackupVirtualGroup> = emptyList(),
    val settings: Map<String, String> = emptyMap(),
)

@JsonClass(generateAdapter = true)
data class BackupChannelState(
    val channelId: String,
    val playlistId: String,
    val hidden: Boolean = false,
    val locked: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class BackupChannelOverride(
    val channelId: String,
    val playlistId: String,
    val displayName: String = "",
    val customGroupName: String = "",
    val customNumber: Int? = null,
)

@JsonClass(generateAdapter = true)
data class BackupChannelPosition(
    val playlistId: String,
    val groupName: String,
    val channelId: String,
    val position: Int,
)

@JsonClass(generateAdapter = true)
data class BackupVirtualGroup(
    val id: String,
    val name: String,
    val sortOrder: Int = 0,
    val channels: List<BackupVirtualGroupChannel> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class BackupVirtualGroupChannel(
    val channelId: String,
    val playlistId: String,
    val position: Int,
)

@JsonClass(generateAdapter = true)
data class BackupPlaylist(
    val id: String,
    val name: String,
    val type: String,
    val url: String,
    val username: String,
    val password: String?,
    val epgUrl: String,
    val userAgent: String,
    val autoUpdate: Boolean = true,
    val updateIntervalHours: Int = 12,
    val enabled: Boolean = true,
    val sortOrder: Int = Int.MAX_VALUE,
)

@JsonClass(generateAdapter = true)
data class BackupLibrary(
    val id: String,
    val name: String,
    val playlistIds: List<String> = emptyList(),
)

@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val playlists: PlaylistRepository,
    private val settings: SettingsRepository,
    private val vault: PasswordVault,
    private val importer: PlaylistImporter,
    private val db: NovaDatabase,
    moshi: Moshi,
) {
    private val adapter = moshi.adapter(BackupPayload::class.java)

    suspend fun export(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        cancellableRunCatching {
            val payload = buildBackupPayload()
            context.contentResolver.openOutputStream(uri)?.use { os ->
                os.write(adapter.toJson(payload).toByteArray())
            } ?: error("cannot write")
        }.onFailure { Timber.e(it, "backup export") }
    }

    suspend fun export(file: java.io.File): Result<Unit> = withContext(Dispatchers.IO) {
        cancellableRunCatching {
            val payload = buildBackupPayload()
            file.parentFile?.mkdirs()
            file.outputStream().use { os ->
                os.write(adapter.toJson(payload).toByteArray())
            }
        }.onFailure { Timber.e(it, "backup export") }
    }

    suspend fun restore(uri: Uri): Result<RestoreResult> = withContext(Dispatchers.IO) {
        cancellableRunCatching {
            val json = context.contentResolver.openInputStream(uri)?.use { it.readUtf8Limited(MAX_BACKUP_BYTES) }
                ?: error("cannot read")
            applyBackupPayload(json)
        }.onFailure { Timber.e(it, "backup restore") }
    }

    suspend fun restore(file: java.io.File): Result<RestoreResult> = withContext(Dispatchers.IO) {
        cancellableRunCatching {
            val json = file.inputStream().use { it.readUtf8Limited(MAX_BACKUP_BYTES) }
            applyBackupPayload(json)
        }.onFailure { Timber.e(it, "backup restore") }
    }

    private suspend fun buildBackupPayload(): BackupPayload {
        val pls = playlists.playlists().first().map { p ->
            BackupPlaylist(
                id = p.id,
                name = p.name,
                type = p.type.name,
                url = p.url,
                username = p.username,
                // Password export is intentionally unsupported. User-selected SAF
                // destinations are not guaranteed to be private or encrypted.
                password = null,
                epgUrl = p.epgUrl,
                userAgent = p.userAgent,
                autoUpdate = p.autoUpdate,
                updateIntervalHours = p.updateIntervalHours,
                enabled = p.enabled,
                sortOrder = p.sortOrder,
            )
        }
        val favs = pls.flatMap { playlists.favoriteIdsIncludingHidden(it.id) }
        val watchlist = pls.flatMap { playlists.watchlistIds(it.id) }
        val channelOverrides = pls.flatMap { playlist ->
            playlists.snapshotChannelOverrides(playlist.id).map { override ->
                BackupChannelOverride(
                    channelId = override.channelId,
                    playlistId = override.playlistId,
                    displayName = override.displayName,
                    customGroupName = override.customGroupName,
                    customNumber = override.customNumber,
                )
            }
        }
        val channelPositions = pls.flatMap { playlist ->
            playlists.snapshotChannelPositions(playlist.id).map { pos ->
                BackupChannelPosition(
                    playlistId = pos.playlistId,
                    groupName = pos.groupName,
                    channelId = pos.channelId,
                    position = pos.position,
                )
            }
        }
        val virtualGroups = playlists.snapshotVirtualGroups().map { (group, channels) ->
            BackupVirtualGroup(
                id = group.id,
                name = group.name,
                sortOrder = group.sortOrder,
                channels = channels.map { ch ->
                    BackupVirtualGroupChannel(
                        channelId = ch.channelId,
                        playlistId = ch.playlistId,
                        position = ch.position,
                    )
                },
            )
        }
        val channelStates = pls.flatMap { playlist ->
            playlists.snapshotChannelStates(playlist.id).map { state ->
                BackupChannelState(
                    channelId = state.channelId,
                    playlistId = state.playlistId,
                    hidden = state.hidden,
                    locked = state.locked,
                )
            }
        }
        val s = settings.loadedSettings.filterNotNull().first()
        return BackupPayload(
            version = CURRENT_BACKUP_VERSION,
            settingsSchemaVersion = CURRENT_SETTINGS_SCHEMA_VERSION,
            playlists = pls,
            libraries = playlists.libraries().first().map { library ->
                BackupLibrary(library.id, library.name, library.playlistIds)
            },
            favorites = favs,
            watchlist = watchlist,
            channelOverrides = channelOverrides,
            channelStates = channelStates,
            channelPositions = channelPositions,
            virtualGroups = virtualGroups,
            settings = buildSettingsMap(s),
        )
    }

    private suspend fun applyBackupPayload(json: String): RestoreResult {
        val payload = adapter.fromJson(json) ?: error("bad backup")
        BackupVersionPolicy.requireSupported(payload.version)
        val unusedSettingsSchema = BackupSettingsPolicy.resolveSchemaVersion(payload)
        val playlistsRequiringPassword = mutableListOf<String>()
        val unsyncedPlaylistIds = linkedSetOf<String>()
        payload.playlists.forEach { bp ->
            val plType = runCatching { PlaylistType.valueOf(bp.type) }
                .getOrDefault(PlaylistType.M3U)
            if (plType == PlaylistType.STALKER) {
                val inlineMac = bp.password?.takeIf { it.isNotBlank() } ?: bp.username.takeIf { it.isNotBlank() }
                if (!inlineMac.isNullOrBlank()) {
                    vault.putMac(bp.id, StalkerPortalClient.normalizeMac(inlineMac))
                }
            } else if (!bp.password.isNullOrBlank()) {
                check(vault.putPassword(bp.id, bp.password)) {
                    "Secure credential storage is unavailable"
                }
            }
            val needsCredentials = BackupRestorePolicy.requiresCredentials(
                type = plType,
                inlinePassword = bp.password,
                vaultPassword = vault.getPassword(bp.id),
                vaultMac = vault.getMac(bp.id),
                username = bp.username,
            )
            if (needsCredentials) {
                playlistsRequiringPassword.add(bp.name.ifBlank { bp.url })
            }
            val pl = com.nova.iptv.domain.model.Playlist(
                id = bp.id,
                name = bp.name,
                type = plType,
                url = bp.url,
                username = if (plType == PlaylistType.STALKER) "" else bp.username,
                resolvedMac = if (plType == PlaylistType.STALKER) vault.getMac(bp.id) else "",
                epgUrl = bp.epgUrl,
                userAgent = bp.userAgent,
                autoUpdate = bp.autoUpdate,
                updateIntervalHours = bp.updateIntervalHours,
                enabled = bp.enabled,
                sortOrder = bp.sortOrder,
            )
            playlists.upsertPlaylist(pl)
            if (needsCredentials) {
                unsyncedPlaylistIds += pl.id
            } else {
                val refreshed = cancellableRunCatching { importer.refresh(pl).getOrThrow() }
                    .onFailure { Timber.e(it, "Failed to refresh restored playlist %s", pl.id) }
                if (refreshed.isFailure) {
                    val hasAnyRows = db.channels().idsByPlaylist(pl.id).isNotEmpty() ||
                        db.vod().byKind(pl.id, "MOVIE").isNotEmpty() ||
                        db.vod().byKind(pl.id, "SERIES").isNotEmpty()
                    if (!hasAnyRows) unsyncedPlaylistIds += pl.id
                }
            }
        }
        val nowMs = System.currentTimeMillis()
        db.withTransaction {
            payload.libraries.forEach { library ->
                playlists.saveLibrary(library.id, library.name, library.playlistIds)
            }
            val restoredPlaylistIds = payload.playlists.mapTo(linkedSetOf(), BackupPlaylist::id)
            val desiredFavorites = payload.favorites.toSet()
            val currentFavorites = restoredPlaylistIds.flatMapTo(linkedSetOf()) { playlistId ->
                playlists.favoriteIdsIncludingHidden(playlistId)
            }
            val favoriteChanges = BackupReconcilePolicy.exact(currentFavorites, desiredFavorites)
            playlists.setChannelsFavorite(favoriteChanges.disable, false)
            playlists.setChannelsFavorite(favoriteChanges.enable, true)

            val desiredWatchlist = payload.watchlist.toSet()
            val currentWatchlist = restoredPlaylistIds.flatMapTo(linkedSetOf()) { playlistId ->
                playlists.watchlistIds(playlistId)
            }
            val watchlistChanges = BackupReconcilePolicy.exact(currentWatchlist, desiredWatchlist)
            watchlistChanges.disable.forEach { playlists.setWatchlist(it, false) }
            watchlistChanges.enable.forEach { playlists.setWatchlist(it, true) }

            // ChannelOverrideEntity intentionally has no foreign key to channels so custom names,
            // custom groups, and custom numbers survive even before authenticated playlists sync.
            val overrideEntities = payload.channelOverrides.map { override ->
                ChannelOverrideEntity(
                    channelId = override.channelId,
                    playlistId = override.playlistId,
                    displayName = override.displayName,
                    customGroupName = override.customGroupName,
                    customNumber = override.customNumber,
                    updatedAtMs = nowMs,
                )
            }
            playlists.restoreChannelOverrides(overrideEntities)

            if (payload.version >= CHANNEL_STATE_BACKUP_VERSION) {
                val currentStates = restoredPlaylistIds.flatMap { playlists.snapshotChannelStates(it) }
                val desiredHidden = payload.channelStates
                    .filter(BackupChannelState::hidden)
                    .mapTo(linkedSetOf(), BackupChannelState::channelId)
                val desiredLocked = payload.channelStates
                    .filter(BackupChannelState::locked)
                    .mapTo(linkedSetOf(), BackupChannelState::channelId)
                val currentHidden = currentStates.filter { it.hidden }.mapTo(linkedSetOf()) { it.channelId }
                val currentLocked = currentStates.filter { it.locked }.mapTo(linkedSetOf()) { it.channelId }
                val hiddenChanges = BackupReconcilePolicy.exact(currentHidden, desiredHidden)
                val lockedChanges = BackupReconcilePolicy.additive(currentLocked, desiredLocked)
                if (hiddenChanges.disable.isNotEmpty()) playlists.setChannelsHidden(hiddenChanges.disable, false)
                if (hiddenChanges.enable.isNotEmpty()) playlists.setChannelsHidden(hiddenChanges.enable, true)
                if (lockedChanges.enable.isNotEmpty()) playlists.setChannelsLocked(lockedChanges.enable, true)
            }
            if (payload.version >= CHANNEL_CUSTOMIZATION_BACKUP_VERSION) {
                val positions = payload.channelPositions.map { pos ->
                    ChannelGroupPositionEntity(
                        playlistId = pos.playlistId,
                        groupName = pos.groupName,
                        channelId = pos.channelId,
                        position = pos.position,
                    )
                }
                playlists.restoreChannelPositions(positions)

                val vGroups = payload.virtualGroups.map { vg ->
                    val groupEntity = VirtualGroupEntity(
                        id = vg.id,
                        name = vg.name,
                        sortOrder = vg.sortOrder,
                    )
                    val channelEntities = vg.channels.map { ch ->
                        VirtualGroupChannelEntity(
                            groupId = vg.id,
                            channelId = ch.channelId,
                            playlistId = ch.playlistId,
                            position = ch.position,
                        )
                    }
                    groupEntity to channelEntities
                }
                playlists.restoreVirtualGroups(vGroups)
            }
            settings.update { current ->
                current.copy(
                    theme = payload.settings["theme"]?.let {
                        runCatching { com.nova.iptv.domain.model.ThemeName.valueOf(it) }.getOrNull()
                    } ?: current.theme,
                    accentArgb = payload.settings["accent"]?.toLongOrNull() ?: current.accentArgb,
                    clock24h = payload.settings["clock24h"]?.toBooleanStrictOrNull() ?: current.clock24h,
                    startupMode = payload.settings["startup"]?.let {
                        runCatching { com.nova.iptv.domain.model.StartupMode.valueOf(it) }.getOrNull()
                    } ?: current.startupMode,
                    listStyle = payload.settings["listStyle"]?.let {
                        runCatching { com.nova.iptv.domain.model.ListStyle.valueOf(it) }.getOrNull()
                    } ?: current.listStyle,
                    groupOrderJson = payload.settings["groupOrder"] ?: current.groupOrderJson,
                    preferredAudioLanguage = payload.settings["preferredAudioLanguage"]
                        ?.takeIf { it.isEmpty() || it in TrackLanguages.codes } ?: current.preferredAudioLanguage,
                    preferredSubtitleLanguage = payload.settings["preferredSubtitleLanguage"]
                        ?.takeIf { it.isEmpty() || it in TrackLanguages.codes } ?: current.preferredSubtitleLanguage,
                    remoteOkShortAction = payload.settings["remoteOkShortAction"]?.let {
                        runCatching { com.nova.iptv.domain.model.RemoteButtonAction.valueOf(it) }.getOrNull()
                    } ?: current.remoteOkShortAction,
                    remoteOkLongAction = payload.settings["remoteOkLongAction"]?.let {
                        runCatching { com.nova.iptv.domain.model.RemoteButtonAction.valueOf(it) }.getOrNull()
                    } ?: current.remoteOkLongAction,
                    remoteUpAction = payload.settings["remoteUpAction"]?.let {
                        runCatching { com.nova.iptv.domain.model.RemoteButtonAction.valueOf(it) }.getOrNull()
                    } ?: current.remoteUpAction,
                    remoteDownAction = payload.settings["remoteDownAction"]?.let {
                        runCatching { com.nova.iptv.domain.model.RemoteButtonAction.valueOf(it) }.getOrNull()
                    } ?: current.remoteDownAction,
                    remoteLeftLiveAction = payload.settings["remoteLeftLiveAction"]?.let {
                        runCatching { com.nova.iptv.domain.model.RemoteButtonAction.valueOf(it) }.getOrNull()
                    } ?: current.remoteLeftLiveAction,
                    remoteRightLiveAction = payload.settings["remoteRightLiveAction"]?.let {
                        runCatching { com.nova.iptv.domain.model.RemoteButtonAction.valueOf(it) }.getOrNull()
                    } ?: current.remoteRightLiveAction,
                    remoteLeftVodAction = payload.settings["remoteLeftVodAction"]?.let {
                        runCatching { com.nova.iptv.domain.model.RemoteButtonAction.valueOf(it) }.getOrNull()
                    } ?: current.remoteLeftVodAction,
                    remoteRightVodAction = payload.settings["remoteRightVodAction"]?.let {
                        runCatching { com.nova.iptv.domain.model.RemoteButtonAction.valueOf(it) }.getOrNull()
                    } ?: current.remoteRightVodAction,
                    remoteMenuAction = payload.settings["remoteMenuAction"]?.let {
                        runCatching { com.nova.iptv.domain.model.RemoteButtonAction.valueOf(it) }.getOrNull()
                    } ?: current.remoteMenuAction,
                    remoteRedAction = payload.settings["remoteRedAction"]?.let {
                        runCatching { com.nova.iptv.domain.model.RemoteButtonAction.valueOf(it) }.getOrNull()
                    } ?: current.remoteRedAction,
                    remoteGreenAction = payload.settings["remoteGreenAction"]?.let {
                        runCatching { com.nova.iptv.domain.model.RemoteButtonAction.valueOf(it) }.getOrNull()
                    } ?: current.remoteGreenAction,
                    remoteYellowAction = payload.settings["remoteYellowAction"]?.let {
                        runCatching { com.nova.iptv.domain.model.RemoteButtonAction.valueOf(it) }.getOrNull()
                    } ?: current.remoteYellowAction,
                    remoteBlueAction = payload.settings["remoteBlueAction"]?.let {
                        runCatching { com.nova.iptv.domain.model.RemoteButtonAction.valueOf(it) }.getOrNull()
                    } ?: current.remoteBlueAction,
                )
            }
        }
        if (unsyncedPlaylistIds.isNotEmpty()) {
            val pendingFlags = BackupRestorePolicy.buildPendingFlags(payload, unsyncedPlaylistIds)
            if (pendingFlags.isNotEmpty()) {
                settings.savePendingRestoreFlags(pendingFlags)
            }
        }
        return RestoreResult(playlistsRequiringPassword = playlistsRequiringPassword)
    }

    companion object {
        internal const val CURRENT_BACKUP_VERSION = 8
        internal const val MIN_BACKUP_VERSION = 1
        internal const val CURRENT_SETTINGS_SCHEMA_VERSION = 1
        internal const val CHANNEL_STATE_BACKUP_VERSION = 5
        internal const val CHANNEL_CUSTOMIZATION_BACKUP_VERSION = 8
        internal const val MAX_BACKUP_BYTES = 16 * 1024 * 1024

        internal fun buildSettingsMap(s: com.nova.iptv.domain.model.AppSettings): Map<String, String> = mapOf(
            "settingsSchemaVersion" to CURRENT_SETTINGS_SCHEMA_VERSION.toString(),
            "theme" to s.theme.name,
            "accent" to s.accentArgb.toString(),
            "clock24h" to s.clock24h.toString(),
            "startup" to s.startupMode.name,
            "listStyle" to s.listStyle.name,
            "groupOrder" to s.groupOrderJson,
            "remoteOkShortAction" to s.remoteOkShortAction.name,
            "remoteOkLongAction" to s.remoteOkLongAction.name,
            "remoteUpAction" to s.remoteUpAction.name,
            "remoteDownAction" to s.remoteDownAction.name,
            "remoteLeftLiveAction" to s.remoteLeftLiveAction.name,
            "remoteRightLiveAction" to s.remoteRightLiveAction.name,
            "remoteLeftVodAction" to s.remoteLeftVodAction.name,
            "remoteRightVodAction" to s.remoteRightVodAction.name,
            "remoteMenuAction" to s.remoteMenuAction.name,
            "remoteRedAction" to s.remoteRedAction.name,
            "remoteGreenAction" to s.remoteGreenAction.name,
            "remoteYellowAction" to s.remoteYellowAction.name,
            "remoteBlueAction" to s.remoteBlueAction.name,
            "preferredAudioLanguage" to s.preferredAudioLanguage,
            "preferredSubtitleLanguage" to s.preferredSubtitleLanguage,
        )
    }
}

internal object BackupSettingsPolicy {
    fun resolveSchemaVersion(payload: BackupPayload): Int =
        payload.settings["settingsSchemaVersion"]?.toIntOrNull() ?: payload.settingsSchemaVersion
}

internal object BackupVersionPolicy {
    fun requireSupported(version: Int) {
        require(version in BackupManager.MIN_BACKUP_VERSION..BackupManager.CURRENT_BACKUP_VERSION) {
            "unsupported_backup_version"
        }
    }
}

internal data class BackupSetChanges(
    val enable: Set<String>,
    val disable: Set<String>,
)

data class RestoreResult(
    val playlistsRequiringPassword: List<String> = emptyList(),
)

internal object BackupReconcilePolicy {
    fun exact(current: Set<String>, desired: Set<String>): BackupSetChanges = BackupSetChanges(
        enable = desired - current,
        disable = current - desired,
    )

    fun additive(current: Set<String>, desired: Set<String>): BackupSetChanges = BackupSetChanges(
        enable = desired - current,
        disable = emptySet(),
    )
}

internal object BackupRestorePolicy {
    fun requiresCredentials(
        type: PlaylistType,
        inlinePassword: String?,
        vaultPassword: String,
        vaultMac: String,
        username: String,
    ): Boolean = when {
        type.isXtreamLike -> inlinePassword.isNullOrBlank() && vaultPassword.isBlank()
        type == PlaylistType.STALKER -> vaultMac.isBlank() && username.isBlank() && inlinePassword.isNullOrBlank()
        else -> false
    }

    fun buildPendingFlags(
        payload: BackupPayload,
        unsyncedPlaylistIds: Set<String>,
    ): Map<String, PendingPlaylistRestoreFlags> {
        if (unsyncedPlaylistIds.isEmpty()) return emptyMap()
        // Sort longest prefix first so nested playlist IDs cannot shadow each other.
        val sortedIds = unsyncedPlaylistIds.filter { it.isNotBlank() }.sortedByDescending { it.length }
        if (sortedIds.isEmpty()) return emptyMap()

        fun ownerOf(itemId: String): String? = sortedIds.firstOrNull { itemId.startsWith("$it:") }

        val favorites = mutableMapOf<String, LinkedHashSet<String>>()
        val watchlist = mutableMapOf<String, LinkedHashSet<String>>()
        val hidden = mutableMapOf<String, LinkedHashSet<String>>()
        val locked = mutableMapOf<String, LinkedHashSet<String>>()

        payload.favorites.forEach { chId ->
            val owner = ownerOf(chId) ?: return@forEach
            favorites.getOrPut(owner) { linkedSetOf() } += chId
        }
        payload.watchlist.forEach { vodId ->
            val owner = ownerOf(vodId) ?: return@forEach
            watchlist.getOrPut(owner) { linkedSetOf() } += vodId
        }
        if (payload.version >= BackupManager.CHANNEL_STATE_BACKUP_VERSION) {
            payload.channelStates.forEach { state ->
                val owner = state.playlistId.takeIf { it in unsyncedPlaylistIds } ?: ownerOf(state.channelId) ?: return@forEach
                if (state.hidden) hidden.getOrPut(owner) { linkedSetOf() } += state.channelId
                if (state.locked) locked.getOrPut(owner) { linkedSetOf() } += state.channelId
            }
        }

        return unsyncedPlaylistIds.associateWith { pid ->
            PendingPlaylistRestoreFlags(
                favoriteChannelIds = favorites[pid].orEmpty(),
                hiddenChannelIds = hidden[pid].orEmpty(),
                lockedChannelIds = locked[pid].orEmpty(),
                watchlistVodIds = watchlist[pid].orEmpty(),
            )
        }.filterValues { !it.isEmpty }
    }
}

internal fun InputStream.readUtf8Limited(maxBytes: Int): String {
    require(maxBytes > 0)
    val output = ByteArrayOutputStream(minOf(maxBytes, 64 * 1024))
    val buffer = ByteArray(16 * 1024)
    var total = 0
    while (true) {
        val count = read(buffer)
        if (count < 0) break
        total += count
        require(total <= maxBytes) { "backup_too_large" }
        output.write(buffer, 0, count)
    }
    return output.toString(Charsets.UTF_8.name())
}
