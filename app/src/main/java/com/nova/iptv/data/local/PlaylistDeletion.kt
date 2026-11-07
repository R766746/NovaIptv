package com.nova.iptv.data.local

import androidx.room.withTransaction
import com.nova.iptv.data.playlist.XtreamUrls

/**
 * Deletes every database row that belongs to playlist [playlistId], atomically.
 *
 * Lives here, not in PlaylistRepositoryImpl, so an in-memory database test
 * (`PlaylistDeletionTest`) can check it covers every table without constructing the repository.
 * Non-database side effects (password vault, scheduled recording triggers, settings) remain the
 * repository's job.
 *
 * Only playlist_library_sources has a cascading foreign key to playlists (plan item C3 chose not
 * to add more: Room does not order chunked bulk imports to satisfy them). Every other table that
 * stores a playlistId, or a channelId belonging to one, is cleared explicitly below. Order
 * matters: queries that find the playlist's channels through `channels` must run before
 * `channels().deleteByPlaylist`.
 *
 * Playlist *refresh* deliberately does not come through here. It keeps overrides, positions and
 * virtual-group memberships for channels that drop out temporarily, and moves them when a
 * channel's id changes (`reassign`).
 */
suspend fun NovaDatabase.deletePlaylistRows(playlistId: String) {
    withTransaction {
        val playlist = playlists().byId(playlistId)
        val epgSources = epgSources().byPlaylist(playlistId)

        // Channel-keyed rows, found through `channels`: before channels are deleted.
        programs().deleteByPlaylist(playlistId)
        history().deleteByPlaylist(playlistId)
        recordings().deleteByPlaylist(playlistId)
        recordingRules().byPlaylist(playlistId).forEach { rule -> recordingRules().delete(rule.id) }
        seriesRecordingRules().byPlaylist(playlistId).forEach { rule -> seriesRecordingRules().delete(rule.id) }
        reminders().deleteByPlaylist(playlistId)

        // XMLTV channel lists are keyed by a hash of (playlist, canonical redacted EPG url).
        // Also delete the raw URL hash so rows written by older app versions are cleaned up.
        val epgSourceIds = linkedSetOf<String>()
        epgSources.forEach { src ->
            epgSourceIds += "$playlistId\u0000${src.url}".hashCode().toString()
            epgSourceIds += "$playlistId\u0000${XtreamUrls.canonicalEpgUrl(src.url)}".hashCode().toString()
        }
        playlist?.epgUrl?.takeIf { it.isNotBlank() }?.let { epgUrl ->
            epgSourceIds += "$playlistId\u0000$epgUrl".hashCode().toString()
            epgSourceIds += "$playlistId\u0000${XtreamUrls.canonicalEpgUrl(epgUrl)}".hashCode().toString()
        }
        epgSourceIds.forEach { sourceId ->
            xmltvChannels().deleteBySource(sourceId)
        }
        epgSources().deleteByPlaylist(playlistId)

        // Rows that carry playlistId themselves.
        channelOverrides().deleteByPlaylist(playlistId)
        channelGroupPositions().deleteByPlaylist(playlistId)
        virtualGroups().deleteByPlaylist(playlistId)
        episodes().deleteByPlaylist(playlistId) // finds episodes through `vod`: before vod goes
        channels().deleteByPlaylist(playlistId)
        vod().deleteByPlaylist(playlistId)
        playlists().delete(playlistId) // cascades to playlist_library_sources
    }
}
