package com.nova.iptv.home

import com.nova.iptv.domain.model.CatalogGroup
import com.nova.iptv.ui.home.GenreRailPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The rotating genre rail must be boring on purpose: the same genre for a whole day, a different one
 * tomorrow, and never a genre the provider has no titles in.
 */
class GenreRailPolicyTest {

    private fun group(name: String, count: Int) = CatalogGroup(name = name, count = count)

    @Test
    fun noGenresMeansNoRail() {
        assertNull(GenreRailPolicy.pick(emptyList(), day = 0L))
        assertNull(GenreRailPolicy.pick(listOf(group("", 50)), day = 0L))
        assertNull(GenreRailPolicy.pick(listOf(group("Comedy", 0)), day = 0L))
    }

    @Test
    fun thePickIsStableForAWholeDay() {
        val groups = listOf(group("Comedy", 40), group("Drama", 30), group("Horror", 20))
        val day = GenreRailPolicy.dayIndex(1_760_000_000_000L)

        assertEquals(
            GenreRailPolicy.pick(groups, day),
            GenreRailPolicy.pick(groups, day),
        )
    }

    @Test
    fun thePickRotatesToTheNextGenreTheNextDay() {
        val groups = listOf(group("Comedy", 40), group("Drama", 30), group("Horror", 20))
        val day = 12_345L

        val today = GenreRailPolicy.pick(groups, day)
        val tomorrow = GenreRailPolicy.pick(groups, day + 1)

        assertNotEquals(today, tomorrow)
        assertEquals(setOf("Comedy", "Drama", "Horror"), setOf(today, tomorrow, GenreRailPolicy.pick(groups, day + 2)))
    }

    @Test
    fun theLargestGenresFillTheRotationFirst() {
        val groups = listOf(
            group("Tiny", 1),
            group("Huge", 500),
            group("Medium", 120),
            group("Small", 4),
        )

        val picks = (0L until 4L).map { GenreRailPolicy.pick(groups, it) }

        assertEquals("Huge", GenreRailPolicy.pick(groups, 0L))
        assertTrue("Huge" in picks && "Medium" in picks)
        // Four candidates, four days: every one of them gets a turn, ordered by catalogue size.
        assertEquals(listOf("Huge", "Medium", "Small", "Tiny"), picks)
    }

    @Test
    fun theRotationWrapsAndSurvivesBigDayNumbers() {
        val groups = listOf(group("Comedy", 40), group("Drama", 30))

        assertEquals(
            GenreRailPolicy.pick(groups, 0L),
            GenreRailPolicy.pick(groups, 2L),
        )
        // A day index far past the window still lands on a real genre, not on an index error.
        val far = GenreRailPolicy.pick(groups, 90_000L)
        assertTrue(far == "Comedy" || far == "Drama")
    }

    @Test
    fun duplicateNamesCountOnce() {
        val groups = listOf(group("Comedy", 40), group("Comedy", 12), group("Drama", 30))

        assertEquals("Comedy", GenreRailPolicy.pick(groups, 0L))
        assertEquals("Drama", GenreRailPolicy.pick(groups, 1L))
        assertEquals("Comedy", GenreRailPolicy.pick(groups, 2L))
    }

    @Test
    fun dayIndexIsWholeDays() {
        assertEquals(0L, GenreRailPolicy.dayIndex(0L))
        assertEquals(0L, GenreRailPolicy.dayIndex(GenreRailPolicy.DAY_MS - 1))
        assertEquals(1L, GenreRailPolicy.dayIndex(GenreRailPolicy.DAY_MS))
    }
}
