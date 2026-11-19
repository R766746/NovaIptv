package com.nova.iptv.data.local.vault

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.okio.OkioSerializer
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import javax.crypto.AEADBadTagException
import okio.BufferedSink
import okio.BufferedSource

/**
 * DataStore serializer for the secrets map. The whole file is one AES-GCM blob ([VaultCipher]);
 * nothing in it is readable without the key.
 *
 * A blob that fails authentication (or decodes to garbage) is a [CorruptionException]: the data
 * cannot be recovered with this key. Any other failure (Keystore temporarily unusable) is an
 * [IOException], so DataStore reports an error instead of treating the file as corrupt and
 * replacing it.
 */
internal class SecretsSerializer(private val cipher: VaultCipher) : OkioSerializer<Map<String, String>> {

    override val defaultValue: Map<String, String> = emptyMap()

    override suspend fun readFrom(source: BufferedSource): Map<String, String> = readBlob(source.readByteArray())

    /** Decrypts and decodes a whole vault file. */
    fun readBlob(blob: ByteArray): Map<String, String> {
        if (blob.isEmpty()) return emptyMap()
        val plain = try {
            cipher.decrypt(blob)
        } catch (e: AEADBadTagException) {
            throw CorruptionException("vault file failed authentication", e)
        } catch (e: Exception) {
            throw IOException("vault key unavailable", e)
        }
        return try {
            decode(plain)
        } catch (e: IOException) {
            throw CorruptionException("vault file has an unknown layout", e)
        } finally {
            plain.fill(0)
        }
    }

    override suspend fun writeTo(t: Map<String, String>, sink: BufferedSink) {
        val plain = encode(t)
        try {
            sink.write(cipher.encrypt(plain))
        } finally {
            plain.fill(0)
        }
    }

    internal companion object {
        private const val FORMAT = 1

        fun encode(map: Map<String, String>): ByteArray {
            val bytes = ByteArrayOutputStream()
            DataOutputStream(bytes).use { out ->
                out.writeInt(FORMAT)
                out.writeInt(map.size)
                for ((key, value) in map) {
                    writeChunk(out, key.toByteArray(Charsets.UTF_8))
                    writeChunk(out, value.toByteArray(Charsets.UTF_8))
                }
            }
            return bytes.toByteArray()
        }

        fun decode(plain: ByteArray): Map<String, String> {
            DataInputStream(ByteArrayInputStream(plain)).use { input ->
                if (input.readInt() != FORMAT) throw IOException("unknown vault format")
                val count = input.readInt()
                if (count < 0 || count > 100_000) throw IOException("bad entry count")
                val map = LinkedHashMap<String, String>(count)
                repeat(count) {
                    val key = String(readChunk(input), Charsets.UTF_8)
                    val value = String(readChunk(input), Charsets.UTF_8)
                    map[key] = value
                }
                if (input.read() != -1) throw IOException("trailing bytes")
                return map
            }
        }

        private fun writeChunk(out: DataOutputStream, bytes: ByteArray) {
            out.writeInt(bytes.size)
            out.write(bytes)
        }

        private fun readChunk(input: DataInputStream): ByteArray {
            val size = input.readInt()
            if (size < 0 || size > 1_000_000) throw IOException("bad chunk size")
            val bytes = ByteArray(size)
            try {
                input.readFully(bytes)
            } catch (e: EOFException) {
                throw IOException("truncated vault entry", e)
            }
            return bytes
        }
    }
}
