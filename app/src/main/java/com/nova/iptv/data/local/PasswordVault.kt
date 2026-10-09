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
 */
@Singleton
class PasswordVault @Inject constructor(
    @ApplicationContext context: Context,
) : CredentialStore {
    val usingFallback: Boolean
    private val prefs: SharedPreferences?
    private val legacyFallback = context.getSharedPreferences("nova_vault_fallback", Context.MODE_PRIVATE)

    init {
        val created = runCatching {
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
        }
        usingFallback = created.isFailure
        prefs = created.getOrNull()
        created.exceptionOrNull()?.let { err ->
            Timber.e(err, "EncryptedSharedPreferences unavailable; secret writes are disabled")
        }
    }

    override fun putPassword(playlistId: String, password: String): Boolean =
        putSecret("pw_$playlistId", password)

    override fun getPassword(playlistId: String): String = getSecret("pw_$playlistId")

    /**
     * Used only while removing the plaintext Room column in the v6 -> v7
     * migration. If Android Keystore is temporarily unavailable, retaining the
     * already-plaintext legacy value here prevents an unrecoverable startup
     * loop. Normal secret writes remain disabled in fallback mode.
     */
    fun preserveLegacyPasswordForMigration(playlistId: String, password: String): Boolean {
        val key = "pw_$playlistId"
        if (getSecret(key) == password) return true
        if (putSecret(key, password) && getSecret(key) == password) return true
        if (!usingFallback) return false
        return legacyFallback.edit().putString(key, password).commit() && getSecret(key) == password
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

    /** Durably moves secrets written by old versions out of plaintext preferences. */
    fun migrateLegacySecrets(): Int {
        val securePrefs = prefs ?: return 0
        var migrated = 0
        legacyFallback.all.forEach { (key, rawValue) ->
            val value = rawValue as? String ?: return@forEach
            if (value.isBlank()) return@forEach
            val secured = securePrefs.getString(key, "").orEmpty().isNotBlank() ||
                securePrefs.edit().putString(key, value).commit()
            if (secured && legacyFallback.edit().remove(key).commit()) migrated++
        }
        return migrated
    }

    override fun deleteSecret(key: String) {
        prefs?.edit()?.remove(key)?.apply()
        legacyFallback.edit().remove(key).apply()
    }

    companion object {
        const val OPENSUBTITLES = "opensubtitles_password"
    }
}
