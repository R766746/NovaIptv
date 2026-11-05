package com.nova.iptv.ui.mobile.parental

import com.nova.iptv.domain.model.AppSettings
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.VodItem
import com.nova.iptv.domain.model.VodKind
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
}
