package com.nova.iptv.ui.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.SettingsRemote
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.FiberManualRecord
import androidx.compose.material.icons.outlined.Tune
import com.nova.iptv.data.player.ExternalPlayerPolicy
import com.nova.iptv.domain.contract.EpgCatalog
import com.nova.iptv.domain.contract.PlaylistCatalog
import com.nova.iptv.domain.contract.SecureStorageException
import com.nova.iptv.domain.contract.SettingsAccess

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.paging.cachedIn
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.work.WorkInfo
import androidx.tv.material3.Text
import com.nova.iptv.BuildConfig
import com.nova.iptv.R
import com.nova.iptv.core.perf.LowRam
import com.nova.iptv.core.perf.PlayerBudget
import com.nova.iptv.core.util.GroupOrder
import com.nova.iptv.core.util.DocumentPickerAvailability
import com.nova.iptv.core.util.UserErrorPolicy
import com.nova.iptv.data.recordings.RecordingRepository
import coil.ImageLoader
import coil.annotation.ExperimentalCoilApi
import com.nova.iptv.core.util.formatBytes
import com.nova.iptv.core.util.cancellableRunCatching
import com.nova.iptv.core.util.newId
import com.nova.iptv.data.backup.BackupManager
import com.nova.iptv.data.local.media.LocalMediaRepository
import java.io.File
import com.nova.iptv.data.billing.PremiumActionGate
import com.nova.iptv.data.epg.EpgRefreshWorker
import com.nova.iptv.data.local.PasswordVault
import com.nova.iptv.data.local.StorageDiagnostics
import com.nova.iptv.data.local.DatabaseMaintenance
import com.nova.iptv.core.perf.ProviderConnectionCoordinator
import com.nova.iptv.data.local.ParentalSettingsPolicy
import com.nova.iptv.data.local.SettingsTransformBuffer
import com.nova.iptv.data.playlist.PlaylistImporter
import com.nova.iptv.data.playlist.PlaylistRepository
import com.nova.iptv.data.playlist.XtreamUrls
import com.nova.iptv.data.remote.ArtworkEnrichment
import com.nova.iptv.data.remote.ArtworkEnrichStatus
import com.nova.iptv.data.remote.ProviderAccountRepository
import com.nova.iptv.domain.model.AccentSwatches
import com.nova.iptv.domain.model.AnimSpeed
import com.nova.iptv.domain.model.AppSettings
import com.nova.iptv.domain.model.ChannelEditorFilter
import com.nova.iptv.domain.model.ChannelGroupEditorItem
import com.nova.iptv.domain.model.PosterSize
import com.nova.iptv.domain.model.RecordingStatus
import com.nova.iptv.domain.model.AspectMode
import com.nova.iptv.domain.model.BufferSize
import com.nova.iptv.domain.model.DiagnosticsSnapshot
import com.nova.iptv.domain.model.StorageReport
import com.nova.iptv.domain.model.EpgSource
import kotlinx.coroutines.flow.first
import com.nova.iptv.domain.model.EpgRowHeight
import com.nova.iptv.domain.model.ListStyle
import com.nova.iptv.domain.model.ImportProgress
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.PlaylistLibrary
import com.nova.iptv.domain.model.ProviderAccountStatus
import com.nova.iptv.domain.model.ProviderConnectionLimits
import com.nova.iptv.domain.model.RemoteButtonAction
import com.nova.iptv.domain.model.StartupMode
import com.nova.iptv.domain.model.ThemeName
import com.nova.iptv.domain.monetization.PremiumFeature
import com.nova.iptv.nav.TvLazyColumn
import com.nova.iptv.nav.dpadClickable
import com.nova.iptv.nav.focusHighlight
import com.nova.iptv.nav.glowBorderOnFocus
import com.nova.iptv.ui.components.ConfirmDialog
import com.nova.iptv.ui.components.FocusButton
import com.nova.iptv.ui.components.ProgressBar
import com.nova.iptv.ui.components.GlassPanel
import com.nova.iptv.ui.components.NovaTopBar
import com.nova.iptv.ui.components.PinDialog
import com.nova.iptv.ui.theme.inkOn
import com.nova.iptv.ui.theme.LocalNovaPalette
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.Channel
import javax.inject.Inject

enum class SettingsSection { PLAYLISTS, APPEARANCE, GUIDE, PLAYER, SUBTITLES, REMOTE, PARENTAL, RECORDINGS, GENERAL }

data class EpgRefreshUi(val message: String = "", val active: Boolean = false)

data class ProviderStatusUi(
    val playlist: Playlist? = null,
    val loading: Boolean = false,
    val status: ProviderAccountStatus? = null,
    val error: String = "",
)

/**
 * What the Recordings settings rows show: how much is stored, and what is running or waiting right now.
 * The phone has no Recordings screen, so these three numbers plus the policy rows are the only place a
 * viewer can see what recording is doing with their storage.
 */
data class RecordingSummary(
    val count: Int = 0,
    val bytes: Long = 0L,
    val active: Int = 0,
    val scheduled: Int = 0,
    /** Space left on the recording volume, or null when it cannot be read. */
    val freeBytes: Long? = null,
)

/**
 * Isolates settings mutations, source saves, and secure-storage error handling from
 * Android framework dependencies so the logic can be verified in pure JVM unit tests.
 */
