package com.nova.iptv.data.local.vault

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Encrypts and authenticates the whole secrets file. */
internal interface VaultCipher {
    fun encrypt(plain: ByteArray): ByteArray

    /** Throws [javax.crypto.AEADBadTagException] when the data was not produced by this key. */
    fun decrypt(blob: ByteArray): ByteArray
}

/**
 * AES-256-GCM. Blob layout: `[version 1 byte][IV 12 bytes][ciphertext + 16-byte tag]`, with a
 * fixed associated-data label so a blob from another file or format cannot be swapped in.
 *
 * The key comes from [keyProvider]: an AndroidKeyStore key in the app ([AndroidKeystoreKey]), a
 * plain JCA key in JVM unit tests. The cipher lets the provider pick a random IV
 * (AndroidKeyStore requires that).
 */
internal class AesGcmVaultCipher(private val keyProvider: () -> SecretKey) : VaultCipher {

    override fun encrypt(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, keyProvider())
        cipher.updateAAD(AAD)
        val body = cipher.doFinal(plain)
        val iv = cipher.iv
        check(iv.size == IV_BYTES) { "unexpected IV length" }
        return ByteBuffer.allocate(1 + IV_BYTES + body.size)
            .put(VERSION)
            .put(iv)
            .put(body)
            .array()
    }

    override fun decrypt(blob: ByteArray): ByteArray {
        if (blob.size < 1 + IV_BYTES + TAG_BYTES || blob[0] != VERSION) {
            throw javax.crypto.AEADBadTagException("not a vault blob")
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            keyProvider(),
            GCMParameterSpec(TAG_BYTES * 8, blob, 1, IV_BYTES),
        )
        cipher.updateAAD(AAD)
        return cipher.doFinal(blob, 1 + IV_BYTES, blob.size - 1 - IV_BYTES)
    }

    private companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val VERSION: Byte = 1
        const val IV_BYTES = 12
        const val TAG_BYTES = 16
        val AAD = "nova_vault_v2".toByteArray(Charsets.US_ASCII)
    }
}

/** The vault's AES-256-GCM key, generated in and never leaving the AndroidKeyStore. */
internal object AndroidKeystoreKey {
    private const val PROVIDER = "AndroidKeyStore"
    const val ALIAS = "nova_vault_v2_key"

    /** Returns the key, creating it on first use. Throws if the Keystore cannot provide it. */
    fun getOrCreate(alias: String = ALIAS): SecretKey {
        val keyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (keyStore.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }
}
