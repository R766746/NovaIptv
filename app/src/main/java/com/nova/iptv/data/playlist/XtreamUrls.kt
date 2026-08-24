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
    val portal: String = "",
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
            // Only rewrite one-segment stored paths (/live/55.ts). Leave
            // multi-segment provider URLs alone so m3u_plus tokens survive.
            if (parts.size != 1) return url
            return url.substring(0, idx) + marker + creds.user + "/" + creds.pass + "/" + file
        }
        return url
    }

    fun extractPassword(url: String, user: String): String {
        if (url.isBlank() || user.isBlank()) return ""
        val token = "/$user/"
        val idx = url.indexOf(token)
        if (idx < 0) return ""
        val rest = url.substring(idx + token.length)
        return rest.substringBefore('/').substringBefore('?')
    }

    fun rebuild(kind: String, portal: String, creds: XtreamCreds, streamId: String, ext: String): String {
        if (!creds.xtream || creds.pass.isBlank() || streamId.isBlank()) return ""
        val root = portal.trimEnd('/')
        val suffix = ext.trim().trimStart('.').ifBlank { if (kind == "live") "ts" else "mp4" }
        return "$root/$kind/${creds.user}/${creds.pass}/$streamId.$suffix"
    }

    fun fileExt(url: String, fallback: String): String {
        val file = url.substringAfterLast('/').substringBefore('?')
        val ext = file.substringAfter('.', "")
        return ext.ifBlank { fallback }
    }

    fun streamIdFromUrl(url: String): String {
        val file = url.substringAfterLast('/').substringBefore('?')
        return file.substringBefore('.')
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

    fun playable(channel: Channel, creds: XtreamCreds, portal: String = ""): Channel {
        if (!creds.xtream) return channel
        val rebuilt = rebuild(
            kind = "live",
            portal = portal.ifBlank { creds.portal },
            creds = creds,
            streamId = channel.xtreamStreamId.ifBlank { streamIdFromUrl(channel.streamUrl) },
            ext = fileExt(channel.streamUrl, "ts"),
        )
        val url = rebuilt.ifBlank { inject(channel.streamUrl, creds) }
        return if (url == channel.streamUrl) channel else channel.copy(streamUrl = url)
    }

    fun playable(item: VodItem, creds: XtreamCreds, portal: String = ""): VodItem {
        if (!creds.xtream) return item
        val kind = if (item.kind.name.equals("SERIES", true)) "series" else "movie"
        val rebuilt = rebuild(
            kind = kind,
            portal = portal.ifBlank { creds.portal },
            creds = creds,
            streamId = item.xtreamId.ifBlank { streamIdFromUrl(item.streamUrl) },
            ext = fileExt(item.streamUrl, "mp4"),
        )
        val url = when {
            item.streamUrl.isBlank() && item.xtreamId.isBlank() -> item.streamUrl
            rebuilt.isNotBlank() && item.kind.name.equals("MOVIE", true) -> rebuilt
            else -> inject(item.streamUrl, creds)
        }
        return if (url == item.streamUrl) item else item.copy(streamUrl = url)
    }

    fun playable(episode: Episode, creds: XtreamCreds, portal: String = ""): Episode {
        if (!creds.xtream) return episode
        val episodeId = episode.id.substringAfterLast(":episode:").ifBlank { streamIdFromUrl(episode.streamUrl) }
        val rebuilt = rebuild(
            kind = "series",
            portal = portal.ifBlank { creds.portal },
            creds = creds,
            streamId = episodeId,
            ext = fileExt(episode.streamUrl, "mp4"),
        )
        val url = rebuilt.ifBlank { inject(episode.streamUrl, creds) }
        return if (url == episode.streamUrl) episode else episode.copy(streamUrl = url)
    }

    fun creds(type: String, user: String, pass: String): XtreamCreds {
        val xtream = type.equals(PlaylistType.XTREAM.name, true)
        return if (!xtream) XtreamCreds.None else XtreamCreds(true, user, pass)
    }

    private fun enc(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())
}
