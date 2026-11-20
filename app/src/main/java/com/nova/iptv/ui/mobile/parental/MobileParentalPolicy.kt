package com.nova.iptv.ui.mobile.parental

import com.nova.iptv.core.util.ParentalSearchPolicy
import com.nova.iptv.domain.model.AppSettings
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.VodItem
import com.nova.iptv.domain.model.WatchHistory
import com.nova.iptv.domain.model.WatchKind
import com.nova.iptv.ui.home.HomeHeroSlide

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

    /**
     * Determines whether playback of a VOD movie or episode must be blocked at the playback boundary.
     * Returns true if parental controls are active, the item is locked, and it has not been unlocked
     * for the current session.
     */
    fun shouldGatePlayback(
        vod: VodItem?,
        targetId: String,
        unlockedSessionItems: Set<String>,
        settings: LockSettings,
    ): Boolean {
        if (!settings.parentalEnabled) return false
        if (targetId in unlockedSessionItems) return false
        if (vod == null) return false
        if (vod.id in unlockedSessionItems) return false
        return isVodLocked(vod, settings)
    }

    /**
     * Filters [history] for Mobile Home Continue Watching.
     * When parental controls are enabled, hides any VOD item (Movie or Series)
     * whose resolved [VodItem] is locked under [isVodLocked].
     * When parental controls are disabled, all items remain visible.
     */
    fun filterHistory(
        history: List<WatchHistory>,
        settings: LockSettings,
        resolveVod: (WatchHistory) -> VodItem? = { null },
    ): List<WatchHistory> {
        if (!settings.parentalEnabled) return history
        return history.filterNot { item ->
            if (item.kind == WatchKind.MOVIE || item.kind == WatchKind.SERIES) {
                val vod = resolveVod(item)
                vod != null && isVodLocked(vod, settings)
            } else {
                false
            }
        }
    }

    /**
     * Suspending variant of [filterHistory] for callers resolving VOD items via coroutines.
     */
    suspend fun filterHistorySuspend(
        history: List<WatchHistory>,
        settings: LockSettings,
        resolveVod: suspend (WatchHistory) -> VodItem?,
    ): List<WatchHistory> {
        if (!settings.parentalEnabled) return history
        val visible = ArrayList<WatchHistory>(history.size)
        for (item in history) {
            if (item.kind == WatchKind.MOVIE || item.kind == WatchKind.SERIES) {
                val vod = resolveVod(item)
                if (vod == null || !isVodLocked(vod, settings)) {
                    visible.add(item)
                }
            } else {
                visible.add(item)
            }
        }
        return visible
    }

    /**
     * Filters [slides] for Mobile Home Hero rails.
     * When parental controls are enabled, hides any hero slide whose VOD item
     * or channel is locked under parental policy.
     * When parental controls are disabled, all slides remain visible.
     */
    fun filterHeroSlides(
        slides: List<HomeHeroSlide>,
        settings: LockSettings,
        resolveVod: (WatchHistory) -> VodItem? = { null },
    ): List<HomeHeroSlide> {
        if (!settings.parentalEnabled) return slides
        return slides.filterNot { slide ->
            val vod = slide.vod ?: slide.history?.let(resolveVod)
            if (vod != null && isVodLocked(vod, settings)) return@filterNot true
            val channel = slide.channel
            if (channel != null && isLocked(channel, settings)) return@filterNot true
            false
        }
    }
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
/**
 * The parental decision the on-device Home features ([com.nova.iptv.domain.smart.TonightCurator],
 * New Episodes, New from Provider) apply before ranking: the same rules as [MobileParentalPolicy].
 */
fun LockSettings.asParentalGate(): com.nova.iptv.domain.smart.ParentalGate {
    val lock = this
    return object : com.nova.iptv.domain.smart.ParentalGate {
        override fun isChannelBlocked(channel: Channel) = MobileParentalPolicy.isLocked(channel, lock)
        override fun isVodBlocked(vod: VodItem) = MobileParentalPolicy.isVodLocked(vod, lock)
    }
}

fun AppSettings.asLockSettings(): LockSettings = object : LockSettings {
    override val parentalEnabled: Boolean = this@asLockSettings.parentalEnabled
    override val lockedGroups: Set<String> = this@asLockSettings.lockedGroups
}
