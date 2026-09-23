package com.nova.iptv.home

import com.nova.iptv.ui.home.HomeRail
import com.nova.iptv.ui.home.RailVisibilityPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Rail gating is the one part of the Home performance budget that can be reasoned about without a
 * device, so it is pinned here: which rails open, and — more importantly — that the rail the user is
 * looking at is always open. A gate that fails to open is a rail that never loads.
 */
class RailVisibilityPolicyTest {

    @Test
    fun nothingOpensUntilARailIsVisible() {
        assertTrue(RailVisibilityPolicy.openUpTo(emptyList()).isEmpty())
        assertTrue(RailVisibilityPolicy.openUpTo(listOf("hero", "continue", "up-next")).isEmpty())
    }

    @Test
    fun theVisibleRailItselfOpens() {
        val open = RailVisibilityPolicy.openUpTo(listOf("live"))

        assertTrue("the rail on screen must be open", HomeRail.LIVE in open)
    }

    @Test
    fun everythingAboveTheVisibleRailOpensToo() {
        val open = RailVisibilityPolicy.openUpTo(listOf("movies"))

        assertEquals(
            setOf(HomeRail.MY_LIST, HomeRail.LIVE, HomeRail.NEW_ON_PROVIDER, HomeRail.MOVIES),
            open,
        )
        assertTrue("nothing below the fold yet", HomeRail.SERIES !in open)
    }

    @Test
    fun theNextRailIsPreparedAhead() {
        // "movies" visible, so "series" — the very next rail — is prepared as well.
        val open = RailVisibilityPolicy.openUpTo(listOf("movies"))

        assertTrue(HomeRail.SERIES in open)
        assertTrue(HomeRail.GENRE_MOVIES !in open)
    }

    @Test
    fun aheadOfZeroOpensExactlyTheVisibleRail() {
        val open = RailVisibilityPolicy.openUpTo(listOf("series"), ahead = 0)

        assertEquals(
            setOf(HomeRail.MY_LIST, HomeRail.LIVE, HomeRail.NEW_ON_PROVIDER, HomeRail.MOVIES, HomeRail.SERIES),
            open,
        )
    }

    @Test
    fun unknownKeysAreIgnoredAndDoNotOpenAnything() {
        assertTrue(RailVisibilityPolicy.openUpTo(listOf("hero", "because")).isEmpty())

        // A known key among unknown ones still counts.
        val open = RailVisibilityPolicy.openUpTo(listOf("hero", "because", "my-list"))
        assertEquals(setOf(HomeRail.MY_LIST, HomeRail.LIVE), open)
    }

    @Test
    fun theFurthestDownVisibleRailDecides() {
        // Only the furthest-down visible rail matters: "because" is not a gated rail, and a fling to
        // the bottom must not open everything at once just because several keys were visible.
        val open = RailVisibilityPolicy.openUpTo(listOf("my-list", "genre-movies"))

        assertEquals(
            setOf(
                HomeRail.MY_LIST,
                HomeRail.LIVE,
                HomeRail.NEW_ON_PROVIDER,
                HomeRail.MOVIES,
                HomeRail.SERIES,
                HomeRail.GENRE_MOVIES,
                HomeRail.GENRE_SERIES,
            ),
            open,
        )
        assertTrue(HomeRail.RECORDINGS !in open)
    }

    @Test
    fun theLastRailCannotOverrunTheList() {
        val open = RailVisibilityPolicy.openUpTo(listOf("recordings"))

        assertEquals(HomeRail.entries.toSet(), open)
    }
}
