package com.nova.iptv.data.playlist

import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.PlaylistType
import com.nova.iptv.domain.model.isXtreamLike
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
    /**
     * Settings the user chose must survive a resync.
     *
     * An import always writes what the provider can tell it (guide URL, user agent for Xtream) and
     * knows nothing about local choices, so a resync used to reset a custom user agent or a custom
     * guide URL by accident — which breaks providers that require a specific user agent and hides
     * the user's own XMLTV source.
     */
    fun preserve(imported: Playlist, existing: Playlist?): Playlist {
        if (existing == null) return imported
        return imported.copy(
            referrer = existing.referrer.ifBlank { imported.referrer },
            autoUpdate = existing.autoUpdate,
            updateIntervalHours = existing.updateIntervalHours,
            enabled = existing.enabled,
            sortOrder = existing.sortOrder,
            userAgent = preservedUserAgent(imported, existing),
            epgUrl = preservedEpgUrl(imported, existing),
        )
    }

    /**
     * Playlists whose import cannot see a user agent (Xtream, 1-Stream, Stalker) store
     * [Playlist.DEFAULT_UA], which must not wipe one the source editor set.
     */
    private fun preservedUserAgent(imported: Playlist, existing: Playlist): String = when {
        imported.userAgent.isBlank() -> existing.userAgent.ifBlank { Playlist.DEFAULT_UA }
        imported.userAgent == Playlist.DEFAULT_UA && existing.userAgent.isNotBlank() -> existing.userAgent
        else -> imported.userAgent
    }

    /**
     * Xtream-like imports always rewrite the guide URL to the provider default. A guide URL the
     * user typed is kept — only the provider default (or a blank row) follows the provider.
     */
    private fun preservedEpgUrl(imported: Playlist, existing: Playlist): String {
        if (!existing.type.isXtreamLike || existing.epgUrl.isBlank()) return imported.epgUrl
        val providerDefault = XtreamUrls.xmltvStored(XtreamUrls.portalRoot(existing.url))
        return if (providerDefault.isBlank() || existing.epgUrl == providerDefault) {
            imported.epgUrl
        } else {
            existing.epgUrl
        }
    }
}
