package com.nova.iptv.data.player

import androidx.media3.common.MimeTypes
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.zip.GZIPInputStream

/** Subtitle formats Media3 can side-load, with the file extension and MIME type to use. */
enum class SubtitleFormat(val extension: String, val mimeType: String) {
    SRT("srt", MimeTypes.APPLICATION_SUBRIP),
    VTT("vtt", MimeTypes.TEXT_VTT),
    SSA("ass", MimeTypes.TEXT_SSA),
    ;

    companion object {
        fun forExtension(ext: String): SubtitleFormat? = when (ext.lowercase()) {
            "srt" -> SRT
            "vtt" -> VTT
            "ass", "ssa" -> SSA
            else -> null
        }
    }
}

data class SubtitlePayload(val text: String, val format: SubtitleFormat)

/**
 * Turns downloaded bytes into subtitle text that is safe to hand to Media3, or explains why not.
 *
 * Rejects what used to be saved as a ".srt" regardless: HTML error pages, empty or oversized
 * bodies, archives and text that is not a subtitle. The format is detected from the content, so
 * WebVTT or SSA is never mislabelled as SubRip.
 */
object SubtitleContent {
    const val MAX_BYTES = 2 * 1024 * 1024
    private val BYTE_ORDER_MARK = Char(0xFEFF).toString()

    private val srtCue = Regex("""(?m)^\s*\d{1,2}:\d{2}:\d{2}[,.]\d{1,3}\s*-->\s*\d{1,2}:\d{2}:\d{2}[,.]\d{1,3}""")
    private val vttCue = Regex("""(?m)^\s*(?:\d{1,2}:)?\d{2}:\d{2}\.\d{3}\s*-->""")
    private val html = Regex("""^\s*(?:<!doctype\s+html|<html|<head|<body)""", RegexOption.IGNORE_CASE)

    fun decode(bytes: ByteArray): Result<SubtitlePayload> = runCatching {
        if (bytes.size > MAX_BYTES) throw SubtitleFailure(SubtitleFailure.Reason.INVALID_CONTENT, "too_large")
        val raw = if (isGzip(bytes)) gunzipBounded(bytes) else bytes
        if (isZip(raw)) throw SubtitleFailure(SubtitleFailure.Reason.INVALID_CONTENT, "archive")
        val text = decodeText(raw).removePrefix(BYTE_ORDER_MARK).trim()
        if (text.isEmpty()) throw SubtitleFailure(SubtitleFailure.Reason.INVALID_CONTENT, "empty")
        if (html.containsMatchIn(text.take(512))) throw SubtitleFailure(SubtitleFailure.Reason.INVALID_CONTENT, "html")
        SubtitlePayload(text, detectFormat(text) ?: throw SubtitleFailure(SubtitleFailure.Reason.INVALID_CONTENT, "not_subtitle"))
    }

    fun detectFormat(text: String): SubtitleFormat? = when {
        text.startsWith("WEBVTT") && vttCue.containsMatchIn(text) -> SubtitleFormat.VTT
        text.contains("[Script Info]", ignoreCase = true) && text.contains("Dialogue:", ignoreCase = true) -> SubtitleFormat.SSA
        srtCue.containsMatchIn(text) -> SubtitleFormat.SRT
        else -> null
    }

    private fun isGzip(b: ByteArray) = b.size >= 2 && b[0] == 0x1f.toByte() && b[1] == 0x8b.toByte()

    private fun isZip(b: ByteArray) = b.size >= 4 && b[0] == 'P'.code.toByte() && b[1] == 'K'.code.toByte() &&
        b[2].toInt() in 1..7 && b[3].toInt() in 2..8

    /** Inflates at most [MAX_BYTES]; a larger result is rejected rather than buffered. */
    private fun gunzipBounded(bytes: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        try {
            GZIPInputStream(bytes.inputStream()).use { input ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                    if (out.size() > MAX_BYTES) throw SubtitleFailure(SubtitleFailure.Reason.INVALID_CONTENT, "too_large")
                }
            }
        } catch (e: IOException) {
            throw SubtitleFailure(SubtitleFailure.Reason.INVALID_CONTENT, "bad_gzip")
        }
        return out.toByteArray()
    }

    /** UTF-8 when valid (most OpenSubtitles files), otherwise Windows-1252 (older SubRip files). */
    private fun decodeText(bytes: ByteArray): String = try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    } catch (e: CharacterCodingException) {
        String(bytes, Charset.forName("windows-1252"))
    }
}

/**
 * Why a subtitle search or download failed, so the user is told something actionable: a used-up
 * daily quota is not a network problem, and neither is "no subtitles exist".
 */
class SubtitleFailure(val reason: Reason, detail: String = reason.name.lowercase()) : Exception(detail) {
    enum class Reason {
        MISSING_KEY,
        AUTH,
        QUOTA,
        RATE_LIMITED,
        NOT_FOUND,
        SERVER,
        NETWORK,
        INVALID_CONTENT,
        UNKNOWN,
    }

    companion object {
        /** OpenSubtitles status codes: 401 bad key/token, 406 download quota, 429 too many requests. */
        fun fromHttp(code: Int): Reason = when (code) {
            401, 403 -> Reason.AUTH
            406 -> Reason.QUOTA
            429 -> Reason.RATE_LIMITED
            404, 410 -> Reason.NOT_FOUND
            in 500..599 -> Reason.SERVER
            else -> Reason.UNKNOWN
        }
    }
}
