package com.nova.iptv.playlist

import com.nova.iptv.domain.model.WatchHistory
import com.nova.iptv.domain.model.WatchKind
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
            refId = "vod-1",
            title = "Film",
            positionMs = 600_000L,
            durationMs = 6_000_000L,
            atMs = 1L,
            artwork = "http://poster",
        )
        val opened = WatchHistory(
            id = "new",
            kind = WatchKind.MOVIE,
            refId = "vod-1",
            title = "Film",
            atMs = 2L,
        )
        val merged = opened.mergePreservingProgress(saved)
        assertEquals("old", merged.id)
        assertEquals(600_000L, merged.positionMs)
        assertEquals(6_000_000L, merged.durationMs)
        assertEquals("http://poster", merged.artwork)
        assertEquals(2L, merged.atMs)
    }

    @Test
    fun laterProgressWins() {
        val saved = WatchHistory(
            id = "old",
            kind = WatchKind.MOVIE,
            refId = "vod-1",
            title = "Film",
            positionMs = 100L,
            durationMs = 1_000L,
            atMs = 1L,
        )
        val next = saved.copy(id = "new", positionMs = 400L, durationMs = 1_000L, atMs = 2L)
        val merged = next.mergePreservingProgress(saved)
        assertEquals(400L, merged.positionMs)
    }

    @Test
    fun continueCandidateUsesFractionWhenDurationKnown() {
        val mid = WatchHistory(
            id = "1",
            kind = WatchKind.MOVIE,
            refId = "v",
            title = "t",
            positionMs = 300_000L,
            durationMs = 1_000_000L,
            atMs = 1L,
        )
        assertTrue(mid.isContinueCandidate())
        assertFalse(mid.copy(positionMs = 5_000L).isContinueCandidate())
        assertFalse(mid.copy(positionMs = 980_000L).isContinueCandidate())
    }

    @Test
    fun continueCandidateAllowsUnknownDurationAfterTwentySeconds() {
        val row = WatchHistory(
            id = "1",
            kind = WatchKind.MOVIE,
            refId = "v",
            title = "t",
            positionMs = 25_000L,
            durationMs = 0L,
            atMs = 1L,
        )
        assertTrue(row.isContinueCandidate())
        assertFalse(row.copy(positionMs = 5_000L).isContinueCandidate())
    }
}
