package com.nova.iptv.nav

import android.net.Uri
import com.nova.iptv.core.util.newId
import com.nova.iptv.domain.model.WatchKind
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

object Routes {
    const val Splash = "splash"
    const val Home = "home"
    const val HomeFavorites = "home/favorites"
    const val Guide = "guide"
    const val GuideProgram = "guide/program/{programId}"
    const val Player = "player/{targetJson}"
    const val Movies = "movies"
    const val Series = "series"
    const val Detail = "detail/{kind}/{id}"
    const val Recordings = "recordings"
    const val Search = "search"

    /** [Search] with an optional query to run immediately (Ask Vesper chips). */
    const val SearchWithQuery = "search?q={q}"
    const val Settings = "settings"
    const val AddPlaylist = "addPlaylist"
    const val MultiView = "multiView"
    const val Diagnostics = "diagnostics"
    const val Subscription = "subscription"

    fun player(target: PlayTarget, moshi: Moshi = PlayTarget.moshi): String {
        // Stream URLs are rebuilt in bind() from Room + vault. Putting the
        // injected user/pass path in the route made the encoded JSON huge and
        // could crash Navigation. Keep only recording, standalone stream, and local file URIs.
        val keepUrl = target.kind.equals("RECORDING", true) ||
            target.kind.equals("STREAM", true) ||
            target.kind.equals("LOCAL_MEDIA", true)
        val safe = if (keepUrl) target else target.copy(url = null)
        val json = moshi.adapter(PlayTarget::class.java).toJson(safe)
        return "player/${Uri.encode(json)}"
    }

    fun detail(kind: String, id: String): String = "detail/$kind/${Uri.encode(id)}"

    fun search(query: String = ""): String = if (query.isBlank()) Search else "search?q=${Uri.encode(query)}"

    fun guideProgram(programId: String): String = "guide/program/${Uri.encode(programId)}"
}

@JsonClass(generateAdapter = true)
data class PlayTarget(
    val kind: String,
    val id: String,
    val channelId: String? = null,
    val startMs: Long? = null,
    val endMs: Long? = null,
    val resumeMs: Long? = null,
    val title: String? = null,
    val url: String? = null,
    val subtitle: String? = null,
    val number: Int? = null,
    val groupId: String? = null,
) {
    val watchKind: WatchKind
        get() = runCatching { WatchKind.valueOf(kind.uppercase()) }.getOrDefault(WatchKind.LIVE)

    companion object {
        val moshi: Moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
        fun parse(raw: String): PlayTarget {
            val json = runCatching { Uri.decode(raw) }.getOrDefault(raw)
            return runCatching { moshi.adapter(PlayTarget::class.java).fromJson(json) }.getOrNull()
                ?: PlayTarget(kind = "LIVE", id = raw)
        }

        fun live(channelId: String, title: String? = null, number: Int? = null, url: String? = null, groupId: String? = null) =
            PlayTarget(kind = "LIVE", id = channelId, channelId = channelId, title = title, number = number, url = url, groupId = groupId)

        fun vod(id: String, title: String? = null, url: String? = null, resumeMs: Long? = null) =
            PlayTarget(kind = "MOVIE", id = id, title = title, url = url, resumeMs = resumeMs)

        fun episode(id: String, title: String? = null, url: String? = null, resumeMs: Long? = null) =
            PlayTarget(kind = "SERIES", id = id, title = title, url = url, resumeMs = resumeMs)

        fun catchup(
            channelId: String,
            programId: String,
            start: Long,
            end: Long,
            title: String? = null,
            url: String? = null,
        ) =
            PlayTarget(
                kind = "CATCHUP",
                id = programId,
                channelId = channelId,
                startMs = start,
                endMs = end,
                title = title,
                url = url,
            )

        fun recording(id: String, title: String?, url: String?) =
            PlayTarget(kind = "RECORDING", id = id, title = title, url = url)

        fun stream(url: String, title: String? = null) =
            PlayTarget(
                kind = "STREAM",
                id = "stream_${newId()}",
                title = title ?: "Single Stream",
                url = url,
            )

        fun localMedia(uri: String, title: String? = null) =
            PlayTarget(
                kind = "LOCAL_MEDIA",
                id = "local_${newId()}",
                title = title ?: "Local Media",
                url = uri,
            )
    }
}
