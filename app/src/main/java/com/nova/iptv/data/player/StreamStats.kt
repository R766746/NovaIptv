package com.nova.iptv.data.player

import java.util.Locale
import kotlin.math.roundToInt

/**
 * What the main player is decoding right now, for the Stream info panel. Plain values so the
 * formatting can be tested without a player.
 */
data class StreamStats(
    val width: Int = 0,
    val height: Int = 0,
    val frameRate: Float = 0f,
    val videoMime: String? = null,
    val videoCodecs: String? = null,
    /** Declared stream bitrate in bits per second; 0 or less when the stream does not say. */
    val videoBitrate: Int = 0,
    val audioMime: String? = null,
    val audioCodecs: String? = null,
    val audioChannels: Int = 0,
    val audioLanguage: String? = null,
    val droppedFrames: Int = 0,
    val bufferedMs: Long = 0L,
)

object StreamStatsFormat {
    /** "1920×1080 · 50 fps · H.264 · 6.2 Mbps", leaving out what is unknown. */
    fun video(s: StreamStats): String = listOfNotNull(
        if (s.width > 0 && s.height > 0) "${s.width}×${s.height}" else null,
        frameRate(s.frameRate),
        codecName(s.videoMime, s.videoCodecs),
        bitrate(s.videoBitrate),
    ).joinToString(" · ")

    /** "AAC · 5.1 · English". */
    fun audio(s: StreamStats, display: Locale = Locale.getDefault()): String = listOfNotNull(
        codecName(s.audioMime, s.audioCodecs),
        channels(s.audioChannels),
        language(s.audioLanguage, display),
    ).joinToString(" · ")

    /** "hi"/"hin" → "Hindi"; unknown codes stay as they are, upper-cased. */
    internal fun language(code: String?, display: Locale): String? {
        val c = code?.trim().orEmpty()
        if (c.isBlank() || c.equals("und", ignoreCase = true)) return null
        val name = Locale.forLanguageTag(c).getDisplayLanguage(display)
        return if (name.isBlank() || name.equals(c, ignoreCase = true)) c.uppercase(Locale.ROOT)
        else name.replaceFirstChar { if (it.isLowerCase()) it.titlecase(display) else it.toString() }
    }

    fun buffer(ms: Long): String = String.format(Locale.US, "%.1f s", (ms.coerceAtLeast(0L)) / 1000.0)

    internal fun frameRate(fps: Float): String? {
        if (fps <= 0f || fps.isNaN()) return null
        val rounded = (fps * 100).roundToInt() / 100.0
        return if (rounded % 1.0 == 0.0) "${rounded.toInt()} fps" else String.format(Locale.US, "%.2f fps", rounded)
    }

    internal fun bitrate(bps: Int): String? = when {
        bps <= 0 -> null
        bps >= 1_000_000 -> String.format(Locale.US, "%.1f Mbps", bps / 1_000_000.0)
        else -> "${bps / 1000} kbps"
    }

    internal fun channels(count: Int): String? = when {
        count <= 0 -> null
        count == 1 -> "Mono"
        count == 2 -> "Stereo"
        count == 6 -> "5.1"
        count == 8 -> "7.1"
        else -> "$count ch"
    }

    /** Readable codec from the MIME type, falling back to the RFC 6381 codecs string. */
    internal fun codecName(mime: String?, codecs: String?): String? {
        val m = mime.orEmpty().lowercase(Locale.ROOT)
        val c = codecs.orEmpty().lowercase(Locale.ROOT)
        return when {
            m.endsWith("/avc") || c.startsWith("avc") -> "H.264"
            m.endsWith("/hevc") || c.startsWith("hvc") || c.startsWith("hev") -> "HEVC"
            m.endsWith("/av01") || c.startsWith("av01") -> "AV1"
            m.endsWith("/x-vnd.on2.vp9") || c.startsWith("vp09") -> "VP9"
            m.endsWith("/mpeg2") -> "MPEG-2"
            m == "audio/mp4a-latm" || c.startsWith("mp4a") -> "AAC"
            m == "audio/ac3" || c == "ac-3" -> "AC-3"
            m == "audio/eac3" || m == "audio/eac3-joc" || c == "ec-3" -> "E-AC-3"
            m == "audio/mpeg" || m == "audio/mpeg-l2" -> "MP3/MP2"
            m == "audio/opus" -> "Opus"
            m == "audio/vnd.dts" || m.startsWith("audio/vnd.dts") -> "DTS"
            m.isNotBlank() -> m.substringAfter('/').uppercase(Locale.ROOT)
            c.isNotBlank() -> c.uppercase(Locale.ROOT)
            else -> null
        }
    }
}
