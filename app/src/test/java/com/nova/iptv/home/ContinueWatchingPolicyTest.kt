package com.nova.iptv.home

import com.nova.iptv.domain.model.WatchHistory
import com.nova.iptv.domain.model.WatchKind
import com.nova.iptv.ui.home.ContinueWatchingPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Continue Watching reads history rows the player writes: series rows carry the series title with an
 * episode id, so the rail has to collapse them and say where the viewer actually stopped. Each rule
 * is pinned here — including the boring ones, since a wrong card is only noticed on the phone.
 */
class ContinueWatchingPolicyTest {

    private fun row(
        id: String,
        kind: WatchKind = WatchKind.SERIES,
        targetId: String = "ep-$id",
        title: String = "The Bear",
        subtitle: String = "",
        seriesId: String = "",
        season: Int = 0,
        episode: Int = 0,
        positionMs: Long = 30_000L,
        durationMs: Long = 100_000L,
        watchedAt: Long = 1_000L,
    ) = WatchHistory(
        id = id,
        targetId = targetId,
        title = title,
        subtitle = subtitle,
        kind = kind,
        positionMs = positionMs,
        durationMs = durationMs,
        watchedAt = watchedAt,
        seriesId = seriesId,
        season = season,
        episode = episode,
    )

    @Test
    fun railKeepsOnlyTheNewestRowPerSeries() {
        val older = row(id = "a", targetId = "ep-1", subtitle = "S1:E1", watchedAt = 500L)
        val newer = row(id = "b", targetId = "ep-2", subtitle = "S1:E2", watchedAt = 900L)

        // Input order is deliberately the opposite of the expected order.
        assertEquals(listOf("b"), ContinueWatchingPolicy.rail(listOf(older, newer)).map { it.id })
    }

    @Test
    fun railKeepsDifferentSeriesApart() {
        val bear = row(id = "a", title = "The Bear", subtitle = "S1:E1", watchedAt = 500L)
        val fallout = row(id = "b", title = "Fallout", subtitle = "S1:E1", watchedAt = 900L)

        assertEquals(listOf("b", "a"), ContinueWatchingPolicy.rail(listOf(bear, fallout)).map { it.id })
    }

    @Test
    fun railSortsNewestFirstWhateverTheInputOrder() {
        val first = row(id = "old", title = "A", watchedAt = 100L)
        val second = row(id = "new", title = "B", watchedAt = 300L)
        val third = row(id = "mid", title = "C", watchedAt = 200L)

        val rail = ContinueWatchingPolicy.rail(listOf(first, second, third))

        assertEquals(listOf("new", "mid", "old"), rail.map { it.id })
        assertTrue("newest first", rail.zipWithNext().all { (a, b) -> a.watchedAt >= b.watchedAt })
    }

    @Test
    fun railDropsFinishedAndBarelyStartedRows() {
        val barelyStarted = row(id = "start", positionMs = 1_000L, durationMs = 100_000L)
        val midEpisode = row(id = "mid", positionMs = 30_000L, durationMs = 100_000L)
        val finished = row(id = "done", positionMs = 97_000L, durationMs = 100_000L)

        assertEquals(
            listOf("mid"),
            ContinueWatchingPolicy.rail(listOf(barelyStarted, midEpisode, finished)).map { it.id },
        )
    }

    @Test
    fun railKeepsMoviesAndSeriesAsSeparateCards() {
        val movie = row(id = "m", kind = WatchKind.MOVIE, targetId = "42", title = "The Bear")
        val series = row(id = "s", title = "The Bear")

        assertEquals(2, ContinueWatchingPolicy.rail(listOf(movie, series)).size)
    }

    @Test
    fun seriesKeyPrefersTheSeriesIdWhenTheRowCarriesOne() {
        val first = row(id = "a", seriesId = "series-7", title = "The Bear", watchedAt = 100L)
        val second = row(id = "b", seriesId = "series-7", title = "The Bear (2022)", watchedAt = 200L)

        assertEquals(
            listOf("b"),
            ContinueWatchingPolicy.rail(listOf(first, second)).map { it.id },
        )
    }

