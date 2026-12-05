package com.nova.iptv.home

import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.Episode
import com.nova.iptv.domain.model.Program
import com.nova.iptv.domain.model.VodItem
import com.nova.iptv.domain.model.VodKind
import com.nova.iptv.domain.model.WatchHistory
import com.nova.iptv.domain.model.WatchKind
import com.nova.iptv.domain.smart.HomeRowFilter
import com.nova.iptv.domain.smart.NewEpisodeDetector
import com.nova.iptv.domain.smart.NewFromProvider
import com.nova.iptv.domain.smart.TonightPick
import com.nova.iptv.domain.smart.TonightReason
import com.nova.iptv.domain.smart.EpisodeBadge
import com.nova.iptv.domain.smart.NewEpisodePick
import com.nova.iptv.ui.home.FilteredHome
import com.nova.iptv.ui.home.HomeDiscovery
import com.nova.iptv.ui.home.TONIGHT_ROW
import com.nova.iptv.ui.home.TvContinueItem
import com.nova.iptv.ui.home.TvHomeData
import com.nova.iptv.ui.home.tonightRow
import com.nova.iptv.ui.mobile.parental.LockSettings
import com.nova.iptv.ui.mobile.parental.asParentalGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Home rows as the app builds them: the Live TV / Movies / Series filter over the view model's
 * per-type lists, and New Episodes / New from Provider behind the app's real parental policy.
 */
class HomeDiscoveryRowsTest {

    private val now = 1_800_000_000_000L
    private val day = 86_400_000L

    private fun lock(enabled: Boolean, vararg groups: String) = object : LockSettings {
        override val parentalEnabled = enabled
        override val lockedGroups = groups.toSet()
    }

    private fun channel(id: String, group: String = "News") =
        Channel(id = id, playlistId = "p", number = 1, name = id, groupName = group, streamUrl = "")

    private fun vod(id: String, kind: VodKind = VodKind.MOVIE, genre: String = "Drama", addedMs: Long = 0L) =
        VodItem(id = id, playlistId = "p", kind = kind, title = id, genres = listOf(genre), addedMs = addedMs)

    private fun history(id: String, kind: WatchKind, at: Long = now) =
        WatchHistory(id = "h-$id", targetId = id, title = id, kind = kind, positionMs = 500, durationMs = 1000, watchedAt = at)

    @Test
    fun continueRowShowsTheMixedRowUntilAFilterIsPicked() {
        val film = TvContinueItem.Title(history("film", WatchKind.MOVIE))
        val episode = TvContinueItem.Title(history("ep", WatchKind.SERIES))
        val live = (1..6).map { TvContinueItem.Live(channel("c$it"), history("c$it", WatchKind.LIVE)) }
        val data = TvHomeData(
            continueItems = listOf(film, episode) + live.take(2),
            continueByType = mapOf(
                HomeRowFilter.LIVE to live,
                HomeRowFilter.MOVIES to listOf(film),
                HomeRowFilter.SERIES to listOf(episode),
            ),
        )
        assertEquals(4, data.continueFor(HomeRowFilter.ALL).size)
        // The Live TV filter has more channels than the mixed row keeps.
        assertEquals(6, data.continueFor(HomeRowFilter.LIVE).size)
        assertEquals(listOf(film), data.continueFor(HomeRowFilter.MOVIES))
        assertEquals(listOf(episode), data.continueFor(HomeRowFilter.SERIES))
        // Pressing Movies twice returns to the mixed row.
        val filter = HomeRowFilter.ALL.toggle(HomeRowFilter.MOVIES).toggle(HomeRowFilter.MOVIES)
        assertEquals(data.continueItems, data.continueFor(filter))
    }

    @Test
    fun tonightRowKeepsAFullRowPerType() {
        // A pool led by 20 live picks: the mixed row is all live, the Movies filter still fills up.
        val livePicks = (1..20).map {
            TonightPick.Live(channel("c$it"), Program(id = "p$it", channelId = "c$it", title = "Show", startMs = now, endMs = now + day), 1.0 - it / 100.0, TonightReason.ON_NOW)
        }
        val moviePicks = (1..14).map { TonightPick.Vod(vod("m$it"), 0.5, TonightReason.GENRE_MATCH) }
        val seriesPicks = listOf(TonightPick.Vod(vod("s1", VodKind.SERIES), 0.4, TonightReason.WATCHLIST))
        val pool = livePicks + moviePicks + seriesPicks
        assertEquals(livePicks.take(TONIGHT_ROW), tonightRow(pool, HomeRowFilter.ALL))
        assertEquals(TONIGHT_ROW, tonightRow(pool, HomeRowFilter.MOVIES).size)
        assertTrue(tonightRow(pool, HomeRowFilter.MOVIES).all { it is TonightPick.Vod && it.vod.kind == VodKind.MOVIE })
        assertEquals(1, tonightRow(pool, HomeRowFilter.SERIES).size)
        // Nothing of a type: an empty row, which the screen replaces with its one-line message.
        assertTrue(tonightRow(moviePicks, HomeRowFilter.LIVE).isEmpty())
    }

