package com.nova.iptv.ui.multiview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.cachedIn
import androidx.paging.filter
import com.nova.iptv.core.perf.ConnectionLease
import com.nova.iptv.core.perf.ConnectionSource
import com.nova.iptv.core.perf.LeaseAcquireResult
import com.nova.iptv.core.perf.ProviderConnectionCoordinator
import com.nova.iptv.core.perf.ProviderConnectionPolicy
import com.nova.iptv.core.util.ActivePlaylistPolicy
import com.nova.iptv.data.player.PlayerManager
import com.nova.iptv.data.player.StreamResolver
import com.nova.iptv.data.playlist.PlaylistRepository
import com.nova.iptv.domain.contract.SettingsAccess
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.PlaylistType
import com.nova.iptv.ui.mobile.parental.MobileParentalPolicy
import com.nova.iptv.ui.mobile.parental.asLockSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

@HiltViewModel
class MultiViewViewModel @Inject constructor(
    val playerManager: PlayerManager,
    private val playlists: PlaylistRepository,
    private val settings: SettingsAccess,
    private val coordinator: ProviderConnectionCoordinator,
    private val streamResolver: StreamResolver,
) : ViewModel() {
    private val playlistId = combine(settings.settings, playlists.browsingScopes()) { current, available ->
        com.nova.iptv.core.util.ActivePlaylistPolicy.resolve(current.lastPlaylistId, available.map { it.id })
    }
        .distinctUntilChanged()
    private val pickerQuery = MutableStateFlow("")
    val pickerQueryState = pickerQuery
    private val pickerGroup = MutableStateFlow("all")
    val pickerGroupState = pickerGroup
    val favorites = combine(
        playlistId.flatMapLatest(playlists::favorites),
        settings.settings,
    ) { list, current ->
        val lock = current.asLockSettings()
        list.filterNot { MobileParentalPolicy.isLocked(it, lock) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(4_000), emptyList())
    private val _tileChannels = MutableStateFlow<List<Channel?>>(List(4) { null })
    val tileChannels = _tileChannels
    private val _layout = MutableStateFlow(2)
    val layout = _layout
    /** Provider-reported value shown as advice; it never blocks playback. */
    val providerReportedLimit = combine(playlistId, settings.providerConnectionLimits) { id, limits ->
        limits.reportedFor(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(4_000), null)
    /** Only an explicit user override may cap simultaneous tiles. */
    val providerEnforcedLimit = combine(playlistId, settings.providerConnectionLimits) { id, limits ->
        limits.enforcedFor(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(4_000), null)
    val channelGroups = combine(
        playlistId.flatMapLatest(playlists::channelGroups),
        settings.settings,
    ) { groups, current ->
        if (!current.parentalEnabled) groups
        else groups.filterNot { it.name in current.lockedGroups }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(4_000), emptyList())
    val allChannels = combine(playlistId, pickerGroup, pickerQuery, settings.settings) { id, group, query, current ->
        val safeGroup = if (current.parentalEnabled && group in current.lockedGroups) "all" else group
        Triple(id, safeGroup, query) to current.asLockSettings()
    }.flatMapLatest { (params, lock) ->
        val (id, group, query) = params
        playlists.pagedChannels(id, group, query).map { page ->
            if (!lock.parentalEnabled) page
            else page.filter { ch -> !MobileParentalPolicy.isLocked(ch, lock) }
        }
    }.cachedIn(viewModelScope)
    val clock24h = settings.settings

    init {
        viewModelScope.launch {
            val saved = settings.settings.first()
            val lock = saved.asLockSettings()
            val activeId = playlistId.first { it.isNotBlank() }
            _layout.value = ProviderConnectionPolicy.layoutFor(
                requested = saved.multiViewLayout,
                enforcedLimit = settings.providerConnectionLimits.value.enforcedFor(activeId),
            )
            val savedIds = if (saved.multiViewPlaylistId == activeId) {
                listOf(
                    saved.multiViewChannel1Id,
                    saved.multiViewChannel2Id,
                    saved.multiViewChannel3Id,
                    saved.multiViewChannel4Id,
                )
            } else emptyList()
            val restored = savedIds.map { id ->
                id.takeIf(String::isNotBlank)
                    ?.let { playlists.getChannel(it) }
                    ?.takeUnless { MobileParentalPolicy.isLocked(it, lock) }
            }
            if (restored.any { it != null }) {
                _tileChannels.value = MultiViewInitialTilesPolicy.selectInitialTiles(
                    restored = restored,
                    favorites = emptyList(),
                    fallbackChannels = emptyList(),
                )
            } else {
                val favs = playlists.favorites(activeId).first()
                    .filterNot { MobileParentalPolicy.isLocked(it, lock) }
                val fallback = if (favs.isNotEmpty()) {
                    emptyList()
                } else {
                    playlists.snapshotChannelsLimited(activeId, 24)
                        .filterNot { MobileParentalPolicy.isLocked(it, lock) }
                }
                if (_tileChannels.value.all { it == null }) {
                    _tileChannels.value = MultiViewInitialTilesPolicy.selectInitialTiles(
                        restored = emptyList(),
                        favorites = favs,
                        fallbackChannels = fallback,
                    )
                }
            }
        }
        viewModelScope.launch {
            providerEnforcedLimit.collect { limit ->
                val allowed = ProviderConnectionPolicy.layoutFor(_layout.value, limit)
                if (allowed != _layout.value) setLayout(allowed)
            }
        }
    }

    fun setPickerQuery(value: String) {
        pickerQuery.value = value
    }

    fun setPickerGroup(value: String) {
        pickerGroup.value = value
    }

    /**
     * Resolve a tile's playable stream URL. For Stalker portals this hits the portal and can throw —
     * callers must treat failure as a tile error and **not** fall back to the raw CMD string, which
     * is not a network URL (PlayerViewModel already fails closed the same way).
     */
    suspend fun resolvePlaybackChannel(channel: Channel): Channel {
        val resolved = playlists.resolveMultiViewChannel(channel)
        val playlist = playlists.getPlaylist(resolved.playlistId)
        if (playlist?.type == PlaylistType.STALKER) {
            val streamUrl = streamResolver.resolveUrl(playlist, resolved.streamUrl)
            return resolved.copy(streamUrl = streamUrl)
        }
        return resolved
    }

    suspend fun invalidateStalkerCaches(channel: Channel) {
        val playlist = playlists.getPlaylist(channel.playlistId) ?: return
        if (playlist.type == PlaylistType.STALKER) {
            streamResolver.invalidateStalkerCaches(playlist)
        }
    }

    /**
     * Invalidates any stale Stalker portal session/token for [channel] and resolves a fresh
     * playable [Channel] via [resolvePlaybackChannel] (including Multi-View lower-bitrate sibling
     * resolution and Stalker `create_link`). Throws if Stalker link creation fails so callers fail
     * closed instead of passing raw `ffrt` CMD strings to ExoPlayer.
     */
    suspend fun retryPlaybackChannel(channel: Channel): Channel {
        invalidateStalkerCaches(channel)
        return resolvePlaybackChannel(channel)
    }

    fun selectTile(index: Int, channel: Channel) {
        if (index !in 0..3) return
        _tileChannels.value = _tileChannels.value.toMutableList().also { it[index] = channel }
        persistTiles(channel.playlistId)
    }

    fun clearTile(index: Int) {
        if (index !in 0..3) return
        _tileChannels.value = _tileChannels.value.toMutableList().also { it[index] = null }
        persistTiles()
        viewModelScope.launch { releaseTileLease(index) }
    }

    fun swapTile(index: Int) {
        if (index !in 0..3) return
        val other = if (index % 2 == 0) index + 1 else index - 1
        _tileChannels.value = _tileChannels.value.toMutableList().also {
            val held = it[index]
            it[index] = it[other]
            it[other] = held
        }
        persistTiles()
    }

    fun setLayout(value: Int) {
        _layout.value = ProviderConnectionPolicy.layoutFor(value, providerEnforcedLimit.value)
        viewModelScope.launch {
            settings.update { it.copy(multiViewLayout = _layout.value) }
        }
    }

    private fun persistTiles(playlistId: String = settings.settings.value.lastPlaylistId) {
        val ids = _tileChannels.value.map { it?.id.orEmpty() }
        viewModelScope.launch {
            settings.update { current ->
                current.copy(
                    multiViewPlaylistId = playlistId,
                    multiViewChannel1Id = ids[0],
                    multiViewChannel2Id = ids[1],
                    multiViewChannel3Id = ids[2],
                    multiViewChannel4Id = ids[3],
                )
            }
        }
    }

    private val tileLeases = ConcurrentHashMap<Int, ConnectionLease>()

    suspend fun acquireTileLease(index: Int, channel: Channel): LeaseAcquireResult {
        releaseTileLease(index)
        val result = coordinator.acquire(
            playlistId = channel.playlistId,
            source = ConnectionSource.MULTIVIEW_TILE,
            channelId = channel.id,
            label = channel.name,
        )
        if (result is LeaseAcquireResult.Granted || result is LeaseAcquireResult.Warning) {
            result.lease?.let { tileLeases[index] = it }
        }
        return result
    }

    suspend fun releaseTileLease(index: Int) {
        tileLeases.remove(index)?.let { coordinator.release(it) }
    }

    /**
     * Releases every tile lease without relying on the caller's scope. The screen calls this from
     * `onDispose`, where its composition scope is cancelled before a launched coroutine runs; the
     * leases leave [tileLeases] at once so a later re-acquire cannot overwrite (and leak) them.
     */
    fun releaseAllTileLeasesDetached() {
        val leases = tileLeases.keys.toList().mapNotNull { tileLeases.remove(it) }
        if (leases.isEmpty()) return
        @OptIn(kotlinx.coroutines.DelicateCoroutinesApi::class)
        kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.IO + kotlinx.coroutines.NonCancellable) {
            leases.forEach { coordinator.release(it) }
        }
    }

    override fun onCleared() {
        super.onCleared()
        releaseAllTileLeasesDetached()
    }
}

internal object MultiViewInitialTilesPolicy {
    fun selectInitialTiles(
        restored: List<Channel?>,
        favorites: List<Channel>,
        fallbackChannels: List<Channel>,
        tileCount: Int = 4,
    ): List<Channel?> {
        if (restored.any { it != null }) {
            return List(tileCount) { restored.getOrNull(it) }
        }
        val source = if (favorites.isNotEmpty()) favorites else fallbackChannels
        return List(tileCount) { source.getOrNull(it) }
    }
}

