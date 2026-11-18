package com.nova.iptv.ui.mobile.parental

import com.nova.iptv.domain.model.AppSettings
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.VodItem
import com.nova.iptv.domain.model.VodKind
import com.nova.iptv.domain.model.WatchHistory
import com.nova.iptv.domain.model.WatchKind
import com.nova.iptv.ui.home.HomeHeroKind
import com.nova.iptv.ui.home.HomeHeroSlide
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The phone's parental rule is the one place where a misread decides whether a child can open a channel,
 * so the three cases that matter are pinned here: a flagged channel, a locked group, and the fact that
 * the whole rule is inert while parental controls are switched off.
 */
class MobileParentalPolicyTest {

    private fun channel(group: String, locked: Boolean = false) = Channel(
        id = "ch-1",
        playlistId = "pl-1",
        name = "Channel One",
        groupName = group,
        streamUrl = "http://example.test/stream.m3u8",
        number = 1,
        locked = locked,
    )

    private class Locked(
        override val parentalEnabled: Boolean,
        override val lockedGroups: Set<String>,
    ) : LockSettings

    @Test
    fun aChannelIsLockedByItsGroupOrByItsOwnFlag() {
        val byGroup = channel("Kids", locked = false)
        val byFlag = channel("News", locked = true)
        val settings = Locked(parentalEnabled = true, lockedGroups = setOf("Kids"))

        assertTrue(MobileParentalPolicy.isLocked(byGroup, settings))
        assertTrue(MobileParentalPolicy.isLocked(byFlag, settings))
    }

    @Test
    fun nothingIsLockedWhileParentalControlsAreOff() {
        // The switch is the whole gate: with it off, a flagged channel and a locked group both play.
        val settings = Locked(parentalEnabled = false, lockedGroups = setOf("Kids"))
        assertFalse(MobileParentalPolicy.isLocked(channel("Kids", locked = true), settings))
        assertFalse(MobileParentalPolicy.isLockedProgram("Kids", settings))
    }

    @Test
    fun anUnknownGroupIsNeverLocked() {
        val settings = Locked(parentalEnabled = true, lockedGroups = setOf("Kids"))
        assertFalse(MobileParentalPolicy.isLocked(channel("Sports"), settings))
        // A blank group name must not match a blank entry a settings file may contain.
        assertFalse(MobileParentalPolicy.isLocked(channel(""), settings))
        assertFalse(MobileParentalPolicy.isLockedProgram("", settings))
        assertFalse(MobileParentalPolicy.isLockedProgram(null, settings))
    }

    @Test
    fun storedSettingsAreReadThroughTheTwoFieldsThePolicyUses() {
        // The adapter is what the phone actually passes in, so it gets a test of its own: a lock list
        // that arrives empty here would quietly disable the whole feature.
        val settings = AppSettings(
            parentalEnabled = true,
            lockedGroups = setOf("Kids"),
        ).asLockSettings()

        assertTrue(settings.parentalEnabled)
        assertTrue(MobileParentalPolicy.isLocked(channel("Kids"), settings))
    }

    @Test
    fun aGateWithoutAHostStillRunsTheAction() {
        // The gate is created before any dialog exists and is used by screens that have no PIN host of
        // their own; an action must never be dropped on the floor.
        var played = false
        var openedVod = false
        var playedEpisode = false
        val gate = MobileParentalGate.open()
        gate.play("ch-1") { played = true }
        gate.openVod("vod-1") { openedVod = true }
        gate.playEpisode("ep-1") { playedEpisode = true }
        assertTrue(played)
        assertTrue(openedVod)
        assertTrue(playedEpisode)
    }

    @Test
    fun vodItemsRespectLockedGroupsAndParentalToggle() {
        val restrictedVod = VodItem(
            id = "vod-1",
            playlistId = "pl-1",
            kind = VodKind.MOVIE,
            title = "Restricted Title",
            genres = listOf("Adult"),
        )
        val familyVod = VodItem(
            id = "vod-2",
            playlistId = "pl-1",
            kind = VodKind.MOVIE,
            title = "Family Title",
            genres = listOf("Young Adult"),
        )
        val activeLock = Locked(parentalEnabled = true, lockedGroups = setOf("Adult"))
        val disabledLock = Locked(parentalEnabled = false, lockedGroups = setOf("Adult"))

        assertTrue(MobileParentalPolicy.isVodLocked(restrictedVod, activeLock))
        assertFalse(MobileParentalPolicy.isVodLocked(familyVod, activeLock))
        assertFalse(MobileParentalPolicy.isVodLocked(restrictedVod, disabledLock))
    }

