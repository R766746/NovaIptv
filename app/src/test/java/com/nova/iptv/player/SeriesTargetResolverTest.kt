package com.nova.iptv.player

import com.nova.iptv.ui.player.SeriesTargetResolver
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SeriesTargetResolverTest {
    private data class Series(val id: String)
    private data class Ep(val id: String, val seriesId: String)

    private val series = mapOf("series-1" to Series("series-1"))
    private val episodes = mapOf(
        "series-1" to listOf(Ep("s1e1", "series-1"), Ep("s1e2", "series-1")),
    )
    private val episodeById = episodes.values.flatten().associateBy { it.id }

    private var getEpisodeCalls = 0
    private var firstEpisodeCalls = 0
    private val getVod: suspend (String) -> Series? = { series[it] }
    private val getEpisode: suspend (String) -> Ep? = { getEpisodeCalls++; episodeById[it] }
    private val firstEpisodeOf: suspend (String) -> Ep? = { firstEpisodeCalls++; episodes[it]?.firstOrNull() }

    @Test
    fun playingASeriesByItsOwnIdPlaysTheFirstEpisode() = runTest {
        val lookup = SeriesTargetResolver.lookup("series-1", getVod, getEpisode, firstEpisodeOf)

        assertEquals(Series("series-1"), lookup.directSeries)
        // The episode is not looked up before the parental gate, and getEpisode is never tried
        // for a series id.
        assertNull(lookup.episode)
        assertEquals(0, getEpisodeCalls)
        assertEquals(0, firstEpisodeCalls)

        val ep = SeriesTargetResolver.episodeToPlay(lookup, "series-1", firstEpisodeOf)
        assertEquals(Ep("s1e1", "series-1"), ep)
        assertEquals(1, firstEpisodeCalls)
    }

    @Test
    fun playingAnEpisodeIdPlaysThatEpisode() = runTest {
        val lookup = SeriesTargetResolver.lookup("s1e2", getVod, getEpisode, firstEpisodeOf)

        assertNull(lookup.directSeries)
        assertEquals(Ep("s1e2", "series-1"), lookup.episode)
        assertEquals(Ep("s1e2", "series-1"), SeriesTargetResolver.episodeToPlay(lookup, "s1e2", firstEpisodeOf))
        assertEquals(1, getEpisodeCalls)
        assertEquals(0, firstEpisodeCalls)
    }

    @Test
    fun unknownTargetResolvesToNothing() = runTest {
        val lookup = SeriesTargetResolver.lookup("missing", getVod, getEpisode, firstEpisodeOf)

        assertNull(lookup.directSeries)
        assertNull(lookup.episode)
        assertNull(SeriesTargetResolver.episodeToPlay(lookup, "missing", firstEpisodeOf))
    }

    @Test
    fun seriesWithNoEpisodesYetResolvesToNoEpisode() = runTest {
        val empty: suspend (String) -> Ep? = { null }
        val lookup = SeriesTargetResolver.lookup("series-1", getVod, getEpisode, empty)

        assertNull(SeriesTargetResolver.episodeToPlay(lookup, "series-1", empty))
    }
}
