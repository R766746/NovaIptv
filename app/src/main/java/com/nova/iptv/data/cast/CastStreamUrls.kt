package com.nova.iptv.data.cast

/**
 * What a Cast receiver can actually play from a provider URL — and the one URL fix that matters most.
 *
 * The receiver fetches the stream itself, so the shape of the URL decides everything: HLS playlists and
 * progressive MP4 are fine, a raw MPEG-TS endpoint is not. Xtream providers publish the same live
 * channel under both shapes (`/live/user/pass/1234.ts` and `/live/user/pass/1234.m3u8`), so casting the
 * HLS twin is the difference between "connects, spins, fails" and playing.
 *
 * Pure on purpose: the playlist rewriting below is the fiddliest part of the gateway and is pinned by
 * JVM tests.
 */
object CastStreamUrls {

    const val HLS_MIME = "application/x-mpegURL"
    const val MP4_MIME = "video/mp4"

    /** Empty string when the URL shape is not something a receiver can fetch. */
    fun mimeFor(url: String): String = when (extension(url)) {
        "m3u8", "m3u" -> HLS_MIME
        "mp4", "m4v", "mov" -> MP4_MIME
        else -> ""
    }

    fun castable(url: String): Boolean = mimeFor(url).isNotEmpty()

    /**
     * The HLS twin of a raw transport-stream URL, or null when the URL is not one. Only the extension
     * is rewritten: provider auth lives in the path, not in the query.
     */
    fun hlsVariant(url: String): String? {
        if (extension(url) != "ts") return null
        val cut = url.indexOf('?')
        val path = if (cut >= 0) url.substring(0, cut) else url
        val query = if (cut >= 0) url.substring(cut) else ""
        return path.dropLast(3) + ".m3u8" + query
    }

    fun isHlsPlaylist(body: String): Boolean = body.trimStart().removePrefix("\uFEFF").trimStart().startsWith("#EXTM3U")

    /**
     * Rewrites every URI a playlist points at — `#EXT-X-KEY` and `#EXT-X-MAP` attributes as well as
     * plain segment lines — through [wrap], after resolving relative URIs against the playlist's own
     * URL. Tags and comments pass through untouched.
     */
    fun rewritePlaylist(body: String, baseUrl: String, wrap: (String) -> String): String =
        body.lineSequence().joinToString("\n") { line ->
            when {
                line.isBlank() -> line
                line.startsWith("#") -> URI_ATTRIBUTE.replace(line) { match ->
                    "URI=\"" + wrap(resolve(baseUrl, match.groupValues[1])) + "\""
                }
                else -> wrap(resolve(baseUrl, line.trim()))
            }
        }

    private val URI_ATTRIBUTE = Regex("URI=\"([^\"]*)\"")

    private fun extension(url: String): String {
        val path = url.substringBefore('?').substringBefore('#')
        val dot = path.lastIndexOf('.')
        if (dot < 0 || dot == path.lastIndex) return ""
        return path.substring(dot + 1).lowercase()
    }

    private fun resolve(baseUrl: String, uri: String): String {
        if (uri.startsWith("http://") || uri.startsWith("https://")) return uri
        if (uri.startsWith("//")) return "https:" + uri
        val root = baseUrl.substringBefore('?').substringBefore('#')
        return when {
            uri.startsWith("/") -> origin(root) + uri
            else -> root.substringBeforeLast('/', "") + "/" + uri
        }
    }

    private fun origin(url: String): String {
        val schemeEnd = url.indexOf("://")
        if (schemeEnd < 0) return ""
        val slash = url.indexOf('/', schemeEnd + 3)
        return if (slash < 0) url else url.substring(0, slash)
    }
}
