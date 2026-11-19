package com.nova.iptv.domain.contract

/**
 * Pure domain contract for secure storage of credentials (passwords, tokens, API keys).
 * Platform implementations must use secure storage (Keystore, EncryptedSharedPreferences)
 * and prevent credentials from ever leaking to Room, logs, routes, or backups.
 */
interface CredentialStore {
    val isSecureStorageAvailable: Boolean get() = true

    fun putSecret(key: String, value: String): Boolean
    fun getSecret(key: String): String
    fun deleteSecret(key: String)

    fun putPassword(playlistId: String, password: String): Boolean
    fun getPassword(playlistId: String): String
    fun deletePassword(playlistId: String)

    fun putMac(playlistId: String, mac: String): Boolean = putSecret("mac:$playlistId", mac)
    fun getMac(playlistId: String): String = getSecret("mac:$playlistId")
    fun deleteMac(playlistId: String) = deleteSecret("mac:$playlistId")

    companion object {
        const val OPENSUBTITLES = "opensubtitles_password"
    }
}
