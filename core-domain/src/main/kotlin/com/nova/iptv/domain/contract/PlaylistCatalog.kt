package com.nova.iptv.domain.contract

import com.nova.iptv.domain.model.BrowsingScope
import com.nova.iptv.domain.model.CatalogGroup
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.Episode
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.PlaylistLibrary
import com.nova.iptv.domain.model.VirtualGroup
import com.nova.iptv.domain.model.VodItem
import com.nova.iptv.domain.model.WatchHistory
import kotlinx.coroutines.flow.Flow

interface PlaylistCatalog {
    fun playlists(): Flow<List<Playlist>>
    fun enabledPlaylists(): Flow<List<Playlist>>
    fun libraries(): Flow<List<PlaylistLibrary>>
    fun browsingScopes(): Flow<List<BrowsingScope>>
    fun channels(playlistId: String): Flow<List<Channel>>
    fun channelsByGroup(playlistId: String, group: String): Flow<List<Channel>>
    fun favorites(playlistId: String): Flow<List<Channel>>
    fun groups(playlistId: String): Flow<List<String>>
    fun channelGroups(playlistId: String): Flow<List<CatalogGroup>>
    fun channelCount(playlistId: String): Flow<Int>
    fun favoriteCount(playlistId: String): Flow<Int>
    fun recentChannelCount(playlistId: String): Flow<Int>
    fun vod(playlistId: String, kind: String): Flow<List<VodItem>>
    fun vodGroups(playlistId: String, kind: String): Flow<List<CatalogGroup>>
    fun vodCount(playlistId: String, kind: String): Flow<Int>
    fun watchlistCount(playlistId: String, kind: String): Flow<Int>
    fun episodes(seriesId: String): Flow<List<Episode>>
    fun history(limit: Int = 20): Flow<List<WatchHistory>>
    fun continueWatchingHistory(limit: Int = 20): Flow<List<WatchHistory>>
    fun recentChannels(playlistId: String): Flow<List<Channel>>

    fun virtualGroups(): Flow<List<VirtualGroup>>
    fun virtualGroupChannels(groupId: String): Flow<List<Channel>>
    fun channelVirtualGroupIds(channelId: String): Flow<List<String>>

    suspend fun getPlaylist(id: String): Playlist?
    suspend fun getChannel(id: String): Channel?
    suspend fun getVod(id: String): VodItem?
    suspend fun getEpisode(id: String): Episode?
    suspend fun snapshotChannelsLimited(playlistId: String, limit: Int): List<Channel>

    suspend fun upsertPlaylist(playlist: Playlist)
    suspend fun movePlaylist(id: String, direction: Int)
    suspend fun saveLibrary(id: String?, name: String, playlistIds: List<String>): String
    suspend fun deleteLibrary(id: String)
    suspend fun deletePlaylist(id: String)
    suspend fun resolvedPassword(playlist: Playlist): String
    suspend fun resolvedMac(playlist: Playlist): String = ""

    suspend fun toggleFavorite(channelId: String)
    suspend fun clearFavorites()
    suspend fun clearHistory()
    suspend fun hideChannel(channelId: String)
    suspend fun unhideChannel(channelId: String)
    suspend fun unhideAllChannels(playlistId: String)
    suspend fun setEpgId(channelId: String, epgId: String)
    suspend fun renameChannel(channelId: String, displayName: String)
    suspend fun setChannelNumber(channelId: String, number: Int?)
    suspend fun moveChannelToGroup(channelId: String, groupName: String)
    suspend fun moveChannelsToGroup(channelIds: Set<String>, groupName: String)
    suspend fun clearChannelOverrides(channelId: String)
    suspend fun moveChannelPosition(playlistId: String, groupName: String, channelId: String, newPosition: Int)
    suspend fun renameChannelGroup(playlistId: String, fromName: String, toName: String)

    suspend fun setChannelsFavorite(channelIds: Set<String>, favorite: Boolean)
    suspend fun setChannelsHidden(channelIds: Set<String>, hidden: Boolean)
    suspend fun setChannelsLocked(channelIds: Set<String>, locked: Boolean)

    suspend fun createVirtualGroup(name: String): String
    suspend fun addChannelToVirtualGroup(groupId: String, channelId: String, playlistId: String)
    suspend fun removeChannelFromVirtualGroup(groupId: String, channelId: String)

    suspend fun recordWatch(history: WatchHistory)
}
