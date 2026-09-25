package com.nova.iptv.ui.multiview
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import com.nova.iptv.ui.components.TvTextField
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.activity.compose.BackHandler
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.cachedIn
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.media3.common.Player
import androidx.tv.material3.Text
import androidx.tv.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import com.nova.iptv.R
import com.nova.iptv.core.perf.ConnectionLease
import com.nova.iptv.core.perf.ConnectionSource
import com.nova.iptv.core.perf.LeaseAcquireResult
import com.nova.iptv.core.perf.MultiViewPlaybackPolicy
import com.nova.iptv.domain.contract.SettingsAccess
import com.nova.iptv.core.perf.ProviderConnectionCoordinator
import com.nova.iptv.core.perf.ProviderConnectionPolicy
import com.nova.iptv.data.player.PlayerManager
import com.nova.iptv.data.player.StreamResolver
import com.nova.iptv.data.player.headersFor
import com.nova.iptv.data.playlist.PlaylistRepository
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.PlaylistType
import com.nova.iptv.nav.PlayTarget
import com.nova.iptv.nav.TvLazyColumn
import com.nova.iptv.nav.dpadClickable
import com.nova.iptv.nav.glowBorderOnFocus
import com.nova.iptv.ui.components.FocusButton
import com.nova.iptv.ui.components.NovaTopBar
import com.nova.iptv.ui.theme.LocalNovaPalette
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.delay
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
    val favorites = playlistId.flatMapLatest {
        playlists.favorites(it)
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
    val channelGroups = playlistId
        .flatMapLatest(playlists::channelGroups)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(4_000), emptyList())
    val allChannels = combine(playlistId, pickerGroup, pickerQuery) { id, group, query -> Triple(id, group, query) }
        .flatMapLatest { (id, group, query) -> playlists.pagedChannels(id, group, query) }
        .cachedIn(viewModelScope)
    val clock24h = settings.settings

    init {
        viewModelScope.launch {
            val saved = settings.settings.first()
            val activeId = playlistId.first()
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
            val restored = savedIds.map { id -> id.takeIf(String::isNotBlank)?.let { playlists.getChannel(it) } }
            if (restored.any { it != null }) {
                _tileChannels.value = List(4) { restored.getOrNull(it) }
            } else {
                val initial = favorites.filter { it.isNotEmpty() }.first().take(4)
                if (_tileChannels.value.all { it == null }) {
                    _tileChannels.value = List(4) { initial.getOrNull(it) }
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

    private val tileLeases = mutableMapOf<Int, ConnectionLease>()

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

    suspend fun releaseAllTileLeases() {
        val leases = tileLeases.values.toList()
        tileLeases.clear()
        leases.forEach { coordinator.release(it) }
    }

    override fun onCleared() {
        super.onCleared()
        val leases = tileLeases.values.toList()
        tileLeases.clear()
        @OptIn(kotlinx.coroutines.DelicateCoroutinesApi::class)
        kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.IO + kotlinx.coroutines.NonCancellable) {
            leases.forEach { coordinator.release(it) }
        }
    }
}

