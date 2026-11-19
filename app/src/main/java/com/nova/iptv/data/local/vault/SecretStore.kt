package com.nova.iptv.data.local.vault

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.core.okio.OkioStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import timber.log.Timber
import java.io.File
import okio.FileSystem
import okio.Path.Companion.toOkioPath

/**
 * Synchronous access to the encrypted secrets map. [com.nova.iptv.domain.contract.CredentialStore]
 * is synchronous (callers expect `putSecret` to have committed when it returns), as the old
 * EncryptedSharedPreferences `commit()` was, so these calls block on DataStore.
 */
internal interface SecretStore {
    fun snapshot(): Map<String, String>

    /** Applies [transform] atomically and durably; returns the stored map. Throws on failure. */
    fun update(transform: (Map<String, String>) -> Map<String, String>): Map<String, String>

    /** Reads the file from disk, bypassing DataStore's in-memory copy, to confirm a write landed. */
    fun readFromDisk(): Map<String, String>
}

internal class DataStoreSecretStore(
    private val dataStore: DataStore<Map<String, String>>,
    private val file: File,
    private val serializer: SecretsSerializer,
) : SecretStore {

    override fun snapshot(): Map<String, String> = runBlocking { dataStore.data.first() }

    override fun update(transform: (Map<String, String>) -> Map<String, String>): Map<String, String> =
        runBlocking { dataStore.updateData { transform(it) } }

    override fun readFromDisk(): Map<String, String> =
        if (!file.exists()) emptyMap() else serializer.readBlob(file.readBytes())

    companion object {
        const val FILE_NAME = "nova_vault_v2.vault"

        // DataStore allows one active instance per file in a process; tests and the app may build
        // several PasswordVaults, so instances are shared by path.
        private val open = HashMap<String, DataStoreSecretStore>()

        fun create(file: File, cipher: VaultCipher): DataStoreSecretStore = synchronized(open) {
            open.getOrPut(file.absolutePath) {
                val serializer = SecretsSerializer(cipher)
                // OkioStorage replaces the file with an atomic move that also works on a Windows
                // test host (the default FileStorage's renameTo cannot overwrite there).
                val dataStore = DataStoreFactory.create(
                    storage = OkioStorage(FileSystem.SYSTEM, serializer) { file.toOkioPath() },
                    // Authentication failed: the data cannot be read with this key (e.g. the key
                    // was lost). Start empty so the vault keeps working; secrets must be re-entered.
                    corruptionHandler = ReplaceFileCorruptionHandler {
                        Timber.w("Secure vault could not be decrypted; starting empty")
                        emptyMap()
                    },
                    scope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
                )
                DataStoreSecretStore(dataStore, file, serializer)
            }
        }

        /**
         * The app's vault, or null when the AndroidKeyStore cannot provide a working key. Null
         * means secure storage is unavailable: nothing is written anywhere, never in plaintext.
         */
        fun openDefault(context: Context): SecretStore? = runCatching {
            val cipher = AesGcmVaultCipher { AndroidKeystoreKey.getOrCreate() }
            // Probe once so an unusable Keystore is detected now, not on the first save.
            val probe = byteArrayOf(1, 2, 3)
            check(cipher.decrypt(cipher.encrypt(probe)).contentEquals(probe)) { "keystore probe mismatch" }
            create(File(context.filesDir, "datastore/$FILE_NAME"), cipher)
        }.onFailure { err ->
            Timber.e(err, "Android Keystore unavailable; secret writes are disabled")
        }.getOrNull()
    }
}