    @Test
    fun newFromProviderHidesLockedGenresOnlyWhileParentalControlsAreOn() {
        val items = listOf(
            vod("family", genre = "Kids", addedMs = now - day),
            vod("adult", genre = "Adult", addedMs = now - 2 * day),
            vod("show", VodKind.SERIES, genre = "Drama", addedMs = now - 3 * day),
        )
        fun rank(enabled: Boolean) = NewFromProvider.rank(
            NewFromProvider.Input(now, listOf(NewFromProvider.Source(items)), lock(enabled, "Adult").asParentalGate()),
        ).map { it.id }
        assertEquals(listOf("family", "show"), rank(enabled = true))
        assertEquals(listOf("family", "adult", "show"), rank(enabled = false))
    }

    @Test
    fun newEpisodesHideLockedSeries() {
        fun progress(id: String, genre: String) = NewEpisodeDetector.SeriesProgress(
            series = vod(id, VodKind.SERIES, genre),
            episodes = listOf(
                Episode(id = "$id:1", seriesId = id, season = 1, episode = 1, title = "One"),
                Episode(id = "$id:2", seriesId = id, season = 1, episode = 2, title = "Two", airMs = now),
            ),
            history = listOf(
                WatchHistory(id = "h-$id", targetId = "$id:1", title = id, kind = WatchKind.SERIES, positionMs = 1000, durationMs = 1000, watchedAt = now - day),
            ),
        )
        val picks = NewEpisodeDetector.detect(
            listOf(progress("drama", "Drama"), progress("adult", "Adult")),
            lock(enabled = true, "Adult").asParentalGate(),
        )
        assertEquals(listOf("drama"), picks.map { it.series.id })
        assertEquals("S01E02", picks.single().code)
    }

    @Test
    fun theTopBarFilterAppliesToEveryRowAndHidesRowsThatCannotHoldTheType() {
        val film = vod("film")
        val show = vod("show", VodKind.SERIES)
        val filmItem = TvContinueItem.Title(history("film", WatchKind.MOVIE))
        val liveItem = TvContinueItem.Live(channel("c1"), history("c1", WatchKind.LIVE))
        val home = TvHomeData(
            continueItems = listOf(filmItem, liveItem),
            continueByType = mapOf(HomeRowFilter.LIVE to listOf(liveItem), HomeRowFilter.MOVIES to listOf(filmItem)),
            watchlist = listOf(film, show),
        )
        val livePick = TonightPick.Live(channel("c2"), null, 1.0, TonightReason.FAVORITE_CHANNEL)
        val tonight = listOf(livePick, TonightPick.Vod(film, 0.5, TonightReason.GENRE_MATCH))
        val episode = NewEpisodePick(show, Episode(id = "e", seriesId = "show", season = 1, episode = 2, title = "Two"), EpisodeBadge.NEW, now)
        val discovery = HomeDiscovery(newEpisodes = listOf(episode), newFromProvider = listOf(film, show))

        val all = FilteredHome.of(HomeRowFilter.ALL, tonight, home, discovery)
        assertEquals(2, all.continueItems.size)
        // The film is on the watchlist row, so Tonight does not repeat it.
        assertEquals(listOf(livePick), all.tonight)
        assertEquals(listOf(film, show), all.watchlist)
        assertEquals(1, all.newEpisodes.size)

        val live = FilteredHome.of(HomeRowFilter.LIVE, tonight, home, discovery)
        assertEquals(listOf(liveItem), live.continueItems)
        assertEquals(listOf(livePick), live.tonight)
        assertTrue(live.watchlist.isEmpty() && live.newEpisodes.isEmpty() && live.newFromProvider.isEmpty())

        val movies = FilteredHome.of(HomeRowFilter.MOVIES, tonight, home, discovery)
        assertEquals(listOf(film), movies.watchlist)
        assertEquals(listOf(film), movies.newFromProvider)
        assertTrue(movies.newEpisodes.isEmpty())

        val shows = FilteredHome.of(HomeRowFilter.SERIES, tonight, home, discovery)
        assertTrue(shows.continueItems.isEmpty() && shows.tonight.isEmpty())
        assertEquals(listOf(show), shows.watchlist)
        assertEquals(1, shows.newEpisodes.size)
        assertTrue(!shows.isEmpty)
        // Nothing of the type at all: the screen shows its single empty message.
        assertTrue(FilteredHome.of(HomeRowFilter.SERIES, emptyList(), TvHomeData(), HomeDiscovery()).isEmpty)
    }

    @Test
    fun lockedChannelGroupsAreBlockedForTonight() {
        val gate = lock(enabled = true, "Adult").asParentalGate()
        assertTrue(gate.isChannelBlocked(channel("x", group = "Adult")))
        assertTrue(!gate.isChannelBlocked(channel("y", group = "News")))
    }
}
