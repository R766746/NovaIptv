package com.nova.iptv.home

import com.nova.iptv.domain.model.Episode
import com.nova.iptv.domain.model.WatchHistory
import com.nova.iptv.domain.model.WatchKind
import com.nova.iptv.ui.home.UpNextPolicy
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * "Up next" has three sources of truth to reconcile — the episode id in `targetId`, the `S2:E4`
 * label in `subtitle`, and the ordered episode list — so each reconciliation rule is pinned here.
 */
class UpNextPolicyTest {

    private fun seriesEntry(
        targetId: String,
        positionMs: Long = 90_000L,
        durationMs: Long = 100_000L,
        season: Int = 0,
        episode: Int = 0,
        seriesId: String = "",
        subtitle: String = "",
    ) = WatchHistory(
        id = "h-$targetId",
        targetId = targetId,
        title = "The Bear",
        kind = WatchKind.SERIES,
        positionMs = positionMs,
        durationMs = durationMs,
        watchedAt = 1_600_000_000_000L,
        subtitle = subtitle,
        seriesId = seriesId,
        season = season,
        episode = episode,
    )

    private fun movieEntry() = WatchHistory(
        id = "h-movie",
        targetId = "m1",
        title = "Heat",
        kind = WatchKind.MOVIE,
        positionMs = 9_000L,
        durationMs = 10_000L,
        watchedAt = 1_600_000_000_000L,
    )

    private fun episode(id: String, season: Int, number: Int) = Episode(
        id = id,
        seriesId = "s1",
        season = season,
        episode = number,
        title = "S$season E$number",
    )

    // ---------------------------------------------------------------- candidate

    @Test
    fun midEpisodeIsNotOffered() = runBlocking {
        val candidate = UpNextPolicy.candidate(listOf(seriesEntry("e1", positionMs = 40_000L, durationMs = 100_000L))) { "s1" }
        assertNull(candidate)
    }

    @Test
    fun finishedEpisodeIsOffered() = runBlocking {
        val candidate = UpNextPolicy.candidate(listOf(seriesEntry("e1", positionMs = 95_000L, durationMs = 100_000L))) { "s1" }
        assertEquals("s1", candidate?.seriesId)
        assertEquals("e1", candidate?.entry?.targetId)
    }

    @Test
    fun moviesAreIgnoredEvenWhenMoreRecent() = runBlocking {
        val history = listOf(movieEntry(), seriesEntry("e1", positionMs = 95_000L, durationMs = 100_000L))
        assertEquals("e1", UpNextPolicy.candidate(history) { "s1" }?.entry?.targetId)
        assertNull(UpNextPolicy.candidate(listOf(movieEntry())) { "s1" })
    }

    @Test
    fun seriesIdFallsBackToTheEpisodeLookup() = runBlocking {
        val candidate = UpNextPolicy.candidate(listOf(seriesEntry("e7", seriesId = ""))) { episodeId ->
            if (episodeId == "e7") "s9" else null
        }
        assertEquals("s9", candidate?.seriesId)
    }

    @Test
    fun unresolvableSeriesIsNotOffered() = runBlocking {
        // An episode whose series is gone (source deleted, or an id the catalog no longer knows).
        assertNull(UpNextPolicy.candidate(listOf(seriesEntry("gone", seriesId = ""))) { null })
    }

    // --------------------------------------------------------------------- next

    @Test
    fun nextEpisodeFollowsTheCurrentOne() {
        val episodes = listOf(episode("e1", 1, 1), episode("e2", 1, 2), episode("e3", 1, 3))
        assertEquals("e3", UpNextPolicy.next(seriesEntry("e2"), episodes)?.id)
    }

    @Test
    fun firstEpisodeOfTheNextSeasonFollowsTheLast() {
        val episodes = listOf(episode("e1", 1, 1), episode("e2", 1, 2), episode("e3", 2, 1))
        assertEquals("e3", UpNextPolicy.next(seriesEntry("e2"), episodes)?.id)
    }

    @Test
    fun lastEpisodeOfTheSeriesHasNoNext() {
        val episodes = listOf(episode("e1", 1, 1), episode("e2", 1, 2))
        assertNull(UpNextPolicy.next(seriesEntry("e2"), episodes))
    }

    @Test
    fun emptyEpisodeListHasNoNext() {
        assertNull(UpNextPolicy.next(seriesEntry("e1"), emptyList()))
    }

    @Test
    fun episodeIsFoundByItsSubtitleLabelWhenTheIdIsGone() {
        // A provider re-import replaced the episode ids; the player's `S2:E4` label still decides.
        val episodes = listOf(episode("new-1", 2, 4), episode("new-2", 2, 5))
        val entry = seriesEntry("old-id", subtitle = "S2:E4")
        assertEquals("new-2", UpNextPolicy.next(entry, episodes)?.id)
    }

    @Test
    fun nothingIsInventedWithoutAnIdOrALabel() {
        val episodes = listOf(episode("new-1", 2, 4))
        assertNull(UpNextPolicy.next(seriesEntry("old-id"), episodes))
    }

    @Test
    fun explicitSeasonAndEpisodeWinOverTheSubtitle() {
        val entry = seriesEntry("old-id", season = 3, episode = 1, subtitle = "S1:E9")
        assertEquals(3 to 1, UpNextPolicy.seasonEpisodeOf(entry))
    }

    @Test
    fun subtitleLabelIsParsedInTheFormatsThePlayerWrites() {
        assertEquals(2 to 4, UpNextPolicy.seasonEpisodeOf(seriesEntry("e1", subtitle = "S2:E4")))
        assertEquals(10 to 12, UpNextPolicy.seasonEpisodeOf(seriesEntry("e1", subtitle = "s10e12")))
        assertEquals(2 to 4, UpNextPolicy.seasonEpisodeOf(seriesEntry("e1", subtitle = "S2 E4")))
        assertNull(UpNextPolicy.seasonEpisodeOf(seriesEntry("e1", subtitle = "S2")))
    }
}
