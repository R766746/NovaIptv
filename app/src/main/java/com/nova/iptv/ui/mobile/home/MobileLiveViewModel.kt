package com.nova.iptv.ui.mobile.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.exoplayer.ExoPlayer
import com.nova.iptv.data.player.PlayerManager
import com.nova.iptv.data.player.headersFor
import com.nova.iptv.domain.contract.EpgCatalog
import com.nova.iptv.domain.contract.SettingsAccess
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.Program
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

/**
 * Live TV on a phone: the mini-EPG strips next to every channel, plus the inline preview player.
 *
 * Channel paging, group chips, sort persistence and stream-URL resolution stay in [HomeViewModel]
 * (the same state TV Home uses) — this ViewModel owns only what the mobile layout adds:
 *
 * 1. **Per-row programme strips.** One indexed `programs(channelId)` query per visible channel
 *    (`SEARCH programs USING INDEX index_programs_channelId`, measured 0.022 ms per channel on a
 *    300k-row programme table), cached for a minute so scrolling back and forth does not re-query.
 *    The alternative — one window query for the whole group — is the 296 ms statement the Guide
 *    screen pays for and it grows with the size of the group.
 * 2. **The preview decoder.** [startPreview] hands the confirmed channel to
 *    [PlayerManager.previewPlayer], the same single-decoder slot TV Home uses, so tapping a channel
 *    starts a picture immediately and [beginHandoff] lets fullscreen *adopt* that decoder instead
 *    of building a second one.
 *
 * [tick] drives both the NOW progress bars and the strip refresh, and stops when the screen is not
 * subscribed (no background work while the user is elsewhere).
 */
@HiltViewModel
class MobileLiveViewModel @Inject constructor(
    private val epg: EpgCatalog,
    private val settings: SettingsAccess,
    val playerManager: PlayerManager,
) : ViewModel() {

    /** Wall-clock heartbeat for progress bars and guide refresh. */
    val tick: StateFlow<Long> = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(TICK_MS)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), System.currentTimeMillis())

    /** True while the mini player holds a live decoder (false during a fullscreen handoff). */
    val previewAlive: StateFlow<Boolean> = playerManager.previewAlive

    /** Channel the preview decoder is currently bound to, so re-entering the screen is a no-op. */
    private var boundChannelId: String? = null

    private val cache = HashMap<String, List<Program>>()
    private val cacheLock = Mutex()
    private var cacheBucket = -1L

    /**
     * Programmes overlapping `now … now + epgHours` for one channel, newest window first.
     *
     * Cached per one-minute bucket: several rows can ask for the same channel while the user
     * scrolls, and a scroll back up must not re-hit SQLite.
     */
    suspend fun programs(channelId: String): List<Program> {
        val nowMs = System.currentTimeMillis()
        return cacheLock.withLock {
            val bucket = nowMs / CACHE_BUCKET_MS
            if (bucket != cacheBucket) {
                cache.clear()
                cacheBucket = bucket
            }
            cache.getOrPut(channelId) {
                epg.programsFor(channelId, nowMs, nowMs + windowMs())
            }
        }
    }

    /** Starts (or re-targets) the shared preview decoder for [channel]. */
    suspend fun startPreview(channel: Channel): ExoPlayer? = try {
        if (playerManager.miniPlayerTarget.value != null) {
            playerManager.exitMiniPlayer(stopPlayback = true)
        }
        boundChannelId = channel.id
        playerManager.previewPlayer(
            url = channel.streamUrl,
            headers = headersFor(channel.userAgent, channel.referrer),
            autoPlay = true,
            playlistId = channel.playlistId,
            channelId = channel.id,
            label = channel.name,
        )
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
        // Let a cancelled caller (the user moved on) stop here instead of carrying on.
        throw cancelled
    } catch (failure: Exception) {
        null
    }

    fun currentPreviewPlayer(): ExoPlayer? = playerManager.currentPreviewPlayer()

    /**
     * Binds the preview decoder to the screen's current selection.
     *
     * A different channel (the user tapped another row) starts/switches the preview. The *same*
     * channel only adopts a decoder that fullscreen handed back, so re-entering the tab never
     * starts audio on its own; an explicit tap always calls [startPreview] instead, which also
     * restarts a selection whose preview was already released.
     */
    suspend fun bindPreview(channel: Channel?): ExoPlayer? {
        if (playerManager.miniPlayerTarget.value != null) {
            return null
        }
        if (channel == null) {
            boundChannelId = null
            return null
        }
        if (boundChannelId != channel.id) {
            return startPreview(channel)
        }
        playerManager.currentPreviewPlayer()?.let { return it }
        playerManager.returnLiveToPreview()
        return playerManager.currentPreviewPlayer()
    }

    /** Mirrors the Settings toggle the preview decoder respects. */
    fun previewEnabled(): Boolean = settings.settings.value.preview

    /** Stops the preview decoder. Called when the Live screen leaves the composition. */
    fun releasePreview() = playerManager.releasePreview()

    /**
     * Fullscreen is about to open: keep the decoder alive and detached instead of releasing it,
     * so the player screen promotes the running preview rather than starting a second stream.
     */
    fun beginHandoff() = playerManager.beginPreviewHandoff()

    /** Guide window shown next to each channel, taken from the user's Guide setting. */
    fun windowMs(): Long = settings.settings.value.epgHours.coerceIn(1, MAX_WINDOW_HOURS) * HOUR_MS

    private companion object {
        const val TICK_MS = 60_000L
        const val STOP_TIMEOUT_MS = 5_000L
        const val CACHE_BUCKET_MS = 60_000L
        const val HOUR_MS = 3_600_000L
        const val MAX_WINDOW_HOURS = 12
    }
}
