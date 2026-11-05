package com.nova.iptv.ui.mobile.parental

import com.nova.iptv.core.util.ParentalSearchPolicy
import com.nova.iptv.domain.model.AppSettings
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.VodItem

/**
 * What "locked" means on the phone and TV navigation gates.
 *
 * The rule is deliberately shared across both form factors: a channel itself can be flagged, or a
 * channel / VOD category can be in [com.nova.iptv.domain.model.AppSettings.lockedGroups].
 *
 * Browsing lists keep locked items visible and ask for the PIN when one is tapped, while guide-style
 * and search lists hide them outright.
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

    /** True when this movie or series belongs to a locked provider category/genre. */
    fun isVodLocked(vod: VodItem, settings: LockSettings): Boolean =
        !ParentalSearchPolicy.isVodAllowed(
            parentalEnabled = settings.parentalEnabled,
            genres = vod.genres,
            lockedGroups = settings.lockedGroups,
        )

    /** True when parental controls are already known to be active and [vod] belongs to [lockedGroups]. */
    fun isVodLockedWhenEnabled(vod: VodItem, lockedGroups: Set<String>): Boolean =
        !ParentalSearchPolicy.isVodAllowed(
            parentalEnabled = true,
            genres = vod.genres,
            lockedGroups = lockedGroups,
        )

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
