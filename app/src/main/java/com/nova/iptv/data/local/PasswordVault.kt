package com.nova.iptv.data.local

import android.content.Context
import com.nova.iptv.data.local.vault.AndroidLegacyVaultSource
import com.nova.iptv.data.local.vault.DataStoreSecretStore
import com.nova.iptv.data.local.vault.LegacyVaultSource
import com.nova.iptv.data.local.vault.SecretStore
import com.nova.iptv.domain.contract.CredentialStore
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Xtream passwords, Stalker MACs, the OpenSubtitles login and other secrets. Never persist these
 * in Room or plain DataStore.
 *
 * Since v1.1.0 secrets live in an AES-256-GCM encrypted DataStore file whose key is generated in
 * and never leaves the AndroidKeyStore ([DataStoreSecretStore]). This replaces
 * EncryptedSharedPreferences (androidx.security:security-crypto, deprecated).
 *
 * - When the Keystore cannot provide a key, [isSecureStorageAvailable] is false: writes fail and
 *   nothing is ever written in plaintext.
 * - [migrateLegacySecrets] (run once at start-up) copies the v1.0.x `nova_vault` and
 *   `nova_vault_fallback` entries into the new vault, confirms them on disk and only then deletes
 *   the old files. Until then reads fall back to the old files, so nothing is missing while the
 *   copy runs.
 */
@Singleton
class PasswordVault internal constructor(
    private val store: SecretStore?,
    private val legacy: LegacyVaultSource,
) : CredentialStore {

    @Inject constructor(
        @ApplicationContext context: Context,
    ) : this(
        store = DataStoreSecretStore.openDefault(context),
        legacy = AndroidLegacyVaultSource(context),
    )

    override val isSecureStorageAvailable: Boolean
        get() = store != null

    /** True when secure storage is unavailable (shown as a warning in Settings and Diagnostics). */
    val usingFallback: Boolean
        get() = !isSecureStorageAvailable

    override fun putPassword(playlistId: String, password: String): Boolean =
        putSecret("pw_$playlistId", password)

    override fun getPassword(playlistId: String): String = getSecret("pw_$playlistId")

    /**
     * Used only while removing the plaintext Room column in the v6 -> v7 migration. If secure
     * storage is unavailable or failing it returns false, so Room rolls the migration back and
     * keeps the v6 database intact; it never writes the password in plaintext.
     */
    fun preserveLegacyPasswordForMigration(playlistId: String, password: String): Boolean {
        if (password.isBlank()) return true
        val key = "pw_$playlistId"
        if (getSecret(key) == password) return true
        if (store == null) return false
        return putSecret(key, password) && getSecret(key) == password
    }

    override fun deletePassword(playlistId: String) {
        deleteSecret("pw_$playlistId")
    }

    override fun putMac(playlistId: String, mac: String): Boolean =
        putSecret("mac:$playlistId", mac)

    override fun getMac(playlistId: String): String = getSecret("mac:$playlistId")

    override fun deleteMac(playlistId: String) {
        deleteSecret("mac:$playlistId")
    }

    /** Durable when it returns true. Returns false rather than writing anywhere insecure. */
    override fun putSecret(key: String, value: String): Boolean {
        val s = store ?: return false
        return runCatching { s.update { it + (key to value) }[key] == value }
            .onFailure { Timber.e(it, "Secure vault write failed") }
            .getOrDefault(false)
    }

    override fun getSecret(key: String): String {
        val fromStore = store?.let { s ->
            runCatching { s.snapshot()[key] }
                .onFailure { Timber.e(it, "Secure vault read failed") }
                .getOrNull()
        }
        return fromStore?.takeIf(String::isNotBlank) ?: legacy.get(key)
    }

    override fun deleteSecret(key: String) {
        store?.let { s ->
            runCatching { s.update { it - key } }
                .onFailure { Timber.e(it, "Secure vault delete failed") }
        }
        // Also from the old files, or a deleted secret would come back through the read fallback.
        legacy.remove(key)
    }

    /**
     * One-time move of the v1.0.x secrets into this vault. Returns how many entries were copied.
     *
     * - A non-blank value already in the new vault always wins (it is newer).
     * - `nova_vault` (encrypted) wins over `nova_vault_fallback` (plaintext copies written by old
     *   versions while the Keystore was failing, so older).
     * - Each old file is deleted only after every one of its entries is confirmed in the new file
     *   on disk. If `nova_vault` cannot be opened it is kept for a later attempt.
     * - Without secure storage nothing is moved and nothing is deleted.
     */
    fun migrateLegacySecrets(): Int {
        val s = store ?: return 0
        if (!legacy.encryptedExists && !legacy.fallbackExists) return 0

        val encrypted = legacy.readEncrypted()
        val fallback = legacy.readFallback()
        val legacyEntries = LinkedHashMap<String, String>()
        fallback.forEach { (k, v) -> if (v.isNotBlank()) legacyEntries[k] = v }
        encrypted.orEmpty().forEach { (k, v) -> if (v.isNotBlank()) legacyEntries[k] = v }

        val current = s.snapshot()
        val toImport = legacyEntries.filterKeys { current[it].isNullOrBlank() }
        if (toImport.isNotEmpty()) {
            s.update { it + toImport }
        }

        val onDisk = s.readFromDisk()
        fun allSafe(entries: Map<String, String>) =
            entries.filterValues(String::isNotBlank).keys.all { !onDisk[it].isNullOrBlank() }

        if (allSafe(fallback)) legacy.deleteFallback()
        if (encrypted != null && allSafe(encrypted)) legacy.deleteEncrypted()
        return toImport.size
    }

    companion object {
        const val OPENSUBTITLES = "opensubtitles_password"
    }
}
