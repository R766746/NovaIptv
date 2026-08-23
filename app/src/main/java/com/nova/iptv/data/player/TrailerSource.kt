package com.nova.iptv.data.player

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
