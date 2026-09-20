package com.nova.iptv.playlist

import com.nova.iptv.domain.model.WatchHistory
import com.nova.iptv.domain.model.WatchKind
import com.nova.iptv.domain.model.mergePreservingProgress
import com.nova.iptv.domain.model.isContinueCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchHistoryMergeTest {
    @Test
    fun openingPlayerDoesNotWipeProgress() {
        val saved = WatchHistory(
            id = "old",
            kind = WatchKind.MOVIE,
            targetId = "vod-1",
            title = "Film",
            positionMs = 600_000L,
            durationMs = 6_000_000L,
            watchedAt = 1L,
            posterUrl = "http://poster",
        )
        val opened = WatchHistory(
            id = "new",
            kind = WatchKind.MOVIE,
            targetId = "vod-1",
            title = "Film",
            positionMs = 0L,
            durationMs = 0L,
            watchedAt = 2L,
        )
        val merged = opened.mergePreservingProgress(saved)
        assertEquals("old", merged.id)
        assertEquals(600_000L, merged.positionMs)
        assertEquals(6_000_000L, merged.durationMs)
        assertEquals("http://poster", merged.posterUrl)
        assertEquals(2L, merged.watchedAt)
    }

    @Test
    fun progressingPlayerOverridesSaved() {
        val saved = WatchHistory(
            id = "old",
            kind = WatchKind.MOVIE,
            targetId = "vod-1",
            title = "Film",
            positionMs = 100L,
            durationMs = 1_000L,
            watchedAt = 1L,
        )
        val next = saved.copy(id = "new", positionMs = 400L, durationMs = 1_000L, watchedAt = 2L)
        val merged = next.mergePreservingProgress(saved)
        assertEquals(400L, merged.positionMs)
    }

    @Test
    fun isContinueCandidate_requiresDurationMinimum() {
        val mid = WatchHistory(
            id = "1",
            kind = WatchKind.MOVIE,
            targetId = "v",
            title = "t",
            positionMs = 300_000L,
            durationMs = 1_000_000L,
            watchedAt = 1L,
        )
        assertTrue(mid.isContinueCandidate())
        assertFalse(mid.copy(positionMs = 5_000L).isContinueCandidate())
        assertFalse(mid.copy(positionMs = 999_000L).isContinueCandidate())
    }

    @Test
    fun isContinueCandidate_handlesZeroDuration() {
        // e.g. unknown length stream or live event
        val row = WatchHistory(
            id = "1",
            kind = WatchKind.MOVIE,
            targetId = "v",
            title = "t",
            positionMs = 25_000L,
            durationMs = 0L,
            watchedAt = 1L,
        )
        assertTrue(row.isContinueCandidate())
        assertFalse(row.copy(positionMs = 5_000L).isContinueCandidate())
    }
}
