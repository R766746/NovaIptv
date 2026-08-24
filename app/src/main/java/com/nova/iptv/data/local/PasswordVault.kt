package com.nova.iptv.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys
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
    private val prefs: SharedPreferences

    init {
        val created = runCatching {
            val key = MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC)
            EncryptedSharedPreferences.create(
                "nova_vault",
                key,
                context,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        }
        usingFallback = created.isFailure
        prefs = created.getOrElse { err ->
            Timber.e(err, "EncryptedSharedPreferences unavailable — falling back to private prefs")
            context.getSharedPreferences("nova_vault_fallback", Context.MODE_PRIVATE)
        }
    }

    fun putPassword(playlistId: String, password: String) {
        putSecret("pw_$playlistId", password)
    }

    fun getPassword(playlistId: String): String = getSecret("pw_$playlistId")

    fun deletePassword(playlistId: String) {
        deleteSecret("pw_$playlistId")
    }

    fun putSecret(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    fun getSecret(key: String): String = prefs.getString(key, "") ?: ""

    fun deleteSecret(key: String) {
        prefs.edit().remove(key).apply()
    }

    fun exportPasswords(): Map<String, String> {
        return prefs.all.mapNotNull { (k, v) ->
            if (k.startsWith("pw_") && v is String) k.removePrefix("pw_") to v else null
        }.toMap()
    }

    companion object {
        const val OPENSUBTITLES = "opensubtitles_password"
    }
}
