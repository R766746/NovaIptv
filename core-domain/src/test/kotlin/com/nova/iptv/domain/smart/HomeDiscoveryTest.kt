package com.nova.iptv.domain.smart

import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.Episode
import com.nova.iptv.domain.model.VodItem
import com.nova.iptv.domain.model.VodKind
import com.nova.iptv.domain.model.WatchHistory
import com.nova.iptv.domain.model.WatchKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeDiscoveryTest {

    private val now = 1_800_000_000_000L
    private val day = 86_400_000L

    private fun vod(id: String, kind: VodKind = VodKind.MOVIE, addedMs: Long = 0L, genres: List<String> = emptyList(), title: String = id) =
        VodItem(id = id, playlistId = "p", kind = kind, title = title, addedMs = addedMs, genres = genres)

    private fun history(id: String, kind: WatchKind, at: Long = now, target: String = id, fraction: Double = 0.5, subtitle: String = "") =
        WatchHistory(id = "h-$id-$at", targetId = target, title = id, kind = kind, positionMs = (fraction * 1000).toLong(), durationMs = 1000, watchedAt = at, subtitle = subtitle)

    private val adultGate = object : ParentalGate {
        override fun isChannelBlocked(channel: Channel) = false
        override fun isVodBlocked(vod: VodItem) = "Adult" in vod.genres
    }

    // ---- Row filter -------------------------------------------------------------------------

    @Test
    fun toggleSelectsAndPressingAgainResetsToAll() {
        assertEquals(HomeRowFilter.MOVIES, HomeRowFilter.ALL.toggle(HomeRowFilter.MOVIES))
        assertEquals(HomeRowFilter.ALL, HomeRowFilter.MOVIES.toggle(HomeRowFilter.MOVIES))
        assertEquals(HomeRowFilter.SERIES, HomeRowFilter.MOVIES.toggle(HomeRowFilter.SERIES))
    }

    @Test
    fun filterMatchesHistoryAndTonightPicksByType() {
        val live = history("bbc", WatchKind.LIVE)
        val catchup = history("news", WatchKind.CATCHUP)
        val movie = history("dune", WatchKind.MOVIE)
        val episode = history("ep1", WatchKind.SERIES)
        val rows = listOf(live, movie, episode, catchup)
        val match: HomeRowFilter.(WatchHistory) -> Boolean = { matches(it) }
        assertEquals(rows, HomeRowFilter.apply(rows, HomeRowFilter.ALL, 10, match))
        assertEquals(listOf(live, catchup), HomeRowFilter.apply(rows, HomeRowFilter.LIVE, 10, match))
        assertEquals(listOf(movie), HomeRowFilter.apply(rows, HomeRowFilter.MOVIES, 10, match))
        assertEquals(listOf(episode), HomeRowFilter.apply(rows, HomeRowFilter.SERIES, 10, match))

        val channel = Channel(id = "c", playlistId = "p", number = 1, name = "C", groupName = "", streamUrl = "")
        val livePick = TonightPick.Live(channel, null, 1.0, TonightReason.FAVORITE_CHANNEL)
        val seriesPick = TonightPick.Vod(vod("s", VodKind.SERIES), 1.0, TonightReason.WATCHLIST)
        assertTrue(HomeRowFilter.LIVE.matches(livePick))
        assertTrue(!HomeRowFilter.MOVIES.matches(livePick))
        assertTrue(HomeRowFilter.SERIES.matches(seriesPick))
        assertTrue(!HomeRowFilter.MOVIES.matches(seriesPick))
    }

    @Test
    fun eachFilterSaysWhichKindsOfRowsItKeeps() {
        assertTrue(HomeRowFilter.ALL.includesLive && HomeRowFilter.ALL.includesMovies && HomeRowFilter.ALL.includesSeries)
        assertTrue(HomeRowFilter.LIVE.includesLive && !HomeRowFilter.LIVE.includesMovies && !HomeRowFilter.LIVE.includesSeries)
        assertTrue(!HomeRowFilter.MOVIES.includesLive && HomeRowFilter.MOVIES.includesMovies && !HomeRowFilter.MOVIES.includesSeries)
        assertTrue(!HomeRowFilter.SERIES.includesLive && !HomeRowFilter.SERIES.includesMovies && HomeRowFilter.SERIES.includesSeries)
        assertTrue(!HomeRowFilter.LIVE.matches(VodKind.MOVIE) && HomeRowFilter.SERIES.matches(VodKind.SERIES))
    }

    @Test
    fun applyStopsAtTheLimit() {
        val rows = (1..20).map { history("m$it", WatchKind.MOVIE) }
        assertEquals(5, HomeRowFilter.apply(rows, HomeRowFilter.MOVIES, 5) { matches(it) }.size)
    }

    // ---- New Episodes -----------------------------------------------------------------------

    private fun episode(series: String, season: Int, number: Int, airMs: Long = 0L) =
        Episode(id = "$series:e:$season:$number", seriesId = series, season = season, episode = number, title = "E$number", airMs = airMs)

    private fun watchedEpisode(series: String, season: Int, number: Int, fraction: Double, at: Long) =
        history("$series-$season-$number", WatchKind.SERIES, at = at, target = "$series:e:$season:$number", fraction = fraction)

    @Test
    fun nextEpisodeAfterTheFurthestFinishedOne() {
        val show = vod("show", VodKind.SERIES)
        val picks = NewEpisodeDetector.detect(
            listOf(
                NewEpisodeDetector.SeriesProgress(
                    series = show,
                    episodes = (1..5).map { episode("show", 1, it) },
                    history = listOf(
                        watchedEpisode("show", 1, 1, 0.98, now - 3 * day),
                        watchedEpisode("show", 1, 2, 0.95, now - 2 * day),
                    ),
                ),
            ),
            ParentalGate.OPEN,
        )
        assertEquals(1, picks.size)
        assertEquals(3, picks[0].episode.episode)
        assertEquals(EpisodeBadge.NEXT, picks[0].badge)
        assertEquals("S01E03", picks[0].code)
    }

    @Test
    fun newWhenTheEpisodeAiredOrTheSeriesChangedAfterTheViewerLastWatched() {
        val aired = NewEpisodeDetector.SeriesProgress(
            series = vod("a", VodKind.SERIES),
            episodes = listOf(episode("a", 2, 1), episode("a", 2, 2, airMs = now - day)),
            history = listOf(watchedEpisode("a", 2, 1, 1.0, now - 7 * day)),
        )
        val providerChanged = NewEpisodeDetector.SeriesProgress(
            series = vod("b", VodKind.SERIES),
            episodes = listOf(episode("b", 1, 1), episode("b", 1, 2)),
            history = listOf(watchedEpisode("b", 1, 1, 1.0, now - 7 * day)),
            providerUpdatedMs = now - day,
        )
        val picks = NewEpisodeDetector.detect(listOf(aired, providerChanged), ParentalGate.OPEN)
        assertEquals(listOf(EpisodeBadge.NEW, EpisodeBadge.NEW), picks.map { it.badge })
        assertEquals("S02E02", picks.first { it.series.id == "a" }.code)
    }

    @Test
    fun newPicksComeBeforeNextPicks() {
        val older = NewEpisodeDetector.SeriesProgress(
            series = vod("old", VodKind.SERIES),
            episodes = listOf(episode("old", 1, 1), episode("old", 1, 2, airMs = now)),
            history = listOf(watchedEpisode("old", 1, 1, 1.0, now - 10 * day)),
        )
        val recent = NewEpisodeDetector.SeriesProgress(
            series = vod("recent", VodKind.SERIES),
            episodes = listOf(episode("recent", 1, 1), episode("recent", 1, 2)),
            history = listOf(watchedEpisode("recent", 1, 1, 1.0, now - day)),
        )
        val picks = NewEpisodeDetector.detect(listOf(recent, older), ParentalGate.OPEN)
        assertEquals(listOf("old", "recent"), picks.map { it.series.id })
    }

    @Test
    fun inProgressCaughtUpAndBlockedSeriesAreLeftOut() {
        val inProgress = NewEpisodeDetector.SeriesProgress(
            series = vod("mid", VodKind.SERIES),
            episodes = listOf(episode("mid", 1, 1), episode("mid", 1, 2)),
            history = listOf(watchedEpisode("mid", 1, 1, 0.4, now)),
        )
        val caughtUp = NewEpisodeDetector.SeriesProgress(
            series = vod("done", VodKind.SERIES),
            episodes = listOf(episode("done", 1, 1)),
            history = listOf(watchedEpisode("done", 1, 1, 1.0, now)),
        )
        val adult = NewEpisodeDetector.SeriesProgress(
            series = vod("adult", VodKind.SERIES, genres = listOf("Adult")),
            episodes = listOf(episode("adult", 1, 1), episode("adult", 1, 2, airMs = now)),
            history = listOf(watchedEpisode("adult", 1, 1, 1.0, now - day)),
        )
        assertTrue(NewEpisodeDetector.detect(listOf(inProgress, caughtUp, adult), adultGate).isEmpty())
    }

    @Test
    fun usesTheEpisodeLabelWhenTheStoredIdChanged() {
        // A provider re-import replaced the episode ids: the history row's "S1:E2" label decides.
        val show = NewEpisodeDetector.SeriesProgress(
            series = vod("show", VodKind.SERIES),
            episodes = (1..3).map { episode("show", 1, it) },
            history = listOf(history("gone", WatchKind.SERIES, at = now - day, target = "old-id", fraction = 1.0, subtitle = "S1:E2")),
        )
        assertEquals("S01E03", NewEpisodeDetector.detect(listOf(show), ParentalGate.OPEN).single().code)
    }

    @Test
    fun skipsEpisodesAlreadyFinishedOutOfOrder() {
        val show = NewEpisodeDetector.SeriesProgress(
            series = vod("show", VodKind.SERIES),
            episodes = listOf(episode("show", 1, 1), episode("show", 2, 1), episode("show", 2, 2)),
            history = listOf(
                watchedEpisode("show", 1, 1, 1.0, now - 2 * day),
                watchedEpisode("show", 2, 1, 1.0, now - day),
            ),
        )
        assertEquals("S02E02", NewEpisodeDetector.detect(listOf(show), ParentalGate.OPEN).single().code)
    }

    @Test
    fun refreshPlanFetchesOnlyChangedTrackedSeries() {
        val watched = (1..12).map { "s$it" }
        val known = mapOf("s1" to 100L, "s2" to 100L, "s11" to 100L)
        val current = watched.associateWith { 200L } + ("s2" to 100L)
        val plan = NewEpisodeRefreshPlan.plan(watched, known, current)
        // s1 changed; s2 did not; s11 is outside the 10 most recent; the rest are only remembered.
        assertEquals(listOf("s1"), plan.fetch)
        assertEquals(10, plan.remember.size)
        assertEquals(100L, plan.remember["s2"])
        assertTrue("s11" !in plan.remember)
    }

    @Test
    fun refreshPlanSkipsSeriesMissingFromTheBulkList() {
        val plan = NewEpisodeRefreshPlan.plan(listOf("gone", "s1"), mapOf("gone" to 1L, "s1" to 1L), mapOf("s1" to 5L))
        assertEquals(listOf("s1"), plan.fetch)
        assertEquals(setOf("s1"), plan.remember.keys)
    }

    // ---- New from Provider ------------------------------------------------------------------

    @Test
    fun newestFirstAcrossMoviesAndSeries() {
        val items = listOf(
            vod("m1", addedMs = now - 3 * day),
            vod("s1", VodKind.SERIES, addedMs = now - day),
            vod("m2", addedMs = now - 2 * day),
        )
        val ranked = NewFromProvider.rank(NewFromProvider.Input(now, listOf(NewFromProvider.Source(items)), ParentalGate.OPEN))
        assertEquals(listOf("s1", "m2", "m1"), ranked.map { it.id })
    }

    @Test
    fun parentalWatchedUndatedStaleAndFutureTitlesAreLeftOut() {
        val items = listOf(
            vod("ok", addedMs = now - day),
            vod("adult", addedMs = now - day, genres = listOf("Adult")),
            vod("seen", addedMs = now - day),
            vod("undated", addedMs = 0L),
            vod("stale", addedMs = now - 200 * day),
            vod("future", addedMs = now + 30 * day),
        )
        val ranked = NewFromProvider.rank(
            NewFromProvider.Input(now, listOf(NewFromProvider.Source(items)), adultGate, watchedIds = setOf("seen")),
        )
        assertEquals(listOf("ok"), ranked.map { it.id })
    }

    @Test
    fun theFirstImportStampIsNotNews() {
        val firstSync = now - 10 * day
        val items = (1..50).map { vod("old$it", addedMs = firstSync) } + vod("added", addedMs = now - day)
        val bulk = NewFromProvider.bulkStamp(firstSync, count = 50, total = 51)
        assertEquals(firstSync, bulk)
        val ranked = NewFromProvider.rank(NewFromProvider.Input(now, listOf(NewFromProvider.Source(items, bulk)), ParentalGate.OPEN))
        assertEquals(listOf("added"), ranked.map { it.id })
    }

    @Test
    fun aSmallProviderBatchIsNotABulkStamp() {
        assertEquals(null, NewFromProvider.bulkStamp(now, count = 20, total = 1_000))
        assertEquals(null, NewFromProvider.bulkStamp(now, count = 1, total = 1))
        assertEquals(null, NewFromProvider.bulkStamp(0L, count = 500, total = 500))
    }

    @Test
    fun theSameTitleFromTwoPlaylistsAppearsOnceAndTheLimitHolds() {
        val a = vod("a:dune", addedMs = now - day, title = "Dune")
        val b = vod("b:dune", addedMs = now - 2 * day, title = "DUNE")
        val many = (1..30).map { vod("m$it", addedMs = now - (it + 2) * day) }
        val ranked = NewFromProvider.rank(
            NewFromProvider.Input(now, listOf(NewFromProvider.Source(listOf(a) + many), NewFromProvider.Source(listOf(b))), ParentalGate.OPEN, limit = 10),
        )
        assertEquals(10, ranked.size)
        assertEquals("a:dune", ranked.first().id)
        assertTrue(ranked.none { it.id == "b:dune" })
    }
}
