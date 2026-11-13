package com.nova.iptv.player

import androidx.media3.common.MimeTypes
import com.nova.iptv.data.player.SubtitleContent
import com.nova.iptv.data.player.SubtitleFailure
import com.nova.iptv.data.player.SubtitleFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

class SubtitleContentTest {

    private val srt = "1\n00:00:01,000 --> 00:00:03,500\nHello there\n\n2\n00:00:04,000 --> 00:00:06,000\nGeneral Kenobi\n"
    private val vtt = "WEBVTT\n\n00:01.000 --> 00:03.500\nHello there\n"
    private val ssa = "[Script Info]\nTitle: x\n\n[Events]\nFormat: Layer, Start, End, Style, Text\nDialogue: 0,0:00:01.00,0:00:03.50,Default,Hello\n"

    private fun gzip(text: String): ByteArray = ByteArrayOutputStream().also { out ->
        GZIPOutputStream(out).use { it.write(text.toByteArray()) }
    }.toByteArray()

    private fun reasonOf(bytes: ByteArray): String? =
        (SubtitleContent.decode(bytes).exceptionOrNull() as? SubtitleFailure)?.message

    @Test
    fun `detects SubRip, WebVTT and SSA from the content`() {
        assertEquals(SubtitleFormat.SRT, SubtitleContent.decode(srt.toByteArray()).getOrThrow().format)
        assertEquals(SubtitleFormat.VTT, SubtitleContent.decode(vtt.toByteArray()).getOrThrow().format)
        assertEquals(SubtitleFormat.SSA, SubtitleContent.decode(ssa.toByteArray()).getOrThrow().format)
    }

    @Test
    fun `gzip responses are unpacked`() {
        val payload = SubtitleContent.decode(gzip(srt)).getOrThrow()
        assertEquals(SubtitleFormat.SRT, payload.format)
        assertTrue(payload.text.contains("General Kenobi"))
    }

    @Test
    fun `html error pages, empty bodies and plain text are rejected`() {
        assertEquals("html", reasonOf("<!DOCTYPE html><html><body>Quota exceeded</body></html>".toByteArray()))
        assertEquals("html", reasonOf("  <html><head></head></html>".toByteArray()))
        assertEquals("empty", reasonOf("   \n  ".toByteArray()))
        assertEquals("not_subtitle", reasonOf("""{"message":"You have downloaded your allowed 5 subtitles"}""".toByteArray()))
    }

    @Test
    fun `archives and broken gzip are rejected`() {
        val zip = byteArrayOf('P'.code.toByte(), 'K'.code.toByte(), 3, 4, 0, 0, 0, 0)
        assertEquals("archive", reasonOf(zip))
        assertEquals("bad_gzip", reasonOf(byteArrayOf(0x1f, 0x8b.toByte(), 1, 2, 3)))
    }

    @Test
    fun `oversized bodies are rejected before and after unpacking`() {
        val big = ByteArray(SubtitleContent.MAX_BYTES + 1) { 'a'.code.toByte() }
        assertEquals("too_large", reasonOf(big))
        // A small gzip that inflates past the cap (a "zip bomb") is stopped while inflating.
        assertEquals("too_large", reasonOf(gzip(srt + "x".repeat(SubtitleContent.MAX_BYTES + 10))))
    }

    @Test
    fun `byte order mark is removed and legacy encodings are read`() {
        val withBom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + srt.toByteArray()
        assertTrue(SubtitleContent.decode(withBom).getOrThrow().text.startsWith("1"))
        // "Café" in Windows-1252 is not valid UTF-8.
        val cp1252 = "1\n00:00:01,000 --> 00:00:02,000\nCaf".toByteArray() + byteArrayOf(0xE9.toByte())
        assertTrue(SubtitleContent.decode(cp1252).getOrThrow().text.endsWith("Café"))
    }

    @Test
    fun `failures from the server are classified`() {
        assertEquals(SubtitleFailure.Reason.AUTH, SubtitleFailure.fromHttp(401))
        assertEquals(SubtitleFailure.Reason.QUOTA, SubtitleFailure.fromHttp(406))
        assertEquals(SubtitleFailure.Reason.RATE_LIMITED, SubtitleFailure.fromHttp(429))
        assertEquals(SubtitleFailure.Reason.NOT_FOUND, SubtitleFailure.fromHttp(410))
        assertEquals(SubtitleFailure.Reason.SERVER, SubtitleFailure.fromHttp(503))
        assertEquals(SubtitleFailure.Reason.UNKNOWN, SubtitleFailure.fromHttp(418))
    }

    @Test
    fun `file extensions map to Media3 subtitle types`() {
        assertEquals(MimeTypes.APPLICATION_SUBRIP, SubtitleFormat.forExtension("srt")?.mimeType)
        assertEquals(MimeTypes.TEXT_VTT, SubtitleFormat.forExtension("VTT")?.mimeType)
        assertEquals(MimeTypes.TEXT_SSA, SubtitleFormat.forExtension("ssa")?.mimeType)
        assertEquals(MimeTypes.TEXT_SSA, SubtitleFormat.forExtension("ass")?.mimeType)
        assertNull(SubtitleFormat.forExtension("sub"))
        assertFalse(SubtitleFormat.entries.any { it.extension.isBlank() })
    }
}
