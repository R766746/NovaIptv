package com.nova.iptv.ui.mobile.parental

import com.nova.iptv.domain.model.AppSettings
import com.nova.iptv.domain.model.Channel

/**
 * What "locked" means on the phone.
 *
 * The rule is deliberately the same one the TV applies (`GuideViewModel`), so a group locked on either
 * device means the same thing on both: the channel itself can be flagged, or its whole group can be in
 * [com.nova.iptv.domain.model.AppSettings.lockedGroups].
 *
 * The two screens then use it differently, again matching the TV: a *browsing list* keeps locked
 * channels visible and asks for the PIN when one is tapped (TV Home does this), while a *guide-style
 * list* hides them outright (TV Guide does this). Keeping the decision in one pure function is what
 * lets the phone be consistent with the TV without touching a single TV file.
 */
object MobileParentalPolicy {

    /** True when this channel needs the PIN before it can be watched. */
    fun isLocked(channel: Channel, settings: LockSettings): Boolean =
        settings.parentalEnabled && isLockedWhenEnabled(channel, settings.lockedGroups)

    /**
     * The same question with parental controls already known to be on — for gates that have decided to
     * enforce regardless of the enabled flag (a PIN prompt already in flight, for example).
     */
    fun isLockedWhenEnabled(channel: Channel, lockedGroups: Set<String>): Boolean =
        channel.locked || channel.groupName.isNotBlank() && channel.groupName in lockedGroups

    /** True when this program belongs to a locked channel. Programs carry their channel's group. */
    fun isLockedProgram(channelGroup: String?, settings: LockSettings): Boolean =
        settings.parentalEnabled && !channelGroup.isNullOrBlank() && channelGroup in settings.lockedGroups
}

/**
 * The two settings fields the policy needs. Taking a small interface rather than the whole
 * `AppSettings` keeps this unit-testable without constructing a hundred-field data class.
 */
interface LockSettings {
    val parentalEnabled: Boolean
    val lockedGroups: Set<String>
}

/** The stored settings, seen through the two fields the policy cares about. */
fun AppSettings.asLockSettings(): LockSettings = object : LockSettings {
    override val parentalEnabled: Boolean = this@asLockSettings.parentalEnabled
    override val lockedGroups: Set<String> = this@asLockSettings.lockedGroups
}
