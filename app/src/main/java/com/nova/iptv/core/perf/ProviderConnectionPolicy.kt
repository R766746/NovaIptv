package com.nova.iptv.core.perf

/** Pure multi-view decisions for an optional user-enforced provider limit. */
object ProviderConnectionPolicy {
    fun layoutFor(requested: Int, enforcedLimit: Int?): Int {
        val normalized = if (requested == 4) 4 else 2
        return if (normalized == 4 && (enforcedLimit ?: 4) < 4) 2 else normalized
    }

    fun activeTilesFor(layout: Int, enforcedLimit: Int?): Int {
        val normalized = if (layout == 4) 4 else 2
        return (enforcedLimit ?: normalized).coerceIn(1, normalized)
    }
}
