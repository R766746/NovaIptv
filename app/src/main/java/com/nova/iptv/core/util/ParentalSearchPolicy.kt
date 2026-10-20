package com.nova.iptv.core.util

/**
 * Pure policy for parental control filtering in search suggestions and catalog searches.
 *
 * When parental control is enabled:
 * 1. Directly locked channels (c.locked = 1) are excluded.
 * 2. Channels whose effective group (customGroupName override, or groupName if unoverridden)
 *    is in [lockedGroups] are excluded.
 *
 * When parental control is disabled, all channels are allowed.
 */
object ParentalSearchPolicy {

    fun isChannelAllowed(
        parentalEnabled: Boolean,
        channelLocked: Boolean,
        effectiveGroup: String,
        lockedGroups: Set<String>,
    ): Boolean {
        if (!parentalEnabled) return true
        if (channelLocked) return false
        if (effectiveGroup in lockedGroups) return false
        return true
    }

    fun effectiveGroup(customGroupName: String?, originalGroupName: String): String {
        return if (!customGroupName.isNullOrBlank()) customGroupName else originalGroupName
    }

    /**
     * Builds the SQL WHERE fragment and bind arguments for channel filtering in search queries.
     * Expects channels table aliased as `c` and channel_overrides table aliased as `o`.
     */
    fun channelWhereClause(
        parentalEnabled: Boolean,
        lockedGroups: Set<String>,
    ): Pair<String, List<Any>> {
        if (!parentalEnabled) return "" to emptyList()
        val clauses = mutableListOf("c.locked = 0")
        val args = mutableListOf<Any>()
        if (lockedGroups.isNotEmpty()) {
            val placeholders = lockedGroups.joinToString(",") { "?" }
            clauses.add("COALESCE(NULLIF(o.customGroupName, ''), c.groupName) NOT IN ($placeholders)")
            args.addAll(lockedGroups)
        }
        return clauses.joinToString(" AND ", prefix = " AND ") to args
    }
}
