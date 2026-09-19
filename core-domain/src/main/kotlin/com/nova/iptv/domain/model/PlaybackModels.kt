package com.nova.iptv.domain.model

enum class TrackType { AUDIO, VIDEO, TEXT }

data class MediaTrack(
    val id: String,
    val type: TrackType,
    val label: String,
    val language: String? = null,
    val selected: Boolean = false,
    val mimeType: String? = null,
    val bitrate: Int? = null,
)

data class PlaybackError(
    val message: String,
    val cause: Throwable? = null,
    val errorCode: Int? = null,
    val isFatal: Boolean = true,
)

data class PlayableItem(
    val id: String,
    val title: String,
    val url: String,
    val isLive: Boolean = false,
    val headers: Map<String, String> = emptyMap(),
    val startPositionMs: Long = 0L,
)

data class PlaybackState(
    val currentItem: PlayableItem? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isLiveSeekable: Boolean = false,
    val audioDelayMs: Long = 0L,
    val subtitleDelayMs: Long = 0L,
    val error: PlaybackError? = null,
    val audioTracks: List<MediaTrack> = emptyList(),
    val subtitleTracks: List<MediaTrack> = emptyList(),
)