    @Test
    fun aLockedGroupMatchesRegardlessOfCaseOfTheStoredEntry() {
        // Group names come from the provider verbatim; the lock list stores exactly those names. This
        // test documents that the comparison is exact, not folded, so a mismatch is visible as a bug
        // rather than silently locking the wrong group.
        val settings = Locked(parentalEnabled = true, lockedGroups = setOf("kids"))
        assertFalse(MobileParentalPolicy.isLocked(channel("Kids"), settings))
        assertTrue(MobileParentalPolicy.isLocked(channel("kids"), settings))
    }

    @Test
    fun filterHistoryRemovesLockedVodWhenParentalControlsEnabled() {
        val lockedMovie = VodItem(
            id = "movie-locked",
            playlistId = "pl-1",
            kind = VodKind.MOVIE,
            title = "Adult Movie",
            genres = listOf("Adult"),
        )
        val familyMovie = VodItem(
            id = "movie-family",
            playlistId = "pl-1",
            kind = VodKind.MOVIE,
            title = "Family Movie",
            genres = listOf("Family"),
        )
        val lockedSeries = VodItem(
            id = "series-locked",
            playlistId = "pl-1",
            kind = VodKind.SERIES,
            title = "Mature Series",
            genres = listOf("Adult"),
        )

        val vodMap = mapOf(
            "movie-locked" to lockedMovie,
            "movie-family" to familyMovie,
            "series-locked" to lockedSeries,
        )

        val history = listOf(
            WatchHistory(
                id = "h1",
                targetId = "movie-locked",
                title = "Adult Movie",
                kind = WatchKind.MOVIE,
                positionMs = 1000L,
                durationMs = 5000L,
                watchedAt = 100L,
            ),
            WatchHistory(
                id = "h2",
                targetId = "movie-family",
                title = "Family Movie",
                kind = WatchKind.MOVIE,
                positionMs = 2000L,
                durationMs = 5000L,
                watchedAt = 200L,
            ),
            WatchHistory(
                id = "h3",
                targetId = "ep-1",
                seriesId = "series-locked",
                title = "Mature Series Ep 1",
                kind = WatchKind.SERIES,
                positionMs = 3000L,
                durationMs = 5000L,
                watchedAt = 300L,
            ),
            WatchHistory(
                id = "h4",
                targetId = "ch-1",
                channelId = "ch-1",
                title = "Live Channel",
                kind = WatchKind.LIVE,
                positionMs = 0L,
                durationMs = 0L,
                watchedAt = 400L,
            ),
        )

        val activeLock = Locked(parentalEnabled = true, lockedGroups = setOf("Adult"))
        val disabledLock = Locked(parentalEnabled = false, lockedGroups = setOf("Adult"))

        // Active parental controls: locked movie and series are filtered out completely
        val filteredActive = MobileParentalPolicy.filterHistory(history, activeLock) { item ->
            vodMap[item.targetId] ?: vodMap[item.seriesId]
        }
        assertEquals(listOf("h2", "h4"), filteredActive.map { it.id })

        // Suspend variant produces identical results
        val filteredSuspend = runBlocking {
            MobileParentalPolicy.filterHistorySuspend(history, activeLock) { item ->
                vodMap[item.targetId] ?: vodMap[item.seriesId]
            }
        }
        assertEquals(listOf("h2", "h4"), filteredSuspend.map { it.id })

        // Disabled parental controls: all items remain visible
        val filteredDisabled = MobileParentalPolicy.filterHistory(history, disabledLock) { item ->
            vodMap[item.targetId] ?: vodMap[item.seriesId]
        }
        assertEquals(listOf("h1", "h2", "h3", "h4"), filteredDisabled.map { it.id })
    }

