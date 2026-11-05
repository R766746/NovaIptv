package com.nova.iptv.core.util

/**
 * Pure policy for parental control filtering in search suggestions and catalog searches.
 *
 * When parental control is enabled:
 * 1. Directly locked channels (c.locked = 1) are excluded.
 * 2. Channels whose effective group (customGroupName override, or groupName if unoverridden)
 *    is in [lockedGroups] are excluded.
 * 3. Movies and series whose provider category/genre (`genresCsv`) matches [lockedGroups]
 *    are excluded.
 *
 * When parental control is disabled, all channels and VOD items are allowed.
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
        if (effectiveGroup.isNotBlank() && effectiveGroup in lockedGroups) return false
        return true
    }

    fun isVodAllowed(
        parentalEnabled: Boolean,
        genresCsv: String,
        lockedGroups: Set<String>,
    ): Boolean {
        if (!parentalEnabled || lockedGroups.isEmpty()) return true
        val trimmed = genresCsv.trim()
        if (trimmed.isBlank()) return true
        if (trimmed in lockedGroups) return false
        val normalizedLocks = lockedGroups
            .map(String::trim)
            .filter(String::isNotBlank)
            .mapTo(HashSet()) { it.replace(", ", ",") }
        if (trimmed.replace(", ", ",") in normalizedLocks) return false
        return trimmed.split(',').none { token ->
            val clean = token.trim()
            clean.isNotBlank() && clean in lockedGroups
        }
    }

    fun isVodAllowed(
        parentalEnabled: Boolean,
        genres: List<String>,
        lockedGroups: Set<String>,
    ): Boolean {
        if (!parentalEnabled || lockedGroups.isEmpty() || genres.isEmpty()) return true
        return isVodAllowed(parentalEnabled, genres.joinToString(","), lockedGroups)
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
        val cleanLocks = lockedGroups.filter(String::isNotBlank)
        if (cleanLocks.isNotEmpty()) {
            val placeholders = cleanLocks.joinToString(",") { "?" }
            clauses.add("COALESCE(NULLIF(o.customGroupName, ''), c.groupName) NOT IN ($placeholders)")
            args.addAll(cleanLocks)
        }
        return clauses.joinToString(" AND ", prefix = " AND ") to args
    }

    /**
     * Builds the SQL WHERE fragment and bind arguments for VOD (`vod`) filtering in search queries.
     * Matches both exact trimmed `genresCsv` (including provider category names containing commas)
     * and comma-delimited category tokens without false-matching substrings (e.g. "Young Adult" vs "Adult").
     */
    fun vodWhereClause(
        parentalEnabled: Boolean,
        lockedGroups: Set<String>,
        tableAlias: String = "v",
    ): Pair<String, List<Any>> {
        val activeLocks = lockedGroups.map(String::trim).filter(String::isNotBlank)
        if (!parentalEnabled || activeLocks.isEmpty()) return "" to emptyList()
        val col = if (tableAlias.isBlank()) "genresCsv" else "$tableAlias.genresCsv"
        val placeholders = activeLocks.joinToString(",") { "?" }
        val clauses = mutableListOf("TRIM($col) NOT IN ($placeholders)")
        val args = mutableListOf<Any>().apply { addAll(activeLocks) }
        activeLocks.forEach { group ->
            val compact = group.replace(", ", ",")
            clauses += "INSTR(',' || REPLACE($col, ', ', ',') || ',', ?) = 0"
            args += ",$compact,"
        }
        return clauses.joinToString(" AND ", prefix = " AND ") to args
    }
}
