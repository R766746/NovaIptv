package com.nova.iptv.discovery

import com.nova.iptv.data.discovery.TvWatchNextPolicy
import com.nova.iptv.data.discovery.TvWatchNextLaunchPolicy
import com.nova.iptv.domain.model.WatchHistory
import com.nova.iptv.domain.model.WatchKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TvWatchNextPolicyTest {
    @Test
    fun liveContentIsNeverPublished() {
        assertNull(TvWatchNextPolicy.entryFor(history(WatchKind.LIVE, 600_000L, 3_600_000L)))
    }

    @Test
    fun movieIsPublishedAtEarlierOfThreePercentOrTwoMinutes() {
        val entry = TvWatchNextPolicy.entryFor(history(WatchKind.MOVIE, 108_000L, 3_600_000L))

        assertNotNull(entry)
        assertEquals(108_000L, entry?.positionMs)
    }

    @Test
    fun episodeRequiresTwoMinutes() {
        assertNull(TvWatchNextPolicy.entryFor(history(WatchKind.SERIES, 119_999L, 2_400_000L)))
        assertNotNull(TvWatchNextPolicy.entryFor(history(WatchKind.SERIES, 120_000L, 2_400_000L)))
    }

    @Test
    fun completedContentIsRemovedFromDesiredEntries() {
        assertNull(TvWatchNextPolicy.entryFor(history(WatchKind.MOVIE, 950_000L, 1_000_000L)))
    }

    @Test
    fun missingDurationOrIdentityIsRejected() {
        assertNull(TvWatchNextPolicy.entryFor(history(WatchKind.MOVIE, 300_000L, 0L)))
        assertNull(TvWatchNextPolicy.entryFor(history(WatchKind.MOVIE, 300_000L, 1_000_000L).copy(targetId = "")))
    }

    @Test
    fun launchTargetAcceptsOnlyLocalMovieOrEpisodeIds() {
        val movie = TvWatchNextLaunchPolicy.targetFor("movie", "movie-7", "Title", 45_000L)
        val episode = TvWatchNextLaunchPolicy.targetFor("SERIES", "episode-2", "Series", -1L)

        assertEquals("MOVIE", movie?.kind)
        assertEquals(45_000L, movie?.resumeMs)
        assertEquals("SERIES", episode?.kind)
        assertEquals(0L, episode?.resumeMs)
        assertNull(TvWatchNextLaunchPolicy.targetFor("LIVE", "channel-1", "News", 0L))
        assertNull(TvWatchNextLaunchPolicy.targetFor("MOVIE", "", "No id", 0L))
    }

    private fun history(kind: WatchKind, positionMs: Long, durationMs: Long) = WatchHistory(
        id = "history-1",
        kind = kind,
        targetId = "catalog-42",
        title = "Example",
        subtitle = "S1:E2",
        positionMs = positionMs,
        durationMs = durationMs,
        watchedAt = 1234L,
        posterUrl = "https://example.com/poster.jpg",
    )
}

