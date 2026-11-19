package com.nova.iptv.data.local.vault

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import timber.log.Timber
import java.io.File

/**
 * Read-only access to the secret stores of v1.0.x, used only to move their entries into the new
 * vault and then delete them:
 * - `nova_vault`: EncryptedSharedPreferences (androidx.security:security-crypto).
 * - `nova_vault_fallback`: plaintext preferences that versions before 1.0.9 wrote while the
 *   Keystore was failing. Nothing writes to it any more.
 *
 * REMOVE IN v1.2.0 together with the security-crypto dependency: it is kept for one release so
 * installs upgrading from 1.0.x can still read `nova_vault`.
 */
internal interface LegacyVaultSource {
    val encryptedExists: Boolean
    val fallbackExists: Boolean

    /** Entries of `nova_vault`; empty when the file does not exist, null when it exists but cannot be opened. */
    fun readEncrypted(): Map<String, String>?

    fun readFallback(): Map<String, String>

    /** A legacy value for [key] ("" if none). */
    fun get(key: String): String

    fun remove(key: String)

    fun deleteEncrypted(): Boolean

    fun deleteFallback(): Boolean
}

internal class AndroidLegacyVaultSource(private val context: Context) : LegacyVaultSource {

    private var encrypted: SharedPreferences? = null

    private fun prefsFile(name: String) = File(context.applicationInfo.dataDir, "shared_prefs/$name.xml")

    override val encryptedExists: Boolean get() = prefsFile(ENCRYPTED).exists()
    override val fallbackExists: Boolean get() = prefsFile(FALLBACK).exists()

    /** Opens `nova_vault` only if it exists: on a fresh install this creates no legacy file or key. */
    @Synchronized
    private fun encryptedPrefs(): SharedPreferences? {
        encrypted?.let { return it }
        if (!encryptedExists) return null
        return runCatching {
            val key = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                ENCRYPTED,
                key,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        }.onFailure { Timber.e(it, "Legacy encrypted vault could not be opened") }
            .getOrNull()
            ?.also { encrypted = it }
    }

    private fun fallbackPrefs(): SharedPreferences? =
        if (fallbackExists) context.getSharedPreferences(FALLBACK, Context.MODE_PRIVATE) else null

    override fun readEncrypted(): Map<String, String>? {
        if (!encryptedExists) return emptyMap()
        val prefs = encryptedPrefs() ?: return null
        return runCatching { prefs.all.stringEntries() }
            .onFailure { Timber.e(it, "Legacy encrypted vault could not be read") }
            .getOrNull()
    }

    override fun readFallback(): Map<String, String> = fallbackPrefs()?.all?.stringEntries().orEmpty()

    override fun get(key: String): String {
        if (!encryptedExists && !fallbackExists) return ""
        val fromEncrypted = runCatching { encryptedPrefs()?.getString(key, "") }.getOrNull()
        return fromEncrypted?.takeIf(String::isNotBlank)
            ?: fallbackPrefs()?.getString(key, "").orEmpty()
    }

    override fun remove(key: String) {
        runCatching { encryptedPrefs()?.edit()?.remove(key)?.commit() }
        fallbackPrefs()?.edit()?.remove(key)?.commit()
    }

    @Synchronized
    override fun deleteEncrypted(): Boolean {
        if (!encryptedExists) return true
        // Clear first so the in-memory copy Android caches for this file is empty too.
        runCatching { encryptedPrefs()?.edit()?.clear()?.commit() }
        encrypted = null
        return context.deleteSharedPreferences(ENCRYPTED) || !encryptedExists
    }

    override fun deleteFallback(): Boolean {
        if (!fallbackExists) return true
        fallbackPrefs()?.edit()?.clear()?.commit()
        return context.deleteSharedPreferences(FALLBACK) || !fallbackExists
    }

    private fun Map<String, *>.stringEntries(): Map<String, String> =
        entries.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }.toMap()

    private companion object {
        const val ENCRYPTED = "nova_vault"
        const val FALLBACK = "nova_vault_fallback"
    }
}
