package com.nova.iptv.ui.player

import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.PlaylistType
import kotlinx.coroutines.CancellationException

internal sealed interface PlayerRetryAction {
    data class RebindStalker(val playlist: Playlist) : PlayerRetryAction
    data object RetryPlayer : PlayerRetryAction
    data object Unavailable : PlayerRetryAction
    data object Ignore : PlayerRetryAction
}

/**
 * Select Retry using the requested target's channel, never the last successfully played channel.
 * The lookup can suspend: a newer bind (or leaving the player) must make its result obsolete.
 */
internal object PlayerRetryPolicy {
    suspend fun select(
        targetChannelId: String?,
        playlistForChannel: suspend (String) -> Playlist?,
        isCurrent: () -> Boolean,
    ): PlayerRetryAction {
        if (!isCurrent()) return PlayerRetryAction.Ignore
        if (targetChannelId.isNullOrBlank()) return PlayerRetryAction.RetryPlayer

        val playlist = try {
            playlistForChannel(targetChannelId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Do not replay an old player target when the requested source cannot be loaded.
            return if (isCurrent()) PlayerRetryAction.Unavailable else PlayerRetryAction.Ignore
        }
        if (!isCurrent()) return PlayerRetryAction.Ignore
        return when {
            playlist == null -> PlayerRetryAction.Unavailable
            playlist.type == PlaylistType.STALKER -> PlayerRetryAction.RebindStalker(playlist)
            else -> PlayerRetryAction.RetryPlayer
        }
    }
}
