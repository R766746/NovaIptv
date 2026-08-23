package com.nova.iptv.data.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.nova.iptv.core.util.ArtworkTitle
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

data class TrailerSource(
    val kind: Kind,
    val value: String,
    val label: String,
) {
    enum class Kind { YOUTUBE, DIRECT }
}

object TrailerIds {
    private val idPattern = Regex("^[A-Za-z0-9_-]{6,20}$")

    fun sanitizeVideoId(raw: String?): String? {
        val id = raw?.trim().orEmpty()
        return id.takeIf { idPattern.matches(it) }
    }

    fun sanitizeDirectUrl(raw: String?): String? {
        val url = raw?.trim().orEmpty()
        if (url.length !in 12..500) return null
        if (' ' in url || '<' in url || '"' in url) return null
        val https = if (url.startsWith("http://")) "https://${url.removePrefix("http://")}" else url
        return https.takeIf { it.startsWith("https://") }
    }
}

/**
 * Official YouTube watch / search pages. Used only when the in-app IFrame
 * and iTunes preview cannot play. Does **not** extract streams.
 */
object YoutubeTrailerPage {
    fun watchUrl(videoId: String): String? {
        val id = TrailerIds.sanitizeVideoId(videoId) ?: return null
        return "https://www.youtube.com/watch?v=$id"
    }

    fun searchUrl(title: String, year: Int?): String? {
        val clean = ArtworkTitle.withoutLanguage(title).ifBlank { ArtworkTitle.clean(title) }
        if (clean.isBlank()) return null
        val query = buildString {
            append(clean)
            year?.takeIf { it in 1900..2100 }?.let { append(" $it") }
            append(" official trailer")
        }
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        return "https://www.youtube.com/results?search_query=$encoded"
    }

    fun openWatch(context: Context, videoId: String): Boolean {
        val url = watchUrl(videoId) ?: return false
        return open(context, Uri.parse(url))
    }

    fun openSearch(context: Context, title: String, year: Int?): Boolean {
        val url = searchUrl(title, year) ?: return false
        return open(context, Uri.parse(url))
    }

    private val youtubePackages = listOf(
        "com.google.android.youtube.tv",
        "com.google.android.youtube.tvunplugged",
        "com.google.android.youtube",
        "com.amazon.firetv.youtube",
    )

    private fun open(context: Context, uri: Uri): Boolean {
        val base = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        for (pkg in youtubePackages) {
            val targeted = Intent(base).setPackage(pkg)
            if (runCatching { context.startActivity(targeted); true }.getOrDefault(false)) return true
        }
        return runCatching { context.startActivity(base); true }.getOrDefault(false)
    }
}
