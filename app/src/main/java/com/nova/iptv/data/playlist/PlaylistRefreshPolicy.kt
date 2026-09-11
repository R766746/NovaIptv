package com.nova.iptv.data.playlist

import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.PlaylistType
import java.util.concurrent.TimeUnit

internal enum class PlaylistRefreshScope { REMOTE, LOCAL }

internal object PlaylistRefreshPolicy {
    const val COORDINATOR_INTERVAL_HOURS = 1L
    const val MAX_RUN_ATTEMPTS = 3

    fun isDue(playlist: Playlist, nowMillis: Long): Boolean {
        if (!playlist.enabled || !playlist.autoUpdate) return false
        if (playlist.lastUpdate <= 0L) return true

        val intervalMillis = TimeUnit.HOURS.toMillis(
            playlist.updateIntervalHours.coerceAtLeast(1).toLong(),
        )
        return nowMillis - playlist.lastUpdate >= intervalMillis
    }

    fun matchesScope(playlist: Playlist, scope: PlaylistRefreshScope): Boolean = when (scope) {
        PlaylistRefreshScope.LOCAL -> playlist.type == PlaylistType.FILE
        PlaylistRefreshScope.REMOTE -> playlist.type != PlaylistType.FILE
    }

    fun shouldRetry(failureCount: Int, runAttemptCount: Int): Boolean =
        failureCount > 0 && runAttemptCount + 1 < MAX_RUN_ATTEMPTS

    fun isForcedForAttempt(
        force: Boolean,
        runAttemptCount: Int,
        lastUpdate: Long,
        forceRequestedAt: Long,
    ): Boolean = force && (runAttemptCount == 0 || lastUpdate < forceRequestedAt)
}

internal object PlaylistImportSettingsPolicy {
    fun preserve(imported: Playlist, existing: Playlist?): Playlist = imported.copy(
        referrer = existing?.referrer ?: imported.referrer,
        autoUpdate = existing?.autoUpdate ?: imported.autoUpdate,
        updateIntervalHours = existing?.updateIntervalHours ?: imported.updateIntervalHours,
        enabled = existing?.enabled ?: imported.enabled,
        sortOrder = existing?.sortOrder ?: imported.sortOrder,
    )
}
