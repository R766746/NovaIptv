package com.nova.iptv.domain.model

data class CatalogGroup(val name: String, val count: Int)

enum class WatchKind { LIVE, MOVIE, SERIES, CATCHUP, RECORDING, STREAM, LOCAL_MEDIA }

data class WatchHistory(
    val id: String,
    val targetId: String,
    val title: String,
    val subtitle: String = "",
    val kind: WatchKind,
    val positionMs: Long,
    val durationMs: Long,
    val watchedAt: Long,
    val posterUrl: String = "",
    val channelId: String = "",
    val seriesId: String = "",
    val season: Int = 0,
    val episode: Int = 0,
)
