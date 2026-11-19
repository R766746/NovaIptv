package com.nova.iptv.data.playlist

import com.nova.iptv.data.local.dao.PlaylistDao
import com.nova.iptv.data.local.entity.PlaylistEntity
import com.nova.iptv.domain.contract.CredentialStore
import com.nova.iptv.domain.contract.SecureStorageException
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.PlaylistType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Test

class PlaylistRepositoryTest {

    private class FakePlaylistDao : PlaylistDao {
        val playlists = mutableMapOf<String, PlaylistEntity>()
        private val flow = MutableStateFlow<List<PlaylistEntity>>(emptyList())

        private fun syncFlow() {
            flow.value = playlists.values.toList()
        }

        override fun observeAll(): Flow<List<PlaylistEntity>> = flow

        override suspend fun all(): List<PlaylistEntity> = playlists.values.toList()

        override suspend fun enabledIds(): List<String> =
            playlists.values.filter { it.enabled }.map { it.id }

        override suspend fun byId(id: String): PlaylistEntity? = playlists[id]

        override suspend fun insert(entity: PlaylistEntity): Long {
            if (playlists.containsKey(entity.id)) return -1L
            playlists[entity.id] = entity
            syncFlow()
            return 1L
        }

        override suspend fun update(entity: PlaylistEntity) {
            playlists[entity.id] = entity
            syncFlow()
        }

        override suspend fun upsert(entity: PlaylistEntity) {
            playlists[entity.id] = entity
            syncFlow()
        }

        override suspend fun updateSortOrder(id: String, sortOrder: Int) {
            playlists[id]?.let { playlists[id] = it.copy(sortOrder = sortOrder) }
            syncFlow()
        }

        override suspend fun clearUsername(id: String) {
            playlists[id]?.let { playlists[id] = it.copy(username = "") }
            syncFlow()
        }

        override suspend fun delete(id: String) {
            playlists.remove(id)
            syncFlow()
        }

        override suspend fun count(): Int = playlists.size
    }

    private class FailingCredentialStore(
        private val existingSecrets: MutableMap<String, String> = mutableMapOf(),
    ) : CredentialStore {
        override fun putSecret(key: String, value: String): Boolean = false
        override fun getSecret(key: String): String = existingSecrets[key].orEmpty()
        override fun deleteSecret(key: String) { existingSecrets.remove(key) }
        override fun putPassword(playlistId: String, password: String): Boolean = false
        override fun getPassword(playlistId: String): String = getSecret("pw_$playlistId")
        override fun deletePassword(playlistId: String) { deleteSecret("pw_$playlistId") }
        override fun putMac(playlistId: String, mac: String): Boolean = false
        override fun getMac(playlistId: String): String = getSecret("mac:$playlistId")
        override fun deleteMac(playlistId: String) { deleteSecret("mac:$playlistId") }
    }

    private class WorkingCredentialStore(
        private val secrets: MutableMap<String, String> = mutableMapOf(),
    ) : CredentialStore {
        override fun putSecret(key: String, value: String): Boolean { secrets[key] = value; return true }
        override fun getSecret(key: String): String = secrets[key].orEmpty()
        override fun deleteSecret(key: String) { secrets.remove(key) }
        override fun putPassword(playlistId: String, password: String): Boolean = putSecret("pw_$playlistId", password)
        override fun getPassword(playlistId: String): String = getSecret("pw_$playlistId")
        override fun deletePassword(playlistId: String) { deleteSecret("pw_$playlistId") }
        override fun putMac(playlistId: String, mac: String): Boolean = putSecret("mac:$playlistId", mac)
        override fun getMac(playlistId: String): String = getSecret("mac:$playlistId")
        override fun deleteMac(playlistId: String) { deleteSecret("mac:$playlistId") }
    }

    @Test
    fun upsertPlaylistPersistsStalkerMacToVaultAndBlanksRoomUsernameWhenVaultSucceeds() = runBlocking {
        val fakeDao = FakePlaylistDao()
        val workingVault = WorkingCredentialStore()
        val repository = PlaylistRepositoryImpl(
            db = null,
            vault = workingVault,
            playlistDao = fakeDao,
        )

        val stalker = Playlist(
            id = "stalker_1",
            name = "Stalker Portal",
            type = PlaylistType.STALKER,
            url = "http://portal.example.com/c/",
            username = "00:1A:79:11:22:33",
            lastUpdate = 100_000L,
            autoUpdate = true,
            updateIntervalHours = 24,
            enabled = true,
            sortOrder = 0,
        )
        fakeDao.upsert(PlaylistEntity.from(stalker))

        // Upsert with new MAC
        repository.upsertPlaylist(stalker.copy(resolvedMac = "00:1A:79:44:55:66"))

        // MAC stored in vault
        assertEquals("00:1A:79:44:55:66", workingVault.getMac("stalker_1"))

        // In Room, username is cleared
        val stored = fakeDao.byId("stalker_1")
        assertNotNull(stored)
        assertEquals("", stored!!.username)
    }

    @Test
    fun upsertPlaylistThrowsSecureStorageExceptionAndLeavesRoomIntactWhenPutMacFails() = runBlocking {
        val fakeDao = FakePlaylistDao()
        val failingVault = FailingCredentialStore()
        val repository = PlaylistRepositoryImpl(
            db = null,
            vault = failingVault,
            playlistDao = fakeDao,
        )

        val stalker = Playlist(
            id = "stalker_2",
            name = "Stalker Portal 2",
            type = PlaylistType.STALKER,
            url = "http://portal.example.com/c/",
            username = "00:1A:79:AA:BB:CC",
            lastUpdate = 200_000L,
            autoUpdate = true,
            updateIntervalHours = 24,
            enabled = true,
            sortOrder = 1,
        )
        fakeDao.upsert(PlaylistEntity.from(stalker))

        // Attempt upsert with changed MAC
        assertThrows(SecureStorageException::class.java) {
            runBlocking {
                repository.upsertPlaylist(stalker.copy(resolvedMac = "00:1A:79:DD:EE:FF"))
            }
        }

        // Assert prior Room state remains intact
        val stored = fakeDao.byId("stalker_2")
        assertNotNull(stored)
        assertEquals("00:1A:79:AA:BB:CC", stored!!.username)
        assertEquals(200_000L, stored.lastUpdate)
    }

    @Test
    fun upsertPlaylistThrowsSecureStorageExceptionAndLeavesRoomIntactWhenPutPasswordFails() = runBlocking {
        val fakeDao = FakePlaylistDao()
        val failingVault = FailingCredentialStore()
        val repository = PlaylistRepositoryImpl(
            db = null,
            vault = failingVault,
            playlistDao = fakeDao,
        )

        val xtream = Playlist(
            id = "xtream_1",
            name = "Xtream Source",
            type = PlaylistType.XTREAM,
            url = "http://xtream.example.com",
            username = "user1",
            lastUpdate = 300_000L,
            autoUpdate = true,
            updateIntervalHours = 12,
            enabled = true,
            sortOrder = 2,
        )
        fakeDao.upsert(PlaylistEntity.from(xtream))

        // Attempt upsert with new password
        assertThrows(SecureStorageException::class.java) {
            runBlocking {
                repository.upsertPlaylist(xtream.copy(resolvedPassword = "new_secret_password"))
            }
        }

        // Room state remains unchanged
        val stored = fakeDao.byId("xtream_1")
        assertNotNull(stored)
        assertEquals("user1", stored!!.username)
        assertEquals(300_000L, stored.lastUpdate)
    }
}