internal class SettingsScreenStateHolder(
    private val settings: SettingsAccess,
    private val playlists: PlaylistCatalog,
    private val onSecureStorageError: () -> Unit,
) {
    suspend fun resetAllSettings() {
        flushSettings { current -> com.nova.iptv.data.local.SettingsResetPolicy.reset(current) }
    }

    suspend fun flushSettings(transform: ((AppSettings) -> AppSettings)?) {
        if (transform == null) return
        try {
            settings.update(transform)
        } catch (e: SecureStorageException) {
            timber.log.Timber.e(e, "Secure storage failure during settings flush")
            onSecureStorageError()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            timber.log.Timber.e(e, "Settings flush failed")
        }
    }

    suspend fun savePlaylistSource(
        original: Playlist,
        desired: Playlist,
        endpointChanged: Boolean,
        onReconcile: suspend (Playlist) -> Unit = {},
        onImport: suspend () -> Result<Playlist> = { Result.success(desired) },
    ) {
        try {
            if (!endpointChanged) {
                playlists.upsertPlaylist(desired)
                onReconcile(desired)
                return
            }
            val imported = onImport()
            imported.onSuccess { refreshed ->
                val persisted = playlists.getPlaylist(original.id) ?: refreshed
                val toSave = persisted.copy(
                    name = desired.name,
                    userAgent = desired.userAgent.ifBlank { persisted.userAgent },
                    epgUrl = desired.epgUrl.ifBlank { persisted.epgUrl },
                    autoUpdate = desired.autoUpdate,
                    updateIntervalHours = desired.updateIntervalHours,
                    enabled = desired.enabled,
                    sortOrder = original.sortOrder,
                )
                playlists.upsertPlaylist(toSave)
                onReconcile(desired)
            }
        } catch (e: SecureStorageException) {
            timber.log.Timber.e(e, "Secure storage failure saving playlist source")
            onSecureStorageError()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            timber.log.Timber.e(e, "Failed to save playlist source")
        }
    }

    suspend fun setPin(pin: String) {
        try {
            settings.setPin(pin)
        } catch (e: SecureStorageException) {
            timber.log.Timber.e(e, "Secure storage failure during setPin")
            onSecureStorageError()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            timber.log.Timber.e(e, "setPin failed")
        }
    }
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    val settings: SettingsAccess,
    val playlists: PlaylistRepository,
    private val importer: PlaylistImporter,
    private val epg: EpgCatalog,
    private val backup: BackupManager,
    private val premiumActionGate: PremiumActionGate,
    private val budget: PlayerBudget,
    private val imageLoader: ImageLoader,
    private val artworkEnrichment: ArtworkEnrichment,
    private val vault: PasswordVault,
    private val providerAccounts: ProviderAccountRepository,
    val localMedia: LocalMediaRepository,
    private val coordinator: ProviderConnectionCoordinator,
    private val recordings: RecordingRepository,
    private val storageDiagnostics: StorageDiagnostics,
    private val databaseMaintenance: DatabaseMaintenance,
) : ViewModel() {
    val recordingSummary: StateFlow<RecordingSummary> = recordings.observe()
        .map { rows ->
            RecordingSummary(
                count = rows.size,
                bytes = rows.sumOf { it.bytes },
                active = rows.count { it.status == RecordingStatus.RECORDING },
                scheduled = rows.count { it.status == RecordingStatus.SCHEDULED },
                // StatFs touches the disk; keep it off the main thread.
                freeBytes = withContext(Dispatchers.IO) { recordings.availableRecordingBytes() },
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(4_000), RecordingSummary())

    /** Wipes every recording and its file; running captures are stopped. */
    fun deleteAllRecordings() {
        viewModelScope.launch { recordings.deleteAll() }
    }

    val enrich: StateFlow<ArtworkEnrichStatus> = artworkEnrichment.status
    val playlistSync = importer.syncProgress
    val providerConnectionLimits = settings.providerConnectionLimits
    val activeLeases = coordinator.activeLeases
    private val _providerStatus = MutableStateFlow(ProviderStatusUi())
    val providerStatus: StateFlow<ProviderStatusUi> = _providerStatus

    /** Dismisses the last resync outcome (the Home sync banner uses this). */
    fun dismissSyncResult() = importer.clearSyncProgress()

    fun fillMissingArtwork() {
        if (artworkEnrichment.isRunning) return
        viewModelScope.launch { artworkEnrichment.fillAll() }
    }

    private val updateFlushSignal = Channel<Unit>(Channel.CONFLATED)
    private val transformBuffer = SettingsTransformBuffer()
    /** In-flight source *edits*, so two saves cannot race on the same playlist. */
    private val saveJobs = mutableMapOf<String, Job>()
    val vaultFallback: Boolean get() = vault.usingFallback
    val playlistsFlow = playlists.playlists().stateIn(viewModelScope, SharingStarted.WhileSubscribed(4_000), emptyList())
    val librariesFlow = playlists.libraries().stateIn(viewModelScope, SharingStarted.WhileSubscribed(4_000), emptyList())
    private val _channelEditorPlaylistId = MutableStateFlow("")
    val channelEditorPlaylistId: StateFlow<String> = _channelEditorPlaylistId
    private val _channelEditorQuery = MutableStateFlow("")
    val channelEditorQuery: StateFlow<String> = _channelEditorQuery
    private val _channelEditorFilter = MutableStateFlow(ChannelEditorFilter.ALL)
    val channelEditorFilter: StateFlow<ChannelEditorFilter> = _channelEditorFilter
    private val _groupManagerPlaylistId = MutableStateFlow("")
    val groupManagerPlaylistId: StateFlow<String> = _groupManagerPlaylistId
    val channelEditorChannels = combine(
        _channelEditorPlaylistId,
        _channelEditorQuery,
        _channelEditorFilter,
    ) { playlistId, query, filter -> Triple(playlistId, query, filter) }
        .flatMapLatest { (playlistId, query, filter) ->
        if (playlistId.isBlank()) flowOf(androidx.paging.PagingData.empty())
        else playlists.editableChannels(playlistId, query, filter)
    }.cachedIn(viewModelScope)
    suspend fun getMatchingChannelIds(): Set<String> {
        val playlistId = _channelEditorPlaylistId.value
        if (playlistId.isBlank()) return emptySet()
        return playlists.editableChannelIds(playlistId, _channelEditorQuery.value, _channelEditorFilter.value)
    }
    val groupManagerGroups = combine(
        _groupManagerPlaylistId,
        settings.settings,
    ) { playlistId, current -> playlistId to current }
        .flatMapLatest { (playlistId, current) ->
            if (playlistId.isBlank()) {
                flowOf(emptyList())
            } else {
                playlists.channelGroups(playlistId).map { groups ->
                    val pinnedIds = GroupOrder.pinnedNames(
                        current.groupOrderJson,
                        GroupOrder.KIND_LIVE,
                        playlistId,
                    ).toSet()
                    val items = groups.map { group ->
                        val id = "g:${group.name}"
                        ChannelGroupEditorItem(group.name, group.count, id in pinnedIds)
                    }
                    GroupOrder.apply(
                        items,
                        GroupOrder.names(current.groupOrderJson, GroupOrder.KIND_LIVE, playlistId),
                        pinnedIds,
                    ) { "g:${it.name}" }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(4_000), emptyList())
    val activePlaylistId = combine(settings.settings, playlists.browsingScopes()) { current, scopes ->
        scopes.firstOrNull { it.id == current.lastPlaylistId }?.id ?: scopes.firstOrNull()?.id.orEmpty()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(4_000), "")
    val epgSources = activePlaylistId.flatMapLatest { playlistId ->
        if (playlistId.isBlank()) flowOf(emptyList()) else epg.sources(playlistId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(4_000), emptyList())
    val epgSourceMessage = MutableStateFlow("")
    val groups = activePlaylistId.flatMapLatest { playlistId ->
        if (playlistId.isBlank()) {
            flowOf(emptyList())
        } else {
            combine(
                playlists.groups(playlistId),
                playlists.vodGroups(playlistId, "MOVIE"),
                playlists.vodGroups(playlistId, "SERIES"),
            ) { live, movies, series ->
                (live + movies.map { it.name } + series.map { it.name })
                    .map(String::trim)
                    .filter(String::isNotBlank)
                    .distinct()
            }
                .flowOn(Dispatchers.Default)
                .distinctUntilChanged()
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(4_000), emptyList())
    val epgRefresh = EpgRefreshWorker.observeNow(appContext).map { work ->
        when (work?.state) {
            WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> EpgRefreshUi(appContext.getString(R.string.epg_refresh_queued_progress), true)
            WorkInfo.State.RUNNING -> EpgRefreshUi(
                work.progress.getString(EpgRefreshWorker.KEY_MESSAGE) ?: appContext.getString(R.string.epg_refresh_downloading),
                true,
            )
            WorkInfo.State.SUCCEEDED -> {
                val count = work.outputData.getInt(EpgRefreshWorker.KEY_IMPORTED, 0)
                val message = work.outputData.getString(EpgRefreshWorker.KEY_MESSAGE)
                    ?: appContext.getString(R.string.epg_refresh_complete)
                EpgRefreshUi(if (count > 0) appContext.getString(R.string.epg_refresh_program_count, message, count) else message)
            }
            WorkInfo.State.FAILED -> EpgRefreshUi(appContext.getString(R.string.epg_refresh_failed))
            WorkInfo.State.CANCELLED -> EpgRefreshUi(appContext.getString(R.string.epg_refresh_cancelled))
            null -> EpgRefreshUi()
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(4_000), EpgRefreshUi())

    private fun showSecureStorageError() {
        viewModelScope.launch(Dispatchers.Main) {
            android.widget.Toast.makeText(
                appContext,
                appContext.getString(R.string.secure_storage_unavailable),
                android.widget.Toast.LENGTH_LONG,
            ).show()
        }
    }

    internal val stateHolder = SettingsScreenStateHolder(
        settings = settings,
        playlists = playlists,
        onSecureStorageError = { showSecureStorageError() },
    )

    init {
        viewModelScope.launch {
            for (signal in updateFlushSignal) {
                val transform = transformBuffer.drain() ?: continue
                stateHolder.flushSettings(transform)
            }
        }
    }

    fun update(t: (AppSettings) -> AppSettings) {
        // Settings changes can arrive faster than DataStore fsync on TV flash.
        // Compose pending transforms rather than snapshotting settings.value so
        // concurrent writes (e.g. setPin) are never overwritten with stale state.
        transformBuffer.enqueue(t)
        updateFlushSignal.trySend(Unit)
    }

    fun resetAllSettings() {
        transformBuffer.clear()
        viewModelScope.launch {
            stateHolder.resetAllSettings()
        }
    }

    /**
     * Manual resync ("Update now").
     *
     * Runs on [PlaylistImporter]'s application-scoped job instead of `viewModelScope`: a resync of a
     * large Xtream source can take minutes, and it used to be cancelled the moment the user left
     * Settings — the catalogue stayed stale and nothing reported why. Progress still arrives through
     * [playlistSync], the per-source spinner through [refreshingIds], and a failure stays visible as
     * an `ImportProgress.Stage.ERROR` message until the next refresh.
     */
    fun refresh(pl: Playlist) {
        importer.startRefresh(pl)
    }

    /** Playlist ids currently resyncing, for the per-source spinner in the sources pane. */
    val refreshingIds: StateFlow<Set<String>> = importer.refreshingIds

    /** Stops a resync that is wedged (a portal that never answers) or no longer wanted. */
    fun cancelRefresh(id: String) = importer.cancelRefresh(id)

    /** Source the current/most recent resync belongs to, so progress and errors can name it. */
    val refreshLabel: StateFlow<String> = importer.lastRefreshLabel

    val deletingIds = MutableStateFlow<Set<String>>(emptySet())
    private val deletionStateLock = Any()

    fun delete(id: String) {
        synchronized(deletionStateLock) {
            if (id in deletingIds.value) return
            deletingIds.value = deletingIds.value + id
        }
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                importer.cancelRefreshAndJoin(id)
                playlists.deletePlaylist(id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                timber.log.Timber.e(error, "Failed to delete playlist %s", id)
                val message = UserErrorPolicy.safeMessage(error, "Failed to delete playlist")
                android.widget.Toast.makeText(appContext, message, android.widget.Toast.LENGTH_LONG).show()
            } finally {
                importer.clearDeleting(id)
                synchronized(deletionStateLock) {
                    deletingIds.value = deletingIds.value - id
                }
            }
        }
    }

    fun savePlaylistSource(original: Playlist, draft: PlaylistSourceDraft) {
        if (saveJobs[original.id]?.isActive == true || importer.isRefreshing(original.id)) return
        lateinit var saveJob: Job
        saveJob = viewModelScope.launch(start = CoroutineStart.LAZY) {
            val desired = original.copy(
                name = draft.name.trim().ifBlank { original.name },
                url = draft.url.trim(),
                username = draft.username.trim(),
                epgUrl = draft.epgUrl.trim(),
                userAgent = draft.userAgent.trim().ifBlank { Playlist.DEFAULT_UA },
                autoUpdate = draft.autoUpdate,
                updateIntervalHours = draft.updateIntervalHours.coerceIn(1, 168),
                enabled = draft.enabled,
            )
            val endpointChanged = when (original.type) {
                com.nova.iptv.domain.model.PlaylistType.M3U -> desired.url != original.url
                com.nova.iptv.domain.model.PlaylistType.XTREAM,
                com.nova.iptv.domain.model.PlaylistType.ONE_STREAM ->
                    desired.url.trimEnd('/') != original.url.trimEnd('/') ||
                        desired.username != original.username || draft.password.isNotBlank()
                com.nova.iptv.domain.model.PlaylistType.STALKER ->
                    desired.url.trimEnd('/') != original.url.trimEnd('/') ||
                        desired.username != original.resolvedMac.ifBlank { original.username }
                com.nova.iptv.domain.model.PlaylistType.FILE -> false
            }
            try {
                stateHolder.savePlaylistSource(
                    original = original,
                    desired = desired,
                    endpointChanged = endpointChanged,
                    onReconcile = { reconcileActiveSource(it) },
                    onImport = {
                        when (original.type) {
                            com.nova.iptv.domain.model.PlaylistType.M3U -> importer.importRemoteM3u(
                                name = desired.name,
                                url = desired.url,
                                epgUrl = desired.epgUrl,
                                userAgent = desired.userAgent,
                                existingId = original.id,
                                onProgress = {},
                            )
                            com.nova.iptv.domain.model.PlaylistType.XTREAM -> importer.importXtream(
                                name = desired.name,
                                portal = desired.url,
                                username = desired.username,
                                password = draft.password.ifBlank { playlists.resolvedPassword(original) },
                                existingId = original.id,
                                onProgress = {},
                            )
                            com.nova.iptv.domain.model.PlaylistType.ONE_STREAM -> importer.import1Stream(
                                name = desired.name,
                                portal = desired.url,
                                username = desired.username,
                                password = draft.password.ifBlank { playlists.resolvedPassword(original) },
                                existingId = original.id,
                                onProgress = {},
                            )
                            com.nova.iptv.domain.model.PlaylistType.STALKER -> importer.importStalker(
                                name = desired.name,
                                portal = desired.url,
                                macAddress = desired.username,
                                existingId = original.id,
                                onProgress = {},
                            )
                            com.nova.iptv.domain.model.PlaylistType.FILE -> error("Local source endpoint cannot be edited")
                        }
                    },
                )
            } finally {
                if (saveJobs[original.id] === saveJob) saveJobs.remove(original.id)
            }
        }
        saveJobs[original.id] = saveJob
        saveJob.start()
    }

    private suspend fun reconcileActiveSource(source: Playlist) {
        if (source.enabled || settings.settings.value.lastPlaylistId != source.id) return
        val replacement = playlists.enabledPlaylists().first().firstOrNull()?.id.orEmpty()
        settings.update { current ->
            if (current.lastPlaylistId != source.id) current else current.copy(
                lastPlaylistId = replacement,
                lastChannelId = "",
                lastGroup = "all",
            )
        }
    }

    fun movePlaylist(id: String, direction: Int) = viewModelScope.launch {
        playlists.movePlaylist(id, direction)
    }

    fun saveLibrary(library: PlaylistLibrary?, name: String, playlistIds: List<String>) = viewModelScope.launch {
        playlists.saveLibrary(library?.id, name, playlistIds)
    }

    fun deleteLibrary(id: String) = viewModelScope.launch {
        playlists.deleteLibrary(id)
    }

    fun selectPlaylist(id: String) = viewModelScope.launch {
        if (playlists.browsingScopes().first().none { it.id == id }) return@launch
        settings.update { current ->
            current.copy(
                firstRunDone = true,
                lastPlaylistId = id,
                lastChannelId = "",
                lastGroup = "all",
            )
        }
    }

    fun unhideAllChannels(playlistId: String) = viewModelScope.launch {
        playlists.unhideAllChannels(playlistId)
    }

    fun showChannelEditor(playlist: Playlist) {
        if (!premiumActionGate.allow(PremiumFeature.CHANNEL_EDITOR)) return
        _channelEditorQuery.value = ""
        _channelEditorFilter.value = ChannelEditorFilter.ALL
        _channelEditorPlaylistId.value = playlist.id
    }

    fun dismissChannelEditor() {
        _groupManagerPlaylistId.value = ""
        _channelEditorPlaylistId.value = ""
        _channelEditorQuery.value = ""
        _channelEditorFilter.value = ChannelEditorFilter.ALL
    }

    fun setChannelEditorQuery(query: String) {
        _channelEditorQuery.value = query.take(80)
    }

    fun setChannelEditorFilter(filter: ChannelEditorFilter) {
        _channelEditorFilter.value = filter
    }

    fun renameChannel(channelId: String, displayName: String) = viewModelScope.launch {
        playlists.renameChannel(channelId, displayName)
    }

    fun setChannelNumber(channelId: String, number: Int?) = viewModelScope.launch {
        playlists.setChannelNumber(channelId, number)
    }

    fun moveChannelPosition(playlistId: String, groupName: String, channelId: String, newPosition: Int) = viewModelScope.launch {
        playlists.moveChannelPosition(playlistId, groupName, channelId, newPosition)
    }

    fun moveChannelToGroup(channelId: String, groupName: String) = viewModelScope.launch {
        playlists.moveChannelToGroup(channelId, groupName)
    }

    fun clearChannelOverrides(channelId: String) = viewModelScope.launch {
        playlists.clearChannelOverrides(channelId)
    }

    fun setChannelHidden(channelId: String, hidden: Boolean) = viewModelScope.launch {
        if (hidden) playlists.hideChannel(channelId) else playlists.unhideChannel(channelId)
    }

    fun setChannelsFavorite(channelIds: Set<String>, favorite: Boolean) = viewModelScope.launch {
        playlists.setChannelsFavorite(channelIds, favorite)
    }

    fun setChannelsHidden(channelIds: Set<String>, hidden: Boolean) = viewModelScope.launch {
        playlists.setChannelsHidden(channelIds, hidden)
    }

    fun setChannelsLocked(channelIds: Set<String>, locked: Boolean) = viewModelScope.launch {
        playlists.setChannelsLocked(channelIds, locked)
    }

    fun moveChannelsToGroup(channelIds: Set<String>, groupName: String) = viewModelScope.launch {
        playlists.moveChannelsToGroup(channelIds, groupName)
    }

    fun showGroupManager(playlist: Playlist) {
        if (!premiumActionGate.allow(PremiumFeature.GROUP_EDITOR)) return
        _groupManagerPlaylistId.value = playlist.id
    }

    fun dismissGroupManager() {
        _groupManagerPlaylistId.value = ""
    }

    fun setChannelGroupPinned(playlistId: String, groupName: String, pinned: Boolean) {
        val id = "g:$groupName"
        update { current ->
            val ids = GroupOrder.pinnedNames(
                current.groupOrderJson,
                GroupOrder.KIND_LIVE,
                playlistId,
            ).toMutableList()
            if (pinned) {
                if (id !in ids) ids += id
            } else {
                ids.removeAll { it == id }
            }
            current.copy(
                groupOrderJson = GroupOrder.putPinned(
                    current.groupOrderJson,
                    GroupOrder.KIND_LIVE,
                    playlistId,
                    ids,
                ),
            )
        }
    }

    fun saveChannelGroupOrder(playlistId: String, names: List<String>) {
        update { current ->
            current.copy(
                groupOrderJson = GroupOrder.put(
                    current.groupOrderJson,
                    GroupOrder.KIND_LIVE,
                    playlistId,
                    names.map { "g:$it" },
                ),
            )
        }
    }

    fun renameChannelGroup(playlistId: String, fromName: String, requestedName: String) {
        val target = requestedName.trim().take(120)
        if (playlistId.isBlank() || fromName.isBlank() || target.isBlank() || fromName == target) return
        viewModelScope.launch {
            playlists.renameChannelGroup(playlistId, fromName, target)
            val fromId = "g:$fromName"
            val targetId = "g:$target"
            update { current ->
                current.copy(
                    groupOrderJson = GroupOrder.rename(
                        current.groupOrderJson,
                        GroupOrder.KIND_LIVE,
                        playlistId,
                        fromId,
                        targetId,
                    ),
                    lastGroup = if (current.lastPlaylistId == playlistId && current.lastGroup == fromId) {
                        targetId
                    } else {
                        current.lastGroup
                    },
                    lockedGroups = if (fromName in current.lockedGroups) {
                        current.lockedGroups - fromName + target
                    } else {
                        current.lockedGroups
                    },
                )
            }
        }
    }

    fun checkProviderStatus(playlist: Playlist) {
        _providerStatus.value = ProviderStatusUi(playlist = playlist, loading = true)
        viewModelScope.launch {
            val password = playlists.resolvedPassword(playlist)
            providerAccounts.check(playlist, password).fold(
                onSuccess = { status ->
                    _providerStatus.value = ProviderStatusUi(playlist = playlist, status = status)
                },
                onFailure = { error ->
                    _providerStatus.value = ProviderStatusUi(
                        playlist = playlist,
                        error = UserErrorPolicy.safeMessage(
                            error,
                            appContext.getString(R.string.provider_contact_failed),
                        ),
                    )
                },
            )
        }
    }

    fun dismissProviderStatus() {
        _providerStatus.value = ProviderStatusUi()
    }

    fun setProviderConnectionLimit(playlistId: String, limit: Int?) = viewModelScope.launch {
        providerAccounts.setManualLimit(playlistId, limit)
    }

    fun setPin(pin: String) = viewModelScope.launch {
        stateHolder.setPin(pin)
    }

    fun allowBackupExport(): Boolean = premiumActionGate.allow(PremiumFeature.BACKUP_EXPORT)

    // Export is entry-gated. Import remains free so users can always recover their own data.
    fun export(uri: Uri) = viewModelScope.launch {
        backup.export(uri).fold(
            onSuccess = { showBackupMessage(R.string.backup_export_success) },
            onFailure = { showBackupMessage(R.string.backup_export_failed) },
        )
    }

    fun export(file: File) = viewModelScope.launch {
        backup.export(file).fold(
            onSuccess = {
                val msg = appContext.getString(R.string.backup_export_saved_to, file.absolutePath)
                android.widget.Toast.makeText(appContext, msg, android.widget.Toast.LENGTH_LONG).show()
            },
            onFailure = { showBackupMessage(R.string.backup_export_failed) },
        )
    }

    fun restore(uri: Uri) = viewModelScope.launch {
        backup.restore(uri).fold(
            onSuccess = { result ->
                if (result.playlistsRequiringPassword.isNotEmpty()) {
                    val names = result.playlistsRequiringPassword.joinToString(", ")
                    val msg = appContext.getString(R.string.backup_restore_password_required, names)
                    android.widget.Toast.makeText(appContext, msg, android.widget.Toast.LENGTH_LONG).show()
                } else {
                    showBackupMessage(R.string.backup_restore_success)
                }
            },
            onFailure = { error ->
                showBackupMessage(
                    when (error.message) {
                        "backup_too_large" -> R.string.backup_restore_too_large
                        "unsupported_backup_version" -> R.string.backup_restore_unsupported
                        else -> R.string.backup_restore_failed
                    },
                )
            },
        )
    }

    fun restore(file: File) = viewModelScope.launch {
        backup.restore(file).fold(
            onSuccess = { result ->
                if (result.playlistsRequiringPassword.isNotEmpty()) {
                    val names = result.playlistsRequiringPassword.joinToString(", ")
                    val msg = appContext.getString(R.string.backup_restore_password_required, names)
                    android.widget.Toast.makeText(appContext, msg, android.widget.Toast.LENGTH_LONG).show()
                } else {
                    showBackupMessage(R.string.backup_restore_success)
                }
            },
            onFailure = { error ->
                showBackupMessage(
                    when (error.message) {
                        "backup_too_large" -> R.string.backup_restore_too_large
                        "unsupported_backup_version" -> R.string.backup_restore_unsupported
                        else -> R.string.backup_restore_failed
                    },
                )
            },
        )
    }

    private fun showBackupMessage(messageRes: Int) {
        android.widget.Toast.makeText(appContext, appContext.getString(messageRes), android.widget.Toast.LENGTH_LONG).show()
    }

    fun setTheme(theme: ThemeName) {
        if (theme != ThemeName.MIDNIGHT && !premiumActionGate.allow(PremiumFeature.PREMIUM_THEMES)) return
        update { current -> current.copy(theme = theme) }
    }

    fun refreshEpg(ctx: Context) = EpgRefreshWorker.enqueueNow(ctx)

    fun addEpgSource(rawUrl: String, sourceName: String = "") {
        val url = rawUrl.trim()
        val scheme = Uri.parse(url).scheme?.lowercase()
        if (scheme !in setOf("http", "https", "content")) {
            epgSourceMessage.value = appContext.getString(R.string.epg_source_invalid)
            return
        }
        viewModelScope.launch {
            val playlistId = activePlaylistId.value
            if (playlistId.isBlank()) {
                epgSourceMessage.value = appContext.getString(R.string.epg_source_select_playlist)
                return@launch
            }
            val existing = epg.sources(playlistId).first().firstOrNull { it.url == url }
            val label = sourceName.trim().ifBlank {
                XtreamUrls.safeSourceLabel(url).takeUnless { it == "Source configured" }
                    ?: appContext.getString(R.string.epg_source_default_name)
            }
            epg.upsertSource(
                EpgSource(
                    id = existing?.id ?: newId(),
                    playlistId = playlistId,
                    url = url,
                    enabled = true,
                    timeShiftHours = existing?.timeShiftHours ?: settings.settings.value.epgTimeShiftHours,
                    name = label,
                ),
            )
            epgSourceMessage.value = appContext.getString(R.string.epg_source_added, label)
            EpgRefreshWorker.enqueueNow(appContext)
        }
    }

    fun toggleEpgSource(source: EpgSource) = viewModelScope.launch {
        val enabled = !source.enabled
        epg.upsertSource(source.copy(enabled = enabled))
        val label = source.name.ifBlank { appContext.getString(R.string.epg_source_default_name) }
        epgSourceMessage.value = appContext.getString(
            if (enabled) R.string.epg_source_enabled_message else R.string.epg_source_disabled_message,
            label,
        )
        if (enabled) EpgRefreshWorker.enqueueNow(appContext)
    }

    fun deleteEpgSource(source: EpgSource) = viewModelScope.launch {
        epg.deleteSource(source.id)
        val label = source.name.ifBlank { appContext.getString(R.string.epg_source_default_name) }
        epgSourceMessage.value = appContext.getString(R.string.epg_source_removed_message, label)
    }

    @OptIn(ExperimentalCoilApi::class)
    fun clearCaches() = viewModelScope.launch {
        imageLoader.memoryCache?.clear()
        imageLoader.diskCache?.clear()
        epg.clearCache()
    }

    fun clearFavorites() = viewModelScope.launch { playlists.clearFavorites() }

    fun clearHistory() = viewModelScope.launch { playlists.clearHistory() }

    @OptIn(ExperimentalCoilApi::class)
    suspend fun diagnostics(): DiagnosticsSnapshot {
        val rt = Runtime.getRuntime()
        val allPlaylists = playlists.playlists().first()
        val channelCount = allPlaylists.sumOf { playlists.channelCount(it.id).first() }
        val movieCount = allPlaylists.sumOf { playlists.vodCount(it.id, "MOVIE").first() }
        val seriesCount = allPlaylists.sumOf { playlists.vodCount(it.id, "SERIES").first() }
        val dbFile = appContext.getDatabasePath("nova.db")
        val databaseBytes = listOf(dbFile, java.io.File(dbFile.path + "-wal"), java.io.File(dbFile.path + "-shm"))
            .sumOf { if (it.exists()) it.length() else 0L }
        val imageBytes = (imageLoader.memoryCache?.size?.toLong() ?: 0L) +
            (imageLoader.diskCache?.size ?: 0L)
        return DiagnosticsSnapshot(
            heapUsedMb = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024),
            heapMaxMb = rt.maxMemory() / (1024 * 1024),
            decoderCount = budget.activeDecoders,
            lastEpgDurationMs = epg.lastIngestDurationMs(),
            playlistSize = channelCount + movieCount + seriesCount,
            lowRam = LowRam.isLowRam,
            previewActive = budget.mode.name.contains("PREVIEW"),
            multiViewActive = if (budget.mode.name == "MULTIVIEW") budget.activeDecoders else 0,
            channelCount = channelCount,
            movieCount = movieCount,
            seriesCount = seriesCount,
            databaseMb = databaseBytes / (1024 * 1024),
            imageCacheMb = imageBytes / (1024 * 1024),
            physicalRamMb = LowRam.totalMemMb,
            heapClassMb = LowRam.heapClassMb,
            vaultFallback = vault.usingFallback,
        )
    }

    /** Separate from [diagnostics]: sizing a large database reads every page and can take seconds. */
    suspend fun storageReport(): StorageReport? =
        cancellableRunCatching { storageDiagnostics.read() }
            .onFailure { timber.log.Timber.w(it, "storage diagnostics failed") }
            .getOrNull()

    /** Merges the search indexes, which shrinks the file. Returns text for the screen. */
    suspend fun compactDatabase(): String {
        val merged = cancellableRunCatching { databaseMaintenance.compactNow() }
            .onFailure { timber.log.Timber.w(it, "database maintenance failed") }
            .getOrNull()
        val complete = merged != null && merged.size == DatabaseMaintenance.ALL_FTS.size
        return appContext.getString(if (complete) R.string.diag_compact_done else R.string.diag_compact_failed)
    }
}

@Composable
fun SettingsRoute(
    onAddPlaylist: () -> Unit,
    onDiagnostics: () -> Unit,
    onSubscription: () -> Unit,
    onBack: () -> Unit,
    vm: SettingsViewModel = hiltViewModel(),
) {
    val loadedSettings by vm.settings.loadedSettings.collectAsStateWithLifecycle()
    val settings = loadedSettings
    if (settings == null) {
        val colors = LocalNovaPalette.current
        Box(
            Modifier.fillMaxSize().background(colors.background),
            contentAlignment = Alignment.Center,
        ) {
            Text(stringResource(R.string.settings_loading), color = colors.muted, fontSize = 16.sp)
        }
        return
    }
    val lists by vm.playlistsFlow.collectAsStateWithLifecycle()
    val libraries by vm.librariesFlow.collectAsStateWithLifecycle()
    val activePlaylistId by vm.activePlaylistId.collectAsStateWithLifecycle()
    val groups by vm.groups.collectAsStateWithLifecycle()
    val epgSources by vm.epgSources.collectAsStateWithLifecycle()
    val epgSourceMessage by vm.epgSourceMessage.collectAsStateWithLifecycle()
    val epgRefresh by vm.epgRefresh.collectAsStateWithLifecycle()
    val enrich by vm.enrich.collectAsStateWithLifecycle()
    val playlistSync by vm.playlistSync.collectAsStateWithLifecycle()
    val deletingIds by vm.deletingIds.collectAsStateWithLifecycle()
    val refreshingIds by vm.refreshingIds.collectAsStateWithLifecycle()
    val refreshLabel by vm.refreshLabel.collectAsStateWithLifecycle()
    val providerConnectionLimits by vm.providerConnectionLimits.collectAsStateWithLifecycle()
    val providerStatus by vm.providerStatus.collectAsStateWithLifecycle()
    val channelEditorPlaylistId by vm.channelEditorPlaylistId.collectAsStateWithLifecycle()
    val channelEditorQuery by vm.channelEditorQuery.collectAsStateWithLifecycle()
    val channelEditorFilter by vm.channelEditorFilter.collectAsStateWithLifecycle()
    val groupManagerPlaylistId by vm.groupManagerPlaylistId.collectAsStateWithLifecycle()
    val groupManagerGroups by vm.groupManagerGroups.collectAsStateWithLifecycle()
    val channelEditorChannels = vm.channelEditorChannels.collectAsLazyPagingItems()
    val recordingSummary by vm.recordingSummary.collectAsStateWithLifecycle()
    SettingsScreen(
        settings = settings,
        playlists = lists,
        libraries = libraries,
        activePlaylistId = activePlaylistId,
        groups = groups,
        recordingSummary = recordingSummary,
        epgSources = epgSources,
        epgSourceMessage = epgSourceMessage,
        epgRefresh = epgRefresh,
        enrich = enrich,
        playlistSync = playlistSync,
        refreshingIds = refreshingIds,
        deletingIds = deletingIds,
        refreshLabel = refreshLabel,
        providerConnectionLimits = providerConnectionLimits,
        onFillArtwork = vm::fillMissingArtwork,
        onUpdate = vm::update,
        onAdd = onAddPlaylist,
        onRefresh = vm::refresh,
        onCancelRefresh = vm::cancelRefresh,
        onDelete = vm::delete,
        onSavePlaylistSource = vm::savePlaylistSource,
        onMovePlaylist = vm::movePlaylist,
        onSaveLibrary = vm::saveLibrary,
        onDeleteLibrary = vm::deleteLibrary,
        onSelectPlaylist = vm::selectPlaylist,
        onProviderStatus = vm::checkProviderStatus,
        onChannelEditor = vm::showChannelEditor,
        onThemeChange = vm::setTheme,
        onPin = vm::setPin,
        verifyPin = vm.settings::verifyPin,
        onExport = vm::export,
        onRestore = vm::restore,
        localMedia = vm.localMedia,
        onExportFile = vm::export,
        onRestoreFile = vm::restore,
        onBackupExportRequest = vm::allowBackupExport,
        onEpgNow = vm::refreshEpg,
        onAddEpgSource = vm::addEpgSource,
        onToggleEpgSource = vm::toggleEpgSource,
        onDeleteEpgSource = vm::deleteEpgSource,
        onClearCaches = vm::clearCaches,
        onClearFavorites = vm::clearFavorites,
        onClearHistory = vm::clearHistory,
        onDiagnostics = onDiagnostics,
        onSubscription = onSubscription,
        onReset = vm::resetAllSettings,
    )
    val activeLeases by vm.activeLeases.collectAsStateWithLifecycle()
    providerStatus.playlist?.let { playlist ->
        ProviderStatusDialog(
            ui = providerStatus,
            limits = providerConnectionLimits,
            activeStreams = activeLeases[playlist.id]?.size ?: 0,
            clock24h = settings.clock24h,
            onRetry = { vm.checkProviderStatus(playlist) },
            onSetManualLimit = { vm.setProviderConnectionLimit(playlist.id, it) },
            onDismiss = vm::dismissProviderStatus,
        )
    }
    lists.firstOrNull { it.id == channelEditorPlaylistId }?.let { playlist ->
        ChannelEditorDialog(
            playlist = playlist,
            channels = channelEditorChannels,
            query = channelEditorQuery,
            onQueryChange = vm::setChannelEditorQuery,
            filter = channelEditorFilter,
            onFilterChange = vm::setChannelEditorFilter,
            onRename = vm::renameChannel,
            onSetChannelNumber = vm::setChannelNumber,
            onMoveToGroup = vm::moveChannelToGroup,
            onClearOverrides = vm::clearChannelOverrides,
            onSetHidden = vm::setChannelHidden,
            getMatchingChannelIds = vm::getMatchingChannelIds,
            onBulkFavorite = vm::setChannelsFavorite,
            onBulkHidden = vm::setChannelsHidden,
            onBulkLocked = vm::setChannelsLocked,
            onBulkMoveToGroup = vm::moveChannelsToGroup,
            onManageGroups = { vm.showGroupManager(playlist) },
            onUnhideAll = { vm.unhideAllChannels(playlist.id) },
            onDismiss = vm::dismissChannelEditor,
        )
    }
    lists.firstOrNull { it.id == groupManagerPlaylistId }?.let { playlist ->
        ChannelGroupManagerDialog(
            playlist = playlist,
            groups = groupManagerGroups,
            onRename = vm::renameChannelGroup,
            onSetPinned = vm::setChannelGroupPinned,
            onReorder = vm::saveChannelGroupOrder,
            onDismiss = vm::dismissGroupManager,
        )
    }
}

@Composable
private fun sectionLabel(sec: SettingsSection): String = when (sec) {
    SettingsSection.PLAYLISTS -> stringResource(R.string.sec_playlists)
    SettingsSection.APPEARANCE -> stringResource(R.string.sec_appearance)
    SettingsSection.GUIDE -> stringResource(R.string.sec_tv_guide)
    SettingsSection.PLAYER -> stringResource(R.string.sec_player)
    SettingsSection.SUBTITLES -> stringResource(R.string.sec_subtitles)
    SettingsSection.REMOTE -> stringResource(R.string.sec_remote)
    SettingsSection.PARENTAL -> stringResource(R.string.sec_parental)
    SettingsSection.RECORDINGS -> stringResource(R.string.sec_recordings)
    SettingsSection.GENERAL -> stringResource(R.string.sec_general)
}

private fun sectionIcon(sec: SettingsSection): androidx.compose.ui.graphics.vector.ImageVector = when (sec) {
    SettingsSection.PLAYLISTS -> Icons.Outlined.VideoLibrary
    SettingsSection.APPEARANCE -> Icons.Outlined.Palette
    SettingsSection.GUIDE -> Icons.Outlined.Tv
    SettingsSection.PLAYER -> Icons.Outlined.PlayCircle
    SettingsSection.SUBTITLES -> Icons.Outlined.ClosedCaption
    SettingsSection.REMOTE -> Icons.Outlined.SettingsRemote
    SettingsSection.PARENTAL -> Icons.Outlined.Lock
    SettingsSection.RECORDINGS -> Icons.Outlined.FiberManualRecord
    SettingsSection.GENERAL -> Icons.Outlined.Tune
}

private fun defaultSectionHelp(sec: SettingsSection): SettingHelp = when (sec) {
    SettingsSection.PLAYLISTS -> SettingHelp(
        title = "Playlists",
        category = "Sources",
        description = "Add, update and edit M3U, Xtream Codes and Stalker sources, and combine several into one library.",
        recommendation = "Update a playlist after your provider adds channels or titles.",
    )
    SettingsSection.APPEARANCE -> SettingHelp(
        title = "Appearance",
        category = "Interface",
        description = "Theme, accent colour, list and poster sizes, clock format, animations and text size.",
    )
    SettingsSection.GUIDE -> SettingHelp(
        title = "TV Guide",
        category = "Programme guide",
        description = "How the guide looks, its preview, and where programme data comes from.",
    )
    SettingsSection.PLAYER -> SettingHelp(
        title = "Player",
        category = "Playback",
        description = "Controls, seeking, picture, buffering and frame-rate matching for live TV and for movies and series.",
    )
    SettingsSection.SUBTITLES -> SettingHelp(
        title = "Subtitles",
        category = "Subtitles",
        description = "Subtitle size, the language for online subtitles, and an optional OpenSubtitles account.",
    )
    SettingsSection.REMOTE -> SettingHelp(
        title = "Remote control",
        category = "Buttons",
        description = "Choose what OK, the arrows, Menu and the colour buttons do while watching.",
    )
    SettingsSection.PARENTAL -> SettingHelp(
        title = "Parental controls",
        category = "PIN lock",
        description = "Lock channel and title groups behind a 4-digit PIN.",
    )
    SettingsSection.RECORDINGS -> SettingHelp(
        title = "Recordings",
        category = "Storage",
        description = "Where recordings are saved, extra minutes before and after, and automatic clean-up.",
    )
    SettingsSection.GENERAL -> SettingHelp(
        title = "General",
        category = "System",
        description = "Startup screen, backups, artwork and API keys, storage clean-up and app information.",
    )
}

@Composable
fun SettingsScreen(
    settings: AppSettings,
    playlists: List<Playlist>,
    libraries: List<PlaylistLibrary> = emptyList(),
    activePlaylistId: String = "",
    groups: List<String>,
    recordingSummary: RecordingSummary = RecordingSummary(),
    epgSources: List<EpgSource> = emptyList(),
    epgSourceMessage: String = "",
    epgRefresh: EpgRefreshUi = EpgRefreshUi(),
    enrich: ArtworkEnrichStatus = ArtworkEnrichStatus(),
    playlistSync: ImportProgress? = null,
    refreshingIds: Set<String> = emptySet(),
    deletingIds: Set<String> = emptySet(),
    refreshLabel: String = "",
    providerConnectionLimits: ProviderConnectionLimits = ProviderConnectionLimits(),
    onFillArtwork: () -> Unit = {},
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onAdd: () -> Unit,
    onRefresh: (Playlist) -> Unit,
    onCancelRefresh: (String) -> Unit = {},
    onDelete: (String) -> Unit,
    onSavePlaylistSource: (Playlist, PlaylistSourceDraft) -> Unit = { _, _ -> },
    onMovePlaylist: (String, Int) -> Unit = { _, _ -> },
    onSaveLibrary: (PlaylistLibrary?, String, List<String>) -> Unit = { _, _, _ -> },
    onDeleteLibrary: (String) -> Unit = {},
    onSelectPlaylist: (String) -> Unit = {},
    onProviderStatus: (Playlist) -> Unit = {},
    onChannelEditor: (Playlist) -> Unit = {},
    onThemeChange: (ThemeName) -> Unit = {},
    onPin: (String) -> Unit,
    verifyPin: suspend (String) -> Boolean,
    onExport: (Uri) -> Unit,
    onRestore: (Uri) -> Unit,
    localMedia: LocalMediaRepository? = null,
    onExportFile: (File) -> Unit = {},
    onRestoreFile: (File) -> Unit = {},
    onBackupExportRequest: () -> Boolean = { true },
    onEpgNow: (Context) -> Unit,
    onAddEpgSource: (String, String) -> Unit = { _, _ -> },
    onToggleEpgSource: (EpgSource) -> Unit = {},
    onDeleteEpgSource: (EpgSource) -> Unit = {},
    onClearCaches: () -> Unit,
    onClearFavorites: () -> Unit = {},
    onClearHistory: () -> Unit = {},
    onDiagnostics: () -> Unit,
    onSubscription: () -> Unit = {},
    onReset: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    val ctx = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var section by remember { mutableStateOf(SettingsSection.PLAYLISTS) }
    var currentHelp by remember(section) { mutableStateOf(defaultSectionHelp(section)) }
    val sidebarFocusRequester = remember { FocusRequester() }
    var contentFocused by remember { mutableStateOf(false) }

    BackHandler(enabled = contentFocused) {
        sidebarFocusRequester.requestFocus()
    }

    var pinGate by remember { mutableStateOf(false) }
    var pinError by remember { mutableStateOf(false) }
    var resetPinGate by remember { mutableStateOf(false) }
    var resetPinError by remember { mutableStateOf(false) }
    var setPinOpen by remember { mutableStateOf(false) }
    var parentalGroupQuery by remember { mutableStateOf("") }
    var parentalGroupsOpen by remember { mutableStateOf(false) }
    var epgUrl by remember { mutableStateOf("") }
    var epgPickerUnavailable by remember { mutableStateOf(false) }
    var confirmClearFavorites by remember { mutableStateOf(false) }
    var confirmClearHistory by remember { mutableStateOf(false) }
    var confirmResetSettings by remember { mutableStateOf(false) }
    var showBackupExportDialog by remember { mutableStateOf(false) }
    var showBackupRestoreDialog by remember { mutableStateOf(false) }
    val createDoc = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let(onExport)
    }
    val openDoc = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { onRestore(it) }
    }
    val localEpgSourceLabel = stringResource(R.string.epg_source_local)
    val openEpgDocument = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            runCatching {
                ctx.contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val displayName = runCatching {
                ctx.contentResolver.query(it, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
            }.getOrNull().orEmpty().ifBlank { localEpgSourceLabel }
            onAddEpgSource(it.toString(), displayName)
        }
    }
    val tree = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let {
            ctx.contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            onUpdate { s -> s.copy(recTreeUri = it.toString()) }
        }
    }
    // SAF probing lives in one place now: Android TV resolves these actions to framework stubs
    // that only show the "You don't have an app that can do this" toast, so the old local check
    // plus its leanback short-circuit both mis-detected TV boxes. See DocumentPickerAvailability.
    val hasFolderPicker = remember(ctx) { DocumentPickerAvailability.hasOpenDocumentTreePicker(ctx) }
    val hasDocPicker = remember(ctx) {
        DocumentPickerAvailability.hasCreateDocumentPicker(ctx) &&
            DocumentPickerAvailability.hasOpenDocumentPicker(ctx)
    }
    fun hasEpgFilePicker(): Boolean =
        listOf("text/xml", "application/xml", "*/*").any { mimeType ->
            DocumentPickerAvailability.hasOpenDocumentPicker(ctx, mimeType)
        }

    Column(Modifier.fillMaxSize().background(colors.background)) {
        NovaTopBar(settings.clock24h)
        Row(Modifier.weight(1f)) {
            TvLazyColumn(
                Modifier
                    .width(236.dp)
                    .fillMaxHeight()
                    .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp)
            ) {
                items(SettingsSection.entries, key = { it.name }, contentType = { "settings-section" }) { sec ->
                    val label = sectionLabel(sec)
                    var focused by remember { mutableStateOf(false) }
                    val active = section == sec
                    val onTint = inkOn(colors.accent)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .then(if (active) Modifier.focusRequester(sidebarFocusRequester) else Modifier)
                            .onFocusChanged {
                                focused = it.isFocused
                                if (it.isFocused) {
                                    if (sec != SettingsSection.PARENTAL || !ParentalSettingsPolicy.requiresPin(settings)) {
                                        section = sec
                                    }
                                    currentHelp = defaultSectionHelp(sec)
                                }
                            }
                            .focusHighlight(
                                focusedScale = 1.02f,
                                cornerRadius = 11.dp,
                                tint = colors.accent,
                                unfocusedTint = if (active) colors.accent.copy(alpha = 0.14f) else Color.Transparent,
                                showBorder = false,
                            )
                            .clip(RoundedCornerShape(11.dp))
                            .dpadClickable {
                                // Once a PIN exists, all parental configuration is
                                // protected: disabling controls, changing the PIN,
                                // and editing locked groups all live behind this gate.
                                if (sec == SettingsSection.PARENTAL && ParentalSettingsPolicy.requiresPin(settings)) {
                                    pinGate = true
                                } else {
                                    section = sec
                                    currentHelp = defaultSectionHelp(sec)
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .width(3.dp)
                                .height(18.dp)
                                .background(if (active && !focused) colors.accent else Color.Transparent, RoundedCornerShape(2.dp)),
                        )
                        Spacer(Modifier.width(10.dp))
                        androidx.tv.material3.Icon(
                            imageVector = sectionIcon(sec),
                            contentDescription = null,
                            tint = if (focused) onTint else if (active) colors.accent else colors.muted,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            label,
                            color = if (focused) onTint else colors.onBackground,
                            fontSize = 15.sp,
                            fontWeight = if (active || focused) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                        )
                    }
                }
            }
            GlassPanel(
                Modifier
                    .weight(1.7f)
                    .fillMaxHeight()
                    .padding(horizontal = 6.dp, vertical = 12.dp)
                    .focusProperties {
                        exit = { direction ->
                            if (direction == FocusDirection.Left) sidebarFocusRequester else FocusRequester.Default
                        }
                    }
                    .onFocusChanged { contentFocused = it.hasFocus }
            ) {
                if (section == SettingsSection.PARENTAL) {
                    val filteredGroups = remember(groups, parentalGroupQuery) {
                        val q = parentalGroupQuery.trim()
                        if (q.isEmpty()) groups
                        else groups.filter { it.contains(q, ignoreCase = true) }
                    }
                    // Virtualize Parental Categories via TvLazyColumn so large Xtream catalogs
                    // (1,000+ Live, Movie, and Series categories) never compose synchronously on Main.
                    TvLazyColumn(
                        Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                    ) {
                        item(key = "parental-header", contentType = "parental-header") {
                            Column {
                                Text(
                                    sectionLabel(section),
                                    color = colors.onBackground,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Spacer(Modifier.height(8.dp))
                                Box(
                                    Modifier
                                        .width(26.dp)
                                        .height(3.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(colors.accent),
                                )
                                Spacer(Modifier.height(14.dp))
                                ToggleRow(
                                    stringResource(R.string.parental_enable),
                                    settings.parentalEnabled,
                                    onFocus = {
                                        currentHelp = SettingHelp(
                                            title = "Enable Parental Controls",
                                            category = "Parental Controls",
                                            description = "Protect sensitive content and adult channel categories behind a 4-digit security PIN.",
                                            recommendation = "Enable to prevent unauthorized viewing of restricted channels.",
                                        )
                                    },
                                ) { enabled ->
                                    if (enabled && settings.parentalPinHash.isBlank()) {
                                        setPinOpen = true
                                    } else {
                                        onUpdate { s -> s.copy(parentalEnabled = enabled) }
                                    }
                                }
                                SettingsActionTile(
                                    title = stringResource(
                                        if (settings.parentalPinHash.isBlank()) R.string.parental_set else R.string.parental_change,
                                    ),
                                    subtitle = stringResource(R.string.parental_pin_subtitle),
                                    badge = if (settings.parentalPinHash.isBlank()) stringResource(R.string.badge_setup) else stringResource(R.string.badge_change),
                                    onClick = { setPinOpen = true },
                                    onFocus = {
                                        currentHelp = SettingHelp(
                                            title = "Parental Security PIN",
                                            category = "Security",
                                            description = "Configure or change the 4-digit PIN required to unlock protected channels and parental settings.",
                                            recommendation = "Choose a memorable 4-digit numeric code.",
                                        )
                                    },
                                )
                                Spacer(Modifier.height(14.dp))
                                SettingsGroupHeader(stringResource(R.string.parental_locked_groups))
                                SettingsActionTile(
                                    title = stringResource(R.string.parental_groups_row),
                                    subtitle = stringResource(
                                        R.string.parental_groups_summary,
                                        groups.count { it in settings.lockedGroups },
                                        groups.size,
                                    ),
                                    badge = stringResource(if (parentalGroupsOpen) R.string.badge_hide else R.string.badge_show),
                                    onClick = { parentalGroupsOpen = !parentalGroupsOpen },
                                    onFocus = {
                                        currentHelp = SettingHelp(
                                            title = "Locked Groups",
                                            category = "Locked Categories",
                                            description = "Opening a channel or title in a locked group asks for the PIN. Show the list to choose groups.",
                                        )
                                    },
                                )
                                Spacer(Modifier.height(4.dp))
                                if (parentalGroupsOpen && groups.size > 15) {
                                    KeyRow(
                                        label = stringResource(R.string.parental_filter_groups),
                                        value = parentalGroupQuery,
                                        onChange = { parentalGroupQuery = it },
                                        onFocus = {
                                            currentHelp = SettingHelp(
                                                title = "Filter Categories",
                                                category = "Locked Categories",
                                                description = "Narrow Live, Movie, and Series categories by name.",
                                            )
                                        },
                                    )
                                    Spacer(Modifier.height(6.dp))
                                }
                            }
                        }
                        items(
                            if (parentalGroupsOpen) filteredGroups else emptyList(),
                            key = { "parental-group:$it" },
                            contentType = { "parental-group-toggle" },
                        ) { group ->
                            ToggleRow(
                                group,
                                group in settings.lockedGroups,
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Lock Group: $group",
                                        category = "Locked Categories",
                                        description = "When locked, opening channels or VOD titles in this category requires entering your parental PIN.",
                                    )
                                },
                            ) { locked ->
                                onUpdate { s ->
                                    s.copy(lockedGroups = if (locked) s.lockedGroups + group else s.lockedGroups - group)
                                }
                            }
                        }
                    }
                } else {
                    // Long sections (Appearance, Player, General) overflow
                    // the pane; focused rows now bring themselves into view.
                    Column(
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(20.dp),
                    ) {
                        Text(
                            sectionLabel(section),
                            color = colors.onBackground,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(8.dp))
                        Box(
                            Modifier
                                .width(26.dp)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(colors.accent),
                        )
                        Spacer(Modifier.height(14.dp))
                        when (section) {
                            SettingsSection.PLAYLISTS -> PlaylistsPane(
                            playlists = playlists,
                            libraries = libraries,
                            activePlaylistId = activePlaylistId,
                            playlistSync = playlistSync,
                            refreshingIds = refreshingIds,
                            deletingIds = deletingIds,
                            refreshLabel = refreshLabel,
                            clock24h = settings.clock24h,
                            providerConnectionLimits = providerConnectionLimits,
                            onAdd = onAdd,
                            onRefresh = onRefresh,
                            onCancelRefresh = onCancelRefresh,
                            onDelete = onDelete,
                            onSaveSource = onSavePlaylistSource,
                            onMoveSource = onMovePlaylist,
                            onSaveLibrary = onSaveLibrary,
                            onDeleteLibrary = onDeleteLibrary,
                            onSelect = onSelectPlaylist,
                            onProviderStatus = onProviderStatus,
                            onChannelEditor = onChannelEditor,
                            onUpdate = onUpdate,
                        )
                        SettingsSection.APPEARANCE -> {
                            CycleRow(
                                stringResource(R.string.appearance_theme),
                                ThemeName.entries.toList(),
                                settings.theme,
                                display = { themeLabel(it) },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Appearance Theme",
                                        category = "Interface",
                                        description = "Select your preferred visual style and background contrast.",
                                        recommendation = "OLED Black gives deepest contrast and is easiest on the eyes in dark viewing rooms.",
                                    )
                                },
                                onChange = onThemeChange,
                            )
                            SettingsGroupHeader(stringResource(R.string.accent_color))
                            Row {
                                AccentSwatches.forEach { argb ->
                                    val accentDescription = stringResource(
                                        R.string.cd_accent_color,
                                        "#%06X".format(argb and 0xFFFFFF),
                                    )
                                    Box(
                                        Modifier
                                            .padding(6.dp)
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(Color(argb))
                                            .semantics {
                                                contentDescription = accentDescription
                                                role = Role.RadioButton
                                                selected = settings.accentArgb == argb
                                            }
                                            .onFocusChanged {
                                                if (it.isFocused) {
                                                    currentHelp = SettingHelp(
                                                        title = "Accent Color",
                                                        category = "Interface",
                                                        description = "Sets the primary highlight color for focused controls, badges, and progress bars.",
                                                        recommendation = "Brand Gold (#C9A36A) provides 7.9:1 WCAG contrast against dark backgrounds.",
                                                    )
                                                }
                                            }
                                            .glowBorderOnFocus(radius = 14.dp)
                                            .dpadClickable { onUpdate { s -> s.copy(accentArgb = argb) } },
                                    )
                                }
                            }
                            CycleRow(
                                stringResource(R.string.list_style),
                                ListStyle.entries.toList(),
                                settings.listStyle,
                                display = { listStyleLabel(it) },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Channel List Style",
                                        category = "Interface",
                                        description = "Choose between standard item layout or compact rows with higher information density.",
                                        recommendation = "Compact is great for large provider lineups with hundreds of channels.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(listStyle = it) } }

                            CycleRow(
                                stringResource(R.string.poster_size),
                                PosterSize.entries.toList(),
                                settings.posterSize,
                                display = { posterSizeLabel(it) },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Poster Card Size",
                                        category = "Interface",
                                        description = "Controls the dimensions of movie and series posters in VOD catalogues.",
                                        recommendation = "Medium provides an ideal balance of visual fidelity and visible grid rows.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(posterSize = it) } }

                            ToggleRow(
                                stringResource(R.string.show_numbers),
                                settings.showNumbers,
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Channel Numbers",
                                        category = "Interface",
                                        description = "Display sequential stream numbers alongside channel titles in channel lists.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(showNumbers = it) } }

                            ToggleRow(
                                stringResource(R.string.normalize_category_names),
                                settings.normalizeCategoryNames,
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Category Names",
                                        category = "Interface",
                                        description = "Display provider category names in a consistent case (for example SPORTS becomes Sports). Stored names and grouping are unchanged; channel and network acronyms such as BBC, HD and 4K are preserved.",
                                        recommendation = "Recommended On for providers with inconsistent ALL-CAPS and mixed-case categories.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(normalizeCategoryNames = it) } }

                            ToggleRow(
                                stringResource(R.string.clock_24h),
                                settings.clock24h,
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "24-Hour Clock",
                                        category = "Interface",
                                        description = "Show the top-bar clock in 24-hour military format instead of 12-hour AM/PM.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(clock24h = it) } }

                            CycleRow(
                                stringResource(R.string.anim_speed),
                                AnimSpeed.entries.toList(),
                                settings.animSpeed,
                                display = { animSpeedLabel(it) },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Animation Speed",
                                        category = "Interface",
                                        description = "Control the speed of screen transitions, drawer slides, and focus scaling animations.",
                                        recommendation = "Normal provides smooth easing. Off gives instantaneous navigation on low-power TV sticks.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(animSpeed = it) } }

                            CycleRow(
                                stringResource(R.string.font_scale),
                                listOf(0.9f, 1.0f, 1.1f, 1.25f),
                                settings.fontScale,
                                display = { "${(it * 100).toInt()}%" },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "UI Font Scale",
                                        category = "Interface",
                                        description = "Scale interface typography up or down for optimal viewing distance from your screen.",
                                        recommendation = "Increase to 110% or 125% if sitting far from your television.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(fontScale = it) } }

                        }
                        SettingsSection.GUIDE -> {
                            CycleRow(
                                stringResource(R.string.guide_hours),
                                listOf(2, 4, 6, 12),
                                settings.epgHours,
                                display = { stringResource(R.string.unit_hours, it) },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Timeline Window",
                                        category = "TV Guide",
                                        description = "Number of broadcast hours displayed horizontally across the TV Guide timeline grid.",
                                        recommendation = "4 hours is recommended for standard TV viewing.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(epgHours = it) } }

                            CycleRow(
                                stringResource(R.string.guide_row_height),
                                EpgRowHeight.entries.toList(),
                                settings.epgRowHeight,
                                display = { epgRowHeightLabel(it) },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Channel Row Height",
                                        category = "TV Guide",
                                        description = "Vertical height of channel rows in the electronic program guide.",
                                        recommendation = "Compact fits more channels per screen; Comfortable gives larger program titles.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(epgRowHeight = it) } }

                            ToggleRow(
                                stringResource(R.string.guide_grid_lines),
                                settings.epgGridLines,
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Time Grid Lines",
                                        category = "TV Guide",
                                        description = "Display vertical divider lines between half-hour blocks on the guide schedule timeline.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(epgGridLines = it) } }

                            ToggleRow(
                                stringResource(R.string.guide_preview),
                                settings.preview,
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Channel Preview",
                                        category = "TV Guide",
                                        description = "Displays the currently highlighted channel's live broadcast in the background while browsing the guide.",
                                        recommendation = "Recommended On for seamless TV channel browsing.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(preview = it) } }

                            ToggleRow(
                                stringResource(R.string.guide_autoplay),
                                settings.autoplayPreview,
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Autoplay Preview",
                                        category = "TV Guide",
                                        description = "Automatically tunes and plays audio/video when lingering on a channel in the TV Guide.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(autoplayPreview = it) } }
                            
                            Spacer(Modifier.height(24.dp))
                            SettingsGroupHeader(stringResource(R.string.sec_epg))
                            Spacer(Modifier.height(8.dp))
                            
                            val activePlaylist = playlists.firstOrNull { it.id == settings.lastPlaylistId }
                                ?: playlists.firstOrNull()
                            Text(
                                stringResource(
                                    R.string.epg_source_playlist,
                                    activePlaylist?.name ?: stringResource(R.string.epg_source_no_playlist),
                                ),
                                color = colors.onBackground,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Spacer(Modifier.height(10.dp))
                            KeyRow(
                                label = stringResource(R.string.epg_source_url),
                                value = epgUrl,
                                onChange = { epgUrl = it },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "XMLTV EPG Source URL",
                                        category = "EPG Sources",
                                        description = "Custom XMLTV EPG URL (.xml or .xml.gz) or local file path to supplement channel schedules.",
                                        recommendation = "Add multiple sources if your IPTV provider has incomplete guide data.",
                                    )
                                },
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FocusButton(
                                    label = stringResource(R.string.epg_source_add_url),
                                    onClick = {
                                        onAddEpgSource(epgUrl, "")
                                        if (epgUrl.startsWith("http://") || epgUrl.startsWith("https://")) epgUrl = ""
                                    },
                                )
                                FocusButton(
                                    label = stringResource(R.string.epg_source_choose_file),
                                    onClick = {
                                        if (hasEpgFilePicker()) {
                                            epgPickerUnavailable = false
                                            openEpgDocument.launch(
                                                arrayOf("application/xml", "text/xml", "application/gzip", "application/x-gzip", "*/*"),
                                            )
                                        } else {
                                            epgPickerUnavailable = true
                                        }
                                    },
                                )
                            }
                            if (epgPickerUnavailable) {
                                Text(stringResource(R.string.epg_source_picker_unavailable), color = colors.danger, fontSize = 12.sp)
                            }
                            if (epgSourceMessage.isNotBlank()) {
                                Text(epgSourceMessage, color = colors.accent, fontSize = 12.sp)
                            }
                            Spacer(Modifier.height(14.dp))
                            SettingsGroupHeader(stringResource(R.string.epg_sources))
                            if (epgSources.isEmpty()) {
                                Text(stringResource(R.string.epg_source_none), color = colors.muted, fontSize = 12.sp)
                            } else {
                                epgSources.forEach { source ->
                                    EpgSourceRow(
                                        source = source,
                                        onToggle = { onToggleEpgSource(source) },
                                        onDelete = { onDeleteEpgSource(source) },
                                    )
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                            ToggleRow(
                                stringResource(R.string.epg_update_start),
                                settings.updateEpgOnStart,
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Update EPG On Start",
                                        category = "EPG Sync",
                                        description = "Silently check and download fresh EPG schedules every time the app launches.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(updateEpgOnStart = it) } }

                            ToggleRow(
                                stringResource(R.string.epg_update_playlist),
                                settings.updateEpgOnPlaylistChange,
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Update on Playlist Switch",
                                        category = "EPG Sync",
                                        description = "Automatically fetch the corresponding EPG source whenever switching to another active playlist.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(updateEpgOnPlaylistChange = it) } }

                            CycleRow(
                                stringResource(R.string.epg_past_days),
                                listOf(1, 2, 3, 7),
                                settings.epgPastDays,
                                display = { pluralStringResource(R.plurals.unit_days, it, it) },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "EPG Past History Days",
                                        category = "EPG Retention",
                                        description = "How many days of past TV schedule to retain for catchup and reverse timeline browsing.",
                                        recommendation = "Set to 3 or 7 days if your provider supports catchup / replay.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(epgPastDays = it) } }

                            CycleRow(
                                stringResource(R.string.epg_timeshift),
                                listOf(-6, -3, 0, 1, 3, 6),
                                settings.epgTimeShiftHours,
                                display = { if (it > 0) "+" + stringResource(R.string.unit_hours, it) else stringResource(R.string.unit_hours, it) },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "EPG Time Offset",
                                        category = "EPG Sync",
                                        description = "Shift schedule timings forward or backward by hours if your provider streams from a different timezone.",
                                        recommendation = "Use 0 if your provider streams in your local timezone.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(epgTimeShiftHours = it) } }

                            SettingsActionTile(
                                title = stringResource(R.string.epg_refresh_now),
                                subtitle = "Download latest program schedules",
                                badge = if (epgRefresh.active) stringResource(R.string.badge_syncing) else stringResource(R.string.badge_sync),
                                onClick = { onEpgNow(ctx) },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Refresh TV Guide",
                                        category = "EPG Sync",
                                        description = "Manually download and re-index the latest program guide schedules from all active sources.",
                                    )
                                },
                            )
                            if (epgRefresh.active || epgRefresh.message.isNotBlank()) {
                                Spacer(Modifier.height(10.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (epgRefresh.active) {
                                        com.nova.iptv.ui.components.CenteredProgressIndicator(Modifier.size(28.dp))
                                        Spacer(Modifier.width(10.dp))
                                    }
                                    Text(
                                        epgRefresh.message,
                                        color = if (epgRefresh.active) colors.accent else colors.muted,
                                        fontSize = 13.sp,
                                    )
                                }
                            }
                        }
                        SettingsSection.PLAYER -> {
                            CycleRow(
                                stringResource(R.string.player_overlay_timeout),
                                listOf(3, 5, 8, 12),
                                settings.overlayTimeoutSec,
                                display = { stringResource(R.string.unit_seconds, it) },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Overlay Timeout",
                                        category = "Player Controls",
                                        description = "Duration in seconds before playback controls, channel banner, and progress bar fade off-screen during playback.",
                                        recommendation = "5 seconds is recommended for comfortable reading.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(overlayTimeoutSec = it) } }

                            CycleRow(
                                stringResource(R.string.player_seek),
                                listOf(5, 10, 15, 30),
                                settings.seekStepSec,
                                display = { stringResource(R.string.unit_seconds, it) },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Seek Step",
                                        category = "Playback",
                                        description = "Seconds to jump forward or backward when pressing Left / Right arrows during on-demand video.",
                                        recommendation = "10 or 15 seconds allows quick navigation past intros.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(seekStepSec = it) } }

                            CycleRow(
                                stringResource(R.string.player_aspect),
                                AspectMode.entries.toList(),
                                settings.aspect,
                                display = { aspectLabel(it) },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Aspect Ratio",
                                        category = "Display",
                                        description = "Scaling mode applied to video output: Fit (maintain aspect ratio), Zoom (crop to screen), or Stretch (fill entire display).",
                                        recommendation = "Fit is recommended to preserve intended aspect ratio without distortion.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(aspect = it) } }

                            val streamDefault = stringResource(R.string.lang_stream_default)
                            CycleRow(
                                stringResource(R.string.player_audio_language),
                                com.nova.iptv.data.player.TrackLanguages.choices,
                                settings.preferredAudioLanguage,
                                display = { com.nova.iptv.data.player.TrackLanguages.label(it).ifBlank { streamDefault } },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Audio language",
                                        category = "Playback",
                                        description = "When a channel or title has several audio tracks, this one plays first. You can still change the track in the player.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(preferredAudioLanguage = it) } }
                            ToggleRow(
                                stringResource(R.string.player_auto_next_episode),
                                settings.autoPlayNextEpisode,
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Auto-play Next Episode",
                                        category = "Series",
                                        description = "Automatically loads and plays the subsequent episode when the current TV show episode finishes.",
                                        recommendation = "Recommended On for continuous series binge-watching.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(autoPlayNextEpisode = it) } }

                            ToggleRow(
                                stringResource(R.string.tv_home_continue_watching),
                                settings.tvHomeContinueWatching,
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Continue Watching Row",
                                        category = "Home Screen",
                                        description = "Shows resume tiles for recently viewed movies and episodes directly on your TV home screen.",
                                        recommendation = "When parental controls are active, adult and PIN-locked titles are automatically excluded.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(tvHomeContinueWatching = it) } }

                            Spacer(Modifier.height(18.dp))
                            SettingsGroupHeader(stringResource(R.string.player_live_section))
                            Spacer(Modifier.height(8.dp))

                            CycleRow(
                                stringResource(R.string.player_live_buffer),
                                listOf(BufferSize.SMALL, BufferSize.MEDIUM, BufferSize.LARGE),
                                settings.liveBufferSize,
                                display = { bufferSizeLabel(it) },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Live TV Buffer Size",
                                        category = "Live Streaming",
                                        description = "Pre-buffered stream cache size. Larger buffers prevent playback stutter on fluctuating internet connections at the expense of a slight live broadcast delay.",
                                        recommendation = "Medium (5s) is recommended for most home Wi-Fi networks.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(liveBufferSize = it) } }

                            ToggleRow(
                                stringResource(R.string.player_live_auto_backup),
                                settings.liveAutoBackup,
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Backup source",
                                        category = "Live TV",
                                        description = "If a channel stops and does not come back after two reconnect attempts, Vesper plays the same channel from another playlist, or another version of it (HD, FHD, Backup) in the same playlist. At most three switches.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(liveAutoBackup = it) } }
                            ToggleRow(
                                stringResource(R.string.player_live_afr),
                                settings.liveAfr,
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Live Auto Frame Rate (AFR)",
                                        category = "Live Display",
                                        description = "Dynamically switches your TV's HDMI display refresh rate (50Hz / 59.94Hz / 60Hz) to match the broadcast feed.",
                                        recommendation = "Recommended On for smooth, judder-free motion in live sports.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(liveAfr = it) } }

                            ToggleRow(
                                stringResource(R.string.player_live_tunnel),
                                settings.liveTunneling,
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Live Tunneled Playback",
                                        category = "Hardware Acceleration",
                                        description = "Hardware direct-to-display tunneling. Decodes video directly to the display processor to reduce CPU overhead and audio drift.",
                                        recommendation = "Recommended on supported TV chipsets. Turn off if you experience a black screen.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(liveTunneling = it) } }

                            val liveDelayAuto = stringResource(R.string.live_delay_auto)
                            CycleRow(
                                stringResource(R.string.player_live_delay),
                                listOf(0, 1500, 3000, 5000),
                                settings.liveTargetOffsetMs,
                                display = {
                                    when (it) {
                                        0 -> liveDelayAuto
                                        1500 -> "1.5 s"
                                        else -> stringResource(R.string.unit_seconds, it / 1000)
                                    }
                                },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Live Target Delay",
                                        category = "Live Edge",
                                        description = "Target latency behind the real-time live edge. Auto optimizes latency dynamically based on network jitter.",
                                        recommendation = "Auto or 1.5s gives the closest real-time experience.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(liveTargetOffsetMs = it) } }

                            Spacer(Modifier.height(18.dp))
                            SettingsGroupHeader(stringResource(R.string.player_vod_section))
                            Spacer(Modifier.height(8.dp))

                            CycleRow(
                                stringResource(R.string.player_vod_buffer),
                                listOf(BufferSize.SMALL, BufferSize.MEDIUM, BufferSize.LARGE),
                                settings.bufferSize,
                                display = { bufferSizeLabel(it) },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "VOD Buffer Size",
                                        category = "On-Demand Playback",
                                        description = "Pre-buffer duration for Movies and TV Series on demand.",
                                        recommendation = "Medium or Large is recommended for high-bitrate 4K HDR streams.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(bufferSize = it) } }

                            ToggleRow(
                                stringResource(R.string.player_vod_afr),
                                settings.afr,
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "VOD Auto Frame Rate (AFR)",
                                        category = "Cinema Display",
                                        description = "Switches your TV to 24p mode (23.976 / 24Hz) to match standard theatrical film frame rates.",
                                        recommendation = "Recommended On to eliminate 3:2 pulldown judder during movie playback.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(afr = it) } }

                            ToggleRow(
                                stringResource(R.string.player_vod_tunnel),
                                settings.vodTunneling,
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "VOD Tunneled Playback",
                                        category = "Hardware Acceleration",
                                        description = "Direct hardware video tunneling for on-demand playback.",
                                        recommendation = "Turn off if you experience audio sync issues or black screens.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(vodTunneling = it) } }

                            Spacer(Modifier.height(18.dp))
                            SettingsGroupHeader(stringResource(R.string.player_external_section))
                            Spacer(Modifier.height(8.dp))

                            ToggleRow(
                                stringResource(R.string.player_external_vod_only),
                                settings.externalPlayerVodOnly,
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "External Player VOD Only",
                                        category = "External Player",
                                        description = "Launch external player only for movies and TV series, retaining the internal ExoPlayer for Live TV. Automatically enabled when an external player package is configured.",
                                    )
                                },
                            ) { onUpdate { s -> ExternalPlayerPolicy.onToggleVodOnly(s, it) } }

                            KeyRow(
                                label = stringResource(R.string.player_external_pkg),
                                value = settings.externalPlayerPackage,
                                onChange = { v -> onUpdate { s -> ExternalPlayerPolicy.onPackageChanged(s, v) } },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "External Player Package",
                                        category = "External Player",
                                        description = "Android app package to launch for playback. Common options: org.videolan.vlc, com.brouken.player (Just Player), com.mxtech.videoplayer.ad. Setting a package automatically enables external playback for movies and series.",
                                        recommendation = "Leave empty to use the built-in ExoPlayer engine.",
                                    )
                                },
                            )
                        }
                        SettingsSection.SUBTITLES -> {
                            CycleRow(
                                stringResource(R.string.player_sub_size),
                                listOf(14, 18, 22, 28),
                                settings.subtitleSize,
                                display = {
                                    stringResource(
                                        when (it) {
                                            14 -> R.string.size_small
                                            18 -> R.string.size_medium
                                            22 -> R.string.size_large
                                            else -> R.string.size_extra_large
                                        },
                                    )
                                },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Subtitle Size",
                                        category = "Subtitles",
                                        description = "Text font size for embedded and downloaded subtitles.",
                                        recommendation = "18sp or 22sp is easily readable from 10 feet away on a large screen.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(subtitleSize = it) } }

                            val subtitlesOff = stringResource(R.string.state_off)
                            CycleRow(
                                stringResource(R.string.subs_builtin_language),
                                com.nova.iptv.data.player.TrackLanguages.choices,
                                settings.preferredSubtitleLanguage,
                                display = { com.nova.iptv.data.player.TrackLanguages.label(it).ifBlank { subtitlesOff } },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Built-in subtitles",
                                        category = "Subtitles",
                                        description = "Turns on the stream's own subtitle track in this language whenever there is one. Off shows only subtitles the stream marks as required.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(preferredSubtitleLanguage = it) } }

                            CycleRow(
                                stringResource(R.string.subs_language),
                                com.nova.iptv.data.player.SubtitleLangs.codes,
                                settings.subtitleLanguage.ifBlank { "en" },
                                display = { com.nova.iptv.data.player.SubtitleLangs.label(it) },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Online subtitle language",
                                        category = "Subtitles",
                                        description = "Language used when searching OpenSubtitles for movies and series.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(subtitleLanguage = it) } }

                            ToggleRow(
                                stringResource(R.string.subs_auto),
                                settings.openSubtitlesAuto,
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "OpenSubtitles Auto-Download",
                                        category = "Subtitles",
                                        description = "Automatically searches and downloads subtitles from OpenSubtitles.com if the video lacks embedded tracks.",
                                        recommendation = if (BuildConfig.OPENSUBTITLES_API_KEY.isNotBlank()) "Built-in API key active." else "Requires custom API key below.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(openSubtitlesAuto = it) } }

                            KeyRow(
                                label = stringResource(R.string.opensubtitles_key),
                                value = settings.openSubtitlesKey,
                                onChange = { v -> onUpdate { s -> s.copy(openSubtitlesKey = v.trim()) } },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "OpenSubtitles API Key",
                                        category = "Subtitles API",
                                        description = "Personal Consumer API key from opensubtitles.com. Leave empty to use the application's built-in key.",
                                        recommendation = "Free API keys can be requested at opensubtitles.com/api.",
                                    )
                                },
                            )

                            KeyRow(
                                label = stringResource(R.string.opensubtitles_user),
                                value = settings.openSubtitlesUser,
                                onChange = { v -> onUpdate { s -> s.copy(openSubtitlesUser = v.trim()) } },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "OpenSubtitles Account",
                                        category = "Subtitles Account",
                                        description = "Log in with your OpenSubtitles account for higher daily download limits and VIP ad-free subtitle access.",
                                    )
                                },
                            )

                            KeyRow(
                                label = stringResource(R.string.opensubtitles_password),
                                value = settings.openSubtitlesPassword,
                                onChange = { v -> onUpdate { s -> s.copy(openSubtitlesPassword = v) } },
                                secret = true,
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "OpenSubtitles Password",
                                        category = "Subtitles Account",
                                        description = "Your OpenSubtitles account password. Stored securely on device.",
                                    )
                                },
                            )

                            Spacer(Modifier.height(4.dp))
                        }
                        SettingsSection.REMOTE -> {
                            val remoteActionLabels = mapOf(
                                RemoteButtonAction.NONE to stringResource(R.string.remote_action_none),
                                RemoteButtonAction.SHOW_CONTROLS to stringResource(R.string.remote_action_show_controls),
                                RemoteButtonAction.QUICK_CHANNEL_LIST to stringResource(R.string.remote_action_quick_channel_list),
                                RemoteButtonAction.GUIDE to stringResource(R.string.remote_action_guide),
                                RemoteButtonAction.LAST_CHANNEL to stringResource(R.string.remote_action_last_channel),
                                RemoteButtonAction.CAPTIONS to stringResource(R.string.remote_action_captions),
                                RemoteButtonAction.AUDIO_TRACK to stringResource(R.string.remote_action_audio_track),
                                RemoteButtonAction.ASPECT to stringResource(R.string.remote_action_aspect),
                                RemoteButtonAction.RECORD to stringResource(R.string.remote_action_record),
                                RemoteButtonAction.CHANNEL_UP to stringResource(R.string.remote_action_channel_up),
                                RemoteButtonAction.CHANNEL_DOWN to stringResource(R.string.remote_action_channel_down),
                                RemoteButtonAction.SEEK_FORWARD to stringResource(R.string.remote_action_seek_forward),
                                RemoteButtonAction.SEEK_BACKWARD to stringResource(R.string.remote_action_seek_backward),
                                RemoteButtonAction.OPTIONS to stringResource(R.string.remote_action_options),
                                RemoteButtonAction.MULTI_VIEW to stringResource(R.string.remote_action_multiview),
                                RemoteButtonAction.PICTURE_IN_PICTURE to stringResource(R.string.remote_action_picture_in_picture),
                                RemoteButtonAction.CONTEXT_MENU to stringResource(R.string.remote_action_context_menu),
                            )

                            SettingsGroupHeader(stringResource(R.string.remote_header_selection))
                            Spacer(Modifier.height(6.dp))
                            CycleRow(
                                stringResource(R.string.remote_button_ok_short),
                                RemoteButtonAction.entries.toList(),
                                settings.remoteOkShortAction,
                                display = { remoteActionLabels.getValue(it) },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "OK / Center (Short Press)",
                                        category = "Selection Key",
                                        description = "Action triggered when clicking the center OK or Select button during playback.",
                                        recommendation = "Show Playback Controls is standard TV behavior.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(remoteOkShortAction = it) } }

                            CycleRow(
                                stringResource(R.string.remote_button_ok_long),
                                RemoteButtonAction.entries.toList(),
                                settings.remoteOkLongAction,
                                display = { remoteActionLabels.getValue(it) },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "OK / Center (Long Press)",
                                        category = "Selection Key",
                                        description = "Action triggered when pressing and holding the OK button for 0.5 seconds.",
                                        recommendation = "Quick Channel List enables instant zap browsing.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(remoteOkLongAction = it) } }

                            Spacer(Modifier.height(18.dp))
                            SettingsGroupHeader(stringResource(R.string.remote_header_dpad_live))
                            Spacer(Modifier.height(6.dp))

                            CycleRow(
                                stringResource(R.string.remote_button_up),
                                RemoteButtonAction.entries.toList(),
                                settings.remoteUpAction,
                                display = { remoteActionLabels.getValue(it) },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Up Arrow (Live TV)",
                                        category = "D-Pad Live",
                                        description = "Action triggered when pressing Up on your remote during live broadcast playback.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(remoteUpAction = it) } }

                            CycleRow(
                                stringResource(R.string.remote_button_down),
                                RemoteButtonAction.entries.toList(),
                                settings.remoteDownAction,
                                display = { remoteActionLabels.getValue(it) },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Down Arrow (Live TV)",
                                        category = "D-Pad Live",
                                        description = "Action triggered when pressing Down on your remote during live broadcast playback.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(remoteDownAction = it) } }

                            CycleRow(
                                stringResource(R.string.remote_button_left_live),
                                RemoteButtonAction.entries.toList(),
                                settings.remoteLeftLiveAction,
                                display = { remoteActionLabels.getValue(it) },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Left Arrow (Live TV)",
                                        category = "D-Pad Live",
                                        description = "Action triggered when pressing Left on your remote during live broadcast playback.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(remoteLeftLiveAction = it) } }

                            CycleRow(
                                stringResource(R.string.remote_button_right_live),
                                RemoteButtonAction.entries.toList(),
                                settings.remoteRightLiveAction,
                                display = { remoteActionLabels.getValue(it) },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Right Arrow (Live TV)",
                                        category = "D-Pad Live",
                                        description = "Action triggered when pressing Right on your remote during live broadcast playback.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(remoteRightLiveAction = it) } }

                            Spacer(Modifier.height(18.dp))
                            SettingsGroupHeader(stringResource(R.string.remote_header_dpad_vod))
                            Spacer(Modifier.height(6.dp))

                            CycleRow(
                                stringResource(R.string.remote_button_left_vod),
                                RemoteButtonAction.entries.toList(),
                                settings.remoteLeftVodAction,
                                display = { remoteActionLabels.getValue(it) },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Left Arrow (VOD)",
                                        category = "D-Pad Movies & Series",
                                        description = "Action triggered when pressing Left during on-demand video playback.",
                                        recommendation = "Seek Backward is recommended.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(remoteLeftVodAction = it) } }

                            CycleRow(
                                stringResource(R.string.remote_button_right_vod),
                                RemoteButtonAction.entries.toList(),
                                settings.remoteRightVodAction,
                                display = { remoteActionLabels.getValue(it) },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Right Arrow (VOD)",
                                        category = "D-Pad Movies & Series",
                                        description = "Action triggered when pressing Right during on-demand video playback.",
                                        recommendation = "Seek Forward is recommended.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(remoteRightVodAction = it) } }

                            Spacer(Modifier.height(18.dp))
                            SettingsGroupHeader(stringResource(R.string.remote_header_menu_color))
                            Spacer(Modifier.height(6.dp))

                            CycleRow(
                                stringResource(R.string.remote_button_menu),
                                RemoteButtonAction.entries.toList(),
                                settings.remoteMenuAction,
                                display = { remoteActionLabels.getValue(it) },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Menu / Info Key",
                                        category = "Special Buttons",
                                        description = "Action triggered when pressing Menu, Guide, or Info on your TV remote.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(remoteMenuAction = it) } }

                            CycleRow(
                                stringResource(R.string.remote_button_red),
                                RemoteButtonAction.entries.toList(),
                                settings.remoteRedAction,
                                display = { remoteActionLabels.getValue(it) },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Red Button",
                                        category = "Color Shortcuts",
                                        description = "Shortcut assigned to the Red button on traditional European and IPTV remotes.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(remoteRedAction = it) } }

                            CycleRow(
                                stringResource(R.string.remote_button_green),
                                RemoteButtonAction.entries.toList(),
                                settings.remoteGreenAction,
                                display = { remoteActionLabels.getValue(it) },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Green Button",
                                        category = "Color Shortcuts",
                                        description = "Shortcut assigned to the Green button on your TV remote.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(remoteGreenAction = it) } }

                            CycleRow(
                                stringResource(R.string.remote_button_yellow),
                                RemoteButtonAction.entries.toList(),
                                settings.remoteYellowAction,
                                display = { remoteActionLabels.getValue(it) },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Yellow Button",
                                        category = "Color Shortcuts",
                                        description = "Shortcut assigned to the Yellow button on your TV remote.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(remoteYellowAction = it) } }

                            CycleRow(
                                stringResource(R.string.remote_button_blue),
                                RemoteButtonAction.entries.toList(),
                                settings.remoteBlueAction,
                                display = { remoteActionLabels.getValue(it) },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Blue Button",
                                        category = "Color Shortcuts",
                                        description = "Shortcut assigned to the Blue button on your TV remote.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(remoteBlueAction = it) } }
                        }
                        SettingsSection.PARENTAL -> Unit
                        SettingsSection.RECORDINGS -> {
                            SettingsActionTile(
                                title = stringResource(if (hasFolderPicker) R.string.rec_pick_folder else R.string.rec_use_app_folder),
                                subtitle = stringResource(
                                    when {
                                        settings.recTreeUri.isNotBlank() -> R.string.rec_external_folder_selected
                                        hasFolderPicker -> R.string.rec_app_folder_selected
                                        else -> R.string.rec_folder_picker_unavailable
                                    },
                                ),
                                badge = stringResource(R.string.badge_browse),
                                onClick = {
                                    if (hasFolderPicker) tree.launch(null)
                                    else onUpdate { s -> s.copy(recTreeUri = "") }
                                },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Recording Storage Location",
                                        category = "DVR Storage",
                                        description = "Folder on internal storage or attached USB drive where scheduled and live stream recordings will be saved.",
                                        recommendation = "External USB storage formatted as FAT32 or exFAT is recommended for extended recording capacity.",
                                    )
                                },
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                stringResource(R.string.rec_storage_title),
                                color = colors.onBackground,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 18.dp),
                            )
                            val storedLabel = if (recordingSummary.count == 0) {
                                stringResource(R.string.rec_storage_empty)
                            } else {
                                stringResource(
                                    R.string.rec_storage_summary,
                                    formatBytes(recordingSummary.bytes),
                                    recordingSummary.count,
                                )
                            }
                            val freeLabel = recordingSummary.freeBytes?.let { free ->
                                stringResource(R.string.rec_storage_free, formatBytes(free))
                            }
                            Text(
                                listOfNotNull(storedLabel, freeLabel).joinToString(" · "),
                                color = colors.muted,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 18.dp),
                            )
                            // Used / (used + free) when free is known; otherwise a quiet empty track.
                            val freeBytes = recordingSummary.freeBytes
                            val usedRatio = if (freeBytes != null && freeBytes >= 0L) {
                                val total = recordingSummary.bytes + freeBytes
                                if (total > 0L) {
                                    (recordingSummary.bytes.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                } else {
                                    0f
                                }
                            } else {
                                0f
                            }
                            Spacer(Modifier.height(6.dp))
                            ProgressBar(
                                progress = usedRatio,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp),
                            )
                            if (recordingSummary.active > 0 || recordingSummary.scheduled > 0) {
                                val activityParts = buildList {
                                    if (recordingSummary.active > 0) {
                                        add(stringResource(R.string.mobile_rec_running_now, recordingSummary.active))
                                    }
                                    if (recordingSummary.scheduled > 0) {
                                        add(
                                            stringResource(
                                                R.string.mobile_rec_scheduled_count,
                                                recordingSummary.scheduled,
                                            ),
                                        )
                                    }
                                }
                                Text(
                                    activityParts.joinToString(" · "),
                                    color = colors.muted,
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(horizontal = 18.dp),
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            CycleRow(
                                stringResource(R.string.rec_padding),
                                listOf(0, 1, 3, 5, 10),
                                settings.recPaddingMin,
                                display = { "${it} min" },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Recording Padding Minutes",
                                        category = "DVR Schedule",
                                        description = "Additional buffer minutes added before start time and after end time of scheduled recordings.",
                                        recommendation = "3 or 5 minutes prevents missed endings during live sports or broadcast overruns.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(recPaddingMin = it) } }

                            ToggleRow(
                                stringResource(R.string.rec_delete_watched),
                                settings.recDeleteWatched,
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Auto-Delete Watched",
                                        category = "DVR Retention",
                                        description = "Automatically deletes recorded programs once watched in full to reclaim storage space.",
                                        recommendation = "Turn on if recording to limited internal TV flash storage.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(recDeleteWatched = it) } }
                        }
                        SettingsSection.GENERAL -> {
                            CycleRow(
                                stringResource(R.string.startup_mode),
                                StartupMode.entries.toList(),
                                settings.startupMode,
                                display = { startupLabel(it) },
                                onFocus = {
                                    currentHelp = SettingHelp(
                                        title = "Startup Screen",
                                        category = "System",
                                        description = "Screen presented when the application launches: Last Played Channel, TV Guide, or Home Dashboard.",
                                        recommendation = "Last Channel gives an instant cable TV feel upon turning on.",
                                    )
                                },
                            ) { onUpdate { s -> s.copy(startupMode = it) } }

                            SettingsCard(title = stringResource(R.string.sec_backup_restore)) {
                                SettingsActionTile(
                                    title = stringResource(R.string.backup_export),
                                    subtitle = stringResource(R.string.backup_export_sub),
                                    badge = stringResource(R.string.badge_export),
                                    onClick = {
                                        if (onBackupExportRequest()) {
                                            if (hasDocPicker) {
                                                try {
                                                    createDoc.launch("nova-backup.json")
                                                } catch (_: Exception) {
                                                    showBackupExportDialog = true
                                                }
                                            } else {
                                                showBackupExportDialog = true
                                            }
                                        }
                                    },
                                    onFocus = {
                                        currentHelp = SettingHelp(
                                            title = "Export Backup",
                                            category = "Backup & Data",
                                            description = "Exports all playlists, custom channels, locked groups, and settings into a JSON backup file.",
                                            recommendation = "Save backup files to external USB storage or network share for safekeeping.",
                                        )
                                    },
                                )

                                SettingsActionTile(
                                    title = stringResource(R.string.backup_import),
                                    subtitle = stringResource(R.string.backup_import_sub),
                                    badge = stringResource(R.string.badge_restore),
                                    onClick = {
                                        if (hasDocPicker) {
                                            try {
                                                openDoc.launch(arrayOf("application/json", "*/*"))
                                            } catch (_: Exception) {
                                                showBackupRestoreDialog = true
                                            }
                                        } else {
                                            showBackupRestoreDialog = true
                                        }
                                    },
                                    onFocus = {
                                        currentHelp = SettingHelp(
                                            title = "Restore Backup",
                                            category = "Backup & Data",
                                            description = "Restores all configurations and saved playlists from a previously exported JSON backup file.",
                                        )
                                    },
                                )
                            }

                            SettingsCard(title = stringResource(R.string.sec_artwork_keys)) {
                                KeyRow(
                                    label = stringResource(R.string.tmdb_key),
                                    value = settings.tmdbKey,
                                    onChange = { v -> onUpdate { s -> s.copy(tmdbKey = v.trim()) } },
                                    onFocus = {
                                        currentHelp = SettingHelp(
                                            title = "TMDB API Key",
                                            category = "Metadata",
                                            description = "Personal v3 API key from themoviedb.org used to fetch high-resolution backdrops, plot summaries, and cast lists.",
                                            recommendation = "Get a free API key at themoviedb.org/settings/api to unlock rich movie artwork.",
                                        )
                                    },
                                )
                                Spacer(Modifier.height(8.dp))
                                KeyRow(
                                    label = stringResource(R.string.omdb_key),
                                    value = settings.omdbKey,
                                    onChange = { v -> onUpdate { s -> s.copy(omdbKey = v.trim()) } },
                                    onFocus = {
                                        currentHelp = SettingHelp(
                                            title = "OMDb API Key",
                                            category = "Metadata",
                                            description = "Optional API key from omdbapi.com used for IMDb ratings, Rotten Tomatoes scores, and awards information.",
                                            recommendation = "Free keys are available at omdbapi.com.",
                                        )
                                    },
                                )
                                Spacer(Modifier.height(8.dp))
                                SettingsActionTile(
                                    title = stringResource(R.string.tmdb_fill),
                                    subtitle = "Enrich movie and series catalogues with TMDB posters",
                                    badge = if (enrich.running) stringResource(R.string.badge_running) else stringResource(R.string.badge_fetch),
                                    onClick = onFillArtwork,
                                    onFocus = {
                                        currentHelp = SettingHelp(
                                            title = "Enrich Missing Artwork",
                                            category = "Metadata",
                                            description = "Scans all imported movies and series in the background and downloads posters and descriptions from TMDB.",
                                            recommendation = "Run once after adding a large VOD playlist to fill missing poster art.",
                                        )
                                    },
                                )
                                if (enrich.message.isNotBlank()) {
                                    Spacer(Modifier.height(10.dp))
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        if (enrich.running) {
                                            com.nova.iptv.ui.components.CenteredProgressIndicator(Modifier.size(26.dp))
                                            Spacer(Modifier.width(10.dp))
                                        }
                                        Text(
                                            enrich.message,
                                            color = if (enrich.running) colors.accent else colors.muted,
                                            fontSize = 13.sp,
                                            modifier = Modifier.weight(1f).fillMaxWidth(),
                                            maxLines = 4,
                                        )
                                    }
                                }
                            }

                            SettingsCard(title = stringResource(R.string.sec_maintenance)) {
                                SettingsActionTile(
                                    title = stringResource(R.string.clear_cache),
                                    subtitle = stringResource(R.string.clear_cache_sub),
                                    badge = stringResource(R.string.badge_clear),
                                    onClick = onClearCaches,
                                    onFocus = {
                                        currentHelp = SettingHelp(
                                            title = "Clear Storage Cache",
                                            category = "Maintenance",
                                            description = "Frees up local TV flash storage by clearing cached channel logos, poster thumbnails, and temporary network data.",
                                        )
                                    },
                                )

                                SettingsActionTile(
                                    title = stringResource(R.string.clear_favorites),
                                    subtitle = stringResource(R.string.clear_fav_sub),
                                    badge = stringResource(R.string.badge_reset),
                                    onClick = { confirmClearFavorites = true },
                                    onFocus = {
                                        currentHelp = SettingHelp(
                                            title = "Clear Favorites",
                                            category = "Maintenance",
                                            description = "Removes all channels from your saved favorites list.",
                                        )
                                    },
                                )

                                SettingsActionTile(
                                    title = stringResource(R.string.clear_history),
                                    subtitle = stringResource(R.string.clear_hist_sub),
                                    badge = stringResource(R.string.badge_reset),
                                    onClick = { confirmClearHistory = true },
                                    onFocus = {
                                        currentHelp = SettingHelp(
                                            title = "Clear Watch History",
                                            category = "Maintenance",
                                            description = "Clears resume points and playback progress for all movies and TV shows.",
                                        )
                                    },
                                )
                            }

                            SettingsCard(title = stringResource(R.string.sec_subscription)) {
                                SettingsActionTile(
                                    title = stringResource(R.string.subscription_open),
                                    subtitle = stringResource(R.string.subscription_settings_description),
                                    badge = stringResource(R.string.badge_manage),
                                    onClick = onSubscription,
                                    onFocus = {
                                        currentHelp = SettingHelp(
                                            title = "Subscription & Pro Features",
                                            category = "Licensing",
                                            description = "Preview planned Premium features. Premium is coming in a future update; purchases are not available in this free release.",
                                        )
                                    },
                                )
                            }

                            SettingsCard(title = stringResource(R.string.sec_about)) {
                                Text(
                                    stringResource(R.string.about_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                                    color = colors.onBackground,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                )

                                SettingsActionTile(
                                    title = stringResource(R.string.about_diagnostics),
                                    subtitle = stringResource(R.string.diag_sub),
                                    badge = stringResource(R.string.badge_run),
                                    onClick = onDiagnostics,
                                    onFocus = {
                                        currentHelp = SettingHelp(
                                            title = "Hardware Diagnostics",
                                            category = "Diagnostics",
                                            description = "Runs comprehensive checks on available memory, network ping/bandwidth, and device hardware video decoders.",
                                        )
                                    },
                                )

                                SettingsActionTile(
                                    title = stringResource(R.string.about_privacy),
                                    badge = stringResource(R.string.badge_open),
                                    onClick = {
                                        runCatching {
                                            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ctx.getString(R.string.privacy_url))))
                                        }
                                    },
                                )

                                SettingsActionTile(
                                    title = stringResource(R.string.about_terms),
                                    badge = stringResource(R.string.badge_open),
                                    onClick = {
                                        runCatching {
                                            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ctx.getString(R.string.terms_url))))
                                        }
                                    },
                                )

                                SettingsActionTile(
                                    title = stringResource(R.string.about_feedback),
                                    badge = stringResource(R.string.badge_open),
                                    onClick = {
                                        runCatching {
                                            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ctx.getString(R.string.feedback_url))))
                                        }
                                    },
                                )
                            }

                            SettingsCard(title = stringResource(R.string.sec_danger_zone)) {
                                SettingsActionTile(
                                    title = stringResource(R.string.reset_settings),
                                    subtitle = stringResource(R.string.reset_settings_sub),
                                    badge = stringResource(R.string.badge_reset),
                                    isDanger = true,
                                    onClick = {
                                        if (ParentalSettingsPolicy.requiresPin(settings)) {
                                            resetPinError = false
                                            resetPinGate = true
                                        } else {
                                            confirmResetSettings = true
                                        }
                                    },
                                    onFocus = {
                                        currentHelp = SettingHelp(
                                            title = "Reset All Settings",
                                            category = "Danger Zone",
                                            description = "Restores all player, guide, and appearance settings back to their factory default values. Your playlists and favorites will NOT be deleted.",
                                            recommendation = "Use this if you experience unexpected playback issues or wish to start fresh.",
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
                }
            }
            SettingsInspectorPane(
                help = currentHelp,
                modifier = Modifier
                    .weight(0.8f)
                    .fillMaxHeight()
                    .padding(start = 6.dp, top = 12.dp, bottom = 12.dp, end = 14.dp),
            )
        }
    }
    if (playlistSync?.active == true) {
        Dialog(
            onDismissRequest = {},
            properties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false,
            ),
        ) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.62f)), contentAlignment = Alignment.Center) {
                GlassPanel(Modifier.width(520.dp)) {
                    Column(Modifier.padding(28.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            com.nova.iptv.ui.components.CenteredProgressIndicator(Modifier.size(42.dp))
                            Spacer(Modifier.width(14.dp))
                            Column {
                                Text(
                                    stringResource(R.string.playlist_updating),
                                    color = colors.onBackground,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    playlistSync?.userMessage().orEmpty(),
                                    color = colors.muted,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                        KindCountRow(stringResource(R.string.cat_live), playlistSync?.liveDone ?: 0, playlistSync?.liveTotal ?: 0)
                        Spacer(Modifier.height(8.dp))
                        KindCountRow(stringResource(R.string.cat_movies), playlistSync?.moviesDone ?: 0, playlistSync?.moviesTotal ?: 0)
                        Spacer(Modifier.height(8.dp))
                        KindCountRow(stringResource(R.string.cat_series), playlistSync?.seriesDone ?: 0, playlistSync?.seriesTotal ?: 0)
                        Spacer(Modifier.height(14.dp))
                        Text(
                            stringResource(R.string.playlist_replacing_library),
                            color = colors.muted,
                            fontSize = 12.sp,
                        )
                        if (refreshingIds.isNotEmpty()) {
                            Spacer(Modifier.height(16.dp))
                            FocusButton(
                                label = stringResource(R.string.action_cancel),
                                onClick = { refreshingIds.forEach(onCancelRefresh) },
                            )
                        }
                    }
                }
            }
        }
    }
    if (pinGate) {
        PinDialog(
            title = stringResource(R.string.parental_enter_pin),
            error = pinError,
            onSubmit = { pin ->
                coroutineScope.launch {
                    if (verifyPin(pin)) {
                        pinGate = false
                        pinError = false
                        section = SettingsSection.PARENTAL
                    } else pinError = true
                }
            },
            onDismiss = { pinGate = false },
        )
    }
    if (resetPinGate) {
        PinDialog(
            title = stringResource(R.string.parental_enter_pin),
            error = resetPinError,
            onSubmit = { pin ->
                coroutineScope.launch {
                    if (verifyPin(pin)) {
                        resetPinGate = false
                        resetPinError = false
                        confirmResetSettings = true
                    } else {
                        resetPinError = true
                    }
                }
            },
            onDismiss = {
                resetPinGate = false
                resetPinError = false
            },
        )
    }
    if (confirmResetSettings) {
        ConfirmDialog(
            title = stringResource(R.string.reset_settings_confirm_title),
            body = stringResource(R.string.reset_settings_confirm_body),
            confirmLabel = stringResource(R.string.reset_action),
            onConfirm = {
                confirmResetSettings = false
                onReset()
            },
            onDismiss = { confirmResetSettings = false },
        )
    }
    if (setPinOpen) {
        PinDialog(
            title = stringResource(R.string.parental_set),
            error = false,
            onSubmit = { pin ->
                onPin(pin)
                setPinOpen = false
            },
            onDismiss = { setPinOpen = false },
        )
    }
    if (confirmClearFavorites) {
        ConfirmDialog(
            title = stringResource(R.string.clear_favorites_title),
            body = stringResource(R.string.clear_favorites_body),
            confirmLabel = stringResource(R.string.clear_action),
            onConfirm = {
                confirmClearFavorites = false
                onClearFavorites()
            },
            onDismiss = { confirmClearFavorites = false },
        )
    }
    if (confirmClearHistory) {
        ConfirmDialog(
            title = stringResource(R.string.clear_history_title),
            body = stringResource(R.string.clear_history_body),
            confirmLabel = stringResource(R.string.clear_action),
            onConfirm = {
                confirmClearHistory = false
                onClearHistory()
            },
            onDismiss = { confirmClearHistory = false },
        )
    }
    if (showBackupExportDialog && localMedia != null) {
        BackupExportDialog(
            localMedia = localMedia,
            onExportFile = { file ->
                showBackupExportDialog = false
                onExportFile(file)
            },
            onDismiss = { showBackupExportDialog = false },
        )
    }
    if (showBackupRestoreDialog && localMedia != null) {
        BackupRestoreDialog(
            localMedia = localMedia,
            onRestoreFile = { file ->
                showBackupRestoreDialog = false
                onRestoreFile(file)
            },
            onDismiss = { showBackupRestoreDialog = false },
        )
    }
}

@Composable
fun DiagnosticsRoute(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    var snap by remember { mutableStateOf<DiagnosticsSnapshot?>(null) }
    var refresh by remember { mutableStateOf(0) }
    var storage by remember { mutableStateOf<StorageReport?>(null) }
    var storageLoading by remember { mutableStateOf(true) }
    androidx.compose.runtime.LaunchedEffect(refresh) { snap = vm.diagnostics() }
    androidx.compose.runtime.LaunchedEffect(refresh) {
        storageLoading = true
        storage = vm.storageReport()
        storageLoading = false
    }
    val colors = LocalNovaPalette.current
    Column(Modifier.fillMaxSize().background(colors.background).verticalScroll(rememberScrollState()).padding(28.dp)) {
        NovaTopBar(true)
        Text(stringResource(R.string.sec_diagnostics), color = colors.onBackground, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Box(Modifier.width(26.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(colors.accent))
        Spacer(Modifier.height(16.dp))
        val s = snap
        if (s == null) {
            Text("…", color = colors.muted)
        } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            GlassPanel(Modifier.weight(1f)) {
                Column(Modifier.padding(20.dp)) {
                    DiagRow(stringResource(R.string.diag_heap), stringResource(R.string.diag_heap_value, s.heapUsedMb, s.heapMaxMb))
                    DiagRow(
                        stringResource(R.string.diag_decoders),
                        stringResource(R.string.diag_decoders_value, s.decoderCount, s.previewActive, s.multiViewActive),
                    )
                    DiagRow(stringResource(R.string.diag_epg), stringResource(R.string.diag_duration_ms, s.lastEpgDurationMs))
                    DiagRow(stringResource(R.string.diag_channels), s.channelCount.toString())
                    DiagRow(stringResource(R.string.diag_movies_series), stringResource(R.string.diag_pair_value, s.movieCount, s.seriesCount))
                    DiagRow(
                        stringResource(R.string.diag_database_image_cache),
                        stringResource(R.string.diag_pair_mb_value, s.databaseMb, s.imageCacheMb),
                    )
                    DiagRow(
                        stringResource(R.string.diag_physical_ram_heap),
                        stringResource(R.string.diag_pair_mb_value, s.physicalRamMb, s.heapClassMb),
                    )
                    DiagRow(stringResource(R.string.diag_low_ram), s.lowRam.toString())
                    DiagRow(
                        stringResource(R.string.diag_credential_vault),
                        stringResource(
                            if (s.vaultFallback) R.string.diag_vault_fallback else R.string.diag_vault_encrypted,
                        ),
                    )
                }
            }
            GlassPanel(Modifier.weight(1f)) {
                StorageDiagnosticsPanel(storage, storageLoading)
            }
        }
        Spacer(Modifier.height(16.dp))
        // Side by side: the Storage panel is tall enough that stacked buttons fell off a 1080p TV.
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        var compacting by remember { mutableStateOf(false) }
        var compactMessage by remember { mutableStateOf<String?>(null) }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            FocusButton(label = stringResource(R.string.action_refresh), onClick = { refresh++ })
            FocusButton(
                label = stringResource(if (compacting) R.string.diag_compacting else R.string.diag_compact_now),
                onClick = {
                    if (compacting) return@FocusButton
                    compacting = true
                    compactMessage = null
                    scope.launch {
                        compactMessage = vm.compactDatabase()
                        compacting = false
                        refresh++
                    }
                },
            )
            FocusButton(label = stringResource(R.string.cd_back), onClick = onBack)
            compactMessage?.let { Text(it, color = colors.muted, fontSize = 13.sp) }
        }
    }
}

/** Largest tables shown; the rest are small enough not to matter for the size question. */
private const val STORAGE_TABLES_SHOWN = 6

@Composable
private fun StorageDiagnosticsPanel(report: StorageReport?, loading: Boolean) {
    val colors = LocalNovaPalette.current
    Column(Modifier.padding(20.dp)) {
        Text(stringResource(R.string.diag_storage), color = colors.onBackground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        when {
            report == null && loading -> Text(stringResource(R.string.diag_storage_measuring), color = colors.muted, fontSize = 13.sp)
            report == null -> Text(stringResource(R.string.diag_storage_unavailable), color = colors.muted, fontSize = 13.sp)
            else -> {
                DiagRow(
                    stringResource(R.string.diag_storage_file),
                    stringResource(R.string.diag_storage_file_value, formatBytes(report.fileBytes), formatBytes(report.walBytes)),
                )
                DiagRow(
                    stringResource(R.string.diag_storage_free),
                    stringResource(R.string.diag_storage_free_value, report.freePercent, formatBytes(report.freeBytes)),
                )
                DiagRow(stringResource(R.string.diag_storage_journal), report.journalMode.ifBlank { "?" })
                report.tables.take(STORAGE_TABLES_SHOWN).forEach { table ->
                    val rows = table.rows
                    val bytes = table.bytes
                    val value = when {
                        bytes != null && rows != null ->
                            stringResource(R.string.diag_storage_table_value, formatBytes(bytes), rows)
                        bytes != null -> formatBytes(bytes)
                        rows != null -> stringResource(R.string.diag_storage_rows_value, rows)
                        else -> "?"
                    }
                    DiagRow(table.name, value)
                }
                if (!report.bytesExact) {
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.diag_storage_estimated), color = colors.muted, fontSize = 12.sp)
                }
            }
        }
    }
}
