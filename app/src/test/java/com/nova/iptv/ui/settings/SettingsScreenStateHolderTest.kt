package com.nova.iptv.ui.settings

import com.nova.iptv.domain.contract.PlaylistCatalog
import com.nova.iptv.domain.contract.SecureStorageException
import com.nova.iptv.domain.contract.SettingsAccess
import com.nova.iptv.domain.model.AppSettings
import com.nova.iptv.domain.model.BrowsingScope
import com.nova.iptv.domain.model.CatalogGroup
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.Episode
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.PlaylistLibrary
import com.nova.iptv.domain.model.PlaylistType
import com.nova.iptv.domain.model.ProviderConnectionLimits
import com.nova.iptv.domain.model.VirtualGroup
import com.nova.iptv.domain.model.VodItem
import com.nova.iptv.domain.model.WatchHistory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsScreenStateHolderTest {

    private class FakeSettingsAccess(
        initial: AppSettings = AppSettings(),
    ) : SettingsAccess {
        var currentSettings = initial
        private val _flow = MutableStateFlow(initial)
        override val settings: StateFlow<AppSettings> = _flow
        override val loadedSettings: StateFlow<AppSettings?> = _flow
        override val providerConnectionLimits: StateFlow<ProviderConnectionLimits> =
            MutableStateFlow(ProviderConnectionLimits())

        var shouldThrowSecureStorage = false

        override suspend fun update(transform: (AppSettings) -> AppSettings) {
            if (shouldThrowSecureStorage) {
                throw SecureStorageException("Simulated secure storage failure")
            }
            currentSettings = transform(currentSettings)
            _flow.value = currentSettings
        }

        override suspend fun setPin(pin: String) {
            if (shouldThrowSecureStorage) {
                throw SecureStorageException("Simulated PIN storage failure")
            }
        }

        override suspend fun verifyPin(pin: String): Boolean = true
        override suspend fun setReportedProviderConnectionLimit(playlistId: String, limit: Int?) {}
        override suspend fun setManualProviderConnectionLimit(playlistId: String, limit: Int?) {}
        override suspend fun clearProviderConnectionLimits(playlistId: String) {}
    }

    private open class BaseFakePlaylistCatalog : PlaylistCatalog {
        var shouldThrowSecureStorage = false
        var savedPlaylist: Playlist? = null
        val playlistsMap = mutableMapOf<String, Playlist>()

        override fun playlists(): Flow<List<Playlist>> = emptyFlow()
        override fun enabledPlaylists(): Flow<List<Playlist>> = emptyFlow()
        override fun libraries(): Flow<List<PlaylistLibrary>> = emptyFlow()
        override fun browsingScopes(): Flow<List<BrowsingScope>> = emptyFlow()
        override fun channels(playlistId: String): Flow<List<Channel>> = emptyFlow()
        override fun channelsByGroup(playlistId: String, group: String): Flow<List<Channel>> = emptyFlow()
        override fun favorites(playlistId: String): Flow<List<Channel>> = emptyFlow()
        override fun groups(playlistId: String): Flow<List<String>> = emptyFlow()
        override fun channelGroups(playlistId: String): Flow<List<CatalogGroup>> = emptyFlow()
        override fun channelCount(playlistId: String): Flow<Int> = emptyFlow()
        override fun favoriteCount(playlistId: String): Flow<Int> = emptyFlow()
        override fun recentChannelCount(playlistId: String): Flow<Int> = emptyFlow()
        override fun vod(playlistId: String, kind: String): Flow<List<VodItem>> = emptyFlow()
        override fun vodGroups(playlistId: String, kind: String): Flow<List<CatalogGroup>> = emptyFlow()
        override fun vodCount(playlistId: String, kind: String): Flow<Int> = emptyFlow()
        override fun watchlistCount(playlistId: String, kind: String): Flow<Int> = emptyFlow()
        override fun episodes(seriesId: String): Flow<List<Episode>> = emptyFlow()
        override fun history(limit: Int): Flow<List<WatchHistory>> = emptyFlow()
        override fun continueWatchingHistory(limit: Int): Flow<List<WatchHistory>> = emptyFlow()
        override fun recentChannels(playlistId: String): Flow<List<Channel>> = emptyFlow()
        override fun virtualGroups(): Flow<List<VirtualGroup>> = emptyFlow()
        override fun virtualGroupChannels(groupId: String): Flow<List<Channel>> = emptyFlow()
        override fun channelVirtualGroupIds(channelId: String): Flow<List<String>> = emptyFlow()
        override suspend fun getPlaylist(id: String): Playlist? = playlistsMap[id]
        override suspend fun getChannel(id: String): Channel? = null
        override suspend fun getVod(id: String): VodItem? = null
        override suspend fun getEpisode(id: String): Episode? = null
        override suspend fun snapshotChannelsLimited(playlistId: String, limit: Int): List<Channel> = emptyList()
        override suspend fun upsertPlaylist(playlist: Playlist) {
            if (shouldThrowSecureStorage) {
                throw SecureStorageException("Simulated vault failure during upsert")
            }
            savedPlaylist = playlist
            playlistsMap[playlist.id] = playlist
        }
        override suspend fun movePlaylist(id: String, direction: Int) {}
        override suspend fun saveLibrary(id: String?, name: String, playlistIds: List<String>): String = ""
        override suspend fun deleteLibrary(id: String) {}
        override suspend fun deletePlaylist(id: String) {}
        override suspend fun resolvedPassword(playlist: Playlist): String = ""
        override suspend fun resolvedMac(playlist: Playlist): String = ""
        override suspend fun toggleFavorite(channelId: String) {}
        override suspend fun clearFavorites() {}
        override suspend fun clearHistory() {}
        override suspend fun hideChannel(channelId: String) {}
        override suspend fun unhideChannel(channelId: String) {}
        override suspend fun unhideAllChannels(playlistId: String) {}
        override suspend fun setEpgId(channelId: String, epgId: String) {}
        override suspend fun renameChannel(channelId: String, displayName: String) {}
        override suspend fun setChannelNumber(channelId: String, number: Int?) {}
        override suspend fun moveChannelToGroup(channelId: String, groupName: String) {}
        override suspend fun moveChannelsToGroup(channelIds: Set<String>, groupName: String) {}
        override suspend fun clearChannelOverrides(channelId: String) {}
        override suspend fun moveChannelPosition(playlistId: String, groupName: String, channelId: String, newPosition: Int) {}
        override suspend fun renameChannelGroup(playlistId: String, fromName: String, toName: String) {}
        override suspend fun setChannelsFavorite(channelIds: Set<String>, favorite: Boolean) {}
        override suspend fun setChannelsHidden(channelIds: Set<String>, hidden: Boolean) {}
        override suspend fun setChannelsLocked(channelIds: Set<String>, locked: Boolean) {}
        override suspend fun createVirtualGroup(name: String): String = ""
        override suspend fun addChannelToVirtualGroup(groupId: String, channelId: String, playlistId: String) {}
        override suspend fun removeChannelFromVirtualGroup(groupId: String, channelId: String) {}
        override suspend fun recordWatch(history: WatchHistory) {}
    }

    private val samplePlaylist = Playlist(
        id = "test_p1",
        name = "Test Playlist",
        type = PlaylistType.XTREAM,
        url = "http://example.com",
        username = "user1",
        lastUpdate = 1000L,
        autoUpdate = true,
        updateIntervalHours = 24,
        enabled = true,
        sortOrder = 0,
    )

    @Test
    fun flushSettingsInvokesErrorCallbackWhenSettingsUpdateThrowsSecureStorageException() = runBlocking {
        val fakeSettings = FakeSettingsAccess()
        fakeSettings.shouldThrowSecureStorage = true
        var errorCount = 0
        val stateHolder = SettingsScreenStateHolder(
            settings = fakeSettings,
            playlists = BaseFakePlaylistCatalog(),
            onSecureStorageError = { errorCount++ },
        )

        // Must not throw uncaught exception out of flushSettings
        stateHolder.flushSettings { it.copy(openSubtitlesPassword = "secret_password") }

        assertEquals(1, errorCount)
    }

    @Test
    fun flushSettingsDoesNotInvokeErrorCallbackOnSuccess() = runBlocking {
        val fakeSettings = FakeSettingsAccess()
        fakeSettings.shouldThrowSecureStorage = false
        var errorCount = 0
        val stateHolder = SettingsScreenStateHolder(
            settings = fakeSettings,
            playlists = BaseFakePlaylistCatalog(),
            onSecureStorageError = { errorCount++ },
        )

        stateHolder.flushSettings { it.copy(openSubtitlesUser = "new_user") }

        assertEquals(0, errorCount)
        assertEquals("new_user", fakeSettings.currentSettings.openSubtitlesUser)
    }

    @Test
    fun savePlaylistSourceInvokesErrorCallbackWhenUpsertThrowsSecureStorageException() = runBlocking {
        val fakePlaylists = BaseFakePlaylistCatalog()
        fakePlaylists.shouldThrowSecureStorage = true
        var errorCount = 0
        val stateHolder = SettingsScreenStateHolder(
            settings = FakeSettingsAccess(),
            playlists = fakePlaylists,
            onSecureStorageError = { errorCount++ },
        )

        val desired = samplePlaylist.copy(name = "Updated Name")
        var reconciled = false

        // Endpoint unchanged: calls playlists.upsertPlaylist directly
        stateHolder.savePlaylistSource(
            original = samplePlaylist,
            desired = desired,
            endpointChanged = false,
            onReconcile = { reconciled = true },
        )

        assertEquals(1, errorCount)
        assertFalse("Reconcile should not be called when storage fails", reconciled)
    }

    @Test
    fun savePlaylistSourceInvokesErrorCallbackWhenImportRefreshUpsertThrowsSecureStorageException() = runBlocking {
        val fakePlaylists = BaseFakePlaylistCatalog()
        fakePlaylists.shouldThrowSecureStorage = true
        var errorCount = 0
        val stateHolder = SettingsScreenStateHolder(
            settings = FakeSettingsAccess(),
            playlists = fakePlaylists,
            onSecureStorageError = { errorCount++ },
        )

        val desired = samplePlaylist.copy(url = "http://new-url.example.com")
        var reconciled = false

        // Endpoint changed: runs onImport, then upsert throws
        stateHolder.savePlaylistSource(
            original = samplePlaylist,
            desired = desired,
            endpointChanged = true,
            onReconcile = { reconciled = true },
            onImport = { Result.success(desired) },
        )

        assertEquals(1, errorCount)
        assertFalse(reconciled)
    }

    @Test
    fun savePlaylistSourceSucceedsAndReconcilesWhenNoStorageError() = runBlocking {
        val fakePlaylists = BaseFakePlaylistCatalog()
        fakePlaylists.shouldThrowSecureStorage = false
        var errorCount = 0
        val stateHolder = SettingsScreenStateHolder(
            settings = FakeSettingsAccess(),
            playlists = fakePlaylists,
            onSecureStorageError = { errorCount++ },
        )

        val desired = samplePlaylist.copy(name = "Updated Name")
        var reconciled = false

        stateHolder.savePlaylistSource(
            original = samplePlaylist,
            desired = desired,
            endpointChanged = false,
            onReconcile = { reconciled = true },
        )

        assertEquals(0, errorCount)
        assertTrue(reconciled)
        assertEquals(desired, fakePlaylists.savedPlaylist)
    }

    @Test
    fun setPinInvokesErrorCallbackWhenSettingsSetPinThrowsSecureStorageException() = runBlocking {
        val fakeSettings = FakeSettingsAccess()
        fakeSettings.shouldThrowSecureStorage = true
        var errorCount = 0
        val stateHolder = SettingsScreenStateHolder(
            settings = fakeSettings,
            playlists = BaseFakePlaylistCatalog(),
            onSecureStorageError = { errorCount++ },
        )

        stateHolder.setPin("1234")

        assertEquals(1, errorCount)
    }

    @Test
    fun resetAllSettingsResetsPreferencesWhilePreservingDeviceStateAndCredentials() = runBlocking {
        val initialSettings = AppSettings(
            theme = com.nova.iptv.domain.model.ThemeName.CINEMA,
            accentArgb = 0xFF3D8BFD,
            bufferSize = com.nova.iptv.domain.model.BufferSize.LARGE,
            remoteOkShortAction = com.nova.iptv.domain.model.RemoteButtonAction.GUIDE,
            parentalEnabled = true,
            parentalPinHash = "hashed_pin",
            parentalPinSalt = "salt",
            // Preserved fields:
            firstRunDone = true,
            recTreeUri = "content://com.android.externalstorage.documents/tree/primary%3ARecordings",
            lastPlaylistId = "playlist_123",
            tmdbKey = "tmdb_api_key_xyz",
            omdbKey = "omdb_api_key_abc",
            openSubtitlesKey = "os_key_789",
            openSubtitlesUser = "os_username",
            openSubtitlesPassword = "os_password",
        )
        val fakeSettings = FakeSettingsAccess(initialSettings)
        val stateHolder = SettingsScreenStateHolder(
            settings = fakeSettings,
            playlists = BaseFakePlaylistCatalog(),
            onSecureStorageError = {},
        )

        stateHolder.resetAllSettings()

        val after = fakeSettings.currentSettings

        // Preferences reset to defaults
        assertEquals(com.nova.iptv.domain.model.ThemeName.MIDNIGHT, after.theme)
        assertEquals(0xFFC9A36A, after.accentArgb)
        assertEquals(com.nova.iptv.domain.model.BufferSize.MEDIUM, after.bufferSize)
        assertEquals(com.nova.iptv.domain.model.RemoteButtonAction.SHOW_CONTROLS, after.remoteOkShortAction)
        assertFalse(after.parentalEnabled)
        assertEquals("", after.parentalPinHash)
        assertEquals("", after.parentalPinSalt)

        // Preserved device and credential fields
        assertTrue(after.firstRunDone)
        assertEquals("content://com.android.externalstorage.documents/tree/primary%3ARecordings", after.recTreeUri)
        assertEquals("playlist_123", after.lastPlaylistId)
        assertEquals("tmdb_api_key_xyz", after.tmdbKey)
        assertEquals("omdb_api_key_abc", after.omdbKey)
        assertEquals("os_key_789", after.openSubtitlesKey)
        assertEquals("os_username", after.openSubtitlesUser)
        assertEquals("os_password", after.openSubtitlesPassword)
    }
}
