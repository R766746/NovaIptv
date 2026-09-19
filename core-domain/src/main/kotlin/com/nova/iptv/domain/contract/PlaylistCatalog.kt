package com.nova.iptv.domain.contract

import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.PlaylistLibrary
import com.nova.iptv.domain.model.VirtualGroup
import com.nova.iptv.domain.model.VodItem
import kotlinx.coroutines.flow.Flow

interface PlaylistCatalog {
    fun playlists(): Flow<List<Playlist>>
    fun enabledPlaylists(): Flow<List<Playlist>>
    fun libraries(): Flow<List<PlaylistLibrary>>
    fun channels(playlistId: String): Flow<List<Channel>>
    fun channelsByGroup(playlistId: String, group: String): Flow<List<Channel>>
    fun favorites(playlistId: String): Flow<List<Channel>>
    fun groups(playlistId: String): Flow<List<String>>
    fun virtualGroups(): Flow<List<VirtualGroup>>
    fun virtualGroupChannels(groupId: String): Flow<List<Channel>>
    suspend fun getPlaylist(id: String): Playlist?
    suspend fun getChannel(id: String): Channel?
}
