package com.nova.iptv.domain.smart

import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.Program
import com.nova.iptv.domain.model.VodItem
import com.nova.iptv.domain.model.VodKind
import com.nova.iptv.domain.model.WatchHistory
import com.nova.iptv.domain.model.WatchKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TonightCuratorTest {

    private val now = 1_800_000_000_000L
    private val hour = 3_600_000L

    private fun channel(id: String, group: String = "General", favorite: Boolean = false, locked: Boolean = false) =
        Channel(id = id, playlistId = "p", number = 1, name = id.uppercase(), groupName = group, streamUrl = "", favorite = favorite, locked = locked)

    private fun program(ch: String, title: String, startOffsetH: Double, durH: Double = 1.0, cats: List<String> = emptyList()) =
        Program(
            id = "$ch-$title", channelId = ch, title = title,
            startMs = now + (startOffsetH * hour).toLong(), endMs = now + ((startOffsetH + durH) * hour).toLong(),
            categories = cats,
        )

    private fun vod(id: String, vararg genres: String, kind: VodKind = VodKind.MOVIE) =
        VodItem(id = id, playlistId = "p", kind = kind, title = id, genres = genres.toList())

    private fun liveHistory(ch: String, daysAgo: Int = 0) =
        WatchHistory(id = "h-$ch-$daysAgo", targetId = ch, title = ch, kind = WatchKind.LIVE, positionMs = 0, durationMs = 0, watchedAt = now - daysAgo * 86_400_000L, channelId = ch)

    private fun vodHistory(id: String, fraction: Double) =
        WatchHistory(id = "h-$id", targetId = id, title = id, kind = WatchKind.MOVIE, positionMs = (fraction * 100).toLong(), durationMs = 100, watchedAt = now - 86_400_000L)

    /** Parental gate like the app's: locked channels, locked channel groups and locked VOD genres. */
    private fun gate(lockedGroups: Set<String>) = object : ParentalGate {
        override fun isChannelBlocked(channel: Channel) = channel.locked || channel.groupName in lockedGroups
        override fun isVodBlocked(vod: VodItem) = vod.genres.any { it in lockedGroups }
    }

    private fun input(
        programs: List<Pair<Channel, Program>>,
        vods: List<VodItem> = emptyList(),
        history: List<WatchHistory> = emptyList(),
        historyVod: Map<String, VodItem> = emptyMap(),
        parental: ParentalGate = ParentalGate.OPEN,
        channels: List<Channel> = emptyList(),
        watchlist: List<VodItem> = emptyList(),
    ) = TonightCurator.Input(
        now, now + 6 * hour, programs, vods, history, historyVod, parental,
        channels = channels, watchlist = watchlist,
    )

    @Test
    fun oftenWatchedAndFavoriteChannelsRankFirst() {
        val news = channel("news")
        val fav = channel("fav", favorite = true)
        val random = channel("random")
        val picks = TonightCurator.curate(
            input(
                programs = listOf(
                    random to program("random", "Quiz", 0.0),
                    fav to program("fav", "Late Show", 2.0),
                    news to program("news", "Evening News", 0.0),
                ),
                history = listOf(liveHistory("news"), liveHistory("news", 1), liveHistory("news", 2)),
            ),
        )
        val ids = picks.filterIsInstance<TonightPick.Live>().map { it.channel.id }
        assertEquals(listOf("news", "fav"), ids)
        assertEquals(TonightReason.OFTEN_WATCHED, picks[0].reason)
        assertEquals(TonightReason.FAVORITE_CHANNEL, picks[1].reason)
    }

    @Test
    fun genresTheViewerFinishesDrivePicks() {
        val sciFiDone = vod("dune", "Science Fiction")
        val comedyAbandoned = vod("meh", "Comedy")
        val history = listOf(vodHistory("dune", 0.95), vodHistory("meh", 0.05))
        val picks = TonightCurator.curate(
            input(
                programs = listOf(channel("c1") to program("c1", "Alien Planet", 1.0, cats = listOf("Sci-Fi"))),
                vods = listOf(vod("interstellar", "Sci-Fi"), vod("comedy-2", "Comedy"), sciFiDone),
                history = history,
                historyVod = mapOf("dune" to sciFiDone, "meh" to comedyAbandoned),
            ),
        )
        val titles = picks.map { (it as? TonightPick.Vod)?.vod?.id ?: (it as TonightPick.Live).program?.title }
        assertEquals("sci-fi first", "Alien Planet", titles.first())
        assertTrue("interstellar" in titles)
        assertFalse("already finished titles are not suggested again", "dune" in titles)
        assertTrue(titles.indexOf("interstellar") < titles.indexOf("comedy-2").let { if (it < 0) Int.MAX_VALUE else it })
    }

    @Test
    fun parentalLocksAreNeverPicked() {
        val lockedFlag = channel("locked-ch", favorite = true, locked = true)
        val adultGroup = channel("adult-ch", group = "Adult", favorite = true)
        val ok = channel("ok", favorite = true)
        val history = listOf(liveHistory("locked-ch"), liveHistory("adult-ch"), vodHistory("seed", 1.0))
        val seed = vod("seed", "Horror")
        val picks = TonightCurator.curate(
            input(
                programs = listOf(
                    lockedFlag to program("locked-ch", "Locked Show", 0.0),
                    adultGroup to program("adult-ch", "Adult Show", 0.0),
                    ok to program("ok", "Fine Show", 0.0),
                ),
                vods = listOf(vod("horror-locked", "Horror", "Adult"), vod("horror-ok", "Horror")),
                history = history,
                historyVod = mapOf("seed" to seed),
                parental = gate(lockedGroups = setOf("Adult")),
            ),
        )
        val live = picks.filterIsInstance<TonightPick.Live>().map { it.channel.id }
        val vods = picks.filterIsInstance<TonightPick.Vod>().map { it.vod.id }
        assertEquals(listOf("ok"), live)
        assertEquals(listOf("horror-ok"), vods)

        // Same data with parental controls off: everything is eligible again.
        val open = TonightCurator.curate(
            input(
                programs = listOf(lockedFlag to program("locked-ch", "Locked Show", 0.0), ok to program("ok", "Fine Show", 0.0)),
                vods = listOf(vod("horror-locked", "Horror", "Adult")),
                history = history,
                historyVod = mapOf("seed" to seed),
            ),
        )
        assertTrue(open.any { it is TonightPick.Live && it.channel.id == "locked-ch" })
        assertTrue(open.any { it is TonightPick.Vod && it.vod.id == "horror-locked" })
    }

    @Test
    fun finishedAndOutOfWindowProgrammesAreIgnored() {
        val fav = channel("fav", favorite = true)
        val picks = TonightCurator.curate(
            input(
                programs = listOf(
                    fav to program("fav", "Already Over", -2.0),
                    fav to program("fav", "Tomorrow", 8.0),
                    fav to program("fav", "Tonight", 1.0),
                ),
            ),
        )
        assertEquals(listOf("Tonight"), picks.map { (it as TonightPick.Live).program?.title })
    }

    @Test
    fun noHistoryMeansNoPicksAndOneChannelCannotFillTheRail() {
        val c = channel("c")
        assertTrue(TonightCurator.curate(input(programs = listOf(c to program("c", "X", 0.0)))).isEmpty())

        val fav = channel("fav", favorite = true)
        val many = (0 until 5).map { fav to program("fav", "Show $it", it.toDouble()) }
        assertEquals(2, TonightCurator.curate(input(programs = many)).size)
    }

    @Test
    fun withoutAGuideWatchlistFavoritesAndWatchedGroupsStillFillTheRow() {
        val fav = channel("fav", group = "Movies", favorite = true)
        val watched = channel("watched", group = "UK Sports")
        val sameGroup = channel("sibling", group = "UK Sports")
        val unrelated = channel("other", group = "Shopping")
        val saved = vod("saved-film", "Drama")
        val picks = TonightCurator.curate(
            input(
                programs = emptyList(),
                history = listOf(liveHistory("watched"), liveHistory("watched", 1)),
                channels = listOf(fav, watched, sameGroup, unrelated),
                watchlist = listOf(saved),
            ),
        )
        val live = picks.filterIsInstance<TonightPick.Live>()
        assertTrue("no programme without a guide", live.all { it.program == null })
        assertEquals(listOf("watched", "saved-film", "fav", "sibling"), picks.map {
            (it as? TonightPick.Live)?.channel?.id ?: (it as TonightPick.Vod).vod.id
        })
        assertEquals(TonightReason.OFTEN_WATCHED, picks[0].reason)
        assertEquals(TonightReason.WATCHLIST, picks[1].reason)
        assertEquals(TonightReason.FAVORITE_CHANNEL, picks[2].reason)
        assertEquals("watched channel group", TonightReason.GENRE_MATCH, picks[3].reason)
        assertFalse("never watched, not favourite, other group", live.any { it.channel.id == "other" })
    }

    @Test
    fun fallbackPicksStillRespectParentalLocksAndFinishedTitles() {
        val lockedFav = channel("locked-fav", favorite = true, locked = true)
        val adultFav = channel("adult-fav", group = "Adult", favorite = true)
        val ok = channel("ok", favorite = true)
        val picks = TonightCurator.curate(
            input(
                programs = emptyList(),
                history = listOf(vodHistory("done", 0.97)),
                channels = listOf(lockedFav, adultFav, ok),
                watchlist = listOf(vod("adult-film", "Adult"), vod("done", "Drama"), vod("fine-film", "Drama")),
                parental = gate(lockedGroups = setOf("Adult")),
            ),
        )
        assertEquals(setOf("ok"), picks.filterIsInstance<TonightPick.Live>().map { it.channel.id }.toSet())
        assertEquals(listOf("fine-film"), picks.filterIsInstance<TonightPick.Vod>().map { it.vod.id })
    }

    @Test
    fun watchlistAlsoJoinsAGuideBackedRowBelowFavoriteProgrammesOnNow() {
        val fav = channel("fav", favorite = true)
        val picks = TonightCurator.curate(
            input(
                programs = listOf(fav to program("fav", "Late Show", 0.0)),
                channels = listOf(channel("unused", favorite = true)),
                watchlist = listOf(vod("saved", "Drama")),
            ),
        )
        assertEquals(listOf("Late Show", "saved"), picks.map {
            (it as? TonightPick.Live)?.program?.title ?: (it as TonightPick.Vod).vod.id
        })
    }

    @Test
    fun liveHistoryFromTheDatabaseCountsByTargetId() {
        // Stored rows come back without channelId; the channel id is the row's targetId.
        val stored = liveHistory("news").copy(channelId = "")
        assertEquals("news", stored.liveChannelId())
        val picks = TonightCurator.curate(
            input(programs = emptyList(), history = listOf(stored), channels = listOf(channel("news"))),
        )
        assertEquals(listOf("news"), picks.map { (it as TonightPick.Live).channel.id })
        assertEquals(TonightReason.OFTEN_WATCHED, picks.single().reason)
    }

    @Test
    fun languageVersionsOfOneTitleTakeOneSlotAndTheGenreCapDoesNotEmptyTheRow() {
        val seen = VodItem(id = "seen", playlistId = "p", kind = VodKind.MOVIE, title = "Seen", genres = listOf("Comedy"))
        fun film(id: String, title: String) =
            VodItem(id = id, playlistId = "p", kind = VodKind.MOVIE, title = title, genres = listOf("Comedy"))
        val candidates = listOf(
            film("a-hi", "Road Trip (2026) (Hindi)"),
            film("a-ta", "Road Trip (2026) (Tamil)"),
            film("b-hi", "Band Return [Hindi]"),
            film("b-te", "Band Return (Telugu)"),
            film("c", "Third Film (2025)"),
            film("d", "Fourth Film (2024)"),
        )
        val picks = TonightCurator.curate(
            input(
                programs = emptyList(),
                vods = candidates,
                history = listOf(vodHistory("seen", 0.95)),
                historyVod = mapOf("seen" to seen),
            ),
        ).map { (it as TonightPick.Vod).vod.id }
        assertEquals(listOf("a-hi", "b-hi", "c", "d"), picks)
        assertEquals(TonightCurator.baseTitle("Road Trip (2026) (Hindi)"), TonightCurator.baseTitle("Road Trip (Tamil)"))
    }
}
