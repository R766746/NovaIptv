package com.nova.iptv.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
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
) {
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

    fun putPassword(playlistId: String, password: String): Boolean =
        putSecret("pw_$playlistId", password)

    fun getPassword(playlistId: String): String = getSecret("pw_$playlistId")

    fun deletePassword(playlistId: String) {
        deleteSecret("pw_$playlistId")
    }

    /** Returns false rather than silently writing a secret to plaintext preferences. */
    fun putSecret(key: String, value: String): Boolean =
        prefs?.edit()?.putString(key, value)?.commit() == true

    fun getSecret(key: String): String {
        prefs?.getString(key, "")?.takeIf(String::isNotBlank)?.let { return it }
        val legacy = legacyFallback.getString(key, "").orEmpty()
        if (legacy.isNotBlank() && prefs != null && putSecret(key, legacy)) {
            legacyFallback.edit().remove(key).apply()
        }
        return legacy
    }

    fun deleteSecret(key: String) {
        prefs?.edit()?.remove(key)?.apply()
        legacyFallback.edit().remove(key).apply()
    }

    companion object {
        const val OPENSUBTITLES = "opensubtitles_password"
    }
}
