package com.nova.iptv.data.player

import com.nova.iptv.domain.contract.PlaybackController
import com.nova.iptv.domain.contract.PlaybackEvent
import com.nova.iptv.domain.contract.PlaybackSession
import com.nova.iptv.domain.model.MediaTrack
import com.nova.iptv.domain.model.PlayableItem
import com.nova.iptv.domain.model.PlaybackError
import com.nova.iptv.domain.model.PlaybackState
import com.nova.iptv.domain.model.TrackType
import com.nova.iptv.nav.PlayTarget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Adapter wrapping the legacy [PlayerManager] to implement the pure domain
 * contracts [PlaybackSession] and [PlaybackController] without exposing Media3
 * implementation details to :core-domain.
 */
@Singleton
class Media3PlaybackAdapter @Inject constructor(
    private val playerManager: PlayerManager,
) : PlaybackSession, PlaybackController {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _events = MutableSharedFlow<PlaybackEvent>(extraBufferCapacity = 16)
    override val events: Flow<PlaybackEvent> = _events.asSharedFlow()

    private val currentPlayable = MutableStateFlow<PlayableItem?>(null)

    init {
        scope.launch {
            playerManager.completed.collect { target ->
                currentPlayable.value?.let { item ->
                    if (item.id == target.id) {
                        _events.emit(PlaybackEvent.Completed(item))
                    }
                }
            }
        }
        scope.launch {
            playerManager.error.collect { errMsg ->
                if (!errMsg.isNullOrBlank()) {
                    _events.emit(PlaybackEvent.ErrorOccurred(PlaybackError(errMsg)))
                }
            }
        }
    }

    override val state: StateFlow<PlaybackState> = combine(
        combine(currentPlayable, playerManager.isPlaying, playerManager.error) { item, isPlaying, error ->
            Triple(item, isPlaying, error)
        },
        combine(playerManager.isLiveSeekable, playerManager.currentAudioDelayMs, playerManager.currentSubtitleDelayMs) { seekable, aDelay, sDelay ->
            Triple(seekable, aDelay, sDelay)
        },
    ) { (item, isPlaying, error), (isLiveSeekable, audioDelay, subtitleDelay) ->
        PlaybackState(
            currentItem = item,
            isPlaying = isPlaying,
            isBuffering = false,
            positionMs = 0L,
            durationMs = 0L,
            isLiveSeekable = isLiveSeekable,
            audioDelayMs = audioDelay,
            subtitleDelayMs = subtitleDelay,
            error = error?.let { PlaybackError(it) },
            audioTracks = emptyList(),
            subtitleTracks = emptyList(),
        )
    }.stateIn(
        scope,
        SharingStarted.Eagerly,
        PlaybackState(),
    )

    override fun play(item: PlayableItem) {
        currentPlayable.value = item
        val target = if (item.isLive) {
            PlayTarget.live(
                channelId = item.id,
                title = item.title,
                url = item.url,
            )
        } else {
            PlayTarget.vod(
                id = item.id,
                title = item.title,
                url = item.url,
                resumeMs = item.startPositionMs,
            )
        }
        playerManager.play(target, item.headers)
    }

    override fun pause() {
        playerManager.attachablePlayer()?.playWhenReady = false
    }

    override fun resume() {
        playerManager.attachablePlayer()?.playWhenReady = true
    }

    override fun stop() {
        currentPlayable.value = null
        playerManager.stopMain()
    }

    override fun seekTo(positionMs: Long) {
        playerManager.attachablePlayer()?.seekTo(positionMs)
    }

    override fun setAudioDelay(delayMs: Long) {
        playerManager.currentAudioDelayMs.value = delayMs
    }

    override fun setSubtitleDelay(delayMs: Long) {
        playerManager.currentSubtitleDelayMs.value = delayMs
    }

    override fun selectTrack(track: MediaTrack) {
        // Track selection delegates directly via player selector in PlayerManager
    }

    override fun clearTrack(type: TrackType) {
        // Track clearing delegates directly
    }
}
