package com.nova.iptv.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.nova.iptv.domain.contract.CredentialStore
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Xtream passwords, OpenSubtitles login, and other secrets.
 * Never persist these in Room or plain DataStore.
 *
 * Roadmap note (v1.1.0): Migrate from androidx.security:security-crypto (EncryptedSharedPreferences / MasterKey)
 * to AndroidKeyStore (KeyGenerator) + androidx.datastore:datastore-tink, performing a one-time import
 * and deletion of the legacy "nova_vault" shared preferences file.
 */
@Singleton
class PasswordVault internal constructor(
    private val prefs: SharedPreferences?,
    private val legacyFallback: SharedPreferences,
    val usingFallback: Boolean = (prefs == null),
) : CredentialStore {

    @Inject constructor(
        @ApplicationContext context: Context,
    ) : this(
        prefs = createEncryptedPrefs(context),
        legacyFallback = context.getSharedPreferences("nova_vault_fallback", Context.MODE_PRIVATE),
    )

    override val isSecureStorageAvailable: Boolean
        get() = !usingFallback && prefs != null

    override fun putPassword(playlistId: String, password: String): Boolean =
        putSecret("pw_$playlistId", password)

    override fun getPassword(playlistId: String): String = getSecret("pw_$playlistId")

    /**
     * Used only while removing the plaintext Room column in the v6 -> v7
     * migration. If encrypted storage is unavailable or failing, we do NOT write
     * credentials to plaintext preferences. Returning false allows Room to safely roll
     * back the transaction and retain the v6 database intact.
     */
    fun preserveLegacyPasswordForMigration(playlistId: String, password: String): Boolean {
        if (password.isBlank()) return true
        val key = "pw_$playlistId"
        if (getSecret(key) == password) return true
        if (!isSecureStorageAvailable || prefs == null) return false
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

    /** Returns false rather than silently writing a secret to plaintext preferences. */
    override fun putSecret(key: String, value: String): Boolean =
        prefs?.edit()?.putString(key, value)?.commit() == true

    /** Read-only lookup. Legacy migration is performed explicitly from an IO startup task. */
    override fun getSecret(key: String): String =
        prefs?.getString(key, "")?.takeIf(String::isNotBlank)
            ?: legacyFallback.getString(key, "").orEmpty()

    /**
     * Durably moves secrets written by old versions out of plaintext preferences.
     * Each migrated key is immediately deleted from legacy fallback upon verified write.
     *
     * A non-blank encrypted value always wins: it was written after the plaintext copy (the
     * plaintext store is only written by old versions while the Keystore was down), so the
     * plaintext copy is stale. It is deleted without touching the encrypted value; otherwise an
     * old password would replace one the user changed later and the provider login would fail.
     */
    fun migrateLegacySecrets(): Int {
        val securePrefs = prefs ?: return 0
        var migrated = 0
        legacyFallback.all.forEach { (key, rawValue) ->
            val value = rawValue as? String ?: return@forEach
            if (value.isBlank()) return@forEach
            val existing = securePrefs.getString(key, "").orEmpty()
            val verified = existing.isNotBlank() ||
                (securePrefs.edit().putString(key, value).commit() && securePrefs.getString(key, "") == value)
            if (verified && legacyFallback.edit().remove(key).commit()) {
                migrated++
            }
        }
        return migrated
    }

    override fun deleteSecret(key: String) {
        prefs?.edit()?.remove(key)?.apply()
        legacyFallback.edit().remove(key).apply()
    }

    companion object {
        const val OPENSUBTITLES = "opensubtitles_password"

        private fun createEncryptedPrefs(context: Context): SharedPreferences? = runCatching {
            val key = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                "nova_vault",
                key,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        }.onFailure { err ->
            Timber.e(err, "EncryptedSharedPreferences unavailable; secret writes are disabled")
        }.getOrNull()
    }
}
