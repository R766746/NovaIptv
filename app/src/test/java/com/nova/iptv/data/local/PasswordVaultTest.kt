package com.nova.iptv.data.local

import androidx.datastore.core.CorruptionException
import com.nova.iptv.data.local.vault.AesGcmVaultCipher
import com.nova.iptv.data.local.vault.DataStoreSecretStore
import com.nova.iptv.data.local.vault.LegacyVaultSource
import com.nova.iptv.data.local.vault.SecretsSerializer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * The vault's real DataStore + AES-256-GCM code, with a software key standing in for the
 * AndroidKeyStore key (the Keystore itself is exercised on devices).
 */
class PasswordVaultTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun newKey(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    private fun newStore(key: SecretKey = newKey(), file: File = File(tmp.newFolder(), "vault.bin")) =
        DataStoreSecretStore.create(file, AesGcmVaultCipher { key }) to file

    /** In-memory stand-in for the v1.0.x `nova_vault` / `nova_vault_fallback` files. */
    private class FakeLegacy(
        encrypted: Map<String, String> = emptyMap(),
        fallback: Map<String, String> = emptyMap(),
        private val encryptedReadable: Boolean = true,
    ) : LegacyVaultSource {
        val encrypted = encrypted.toMutableMap()
        val fallback = fallback.toMutableMap()
        var encryptedPresent = encrypted.isNotEmpty()
        var fallbackPresent = fallback.isNotEmpty()
        var writes = 0

        override val encryptedExists get() = encryptedPresent
        override val fallbackExists get() = fallbackPresent
        override fun readEncrypted() = if (!encryptedPresent) emptyMap() else if (encryptedReadable) encrypted.toMap() else null
        override fun readFallback() = if (fallbackPresent) fallback.toMap() else emptyMap()
        override fun get(key: String) =
            (if (encryptedPresent && encryptedReadable) encrypted[key] else null)?.takeIf(String::isNotBlank)
                ?: (if (fallbackPresent) fallback[key] else null).orEmpty()
        override fun remove(key: String) {
            encrypted.remove(key)
            fallback.remove(key)
        }
        override fun deleteEncrypted(): Boolean {
            encrypted.clear(); encryptedPresent = false; return true
        }
        override fun deleteFallback(): Boolean {
            fallback.clear(); fallbackPresent = false; return true
        }
    }

    @Test
    fun secretsRoundTripThroughTheEncryptedDataStore() {
        val (store, file) = newStore()
        val vault = PasswordVault(store, FakeLegacy())

        assertTrue(vault.isSecureStorageAvailable)
        assertFalse(vault.usingFallback)
        assertTrue(vault.putPassword("p1", "s3cret-pässword"))
        assertTrue(vault.putMac("p2", "00:1A:79:00:00:01"))
        assertTrue(vault.putSecret(PasswordVault.OPENSUBTITLES, "os-pass"))

        assertEquals("s3cret-pässword", vault.getPassword("p1"))
        assertEquals("00:1A:79:00:00:01", vault.getMac("p2"))
        assertEquals("os-pass", vault.getSecret(PasswordVault.OPENSUBTITLES))

        // Durable on disk, and nothing readable in the file itself.
        assertEquals("s3cret-pässword", store.readFromDisk()["pw_p1"])
        val raw = file.readBytes()
        for (needle in listOf("s3cret", "pw_p1", "00:1A:79", "os-pass", "opensubtitles")) {
            assertFalse("'$needle' must not appear in the vault file", String(raw, Charsets.ISO_8859_1).contains(needle))
        }

        vault.deletePassword("p1")
        assertEquals("", vault.getPassword("p1"))
        assertFalse(store.readFromDisk().containsKey("pw_p1"))
    }

    @Test
    fun theVaultFileCannotBeReadWithAnotherKey() {
        val (store, file) = newStore()
        assertTrue(PasswordVault(store, FakeLegacy()).putPassword("p1", "secret"))

        val otherKey = SecretsSerializer(AesGcmVaultCipher { newKey() })
        try {
            otherKey.readBlob(file.readBytes())
            fail("Expected CorruptionException")
        } catch (expected: CorruptionException) {
            // authentication failure, not garbage
        }
    }

    @Test
    fun encodingRoundTripsAndRejectsGarbage() {
        val map = mapOf("pw_a" to "x", "mac:b" to "", "unicode" to "ü€😀")
        assertEquals(map, SecretsSerializer.decode(SecretsSerializer.encode(map)))
        val bytes = SecretsSerializer.encode(map)
        try {
            SecretsSerializer.decode(bytes.copyOf(bytes.size - 2))
            fail("Expected a decode failure")
        } catch (expected: java.io.IOException) {
        }
        assertArrayEquals(SecretsSerializer.encode(emptyMap()), SecretsSerializer.encode(emptyMap()))
    }

    @Test
    fun legacyVaultIsImportedVerifiedAndDeleted() {
        val (store, _) = newStore()
        val legacy = FakeLegacy(
            encrypted = mapOf("pw_a" to "enc-a", "mac:b" to "00:11", PasswordVault.OPENSUBTITLES to "os"),
            // Plaintext copies from old versions are older than the encrypted vault.
            fallback = mapOf("pw_a" to "stale-a", "pw_c" to "c-only-in-fallback", "pw_blank" to ""),
        )
        val vault = PasswordVault(store, legacy)

        // Before the move, reads already find the old secrets.
        assertEquals("enc-a", vault.getPassword("a"))
        assertEquals("c-only-in-fallback", vault.getPassword("c"))

        assertEquals(4, vault.migrateLegacySecrets())

        val onDisk = store.readFromDisk()
        assertEquals("enc-a", onDisk["pw_a"])
        assertEquals("00:11", onDisk["mac:b"])
        assertEquals("os", onDisk[PasswordVault.OPENSUBTITLES])
        assertEquals("c-only-in-fallback", onDisk["pw_c"])
        assertFalse(onDisk.containsKey("pw_blank"))
        assertFalse("legacy nova_vault deleted", legacy.encryptedExists)
        assertFalse("legacy nova_vault_fallback deleted", legacy.fallbackExists)

        // Second start-up: nothing left to do.
        assertEquals(0, vault.migrateLegacySecrets())
        assertEquals("enc-a", vault.getPassword("a"))
    }

    @Test
    fun aNewerVaultValueIsNeverOverwrittenByALegacyCopy() {
        val (store, _) = newStore()
        val vault = PasswordVault(store, FakeLegacy())
        assertTrue(vault.putPassword("a", "changed-later"))

        val legacy = FakeLegacy(encrypted = mapOf("pw_a" to "old"), fallback = mapOf("pw_a" to "older"))
        val upgraded = PasswordVault(store, legacy)
        assertEquals(0, upgraded.migrateLegacySecrets())
        assertEquals("changed-later", upgraded.getPassword("a"))
        assertFalse(legacy.encryptedExists)
        assertFalse(legacy.fallbackExists)
    }

    @Test
    fun anUnreadableLegacyVaultIsKeptForALaterAttempt() {
        val (store, _) = newStore()
        val legacy = FakeLegacy(
            encrypted = mapOf("pw_a" to "enc-a"),
            fallback = mapOf("pw_c" to "c"),
            encryptedReadable = false,
        )
        val vault = PasswordVault(store, legacy)

        assertEquals(1, vault.migrateLegacySecrets())
        assertEquals("c", store.readFromDisk()["pw_c"])
        assertFalse(legacy.fallbackExists)
        assertTrue("nova_vault must be kept when it cannot be read", legacy.encryptedExists)
    }

    @Test
    fun keystoreUnavailableDegradesWithoutWritingAnything() {
        val legacy = FakeLegacy(encrypted = mapOf("pw_a" to "enc-a"), fallback = mapOf("pw_c" to "c"))
        val vault = PasswordVault(store = null, legacy = legacy)

        assertFalse(vault.isSecureStorageAvailable)
        assertTrue(vault.usingFallback)
        assertFalse(vault.putPassword("new", "secret"))
        assertFalse(vault.putSecret(PasswordVault.OPENSUBTITLES, "x"))
        assertFalse(vault.preserveLegacyPasswordForMigration("v6", "from-room"))
        assertEquals(0, vault.migrateLegacySecrets())

        // Nothing written or deleted; existing secrets stay readable.
        assertEquals(mapOf("pw_a" to "enc-a"), legacy.encrypted)
        assertEquals(mapOf("pw_c" to "c"), legacy.fallback)
        assertTrue(legacy.encryptedExists && legacy.fallbackExists)
        assertEquals("enc-a", vault.getPassword("a"))
        assertEquals("", vault.getPassword("new"))
    }

    @Test
    fun deletingASecretAlsoRemovesItsLegacyCopy() {
        val (store, _) = newStore()
        val legacy = FakeLegacy(encrypted = mapOf("pw_a" to "enc-a", "pw_keep" to "k"))
        val vault = PasswordVault(store, legacy)

        vault.deletePassword("a")
        assertEquals("", vault.getPassword("a"))
        assertEquals("k", vault.getPassword("keep"))
    }

    @Test
    fun roomV6PasswordIsPreservedDurably() {
        val (store, _) = newStore()
        val vault = PasswordVault(store, FakeLegacy())

        assertTrue(vault.preserveLegacyPasswordForMigration("v6", "from-room"))
        assertEquals("from-room", store.readFromDisk()["pw_v6"])
        assertTrue("blank password is a no-op", vault.preserveLegacyPasswordForMigration("blank", ""))
        assertFalse(store.readFromDisk().containsKey("pw_blank"))
    }
}
