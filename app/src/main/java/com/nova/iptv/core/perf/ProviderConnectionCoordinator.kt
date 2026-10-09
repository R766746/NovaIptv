package com.nova.iptv.core.perf

import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.domain.model.ProviderConnectionLimits
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

enum class ConnectionSource {
    FULLSCREEN_PLAYBACK,
    MULTIVIEW_TILE,
    BACKGROUND_RECORDING,
    PREVIEW,
}

data class ConnectionLease(
    val leaseId: String,
    val playlistId: String,
    val source: ConnectionSource,
    val channelId: String,
    val label: String,
    val acquiredAtMs: Long = System.currentTimeMillis(),
)

sealed interface LeaseAcquireResult {
    val lease: ConnectionLease?

    data class Granted(override val lease: ConnectionLease) : LeaseAcquireResult

    data class Warning(
        override val lease: ConnectionLease,
        val limit: Int,
        val activeCount: Int,
        val activeLeases: List<ConnectionLease>,
    ) : LeaseAcquireResult

    data class Denied(
        val limit: Int,
        val activeCount: Int,
        val activeLeases: List<ConnectionLease>,
    ) : LeaseAcquireResult {
        override val lease: ConnectionLease? = null
    }
}

/**
 * Thread-safe central coordinator for provider stream leases across Fullscreen Playback,
 * Multi-View tiles, and Background Recordings.
 *
 * Prevents provider-side stream bans and dropped connections by tracking active connections
 * per playlist, respecting user-enforced limits, and issuing advisory warnings when
 * provider-reported limits are exceeded.
 */
@Singleton
class ProviderConnectionCoordinator(
    private val limitsSupplier: () -> ProviderConnectionLimits,
) {
    @Inject
    constructor(settings: SettingsRepository) : this(
        limitsSupplier = { settings.providerConnectionLimits.value },
    )
    private val mutex = Mutex()
    private val _leases = MutableStateFlow<Map<String, List<ConnectionLease>>>(emptyMap())
    val activeLeases: StateFlow<Map<String, List<ConnectionLease>>> = _leases.asStateFlow()

    suspend fun acquire(
        playlistId: String,
        source: ConnectionSource,
        channelId: String,
        label: String,
        force: Boolean = false,
    ): LeaseAcquireResult = mutex.withLock {
        val safePlaylistId = playlistId.trim()
        if (safePlaylistId.isBlank()) {
            val unmanagedLease = ConnectionLease(
                leaseId = UUID.randomUUID().toString(),
                playlistId = "",
                source = source,
                channelId = channelId,
                label = label,
            )
            return@withLock LeaseAcquireResult.Granted(unmanagedLease)
        }

        val limits = limitsSupplier()
        val manualLimit = limits.manualFor(safePlaylistId)
        val effectiveLimit = limits.effectiveFor(safePlaylistId)

        val currentList = _leases.value[safePlaylistId].orEmpty()
        val currentCount = currentList.size

        // If manual limit is set, and not forced, deny when hard limit reached
        if (!force && manualLimit != null && currentCount >= manualLimit) {
            return@withLock LeaseAcquireResult.Denied(
                limit = manualLimit,
                activeCount = currentCount,
                activeLeases = currentList,
            )
        }

        val lease = ConnectionLease(
            leaseId = UUID.randomUUID().toString(),
            playlistId = safePlaylistId,
            source = source,
            channelId = channelId,
            label = label,
        )
        val updated = currentList + lease
        _leases.value = _leases.value + (safePlaylistId to updated)

        // Check if advisory warning should be returned
        if (effectiveLimit != null && updated.size > effectiveLimit) {
            LeaseAcquireResult.Warning(
                lease = lease,
                limit = effectiveLimit,
                activeCount = updated.size,
                activeLeases = updated,
            )
        } else {
            LeaseAcquireResult.Granted(lease)
        }
    }

    suspend fun release(lease: ConnectionLease?) {
        if (lease == null || lease.playlistId.isBlank()) return
        release(lease.leaseId)
    }

    suspend fun release(leaseId: String) = mutex.withLock {
        if (leaseId.isBlank()) return@withLock
        val currentMap = _leases.value
        var changed = false
        val updatedMap = currentMap.mapValues { (_, leases) ->
            val filtered = leases.filterNot { it.leaseId == leaseId }
            if (filtered.size != leases.size) changed = true
            filtered
        }.filterValues { it.isNotEmpty() }

        if (changed) {
            _leases.value = updatedMap
        }
    }

    suspend fun releaseAllForPlaylist(playlistId: String) = mutex.withLock {
        if (playlistId.isBlank()) return@withLock
        if (playlistId in _leases.value) {
            _leases.value = _leases.value - playlistId
        }
    }

    fun activeCount(playlistId: String): Int {
        if (playlistId.isBlank()) return 0
        return _leases.value[playlistId]?.size ?: 0
    }

    fun leasesFor(playlistId: String): List<ConnectionLease> {
        if (playlistId.isBlank()) return emptyList()
        return _leases.value[playlistId].orEmpty()
    }
}
