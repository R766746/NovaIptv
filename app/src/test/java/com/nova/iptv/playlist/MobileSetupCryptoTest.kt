package com.nova.iptv.playlist

import com.nova.iptv.data.network.mobilesetup.MobileSetupCrypto
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import javax.crypto.AEADBadTagException

class MobileSetupCryptoTest {

    private fun fromHex(hex: String): ByteArray {
        val clean = hex.replace(" ", "").trim()
        val len = clean.length
        val data = ByteArray(len / 2)
        var i = 0
        while (i < len) {
            data[i / 2] = ((Character.digit(clean[i], 16) shl 4) + Character.digit(clean[i + 1], 16)).toByte()
            i += 2
        }
        return data
    }

    private fun toHex(bytes: ByteArray): String =
        bytes.joinToString("") { "%02x".format(it) }

    @Test
    fun rfc7748TestVectorsMatch() {
        val alicePriv = fromHex("77076d0a7318a57d3c16c17251b26645df4c2f87ebc0992ab177fba51db92c2a")
        val alicePubExpected = "8520f0098930a754748b7ddcb43ef75a0dbf3a0d26381af4eba4a98eaa9b4e6a"
        val bobPriv = fromHex("5dab087e624a8a4b79e17f8b83800ee66f3bb1292618b6fd1c2f8b27ff88e0eb")
        val bobPubExpected = "de9edb7d7b7dc1b4d35b61c2ece435373f8343c85b78674dadfc7e146f882b4f"
        val sharedExpected = "4a5d9d5ba4ce2de1728e3bf480350f25e07e21c947d19e3376f09b3c1e161742"

        val alicePub = MobileSetupCrypto.computeSharedSecret(alicePriv, ByteArray(32).apply { this[0] = 9 })
        assertEquals(alicePubExpected, toHex(alicePub))

        val bobPub = MobileSetupCrypto.computeSharedSecret(bobPriv, ByteArray(32).apply { this[0] = 9 })
        assertEquals(bobPubExpected, toHex(bobPub))

        val sharedAlice = MobileSetupCrypto.computeSharedSecret(alicePriv, bobPub)
        assertEquals(sharedExpected, toHex(sharedAlice))

        val sharedBob = MobileSetupCrypto.computeSharedSecret(bobPriv, alicePub)
        assertEquals(sharedExpected, toHex(sharedBob))
    }

    @Test
    fun endToEndEcdhAndAesGcmRoundTrip() {
        val serverKeys = MobileSetupCrypto.generateKeyPair()
        val clientKeys = MobileSetupCrypto.generateKeyPair()

        val pin = "849201"
        val sessionNonce = "nonce-abcd-1234"

        val serverShared = MobileSetupCrypto.computeSharedSecret(serverKeys.privateKey, clientKeys.publicKey)
        val clientShared = MobileSetupCrypto.computeSharedSecret(clientKeys.privateKey, serverKeys.publicKey)
        assertArrayEquals(serverShared, clientShared)

        val clientAesKey = MobileSetupCrypto.deriveAesKey(clientShared, pin, sessionNonce)
        val serverAesKey = MobileSetupCrypto.deriveAesKey(serverShared, pin, sessionNonce)
        assertArrayEquals(clientAesKey, serverAesKey)

        val iv = ByteArray(12) { it.toByte() }
        val plaintext = "{\"name\":\"Test Playlist\",\"type\":\"XTREAM\"}".toByteArray(Charsets.UTF_8)

        val encrypted = MobileSetupCrypto.encrypt(clientAesKey, iv, plaintext)
        val decrypted = MobileSetupCrypto.decrypt(serverAesKey, iv, encrypted.ciphertext, encrypted.tag)

        assertArrayEquals(plaintext, decrypted)
        assertEquals("{\"name\":\"Test Playlist\",\"type\":\"XTREAM\"}", String(decrypted, Charsets.UTF_8))
    }

    @Test(expected = AEADBadTagException::class)
    fun tamperedCiphertextFailsAuthentication() {
        val serverKeys = MobileSetupCrypto.generateKeyPair()
        val clientKeys = MobileSetupCrypto.generateKeyPair()
        val pin = "123456"
        val nonce = "session-nonce"

        val shared = MobileSetupCrypto.computeSharedSecret(serverKeys.privateKey, clientKeys.publicKey)
        val aesKey = MobileSetupCrypto.deriveAesKey(shared, pin, nonce)
        val iv = ByteArray(12) { (it + 1).toByte() }
        val plaintext = "Sensitive data".toByteArray(Charsets.UTF_8)

        val encrypted = MobileSetupCrypto.encrypt(aesKey, iv, plaintext)
        // Tamper with ciphertext
        encrypted.ciphertext[0] = (encrypted.ciphertext[0].toInt() xor 0x01).toByte()

        MobileSetupCrypto.decrypt(aesKey, iv, encrypted.ciphertext, encrypted.tag)
    }

    @Test(expected = AEADBadTagException::class)
    fun wrongPinFailsAuthentication() {
        val serverKeys = MobileSetupCrypto.generateKeyPair()
        val clientKeys = MobileSetupCrypto.generateKeyPair()
        val nonce = "session-nonce"

        val shared = MobileSetupCrypto.computeSharedSecret(serverKeys.privateKey, clientKeys.publicKey)
        val clientAesKey = MobileSetupCrypto.deriveAesKey(shared, "123456", nonce)
        val serverAesKey = MobileSetupCrypto.deriveAesKey(shared, "654321", nonce) // Wrong PIN
        val iv = ByteArray(12)

        val encrypted = MobileSetupCrypto.encrypt(clientAesKey, iv, "Payload".toByteArray())
        MobileSetupCrypto.decrypt(serverAesKey, iv, encrypted.ciphertext, encrypted.tag)
    }
}
