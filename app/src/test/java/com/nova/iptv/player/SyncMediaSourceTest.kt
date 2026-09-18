package com.nova.iptv.player

import android.os.Handler
import androidx.media3.common.MediaItem
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.drm.DrmSessionEventListener
import androidx.media3.exoplayer.source.MediaPeriod
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MediaSourceEventListener
import androidx.media3.exoplayer.upstream.Allocator
import com.nova.iptv.data.player.SyncMediaSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@UnstableApi
class SyncMediaSourceTest {

    private class FakeMediaSource(
        private var mediaItem: MediaItem = MediaItem.Builder().setMediaId("initial-item").build()
    ) : MediaSource {
        var canUpdateResult = true
        var updatedItem: MediaItem? = null
        val fakeTimeline: Timeline = Timeline.EMPTY

        override fun canUpdateMediaItem(mediaItem: MediaItem): Boolean = canUpdateResult
        override fun updateMediaItem(mediaItem: MediaItem) {
            this.updatedItem = mediaItem
            this.mediaItem = mediaItem
        }
        override fun getMediaItem(): MediaItem = mediaItem
        override fun getInitialTimeline(): Timeline = fakeTimeline
        override fun isSingleWindow(): Boolean = true

        override fun addEventListener(handler: Handler, eventListener: MediaSourceEventListener) {}
        override fun removeEventListener(eventListener: MediaSourceEventListener) {}
        override fun addDrmEventListener(handler: Handler, eventListener: DrmSessionEventListener) {}
        override fun removeDrmEventListener(eventListener: DrmSessionEventListener) {}
        override fun prepareSource(caller: MediaSource.MediaSourceCaller, mediaTransferListener: androidx.media3.datasource.TransferListener?, playerId: androidx.media3.exoplayer.analytics.PlayerId) {}
        override fun maybeThrowSourceInfoRefreshError() {}
        override fun enable(caller: MediaSource.MediaSourceCaller) {}
        override fun disable(caller: MediaSource.MediaSourceCaller) {}
        override fun releaseSource(caller: MediaSource.MediaSourceCaller) {}
        override fun createPeriod(id: MediaSource.MediaPeriodId, allocator: Allocator, startPositionUs: Long): MediaPeriod {
            throw UnsupportedOperationException()
        }
        override fun releasePeriod(mediaPeriod: MediaPeriod) {}
    }

    @Test
    fun canUpdateMediaItemDelegatesToUpstream() {
        val fake = FakeMediaSource()
        fake.canUpdateResult = true
        val syncSource = SyncMediaSource(fake, { 0L }, { 0L })

        val newItem = MediaItem.Builder().setMediaId("new-item").build()
        assertTrue(syncSource.canUpdateMediaItem(newItem))

        fake.canUpdateResult = false
        assertEquals(false, syncSource.canUpdateMediaItem(newItem))
    }

    @Test
    fun updateMediaItemForwardsToUpstream() {
        val fake = FakeMediaSource()
        val syncSource = SyncMediaSource(fake, { 0L }, { 0L })

        val newItem = MediaItem.Builder().setMediaId("updated-item").build()
        syncSource.updateMediaItem(newItem)
        assertEquals(newItem, fake.updatedItem)
    }

    @Test
    fun timelineAndSingleWindowForwardToUpstream() {
        val fake = FakeMediaSource()
        val syncSource = SyncMediaSource(fake, { 0L }, { 0L })

        assertEquals(fake.fakeTimeline, syncSource.initialTimeline)
        assertTrue(syncSource.isSingleWindow)
    }
}
