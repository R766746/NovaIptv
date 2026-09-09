package com.nova.iptv.data.recordings

import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** Process-local ownership signal for rows currently written by [RecordingService]. */
@Singleton
class RecordingSessionRegistry @Inject constructor() {
    private val activeIds = ConcurrentHashMap.newKeySet<String>()

    fun markActive(id: String) {
        activeIds += id
    }

    fun markInactive(id: String) {
        activeIds -= id
    }

    fun isActive(id: String): Boolean = id in activeIds
}

internal enum class RecordingOrphanAction { KEEP_ACTIVE, WAIT_FOR_STALE, FINALIZE }

internal object RecordingOrphanPolicy {
    const val HEARTBEAT_STALE_AFTER_MS = 30_000L

    fun action(sessionActive: Boolean, lastProgressAtMs: Long, nowMs: Long): RecordingOrphanAction = when {
        sessionActive -> RecordingOrphanAction.KEEP_ACTIVE
        lastProgressAtMs > 0L && nowMs - lastProgressAtMs < HEARTBEAT_STALE_AFTER_MS ->
            RecordingOrphanAction.WAIT_FOR_STALE
        else -> RecordingOrphanAction.FINALIZE
    }

    fun retryAfterMs(lastProgressAtMs: Long, nowMs: Long): Long =
        (lastProgressAtMs + HEARTBEAT_STALE_AFTER_MS - nowMs).coerceAtLeast(1_000L)
}