    @Test
    fun filterHeroSlidesHidesLockedVodAndChannelsWhenParentalControlsEnabled() {
        val lockedVod = VodItem(
            id = "vod-locked",
            playlistId = "pl-1",
            kind = VodKind.MOVIE,
            title = "Adult Film",
            genres = listOf("Adult"),
        )
        val openVod = VodItem(
            id = "vod-open",
            playlistId = "pl-1",
            kind = VodKind.MOVIE,
            title = "Open Film",
            genres = listOf("Comedy"),
        )
        val lockedCh = channel("Adult", locked = false)
        val openCh = channel("General", locked = false)

        val slides = listOf(
            HomeHeroSlide(id = "s1", kind = HomeHeroKind.FEATURED, title = "Adult Film", subtitle = "", imageUrl = "", vod = lockedVod),
            HomeHeroSlide(id = "s2", kind = HomeHeroKind.FEATURED, title = "Open Film", subtitle = "", imageUrl = "", vod = openVod),
            HomeHeroSlide(id = "s3", kind = HomeHeroKind.LIVE, title = "Locked Live", subtitle = "", imageUrl = "", channel = lockedCh),
            HomeHeroSlide(id = "s4", kind = HomeHeroKind.LIVE, title = "Open Live", subtitle = "", imageUrl = "", channel = openCh),
        )

        val activeLock = Locked(parentalEnabled = true, lockedGroups = setOf("Adult"))
        val disabledLock = Locked(parentalEnabled = false, lockedGroups = setOf("Adult"))

        // When locked, only non-locked slides remain
        val filteredActive = MobileParentalPolicy.filterHeroSlides(slides, activeLock)
        assertEquals(listOf("s2", "s4"), filteredActive.map { it.id })

        // When disabled, all slides remain
        val filteredDisabled = MobileParentalPolicy.filterHeroSlides(slides, disabledLock)
        assertEquals(listOf("s1", "s2", "s3", "s4"), filteredDisabled.map { it.id })
    }

    @Test
    fun playbackBoundaryGuardBlocksLockedVodAndSeriesUnlessUnlockedOrDisabled() {
        val lockedMovie = VodItem(
            id = "movie-1",
            playlistId = "pl-1",
            kind = VodKind.MOVIE,
            title = "Locked Movie",
            genres = listOf("Adult"),
        )
        val familyMovie = VodItem(
            id = "movie-2",
            playlistId = "pl-1",
            kind = VodKind.MOVIE,
            title = "Family Movie",
            genres = listOf("Family"),
        )
        val lockedSeries = VodItem(
            id = "series-1",
            playlistId = "pl-1",
            kind = VodKind.SERIES,
            title = "Locked Series",
            genres = listOf("Adult"),
        )

        val activeLock = Locked(parentalEnabled = true, lockedGroups = setOf("Adult"))
        val disabledLock = Locked(parentalEnabled = false, lockedGroups = setOf("Adult"))

        val emptyUnlocked = emptySet<String>()

        // 1. Direct MOVIE: locked when parental controls active
        assertTrue(MobileParentalPolicy.shouldGatePlayback(lockedMovie, "movie-1", emptyUnlocked, activeLock))
        // Unlocked movie ID bypasses the gate
        assertFalse(MobileParentalPolicy.shouldGatePlayback(lockedMovie, "movie-1", setOf("movie-1"), activeLock))
        // Family movie is not gated
        assertFalse(MobileParentalPolicy.shouldGatePlayback(familyMovie, "movie-2", emptyUnlocked, activeLock))
        // Disabled parental controls never gate
        assertFalse(MobileParentalPolicy.shouldGatePlayback(lockedMovie, "movie-1", emptyUnlocked, disabledLock))

        // 2. SERIES episode: gated when series is locked
        assertTrue(MobileParentalPolicy.shouldGatePlayback(lockedSeries, "ep-101", emptyUnlocked, activeLock))
        // Unlocking episode ID unblocks playback
        assertFalse(MobileParentalPolicy.shouldGatePlayback(lockedSeries, "ep-101", setOf("ep-101"), activeLock))
        // Unlocking series ID unblocks playback
        assertFalse(MobileParentalPolicy.shouldGatePlayback(lockedSeries, "ep-101", setOf("series-1"), activeLock))
        // Disabled parental controls never gate series
        assertFalse(MobileParentalPolicy.shouldGatePlayback(lockedSeries, "ep-101", emptyUnlocked, disabledLock))
    }
}
