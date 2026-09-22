package com.nova.iptv.ui.home

import com.nova.iptv.domain.model.Episode
import com.nova.iptv.domain.model.WatchHistory
import com.nova.iptv.domain.model.WatchKind
import com.nova.iptv.domain.model.fraction

/**
 * The episode that follows the last series episode a viewer finished — the phone Home "Up next" rail.
 *
 * It lives here, apart from the ViewModel, because the interesting part is the ordering rule: history
 * rows do not reliably carry `season`/`episode` (the player records the label in `subtitle` as
 * `S2:E4`) and provider re-imports can change episode ids, so "which episode comes next" has three
 * sources of truth to reconcile. All of it is pure and unit-tested.
 */
internal object UpNextPolicy {

    /** How much of an episode counts as watched before the *next* one is offered. */
    const val FINISHED_FRACTION = 0.9f

    /** `S2:E4`, `s02e04`, `S2 E4` — the label the player writes into [WatchHistory.subtitle]. */
    private val SUBTITLE_LABEL = Regex("""[Ss](\d+)\s*:?\s*[Ee](\d+)""")

    /** A finished series entry plus the series it belongs to. */
    data class Candidate(val entry: WatchHistory, val seriesId: String)

    /**
     * The most recent series entry that is worth continuing, or null.
     *
     * [seriesIdOf] resolves an episode id to its series — needed because the player stores the
     * *episode* id in `targetId` and leaves `seriesId` empty.
     */
    suspend fun candidate(
        history: List<WatchHistory>,
        seriesIdOf: suspend (episodeId: String) -> String?,
    ): Candidate? {
        val entry = history.firstOrNull { it.kind == WatchKind.SERIES } ?: return null
        if (entry.fraction < FINISHED_FRACTION) return null
        val seriesId = entry.seriesId.ifBlank { seriesIdOf(entry.targetId).orEmpty() }
        if (seriesId.isBlank()) return null
        return Candidate(entry, seriesId)
    }

    /**
     * The episode after [entry] within [episodes] (ordered by season, then episode).
     *
     * The entry's own episode is located by id first; when the id is gone (a provider re-import
     * replaced it) the `S…:E…` label decides. Nothing is invented: if neither is known, or the entry
     * is the last episode of the series, the result is null.
     */
    fun next(entry: WatchHistory, episodes: List<Episode>): Episode? {
        if (episodes.isEmpty()) return null
        val index = episodes.indexOfFirst { it.id == entry.targetId }
        if (index >= 0) return episodes.getOrNull(index + 1)
        val (season, number) = seasonEpisodeOf(entry) ?: return null
        return episodes.firstOrNull { it.season > season || (it.season == season && it.episode > number) }
    }

    /** The entry's position in its series: the explicit fields when set, else the `S…:E…` label. */
    fun seasonEpisodeOf(entry: WatchHistory): Pair<Int, Int>? {
        if (entry.season > 0 && entry.episode > 0) return entry.season to entry.episode
        val match = SUBTITLE_LABEL.find(entry.subtitle) ?: return null
        val season = match.groupValues[1].toIntOrNull() ?: return null
        val number = match.groupValues[2].toIntOrNull() ?: return null
        if (season <= 0 || number <= 0) return null
        return season to number
    }
}

/**
 * The "Up next" rail payload: what to play and how to describe it. [seriesTitle] and [posterUrl]
 * come from the catalog when it still holds the series, and fall back to the history row otherwise.
 */
data class UpNext(
    val seriesId: String,
    val seriesTitle: String,
    val posterUrl: String,
    val episode: Episode,
)
