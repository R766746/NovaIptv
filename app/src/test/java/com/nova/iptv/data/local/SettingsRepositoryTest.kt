package com.nova.iptv.data.local

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.nova.iptv.domain.contract.CredentialStore
import com.nova.iptv.domain.contract.SecureStorageException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SettingsRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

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

    @Test
    fun updateThrowsSecureStorageExceptionWhenVaultWriteFailsAndLeavesDataStoreIntact() = runBlocking {
        val testScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val dataFile = tempFolder.newFile("test_settings.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = testScope,
            produceFile = { dataFile },
        )
        val failingVault = FailingCredentialStore()
        val repository = SettingsRepository(
            store = dataStore,
            vault = failingVault,
            scope = testScope,
        )

        // Set initial baseline settings
        repository.update { current ->
            current.copy(clock24h = false, showNumbers = true)
        }
        val initial = repository.settings.filter { !it.clock24h }.first()
        assertEquals(false, initial.clock24h)
        assertTrue(initial.showNumbers)
        assertTrue(initial.openSubtitlesPassword.isEmpty())

        // Attempt to update OpenSubtitles password with a failing vault
        assertThrows(SecureStorageException::class.java) {
            runBlocking {
                repository.update { current ->
                    current.copy(
                        openSubtitlesPassword = "new_sub_password",
                        clock24h = true,
                        showNumbers = false,
                    )
                }
            }
        }

        // Verify DataStore state was not corrupted or partially updated
        val persisted = repository.settings.value
        assertEquals("Prior clock24h setting must remain intact", false, persisted.clock24h)
        assertTrue("Prior showNumbers setting must remain intact", persisted.showNumbers)
        assertTrue("Password must not be stored in settings", persisted.openSubtitlesPassword.isEmpty())
        testScope.cancel()
    }

    @Test
    fun updateClearsSecretWhenPasswordIsBlank() = runBlocking {
        val testScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val dataFile = tempFolder.newFile("test_settings_clear.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = testScope,
            produceFile = { dataFile },
        )
        val vault = FailingCredentialStore(mutableMapOf(PasswordVault.OPENSUBTITLES to "old_secret"))
        val repository = SettingsRepository(
            store = dataStore,
            vault = vault,
            scope = testScope,
        )

        repository.update { it.copy(openSubtitlesPassword = "") }
        assertTrue(vault.getSecret(PasswordVault.OPENSUBTITLES).isEmpty())
        testScope.cancel()
    }
}
