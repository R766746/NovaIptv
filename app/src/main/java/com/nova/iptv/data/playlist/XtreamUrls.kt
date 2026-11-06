package com.nova.iptv.data.playlist

import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.Episode
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.PlaylistType
import com.nova.iptv.domain.model.isXtreamLike
import com.nova.iptv.domain.model.VodItem
import java.net.URLEncoder
import java.net.URI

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

    /** Canonical, credential-free EPG URL key so EPG storage IDs stay stable across auth/refreshes. */
    fun canonicalEpgUrl(url: String): String = redact(url, "", "")

    /** Builds the authenticated XMLTV fetch URL for [playlist] without persisting credentials. */
    fun playableEpgUrl(playlist: Playlist, password: String): String = when {
        playlist.epgUrl.isNotBlank() -> inject(
            playlist.epgUrl,
            creds(playlist.type.name, playlist.username, password, playlist.url),
        )
        playlist.type.isXtreamLike && password.isNotBlank() ->
            xmltv(playlist.url, playlist.username, password)
        else -> ""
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

    fun portalRoot(raw: String): String {
        if (raw.isBlank()) return ""
        var out = raw.trim().substringBefore('?').substringBefore('#')
        for (suffix in listOf("/player_api.php", "/get.php", "/xmltv.php")) {
            if (out.endsWith(suffix, ignoreCase = true)) {
                out = out.dropLast(suffix.length)
                break
            }
        }
        return out.trimEnd('/')
    }

    fun rebuild(kind: String, portal: String, creds: XtreamCreds, streamId: String, ext: String): String {
        val root = portalRoot(portal)
        if (!creds.xtream || creds.pass.isBlank() || streamId.isBlank() || root.isBlank()) return ""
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
        val label = safeSourceLabel(url)
        return if (label == SOURCE_CONFIGURED) "<redacted>" else label
    }

    /** Host-only label for UI/logging. Never returns user-info, path, query, or fragment. */
    fun safeSourceLabel(raw: String): String {
        if (raw.isBlank()) return SOURCE_CONFIGURED
        val scheme = raw.substringBefore(':', "").lowercase()
        if (scheme == "content" || scheme == "file") return LOCAL_FILE
        return runCatching {
            val parsed = URI(raw)
            val host = parsed.host?.trim('[', ']')?.takeIf(String::isNotBlank)
                ?: return@runCatching SOURCE_CONFIGURED
            if (parsed.port >= 0) "$host:${parsed.port}" else host
        }.getOrDefault(SOURCE_CONFIGURED)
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
        val url = resolvePlayUrl(channel.streamUrl, rebuilt, creds)
        return if (url == channel.streamUrl) channel else channel.copy(streamUrl = url)
    }

    fun playable(item: VodItem, creds: XtreamCreds, portal: String = ""): VodItem {
        if (!creds.xtream) return item
        if (item.streamUrl.isBlank() && item.xtreamId.isBlank()) return item
        val kind = if (item.kind.name.equals("SERIES", true)) "series" else "movie"
        val rebuilt = rebuild(
            kind = kind,
            portal = portal.ifBlank { creds.portal },
            creds = creds,
            streamId = item.xtreamId.ifBlank { streamIdFromUrl(item.streamUrl) },
            ext = fileExt(item.streamUrl, "mp4"),
        )
        val url = resolvePlayUrl(item.streamUrl, rebuilt, creds)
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
        val url = resolvePlayUrl(episode.streamUrl, rebuilt, creds)
        return if (url == episode.streamUrl) episode else episode.copy(streamUrl = url)
    }

    /**
     * Prefer injecting into the stored host (serverInfo root) so we do not
     * rewrite a working IP:port onto the user-typed portal. Rebuild only when
     * the stored path is relative or blank.
     */
    fun resolvePlayUrl(stored: String, rebuilt: String, creds: XtreamCreds): String {
        val injected = inject(stored, creds)
        return when {
            looksAbsolute(injected) -> injected
            rebuilt.isNotBlank() -> rebuilt
            else -> injected
        }
    }

    fun creds(type: String, user: String, pass: String, portal: String = ""): XtreamCreds {
        val xtream = runCatching { PlaylistType.valueOf(type.uppercase()) }.getOrDefault(PlaylistType.M3U).isXtreamLike
        return if (!xtream) XtreamCreds.None else XtreamCreds(true, user, pass, portalRoot(portal))
    }

    private fun looksAbsolute(url: String): Boolean =
        url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)

    fun enc(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())

    private const val LOCAL_FILE = "Local file"
    private const val SOURCE_CONFIGURED = "Source configured"
}
