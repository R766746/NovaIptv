package com.nova.iptv.domain.contract

import com.nova.iptv.domain.model.MediaTrack
import com.nova.iptv.domain.model.PlayableItem
import com.nova.iptv.domain.model.PlaybackState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

sealed interface PlaybackEvent {
    data class Completed(val item: PlayableItem) : PlaybackEvent
    data class ErrorOccurred(val error: com.nova.iptv.domain.model.PlaybackError) : PlaybackEvent
    data object PositionDiscontinuity : PlaybackEvent
}

interface PlaybackSession {
    val state: StateFlow<PlaybackState>
    val events: Flow<PlaybackEvent>
}

interface PlaybackController {
    fun play(item: PlayableItem)
    fun pause()
    fun resume()
    fun stop()
    fun seekTo(positionMs: Long)
    fun setAudioDelay(delayMs: Long)
    fun setSubtitleDelay(delayMs: Long)
    fun selectTrack(track: MediaTrack)
    fun clearTrack(type: com.nova.iptv.domain.model.TrackType)
}