    @Test
    fun seriesKeyFallsBackToATitleIgnoringCaseAndWhitespace() {
        val first = row(id = "a", title = "The Bear", watchedAt = 100L)
        val second = row(id = "b", title = "  the BEAR ", watchedAt = 200L)

        assertEquals(listOf("b"), ContinueWatchingPolicy.rail(listOf(first, second)).map { it.id })
    }

    @Test
    fun episodeLabelReadsTheLabelThePlayerWrites() {
        assertEquals("S2E4", ContinueWatchingPolicy.episodeLabel(row(id = "a", subtitle = "S2:E4")))
        assertEquals("S10E11", ContinueWatchingPolicy.episodeLabel(row(id = "b", subtitle = "S10:E11")))
    }

    @Test
    fun episodeLabelPrefersExplicitFieldsAndIsNullWithoutEither() {
        assertEquals(
            "S3E7",
            ContinueWatchingPolicy.episodeLabel(row(id = "a", subtitle = "S2:E4", season = 3, episode = 7)),
        )
        assertNull(ContinueWatchingPolicy.episodeLabel(row(id = "b", subtitle = "The Bear")))
        assertNull(
            "a film has no episode",
            ContinueWatchingPolicy.episodeLabel(row(id = "c", kind = WatchKind.MOVIE, subtitle = "S2:E4")),
        )
    }

    @Test
    fun remainingNeedsADurationAndSomethingLeftToWatch() {
        assertNull(ContinueWatchingPolicy.remainingMs(row(id = "a", durationMs = 0L)))
        assertNull(ContinueWatchingPolicy.remainingMs(row(id = "b", positionMs = 100_000L)))
        assertEquals(70_000L, ContinueWatchingPolicy.remainingMs(row(id = "c")))
    }

    @Test
    fun remainingFloorsToWholeMinutes() {
        assertEquals(
            ContinueWatchingPolicy.Remaining.LessThanMinute,
            ContinueWatchingPolicy.remaining(1_000L),
        )
        assertEquals(
            ContinueWatchingPolicy.Remaining.LessThanMinute,
            ContinueWatchingPolicy.remaining(59_000L),
        )
        assertEquals(
            ContinueWatchingPolicy.Remaining.Minutes(1),
            ContinueWatchingPolicy.remaining(60_000L),
        )
        // 12 min 59 s left is "12 min left": the number is an under-estimate, never an over-estimate.
        assertEquals(
            ContinueWatchingPolicy.Remaining.Minutes(12),
            ContinueWatchingPolicy.remaining(12 * 60_000L + 59_999L),
        )
    }

    @Test
    fun remainingSwitchesToHoursAtAnHour() {
        // 59 min 30 s stays in minutes rather than becoming the awkward "60 min left".
        assertEquals(
            ContinueWatchingPolicy.Remaining.Minutes(59),
            ContinueWatchingPolicy.remaining(3_570_000L),
        )
        assertEquals(
            ContinueWatchingPolicy.Remaining.Hours(1, 0),
            ContinueWatchingPolicy.remaining(3_600_000L),
        )
        assertEquals(
            ContinueWatchingPolicy.Remaining.Hours(1, 5),
            ContinueWatchingPolicy.remaining(65 * 60_000L + 30_000L),
        )
        assertEquals(
            ContinueWatchingPolicy.Remaining.Hours(2, 15),
            ContinueWatchingPolicy.remaining(135 * 60_000L),
        )
    }

    @Test
    fun remainingOfNothingIsNull() {
        assertNull(ContinueWatchingPolicy.remaining(0L))
        assertNull(ContinueWatchingPolicy.remaining(-5_000L))
    }
}
