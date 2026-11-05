package com.nova.iptv.util

import com.nova.iptv.core.util.ParentalSearchPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ParentalSearchPolicyTest {

    @Test
    fun parentalDisabledAllowsAllChannels() {
        // Locked channel
        assertTrue(
            ParentalSearchPolicy.isChannelAllowed(
                parentalEnabled = false,
                channelLocked = true,
                effectiveGroup = "Adult",
                lockedGroups = setOf("Adult"),
            )
        )
        // Custom group moved into locked group
        assertTrue(
            ParentalSearchPolicy.isChannelAllowed(
                parentalEnabled = false,
                channelLocked = false,
                effectiveGroup = ParentalSearchPolicy.effectiveGroup("Adult", "Sports"),
                lockedGroups = setOf("Adult"),
            )
        )
    }

    @Test
    fun parentalEnabledExcludesLockedChannels() {
        assertFalse(
            ParentalSearchPolicy.isChannelAllowed(
                parentalEnabled = true,
                channelLocked = true,
                effectiveGroup = "General",
                lockedGroups = setOf("Adult"),
            )
        )
    }

    @Test
    fun parentalEnabledExcludesChannelsInLockedGroups() {
        assertFalse(
            ParentalSearchPolicy.isChannelAllowed(
                parentalEnabled = true,
                channelLocked = false,
                effectiveGroup = "Adult",
                lockedGroups = setOf("Adult"),
            )
        )
        assertTrue(
            ParentalSearchPolicy.isChannelAllowed(
                parentalEnabled = true,
                channelLocked = false,
                effectiveGroup = "News",
                lockedGroups = setOf("Adult"),
            )
        )
    }

    @Test
    fun customGroupOverrideAffectsParentalFiltering() {
        // Channel originally in "Sports", moved by custom override into locked "Adult" group -> excluded
        val movedToLocked = ParentalSearchPolicy.effectiveGroup(customGroupName = "Adult", originalGroupName = "Sports")
        assertEquals("Adult", movedToLocked)
        assertFalse(
            ParentalSearchPolicy.isChannelAllowed(
                parentalEnabled = true,
                channelLocked = false,
                effectiveGroup = movedToLocked,
                lockedGroups = setOf("Adult"),
            )
        )

        // Channel originally in locked "Adult", moved by custom override to "News" -> allowed (if not channelLocked)
        val movedToUnlocked = ParentalSearchPolicy.effectiveGroup(customGroupName = "News", originalGroupName = "Adult")
        assertEquals("News", movedToUnlocked)
        assertTrue(
            ParentalSearchPolicy.isChannelAllowed(
                parentalEnabled = true,
                channelLocked = false,
                effectiveGroup = movedToUnlocked,
                lockedGroups = setOf("Adult"),
            )
        )

        // But if channel itself is locked, moving to an unlocked group still excludes it
        assertFalse(
            ParentalSearchPolicy.isChannelAllowed(
                parentalEnabled = true,
                channelLocked = true,
                effectiveGroup = movedToUnlocked,
                lockedGroups = setOf("Adult"),
            )
        )
    }

    @Test
    fun channelWhereClauseSqlGeneration() {
        val (disabledSql, disabledArgs) = ParentalSearchPolicy.channelWhereClause(
            parentalEnabled = false,
            lockedGroups = setOf("Adult"),
        )
        assertEquals("", disabledSql)
        assertTrue(disabledArgs.isEmpty())

        val (noGroupsSql, noGroupsArgs) = ParentalSearchPolicy.channelWhereClause(
            parentalEnabled = true,
            lockedGroups = emptySet(),
        )
        assertEquals(" AND c.locked = 0", noGroupsSql)
        assertTrue(noGroupsArgs.isEmpty())

        val (lockedGroupsSql, lockedGroupsArgs) = ParentalSearchPolicy.channelWhereClause(
            parentalEnabled = true,
            lockedGroups = linkedSetOf("Adult", "XXX"),
        )
        assertEquals(" AND c.locked = 0 AND COALESCE(NULLIF(o.customGroupName, ''), c.groupName) NOT IN (?,?)", lockedGroupsSql)
        assertEquals(listOf("Adult", "XXX"), lockedGroupsArgs)
    }

    @Test
    fun vodParentalFilteringHandlesExactCsvAndAvoidsSubstringFalsePositives() {
        val locks = linkedSetOf("Adult", "Movies, 18+")
        assertTrue(ParentalSearchPolicy.isVodAllowed(parentalEnabled = false, genresCsv = "Adult", lockedGroups = locks))
        assertFalse(ParentalSearchPolicy.isVodAllowed(parentalEnabled = true, genresCsv = "Adult", lockedGroups = locks))
        assertFalse(ParentalSearchPolicy.isVodAllowed(parentalEnabled = true, genresCsv = "Action, Adult", lockedGroups = locks))
        assertFalse(ParentalSearchPolicy.isVodAllowed(parentalEnabled = true, genres = listOf("Movies", "18+"), lockedGroups = locks))
        assertTrue(ParentalSearchPolicy.isVodAllowed(parentalEnabled = true, genresCsv = "Young Adult", lockedGroups = locks))
        assertTrue(ParentalSearchPolicy.isVodAllowed(parentalEnabled = true, genresCsv = "Action, Comedy", lockedGroups = locks))
    }

    @Test
    fun vodWhereClauseSqlGeneration() {
        val (disabledSql, disabledArgs) = ParentalSearchPolicy.vodWhereClause(
            parentalEnabled = false,
            lockedGroups = setOf("Adult"),
        )
        assertEquals("", disabledSql)
        assertTrue(disabledArgs.isEmpty())

        val (sql, args) = ParentalSearchPolicy.vodWhereClause(
            parentalEnabled = true,
            lockedGroups = linkedSetOf("Adult", "XXX"),
            tableAlias = "v",
        )
        assertEquals(
            " AND TRIM(v.genresCsv) NOT IN (?,?) AND INSTR(',' || REPLACE(v.genresCsv, ', ', ',') || ',', ?) = 0 AND INSTR(',' || REPLACE(v.genresCsv, ', ', ',') || ',', ?) = 0",
            sql,
        )
        assertEquals(listOf("Adult", "XXX", ",Adult,", ",XXX,"), args)
    }
}
