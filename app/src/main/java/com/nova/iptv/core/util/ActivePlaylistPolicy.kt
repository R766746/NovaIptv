package com.nova.iptv.core.util

/** Resolves a durable playlist choice against the playlists that still exist. */
object ActivePlaylistPolicy {
    fun resolve(preferredId: String, availableIds: List<String>): String =
        preferredId.takeIf(availableIds::contains) ?: availableIds.firstOrNull().orEmpty()
}
