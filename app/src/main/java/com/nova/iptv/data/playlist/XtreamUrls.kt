package com.nova.iptv.data.playlist

import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.Episode
import com.nova.iptv.domain.model.PlaylistType
import com.nova.iptv.domain.model.VodItem
import java.net.URLEncoder

data class XtreamCreds(
    val xtream: Boolean,
    val user: String,
    val pass: String,
) {
    companion object {
        val None = XtreamCreds(false, "", "")
    }
}

/**
 * Persist Xtream paths **without** username/password. Rebuild the live URL
 * in memory from the vault when playing, recording, or fetching EPG.
 */
object XtreamUrls {
    fun liveStored(root: String, streamId: String): String =
        "${root.trimEnd('/')}/live/$streamId.ts"

    fun movieStored(root: String, streamId: String, ext: String): String =
        "${root.trimEnd('/')}/movie/$streamId.${ext.trim().trimStart('.')}"

    fun seriesStored(root: String, episodeId: String, ext: String): String =
        "${root.trimEnd('/')}/series/$episodeId.${ext.trim().trimStart('.')}"

    fun xmltvStored(base: String): String = "${base.trimEnd('/')}/xmltv.php"

    fun xmltv(base: String, user: String, pass: String): String {
        val root = base.substringBefore("xmltv.php", base).trimEnd('/', '?', '&')
        return "$root/xmltv.php?username=${enc(user)}&password=${enc(pass)}"
    }

    fun redact(url: String, user: String, pass: String): String {
        if (url.isBlank()) return url
        var out = url
        if (user.isNotBlank() && pass.isNotBlank()) {
            out = out.replace("/$user/$pass/", "/")
            val encodedPair = "/${enc(user)}/${enc(pass)}/"
            if (encodedPair != "/$user/$pass/") out = out.replace(encodedPair, "/")
        }
        if (out.contains("xmltv.php", ignoreCase = true)) {
            val root = out.substringBefore("xmltv.php").trimEnd('/', '?', '&')
            return "$root/xmltv.php"
        }
        out = out.replace(Regex("""[?&](username|password)=[^&]*"""), "")
        return out.trimEnd('?', '&')
    }

    fun inject(url: String, creds: XtreamCreds): String {
        if (!creds.xtream || creds.user.isBlank() || creds.pass.isBlank() || url.isBlank()) return url
        if (url.contains("xmltv.php", ignoreCase = true)) {
            return xmltv(url, creds.user, creds.pass)
        }
        for (kind in listOf("live", "movie", "series")) {
            val marker = "/$kind/"
            val idx = url.indexOf(marker, ignoreCase = true)
            if (idx < 0) continue
            val after = url.substring(idx + marker.length)
            val parts = after.split('/')
            val file = parts.last()
            if (parts.size >= 3 && parts[0] == creds.user && parts[1] == creds.pass) return url
            return url.substring(0, idx) + marker + creds.user + "/" + creds.pass + "/" + file
        }
        return url
    }

    fun containsSecret(url: String, pass: String): Boolean =
        pass.isNotBlank() && url.contains(pass)

    fun logSafe(url: String): String {
        var out = url
        if (out.contains("xmltv.php", ignoreCase = true)) {
            return out.substringBefore("xmltv.php") + "xmltv.php"
        }
        out = out.replace(Regex("""/(live|movie|series)/[^/]+/[^/]+/""")) { match ->
            "/${match.groupValues[1]}/***/"
        }
        out = out.replace(Regex("""[?&](username|password)=[^&]*"""), "")
        return out.trimEnd('?', '&')
    }

    fun playable(channel: Channel, creds: XtreamCreds): Channel =
        if (!creds.xtream) channel else channel.copy(streamUrl = inject(channel.streamUrl, creds))

    fun playable(item: VodItem, creds: XtreamCreds): VodItem =
        if (!creds.xtream) item else item.copy(streamUrl = inject(item.streamUrl, creds))

    fun playable(episode: Episode, creds: XtreamCreds): Episode =
        if (!creds.xtream) episode else episode.copy(streamUrl = inject(episode.streamUrl, creds))

    fun creds(type: String, user: String, pass: String): XtreamCreds {
        val xtream = type.equals(PlaylistType.XTREAM.name, true)
        return if (!xtream) XtreamCreds.None else XtreamCreds(true, user, pass)
    }

    private fun enc(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())
}
