package com.nova.iptv.data.player

import com.nova.iptv.core.util.TimeFmt
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.PlaylistType
import com.nova.iptv.domain.model.isXtreamLike
import com.nova.iptv.domain.model.Program
import com.nova.iptv.data.playlist.XtreamUrls
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Builds catch-up / timeshift URLs for Xtream and M3U catchup-source templates.
 */
@Singleton
class CatchupUrlBuilder @Inject constructor() {

    fun build(channel: Channel, program: Program, playlist: Playlist?, allowInProgress: Boolean = false): String? {
        if (!channel.hasCatchup && playlist?.type?.isXtreamLike != true) {
            return null
        }
        val windowDays = channel.catchupWindowDays
        if (windowDays <= 0) return null
        val now = System.currentTimeMillis()
        if (!allowInProgress && program.endMs >= now) return null
        if (program.startMs >= now) return null
        if (now - program.endMs > TimeUnit.DAYS.toMillis(windowDays.toLong())) return null

        val durationMin = kotlin.math.ceil((program.endMs - program.startMs).toDouble() / 60_000.0).toLong().coerceAtLeast(1L)
        val startToken = TimeFmt.xtreamStart(program.startMs)

        if (playlist?.type?.isXtreamLike == true) {
            val portal = playlist.url.trimEnd('/')
            val user = XtreamUrls.enc(playlist.username)
            val pass = XtreamUrls.enc(playlist.resolvedPassword)
            val stream = channel.xtreamStreamId.ifBlank { channel.streamUrl.substringAfterLast('/').substringBefore('.') }
            val php = "$portal/streaming/timeshift.php?username=$user&password=$pass&stream=$stream&start=$startToken&duration=$durationMin"
            val path = "$portal/timeshift/$user/$pass/$durationMin/$startToken/$stream.m3u8"
            return if (channel.catchupSource.contains("timeshift.php", true)) php else path
        }

        val template = channel.catchupSource
        if (template.isNotBlank()) {
            val user = XtreamUrls.enc(playlist?.username.orEmpty())
            val pass = XtreamUrls.enc(playlist?.resolvedPassword.orEmpty())
            return template
                .replace("{utc}", (program.startMs / 1000).toString())
                .replace("{lutc}", (program.endMs / 1000).toString())
                .replace("{start}", startToken)
                .replace("{duration}", durationMin.toString())
                .replace("{offset}", durationMin.toString())
                .replace("\${start}", startToken)
                .replace("\${duration}", durationMin.toString())
                .replace("{Y-m-d:H-M}", startToken)
                .replace("{username}", user)
                .replace("{password}", pass)
                .replace("\${username}", user)
                .replace("\${password}", pass)
                .replace("{user}", user)
                .replace("{pass}", pass)
                .replace("\${user}", user)
                .replace("\${pass}", pass)
        }

        val base = channel.streamUrl
        val sep = if (base.contains('?')) '&' else '?'
        return "${base}${sep}utc=${program.startMs / 1000}&lutc=${program.endMs / 1000}"
    }

    fun isEligible(channel: Channel, program: Program, now: Long = System.currentTimeMillis(), allowInProgress: Boolean = false): Boolean {
        if (!channel.hasCatchup) return false
        if (!allowInProgress && program.endMs >= now) return false
        if (program.startMs >= now) return false
        return now - program.endMs <= TimeUnit.DAYS.toMillis(channel.catchupDays.toLong())
    }
}
