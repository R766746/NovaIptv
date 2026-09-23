package com.nova.iptv.ui.home

import com.nova.iptv.domain.model.CatalogGroup

/**
 * Which genre the phone Home features in its rotating rail.
 *
 * The plan asks for "one or two genre rails that rotate". Rotation is by calendar day and the pick is
 * deterministic: the same genres all day, a different one tomorrow, and — because the candidates are
 * ranked by catalogue size first — always a genre the provider actually carries enough of to fill a
 * rail. No randomness, so the screen cannot reshuffle between two visits on the same day.
 */
internal object GenreRailPolicy {

    /** How many of the largest genres take part in the rotation. */
    const val WINDOW = 8

    const val DAY_MS = 86_400_000L

    fun dayIndex(nowMs: Long): Long = nowMs / DAY_MS

    /** The genre for [day], or null when the library has no usable genre at all. */
    fun pick(groups: List<CatalogGroup>, day: Long): String? {
        val candidates = groups.asSequence()
            .filter { it.name.isNotBlank() && it.count > 0 }
            .sortedWith(compareByDescending<CatalogGroup> { it.count }.thenBy { it.name })
            .map { it.name }
            .distinct()
            .take(WINDOW)
            .toList()
        if (candidates.isEmpty()) return null
        val index = ((day % candidates.size) + candidates.size) % candidates.size
        return candidates[index.toInt()]
    }
}
