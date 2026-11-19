package com.nova.iptv.data.network.mobilesetup

import java.math.BigInteger
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Ephemeral X25519 Diffie-Hellman and AES-256-GCM authenticated encryption for Mobile Setup.
 *
 * Implements Curve25519 scalar multiplication (RFC 7748) in pure Kotlin with [BigInteger],
 * requiring no additional libraries or native dependencies, compatible with minSdk 26+.
 */
internal object MobileSetupCrypto {
    private val P = BigInteger.valueOf(2).pow(255).subtract(BigInteger.valueOf(19))
    private val A24 = BigInteger.valueOf(121665)
    private val BASE_U = BigInteger.valueOf(9)

    fun generateKeyPair(random: SecureRandom = SecureRandom()): KeyPair {
        val privateKey = ByteArray(32)
        random.nextBytes(privateKey)
        clamp(privateKey)
        val publicKey = scalarMultiply(privateKey, BASE_U)
        return KeyPair(privateKey = privateKey, publicKey = publicKey)
    }

    fun generateSessionNonce(random: SecureRandom = SecureRandom()): String {
        val nonce = ByteArray(16)
        random.nextBytes(nonce)
        return toHex(nonce)
    }

    fun toHex(bytes: ByteArray): String =
        bytes.joinToString("") { "%02x".format(it) }

    fun fromHex(hex: String): ByteArray {
        val clean = hex.replace(" ", "").trim()
        val len = clean.length
        require(len % 2 == 0) { "Hex string must have even length" }
        val out = ByteArray(len / 2)
        var i = 0
        while (i < len) {
            val high = Character.digit(clean[i], 16)
            val low = Character.digit(clean[i + 1], 16)
            require(high != -1 && low != -1) { "Invalid hex character" }
            out[i / 2] = ((high shl 4) or low).toByte()
            i += 2
        }
        return out
    }

    fun computeSharedSecret(privateKey: ByteArray, peerPublicKey: ByteArray): ByteArray {
        val u = decodeUCoordinate(peerPublicKey)
        return scalarMultiply(privateKey, u)
    }

    fun deriveAesKey(sharedSecret: ByteArray, pin: String, sessionNonce: String): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(sharedSecret)
        digest.update(pin.trim().toByteArray(Charsets.UTF_8))
        digest.update(sessionNonce.trim().toByteArray(Charsets.UTF_8))
        return digest.digest()
    }

    fun decrypt(
        aesKey: ByteArray,
        iv: ByteArray,
        ciphertext: ByteArray,
        tag: ByteArray,
    ): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val spec = GCMParameterSpec(128, iv)
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(aesKey, "AES"), spec)
        val combined = ByteArray(ciphertext.size + tag.size)
        System.arraycopy(ciphertext, 0, combined, 0, ciphertext.size)
        System.arraycopy(tag, 0, combined, ciphertext.size, tag.size)
        return cipher.doFinal(combined)
    }

    fun encrypt(
        aesKey: ByteArray,
        iv: ByteArray,
        plaintext: ByteArray,
    ): EncryptionResult {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val spec = GCMParameterSpec(128, iv)
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(aesKey, "AES"), spec)
        val encrypted = cipher.doFinal(plaintext)
        val ciphertextSize = encrypted.size - 16
        val ciphertext = encrypted.copyOfRange(0, ciphertextSize)
        val tag = encrypted.copyOfRange(ciphertextSize, encrypted.size)
        return EncryptionResult(ciphertext = ciphertext, tag = tag)
    }

    internal fun clamp(k: ByteArray) {
        k[0] = (k[0].toInt() and 248).toByte()
        k[31] = (k[31].toInt() and 127 or 64).toByte()
    }

    internal fun decodeUCoordinate(u: ByteArray): BigInteger {
        val copy = u.copyOf(32)
        copy[31] = (copy[31].toInt() and 127).toByte()
        return decodeLittleEndian(copy).mod(P)
    }

    internal fun decodeLittleEndian(bytes: ByteArray): BigInteger {
        val reversed = bytes.reversedArray()
        return BigInteger(1, reversed)
    }

    internal fun encodeLittleEndian(value: BigInteger): ByteArray {
        val raw = value.mod(P).toByteArray()
        val result = ByteArray(32)
        for (i in 0 until 32) {
            val byteIndex = raw.size - 1 - i
            if (byteIndex >= 0) {
                result[i] = raw[byteIndex]
            }
        }
        return result
    }

    internal fun scalarMultiply(scalar: ByteArray, uCoordinate: BigInteger): ByteArray {
        val kBytes = scalar.copyOf(32)
        clamp(kBytes)
        val k = decodeLittleEndian(kBytes)

        val x1 = uCoordinate.mod(P)
        var x2 = BigInteger.ONE
        var z2 = BigInteger.ZERO
        var x3 = x1
        var z3 = BigInteger.ONE
        var swap = 0

        for (t in 254 downTo 0) {
            val kt = if (k.testBit(t)) 1 else 0
            swap = swap xor kt
            if (swap == 1) {
                val tx = x2; x2 = x3; x3 = tx
                val tz = z2; z2 = z3; z3 = tz
            }
            swap = kt

            val a = (x2 + z2).mod(P)
            val aa = (a * a).mod(P)
            val b = (x2 - z2).mod(P)
            val bb = (b * b).mod(P)
            val e = (aa - bb).mod(P)
            val c = (x3 + z3).mod(P)
            val d = (x3 - z3).mod(P)
            val da = (d * a).mod(P)
            val cb = (c * b).mod(P)
            x3 = ((da + cb) * (da + cb)).mod(P)
            val diff = (da - cb).mod(P)
            z3 = (x1 * (diff * diff).mod(P)).mod(P)
            x2 = (aa * bb).mod(P)
            z2 = (e * (aa + A24 * e)).mod(P)
        }
        if (swap == 1) {
            val tx = x2; x2 = x3; x3 = tx
            val tz = z2; z2 = z3; z3 = tz
        }
        val result = (x2 * z2.modInverse(P)).mod(P)
        return encodeLittleEndian(result)
    }

    data class KeyPair(val privateKey: ByteArray, val publicKey: ByteArray)
    data class EncryptionResult(val ciphertext: ByteArray, val tag: ByteArray)
}
