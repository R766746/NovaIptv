package com.nova.iptv.data.player

import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.source.MediaPeriod
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.upstream.Allocator

@UnstableApi
class SyncMediaSource(
    private val upstream: MediaSource,
    private val audioDelayProvider: () -> Long,
    private val subtitleDelayProvider: () -> Long
) : MediaSource by upstream {

    override fun createPeriod(id: MediaSource.MediaPeriodId, allocator: Allocator, startPositionUs: Long): MediaPeriod {
        val period = upstream.createPeriod(id, allocator, startPositionUs)
        return SyncMediaPeriod(period, audioDelayProvider, subtitleDelayProvider)
    }

    override fun releasePeriod(mediaPeriod: MediaPeriod) {
        val original = (mediaPeriod as? SyncMediaPeriod)?.upstream ?: mediaPeriod
        upstream.releasePeriod(original)
    }

    override fun canUpdateMediaItem(mediaItem: MediaItem): Boolean {
        return upstream.canUpdateMediaItem(mediaItem)
    }

    override fun updateMediaItem(mediaItem: MediaItem) {
        upstream.updateMediaItem(mediaItem)
    }

    override fun getInitialTimeline(): androidx.media3.common.Timeline? {
        return upstream.initialTimeline
    }

    override fun isSingleWindow(): Boolean {
        return upstream.isSingleWindow
    }
}
