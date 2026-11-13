@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package com.nova.iptv.data.player

import androidx.media3.common.C
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.TrackGroupArray
import androidx.media3.exoplayer.trackselection.ExoTrackSelection
import androidx.media3.exoplayer.upstream.Allocator

/**
 * Time thresholds for a small preview buffer. Pure arithmetic so it can be unit-tested without a
 * player: load below [minMs], stop at [maxMs], and in between keep doing whatever was being done.
 */
internal class PreviewBufferPolicy(
    minMs: Int,
    maxMs: Int,
    playMs: Int,
    rebufferMs: Int,
) {
    private val minUs = minMs * 1_000L
    private val maxUs = maxMs * 1_000L
    private val playUs = playMs * 1_000L
    private val rebufferUs = rebufferMs * 1_000L

    fun shouldLoad(bufferedUs: Long, wasLoading: Boolean): Boolean = when {
        bufferedUs < minUs -> true
        bufferedUs >= maxUs -> false
        else -> wasLoading
    }

    fun shouldStart(bufferedUs: Long, rebuffering: Boolean, targetLiveOffsetUs: Long): Boolean {
        var requiredUs = if (rebuffering) rebufferUs else playUs
        if (targetLiveOffsetUs != C.TIME_UNSET) {
            requiredUs = minOf(targetLiveOffsetUs / 2, requiredUs)
        }
        return requiredUs <= 0L || bufferedUs >= requiredUs
    }
}

/**
 * Load control for a Home/Guide preview player that may later be adopted as the fullscreen player.
 *
 * An ExoPlayer's LoadControl is fixed at build time, so a preview built with a 2-5 s cushion kept
 * that cushion after promotion and ignored the user's Live buffer setting. This wraps a
 * [DefaultLoadControl] configured for fullscreen live playback ([full] owns the allocator and all
 * per-player bookkeeping) and, until [promoted] is set, additionally caps loading with the small
 * [preview] thresholds. Promotion only widens the buffer; it is never narrowed again, because
 * pausing the download of a live stream to drain a large buffer invites the provider to drop the
 * connection.
 */
internal class PromotableLoadControl(
    private val full: DefaultLoadControl,
    private val preview: PreviewBufferPolicy,
) : LoadControl {

    @Volatile
    var promoted: Boolean = false

    // Touched only on the playback thread, like DefaultLoadControl's own loading state.
    private var previewLoading = false

    override fun onPrepared(playerId: PlayerId) {
        previewLoading = false
        full.onPrepared(playerId)
    }

    override fun onTracksSelected(
        parameters: LoadControl.Parameters,
        trackGroups: TrackGroupArray,
        trackSelections: Array<out ExoTrackSelection?>,
    ) {
        full.onTracksSelected(parameters, trackGroups, trackSelections)
    }

    override fun onStopped(playerId: PlayerId) {
        previewLoading = false
        full.onStopped(playerId)
    }

    override fun onReleased(playerId: PlayerId) {
        previewLoading = false
        full.onReleased(playerId)
    }

    override fun getAllocator(playerId: PlayerId): Allocator = full.getAllocator(playerId)

    override fun getBackBufferDurationUs(playerId: PlayerId): Long =
        full.getBackBufferDurationUs(playerId)

    override fun retainBackBufferFromKeyframe(playerId: PlayerId): Boolean =
        full.retainBackBufferFromKeyframe(playerId)

    override fun shouldContinueLoading(parameters: LoadControl.Parameters): Boolean {
        // Always consult the delegate so its own hysteresis state is current at promotion time.
        val fullWantsMore = full.shouldContinueLoading(parameters)
        if (promoted) return fullWantsMore
        previewLoading = preview.shouldLoad(parameters.bufferedDurationUs, previewLoading)
        return fullWantsMore && previewLoading
    }

    override fun shouldStartPlayback(parameters: LoadControl.Parameters): Boolean {
        if (full.shouldStartPlayback(parameters)) return true
        return !promoted && preview.shouldStart(
            bufferedUs = parameters.bufferedDurationUs,
            rebuffering = parameters.rebuffering,
            targetLiveOffsetUs = parameters.targetLiveOffsetUs,
        )
    }

    override fun shouldContinuePreloading(
        playerId: PlayerId,
        timeline: Timeline,
        mediaPeriodId: MediaSource.MediaPeriodId,
        bufferedDurationUs: Long,
    ): Boolean = full.shouldContinuePreloading(playerId, timeline, mediaPeriodId, bufferedDurationUs)
}
