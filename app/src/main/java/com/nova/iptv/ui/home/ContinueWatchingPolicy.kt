package com.nova.iptv.ui.home

import com.nova.iptv.domain.model.WatchHistory
import com.nova.iptv.domain.model.WatchKind
import com.nova.iptv.domain.model.isContinueCandidate

/**
 * Which rows Continue Watching shows, in what order, and how much is left of each one.
 *
 * Series rows need the extra work. [com.nova.iptv.ui.player.PlayerViewModel] records a **series**
 * title and poster together with an **episode** id (`targetId`) and the label `S2:E4` in `subtitle`,
 * so a series watched across an evening leaves one row per episode behind. The rail therefore keeps
 * the newest row per series and describes the episode it points at — "S2E5 · 12 min left" — instead
 * of showing the same series three times with three different progress bars.
 *
 * Everything here is pure so the rules are pinned by JVM tests rather than by watching the screen.
 */
internal object ContinueWatchingPolicy {

    /** One card per title, newest first. */
    fun rail(history: List<WatchHistory>): List<WatchHistory> {
        val newest = LinkedHashMap<String, WatchHistory>()
        history.asSequence()
            .filter { it.isContinueCandidate() }
            .sortedByDescending { it.watchedAt }
            .forEach { entry -> newest.putIfAbsent(keyOf(entry), entry) }
        return newest.values.toList()
    }

    /**
     * Two rows of the same series are the same card. The row usually has no `seriesId` (the player
     * does not fill it), so the title is the fallback key: case and stray whitespace are ignored,
     * because the same series can arrive from different catalog imports.
     */
    fun keyOf(entry: WatchHistory): String = when (entry.kind) {
        WatchKind.SERIES -> "SERIES:" + entry.seriesId.ifBlank { entry.title.trim().lowercase() }
        else -> entry.kind.name + ":" + entry.targetId
    }

    /** `S2E5` when the row names an episode, `null` for a film. */
    fun episodeLabel(entry: WatchHistory): String? {
        if (entry.kind != WatchKind.SERIES) return null
        val (season, episode) = UpNextPolicy.seasonEpisodeOf(entry) ?: return null
        return "S${season}E$episode"
    }

    /**
     * Time still to watch, or `null` when the provider never reported a duration — a card with no
     * duration shows its episode label alone rather than a made-up number.
     */
    fun remainingMs(entry: WatchHistory): Long? =
        (entry.durationMs - entry.positionMs).takeIf { entry.durationMs > 0L && it > 0L }

    /**
     * Floors the minutes: "12 min left" means at least twelve, the last minute reads as
     * "<1 min left" instead of "1 min left" that then sits on screen, and a length of 59 min 30 s
     * never turns into the awkward "60 min left".
     */
    fun remaining(ms: Long): Remaining? {
        if (ms <= 0L) return null
        if (ms < 60_000L) return Remaining.LessThanMinute
        val minutes = (ms / 60_000L).toInt()
        return if (minutes < 60) Remaining.Minutes(minutes) else Remaining.Hours(minutes / 60, minutes % 60)
    }

    /** The second line of a Continue Watching card, in pieces the UI turns into localised text. */
    sealed interface Remaining {
        data object LessThanMinute : Remaining
        data class Minutes(val minutes: Int) : Remaining
        data class Hours(val hours: Int, val minutes: Int) : Remaining
    }
}
