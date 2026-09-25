package com.nova.iptv.ui.settings

import com.nova.iptv.domain.contract.PlaylistCatalog
import com.nova.iptv.domain.contract.EpgCatalog
import com.nova.iptv.domain.contract.SettingsAccess

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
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
import com.nova.iptv.core.util.UserErrorPolicy
import com.nova.iptv.data.recordings.RecordingRepository
import coil.ImageLoader
import coil.annotation.ExperimentalCoilApi
import com.nova.iptv.core.util.formatBytes
import com.nova.iptv.core.util.newId
import com.nova.iptv.data.backup.BackupManager
import com.nova.iptv.data.local.media.LocalMediaRepository
import java.io.File
import com.nova.iptv.data.billing.PremiumActionGate
import com.nova.iptv.data.epg.EpgRefreshWorker
import com.nova.iptv.data.epg.EpgRepository
import com.nova.iptv.data.local.PasswordVault
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.core.perf.ProviderConnectionCoordinator
import com.nova.iptv.data.local.ParentalSettingsPolicy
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
import com.nova.iptv.ui.theme.LocalNovaPalette
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.Channel
import javax.inject.Inject

enum class SettingsSection { PLAYLISTS, APPEARANCE, GUIDE, PLAYER, PARENTAL, RECORDINGS, GENERAL }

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

    private val updateQueue = Channel<AppSettings>(Channel.CONFLATED)
    /** In-flight source *edits*, so two saves cannot race on the same playlist. */
    private val saveJobs = mutableMapOf<String, Job>()
    private val updateLock = Any()
    private var pendingSettings: AppSettings? = null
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
    val groups = activePlaylistId.flatMapLatest(playlists::groups)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(4_000), emptyList())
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

    init {
        viewModelScope.launch {
            for (snapshot in updateQueue) {
                settings.update { snapshot }
                synchronized(updateLock) {
                    if (pendingSettings == snapshot) pendingSettings = null
                }
            }
        }
    }

    fun update(t: (AppSettings) -> AppSettings) {
        // Settings changes can arrive faster than DataStore fsync on TV flash.
        // Merge into one newest complete snapshot instead of accumulating jobs.
        val snapshot = synchronized(updateLock) {
            t(pendingSettings ?: settings.settings.value).also { pendingSettings = it }
        }
        updateQueue.trySend(snapshot)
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

    fun delete(id: String) = viewModelScope.launch {
        importer.cancelRefresh(id)
        playlists.deletePlaylist(id)
    }

    fun savePlaylistSource(original: Playlist, draft: PlaylistSourceDraft) {
        if (saveJobs[original.id]?.isActive == true || importer.isRefreshing(original.id)) return
        lateinit var saveJob: Job
        saveJob = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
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
                            desired.username != original.username
                    com.nova.iptv.domain.model.PlaylistType.FILE -> false
                }
                if (!endpointChanged) {
                    playlists.upsertPlaylist(desired)
                    reconcileActiveSource(desired)
                    return@launch
                }

                val imported = when (original.type) {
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
                imported.onSuccess { refreshed ->
                    val persisted = playlists.getPlaylist(original.id) ?: refreshed
                    // The importer only knows provider values: re-apply what the user typed in the
                    // dialog (blank means "keep what the import resolved", e.g. an M3U header EPG).
                    playlists.upsertPlaylist(
                        persisted.copy(
                            name = desired.name,
                            userAgent = desired.userAgent.ifBlank { persisted.userAgent },
                            epgUrl = desired.epgUrl.ifBlank { persisted.epgUrl },
                            autoUpdate = desired.autoUpdate,
                            updateIntervalHours = desired.updateIntervalHours,
                            enabled = desired.enabled,
                            sortOrder = original.sortOrder,
                        ),
                    )
                    reconcileActiveSource(desired)
                }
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

    fun setPin(pin: String) = viewModelScope.launch { settings.setPin(pin) }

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
            onSuccess = { showBackupMessage(R.string.backup_restore_success) },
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
            onSuccess = { showBackupMessage(R.string.backup_restore_success) },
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
        onReset = { vm.update { AppSettings() } },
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
    SettingsSection.PARENTAL -> stringResource(R.string.sec_parental)
    SettingsSection.RECORDINGS -> stringResource(R.string.sec_recordings)
    SettingsSection.GENERAL -> stringResource(R.string.sec_general)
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
    var pinGate by remember { mutableStateOf(false) }
    var pinError by remember { mutableStateOf(false) }
    var setPinOpen by remember { mutableStateOf(false) }
    var epgUrl by remember { mutableStateOf("") }
    var epgPickerUnavailable by remember { mutableStateOf(false) }
    var confirmClearFavorites by remember { mutableStateOf(false) }
    var confirmClearHistory by remember { mutableStateOf(false) }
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
    val isTvDevice = remember(ctx) {
        ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    }
    fun isRealPicker(pkg: String, name: String): Boolean {
        val lowerPkg = pkg.lowercase()
        val lowerName = name.lowercase()
        return !lowerPkg.contains("frameworkpackagestubs") &&
            !lowerPkg.contains(".stub") &&
            !lowerPkg.contains("stubs") &&
            !lowerName.contains("stub")
    }
    val hasFolderPicker = remember(ctx, isTvDevice) {
        !isTvDevice && ctx.packageManager
            .queryIntentActivities(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), PackageManager.MATCH_DEFAULT_ONLY)
            .any { isRealPicker(it.activityInfo.packageName.orEmpty(), it.activityInfo.name.orEmpty()) }
    }
    val hasDocPicker = remember(ctx, isTvDevice) {
        if (isTvDevice) {
            false
        } else {
            val createIntent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/json"
            }
            val openIntent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
            }
            val canCreate = ctx.packageManager.queryIntentActivities(createIntent, PackageManager.MATCH_DEFAULT_ONLY)
                .any { isRealPicker(it.activityInfo.packageName.orEmpty(), it.activityInfo.name.orEmpty()) }
            val canOpen = ctx.packageManager.queryIntentActivities(openIntent, PackageManager.MATCH_DEFAULT_ONLY)
                .any { isRealPicker(it.activityInfo.packageName.orEmpty(), it.activityInfo.name.orEmpty()) }
            canCreate && canOpen
        }
    }
    fun hasEpgFilePicker(): Boolean {
        if (isTvDevice) return false
        return listOf("text/xml", "application/xml", "*/*").any { mimeType ->
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = mimeType
            }
            ctx.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
                .any { isRealPicker(it.activityInfo.packageName.orEmpty(), it.activityInfo.name.orEmpty()) }
        }
    }

    Column(Modifier.fillMaxSize().background(colors.background)) {
        NovaTopBar(settings.clock24h)
        Row(Modifier.weight(1f)) {
            TvLazyColumn(Modifier.width(240.dp).fillMaxHeight().padding(12.dp)) {
                items(SettingsSection.entries, key = { it.name }, contentType = { "settings-section" }) { sec ->
                    val label = sectionLabel(sec)
                    var focused by remember { mutableStateOf(false) }
                    val active = section == sec
                    val onTint = if (colors.isLight) Color(0xFF0B0E16) else Color.White
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .onFocusChanged { focused = it.isFocused }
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
                                } else section = sec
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
                        Text(
                            label,
                            color = if (focused) onTint else colors.onBackground,
                            fontSize = 14.sp,
                            fontWeight = if (active || focused) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                        )
                    }
                }
            }
            GlassPanel(Modifier.weight(1f).fillMaxHeight().padding(12.dp)) {
                // Long sections (Appearance, Player, Parental groups) overflow
                // the pane; focused rows now bring themselves into view.
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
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
                                onChange = onThemeChange,
                            )
                            Text(stringResource(R.string.accent_color), color = colors.muted, fontSize = 11.sp, letterSpacing = 1.2.sp)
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
                                            .glowBorderOnFocus(radius = 14.dp)
                                            .dpadClickable { onUpdate { s -> s.copy(accentArgb = argb) } },
                                    )
                                }
                            }
                            CycleRow(stringResource(R.string.list_style), ListStyle.entries.toList(), settings.listStyle) { onUpdate { s -> s.copy(listStyle = it) } }
                            CycleRow(stringResource(R.string.poster_size), PosterSize.entries.toList(), settings.posterSize) { onUpdate { s -> s.copy(posterSize = it) } }
                            ToggleRow(stringResource(R.string.show_numbers), settings.showNumbers) { onUpdate { s -> s.copy(showNumbers = it) } }
                            ToggleRow(stringResource(R.string.clock_24h), settings.clock24h) { onUpdate { s -> s.copy(clock24h = it) } }
                            CycleRow(stringResource(R.string.anim_speed), AnimSpeed.entries.toList(), settings.animSpeed) { onUpdate { s -> s.copy(animSpeed = it) } }
                            CycleRow(stringResource(R.string.font_scale), listOf(0.9f, 1.0f, 1.1f, 1.25f), settings.fontScale) { onUpdate { s -> s.copy(fontScale = it) } }
                            Spacer(Modifier.height(16.dp))
                            KeyRow(
                                label = stringResource(R.string.tmdb_key),
                                value = settings.tmdbKey,
                                onChange = { v -> onUpdate { s -> s.copy(tmdbKey = v.trim()) } },
                            )
                            Text(stringResource(R.string.tmdb_key_hint), color = colors.muted, fontSize = 11.sp)
                            Spacer(Modifier.height(8.dp))
                            KeyRow(
                                label = stringResource(R.string.omdb_key),
                                value = settings.omdbKey,
                                onChange = { v -> onUpdate { s -> s.copy(omdbKey = v.trim()) } },
                            )
                            Text(stringResource(R.string.omdb_key_hint), color = colors.muted, fontSize = 11.sp)
                            Spacer(Modifier.height(8.dp))
                            FocusButton(
                                label = stringResource(R.string.tmdb_fill),
                                onClick = onFillArtwork,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                stringResource(R.string.tmdb_fill_idle_hint),
                                color = colors.muted,
                                fontSize = 12.sp,
                                modifier = Modifier.fillMaxWidth(),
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
                        SettingsSection.GUIDE -> {
                            CycleRow(stringResource(R.string.guide_hours), listOf(2, 4, 6, 12), settings.epgHours) { onUpdate { s -> s.copy(epgHours = it) } }
                            CycleRow(stringResource(R.string.guide_row_height), EpgRowHeight.entries.toList(), settings.epgRowHeight) { onUpdate { s -> s.copy(epgRowHeight = it) } }
                            ToggleRow(stringResource(R.string.guide_grid_lines), settings.epgGridLines) { onUpdate { s -> s.copy(epgGridLines = it) } }
                            ToggleRow(stringResource(R.string.guide_preview), settings.preview) { onUpdate { s -> s.copy(preview = it) } }
                            ToggleRow(stringResource(R.string.guide_autoplay), settings.autoplayPreview) { onUpdate { s -> s.copy(autoplayPreview = it) } }
                            
                            Spacer(Modifier.height(24.dp))
                            Text(stringResource(R.string.sec_epg).uppercase(), color = colors.muted, fontSize = 11.sp, letterSpacing = 1.6.sp)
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
                            Text(stringResource(R.string.epg_source_hint), color = colors.muted, fontSize = 12.sp)
                            Spacer(Modifier.height(10.dp))
                            KeyRow(
                                label = stringResource(R.string.epg_source_url),
                                value = epgUrl,
                                onChange = { epgUrl = it },
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                FocusButton(
                                    label = stringResource(R.string.epg_source_add_url),
                                    onClick = {
                                        onAddEpgSource(epgUrl, "")
                                        if (epgUrl.startsWith("http://") || epgUrl.startsWith("https://")) epgUrl = ""
                                    },
                                )
                                Spacer(Modifier.width(8.dp))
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
                            Text(stringResource(R.string.epg_sources), color = colors.muted, fontSize = 11.sp, letterSpacing = 1.2.sp)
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
                            ToggleRow(stringResource(R.string.epg_update_start), settings.updateEpgOnStart) { onUpdate { s -> s.copy(updateEpgOnStart = it) } }
                            ToggleRow(stringResource(R.string.epg_update_playlist), settings.updateEpgOnPlaylistChange) { onUpdate { s -> s.copy(updateEpgOnPlaylistChange = it) } }
                            CycleRow(stringResource(R.string.epg_past_days), listOf(1, 2, 3, 7), settings.epgPastDays) { onUpdate { s -> s.copy(epgPastDays = it) } }
                            CycleRow(stringResource(R.string.epg_timeshift), listOf(-6, -3, 0, 1, 3, 6), settings.epgTimeShiftHours) { onUpdate { s -> s.copy(epgTimeShiftHours = it) } }
                            FocusButton(label = stringResource(R.string.epg_refresh_now), onClick = { onEpgNow(ctx) })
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
                        SettingsSection.PLAYER -> {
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
                            CycleRow(stringResource(R.string.player_overlay_timeout), listOf(3, 5, 8, 12), settings.overlayTimeoutSec) { onUpdate { s -> s.copy(overlayTimeoutSec = it) } }
                            CycleRow(stringResource(R.string.player_seek), listOf(5, 10, 15, 30), settings.seekStepSec) { onUpdate { s -> s.copy(seekStepSec = it) } }
                            CycleRow(stringResource(R.string.player_aspect), AspectMode.entries.toList(), settings.aspect) { onUpdate { s -> s.copy(aspect = it) } }
                            CycleRow(stringResource(R.string.player_sub_size), listOf(14, 18, 22, 28), settings.subtitleSize) { onUpdate { s -> s.copy(subtitleSize = it) } }
                            ToggleRow(stringResource(R.string.player_auto_next_episode), settings.autoPlayNextEpisode) { onUpdate { s -> s.copy(autoPlayNextEpisode = it) } }
                            ToggleRow(stringResource(R.string.tv_home_continue_watching), settings.tvHomeContinueWatching) {
                                onUpdate { s -> s.copy(tvHomeContinueWatching = it) }
                            }
                            Text(
                                stringResource(
                                    if (settings.parentalEnabled) R.string.tv_home_continue_watching_parental_hint
                                    else R.string.tv_home_continue_watching_hint,
                                ),
                                color = colors.muted,
                                fontSize = 12.sp,
                            )
                            CycleRow(
                                stringResource(R.string.subs_language),
                                com.nova.iptv.data.player.SubtitleLangs.codes,
                                settings.subtitleLanguage.ifBlank { "en" },
                                display = { com.nova.iptv.data.player.SubtitleLangs.label(it) },
                            ) { onUpdate { s -> s.copy(subtitleLanguage = it) } }
                            ToggleRow(stringResource(R.string.subs_auto), settings.openSubtitlesAuto) {
                                onUpdate { s -> s.copy(openSubtitlesAuto = it) }
                            }
                            Text(
                                stringResource(
                                    if (BuildConfig.OPENSUBTITLES_API_KEY.isNotBlank()) {
                                        R.string.opensubtitles_build_key_yes
                                    } else {
                                        R.string.opensubtitles_build_key_no
                                    },
                                ),
                                color = if (BuildConfig.OPENSUBTITLES_API_KEY.isNotBlank()) colors.muted else colors.accent,
                                fontSize = 12.sp,
                            )
                            KeyRow(
                                label = stringResource(R.string.opensubtitles_key),
                                value = settings.openSubtitlesKey,
                                onChange = { v -> onUpdate { s -> s.copy(openSubtitlesKey = v.trim()) } },
                            )
                            Text(stringResource(R.string.opensubtitles_key_hint), color = colors.muted, fontSize = 12.sp)
                            KeyRow(
                                label = stringResource(R.string.opensubtitles_user),
                                value = settings.openSubtitlesUser,
                                onChange = { v -> onUpdate { s -> s.copy(openSubtitlesUser = v.trim()) } },
                            )
                            KeyRow(
                                label = stringResource(R.string.opensubtitles_password),
                                value = settings.openSubtitlesPassword,
                                onChange = { v -> onUpdate { s -> s.copy(openSubtitlesPassword = v) } },
                                secret = true,
                            )
                            Text(stringResource(R.string.opensubtitles_account_hint), color = colors.muted, fontSize = 12.sp)
                            Spacer(Modifier.height(18.dp))
                            Text(
                                stringResource(R.string.remote_buttons_section),
                                color = colors.muted,
                                fontSize = 11.sp,
                                letterSpacing = 1.4.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(stringResource(R.string.remote_buttons_hint), color = colors.muted, fontSize = 12.sp)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                stringResource(R.string.remote_header_selection),
                                color = colors.accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            CycleRow(
                                stringResource(R.string.remote_button_ok_short),
                                RemoteButtonAction.entries.toList(),
                                settings.remoteOkShortAction,
                                display = { remoteActionLabels.getValue(it) },
                            ) { onUpdate { s -> s.copy(remoteOkShortAction = it) } }
                            CycleRow(
                                stringResource(R.string.remote_button_ok_long),
                                RemoteButtonAction.entries.toList(),
                                settings.remoteOkLongAction,
                                display = { remoteActionLabels.getValue(it) },
                            ) { onUpdate { s -> s.copy(remoteOkLongAction = it) } }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                stringResource(R.string.remote_header_dpad_live),
                                color = colors.accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            CycleRow(
                                stringResource(R.string.remote_button_up),
                                RemoteButtonAction.entries.toList(),
                                settings.remoteUpAction,
                                display = { remoteActionLabels.getValue(it) },
                            ) { onUpdate { s -> s.copy(remoteUpAction = it) } }
                            CycleRow(
                                stringResource(R.string.remote_button_down),
                                RemoteButtonAction.entries.toList(),
                                settings.remoteDownAction,
                                display = { remoteActionLabels.getValue(it) },
                            ) { onUpdate { s -> s.copy(remoteDownAction = it) } }
                            CycleRow(
                                stringResource(R.string.remote_button_left_live),
                                RemoteButtonAction.entries.toList(),
                                settings.remoteLeftLiveAction,
                                display = { remoteActionLabels.getValue(it) },
                            ) { onUpdate { s -> s.copy(remoteLeftLiveAction = it) } }
                            CycleRow(
                                stringResource(R.string.remote_button_right_live),
                                RemoteButtonAction.entries.toList(),
                                settings.remoteRightLiveAction,
                                display = { remoteActionLabels.getValue(it) },
                            ) { onUpdate { s -> s.copy(remoteRightLiveAction = it) } }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                stringResource(R.string.remote_header_dpad_vod),
                                color = colors.accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            CycleRow(
                                stringResource(R.string.remote_button_left_vod),
                                RemoteButtonAction.entries.toList(),
                                settings.remoteLeftVodAction,
                                display = { remoteActionLabels.getValue(it) },
                            ) { onUpdate { s -> s.copy(remoteLeftVodAction = it) } }
                            CycleRow(
                                stringResource(R.string.remote_button_right_vod),
                                RemoteButtonAction.entries.toList(),
                                settings.remoteRightVodAction,
                                display = { remoteActionLabels.getValue(it) },
                            ) { onUpdate { s -> s.copy(remoteRightVodAction = it) } }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                stringResource(R.string.remote_header_menu_color),
                                color = colors.accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            CycleRow(
                                stringResource(R.string.remote_button_menu),
                                RemoteButtonAction.entries.toList(),
                                settings.remoteMenuAction,
                                display = { remoteActionLabels.getValue(it) },
                            ) { onUpdate { s -> s.copy(remoteMenuAction = it) } }
                            CycleRow(
                                stringResource(R.string.remote_button_red),
                                RemoteButtonAction.entries.toList(),
                                settings.remoteRedAction,
                                display = { remoteActionLabels.getValue(it) },
                            ) { onUpdate { s -> s.copy(remoteRedAction = it) } }
                            CycleRow(
                                stringResource(R.string.remote_button_green),
                                RemoteButtonAction.entries.toList(),
                                settings.remoteGreenAction,
                                display = { remoteActionLabels.getValue(it) },
                            ) { onUpdate { s -> s.copy(remoteGreenAction = it) } }
                            CycleRow(
                                stringResource(R.string.remote_button_yellow),
                                RemoteButtonAction.entries.toList(),
                                settings.remoteYellowAction,
                                display = { remoteActionLabels.getValue(it) },
                            ) { onUpdate { s -> s.copy(remoteYellowAction = it) } }
                            CycleRow(
                                stringResource(R.string.remote_button_blue),
                                RemoteButtonAction.entries.toList(),
                                settings.remoteBlueAction,
                                display = { remoteActionLabels.getValue(it) },
                            ) { onUpdate { s -> s.copy(remoteBlueAction = it) } }
                            Spacer(Modifier.height(18.dp))
                            Text(
                                stringResource(R.string.player_live_section),
                                color = colors.muted,
                                fontSize = 11.sp,
                                letterSpacing = 1.4.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(8.dp))
                            CycleRow(
                                stringResource(R.string.player_live_buffer),
                                listOf(BufferSize.SMALL, BufferSize.MEDIUM, BufferSize.LARGE),
                                settings.liveBufferSize,
                            ) { onUpdate { s -> s.copy(liveBufferSize = it) } }
                            ToggleRow(stringResource(R.string.player_live_afr), settings.liveAfr) { onUpdate { s -> s.copy(liveAfr = it) } }
                            ToggleRow(stringResource(R.string.player_live_tunnel), settings.liveTunneling) { onUpdate { s -> s.copy(liveTunneling = it) } }
                            val liveDelayAuto = stringResource(R.string.live_delay_auto)
                            CycleRow(
                                stringResource(R.string.player_live_delay),
                                listOf(0, 1500, 3000, 5000),
                                settings.liveTargetOffsetMs,
                                display = {
                                    when (it) {
                                        0 -> liveDelayAuto
                                        1500 -> "1.5s"
                                        3000 -> "3s"
                                        5000 -> "5s"
                                        else -> "${it}ms"
                                    }
                                },
                            ) { onUpdate { s -> s.copy(liveTargetOffsetMs = it) } }
                            Spacer(Modifier.height(18.dp))
                            Text(
                                stringResource(R.string.player_vod_section),
                                color = colors.muted,
                                fontSize = 11.sp,
                                letterSpacing = 1.4.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(8.dp))
                            CycleRow(
                                stringResource(R.string.player_vod_buffer),
                                listOf(BufferSize.SMALL, BufferSize.MEDIUM, BufferSize.LARGE),
                                settings.bufferSize,
                            ) { onUpdate { s -> s.copy(bufferSize = it) } }
                            ToggleRow(stringResource(R.string.player_vod_afr), settings.afr) { onUpdate { s -> s.copy(afr = it) } }
                            ToggleRow(stringResource(R.string.player_vod_tunnel), settings.vodTunneling) { onUpdate { s -> s.copy(vodTunneling = it) } }
                            Text(stringResource(R.string.player_tunnel_hint), color = colors.muted, fontSize = 12.sp)
                            Spacer(Modifier.height(18.dp))
                            ToggleRow(stringResource(R.string.player_external_vod_only), settings.externalPlayerVodOnly) {
                                onUpdate { s -> s.copy(externalPlayerVodOnly = it) }
                            }
                            KeyRow(
                                label = stringResource(R.string.player_external_pkg),
                                value = settings.externalPlayerPackage,
                                onChange = { v -> onUpdate { s -> s.copy(externalPlayerPackage = v.trim()) } },
                            )
                            Text(stringResource(R.string.player_external_pkg_hint), color = colors.muted, fontSize = 12.sp)
                        }
                        SettingsSection.PARENTAL -> {
                            ToggleRow(stringResource(R.string.parental_enable), settings.parentalEnabled) { enabled ->
                                if (enabled && settings.parentalPinHash.isBlank()) {
                                    setPinOpen = true
                                } else {
                                    onUpdate { s -> s.copy(parentalEnabled = enabled) }
                                }
                            }
                            FocusButton(
                                label = stringResource(
                                    if (settings.parentalPinHash.isBlank()) R.string.parental_set else R.string.parental_change,
                                ),
                                onClick = { setPinOpen = true },
                            )
                            Text(stringResource(R.string.parental_locked_groups), color = colors.muted, fontSize = 12.sp)
                            groups.forEach { group ->
                                ToggleRow(group, group in settings.lockedGroups) { locked ->
                                    onUpdate { s ->
                                        s.copy(lockedGroups = if (locked) s.lockedGroups + group else s.lockedGroups - group)
                                    }
                                }
                            }
                        }
                        SettingsSection.RECORDINGS -> {
                            FocusButton(
                                label = stringResource(if (hasFolderPicker) R.string.rec_pick_folder else R.string.rec_use_app_folder),
                                onClick = {
                                    if (hasFolderPicker) tree.launch(null)
                                    else onUpdate { s -> s.copy(recTreeUri = "") }
                                },
                            )
                            Text(
                                stringResource(
                                    when {
                                        settings.recTreeUri.isNotBlank() -> R.string.rec_external_folder_selected
                                        hasFolderPicker -> R.string.rec_app_folder_selected
                                        else -> R.string.rec_folder_picker_unavailable
                                    },
                                ),
                                color = colors.muted,
                                fontSize = 12.sp,
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                stringResource(R.string.rec_storage_title),
                                color = colors.onBackground,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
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
                                fontSize = 12.sp,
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
                                    .padding(end = 12.dp),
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
                                    fontSize = 12.sp,
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            CycleRow(stringResource(R.string.rec_padding), listOf(0, 1, 3, 5, 10), settings.recPaddingMin) { onUpdate { s -> s.copy(recPaddingMin = it) } }
                            ToggleRow(stringResource(R.string.rec_delete_watched), settings.recDeleteWatched) { onUpdate { s -> s.copy(recDeleteWatched = it) } }
                            Text(stringResource(R.string.rec_delete_watched_summary), color = colors.muted, fontSize = 12.sp)
                            Text(stringResource(R.string.rec_quality_note), color = colors.muted, fontSize = 13.sp)
                            Text(stringResource(R.string.rec_concurrent_note), color = colors.muted, fontSize = 13.sp)
                        }
                        SettingsSection.GENERAL -> {
                            CycleRow(stringResource(R.string.startup_mode), StartupMode.entries.toList(), settings.startupMode) { onUpdate { s -> s.copy(startupMode = it) } }
                            FocusButton(
                                label = stringResource(R.string.backup_export),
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
                            )
                            FocusButton(
                                label = stringResource(R.string.backup_import),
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
                            )
                            FocusButton(label = stringResource(R.string.clear_cache), onClick = onClearCaches)
                            FocusButton(label = stringResource(R.string.clear_favorites), onClick = { confirmClearFavorites = true })
                            FocusButton(label = stringResource(R.string.clear_history), onClick = { confirmClearHistory = true })
                            FocusButton(label = stringResource(R.string.reset_settings), onClick = onReset)
                            
                            Spacer(Modifier.height(24.dp))
                            Text(stringResource(R.string.sec_subscription).uppercase(), color = colors.muted, fontSize = 11.sp, letterSpacing = 1.6.sp)
                            Spacer(Modifier.height(8.dp))
                            
                            Text(
                                stringResource(R.string.subscription_settings_description),
                                color = colors.muted,
                                fontSize = 14.sp,
                            )
                            Spacer(Modifier.height(12.dp))
                            FocusButton(
                                label = stringResource(R.string.subscription_open),
                                onClick = onSubscription,
                            )
                            
                            Spacer(Modifier.height(24.dp))
                            Text(stringResource(R.string.sec_about).uppercase(), color = colors.muted, fontSize = 11.sp, letterSpacing = 1.6.sp)
                            Spacer(Modifier.height(8.dp))
                            
                            Text(stringResource(R.string.about_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE), color = colors.onBackground, fontSize = 16.sp)
                            Spacer(Modifier.height(8.dp))
                            Text(stringResource(R.string.about_player_only), color = colors.muted, fontSize = 14.sp)
                            Spacer(Modifier.height(8.dp))
                            Text(stringResource(R.string.about_tmdb), color = colors.muted, fontSize = 12.sp)
                            Spacer(Modifier.height(8.dp))
                            val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                            val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
                            Text(stringResource(R.string.about_memory_status, formatBytes(mi.totalMem), LowRam.isLowRam), color = colors.muted, fontSize = 13.sp)
                            Spacer(Modifier.height(12.dp))
                            FocusButton(label = stringResource(R.string.about_privacy), onClick = {
                                runCatching {
                                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ctx.getString(R.string.privacy_url))))
                                }
                            })
                            Spacer(Modifier.height(8.dp))
                            FocusButton(label = stringResource(R.string.about_terms), onClick = {
                                runCatching {
                                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ctx.getString(R.string.terms_url))))
                                }
                            })
                            Spacer(Modifier.height(8.dp))
                            FocusButton(label = stringResource(R.string.about_feedback), onClick = {
                                runCatching {
                                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ctx.getString(R.string.feedback_url))))
                                }
                            })
                            Spacer(Modifier.height(8.dp))
                            FocusButton(label = stringResource(R.string.about_diagnostics), onClick = onDiagnostics)
                        }
                    }
                }
            }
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
    androidx.compose.runtime.LaunchedEffect(refresh) { snap = vm.diagnostics() }
    val colors = LocalNovaPalette.current
    Column(Modifier.fillMaxSize().background(colors.background).padding(28.dp)) {
        NovaTopBar(true)
        Text(stringResource(R.string.sec_diagnostics), color = colors.onBackground, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Box(Modifier.width(26.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(colors.accent))
        Spacer(Modifier.height(16.dp))
        val s = snap
        if (s == null) {
            Text("…", color = colors.muted)
        } else {
            GlassPanel(Modifier.fillMaxWidth()) {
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
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        FocusButton(label = stringResource(R.string.action_refresh), onClick = { refresh++ })
        FocusButton(label = stringResource(R.string.cd_back), onClick = onBack)
    }
}
