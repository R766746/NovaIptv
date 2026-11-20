package com.nova.iptv.domain.smart

import com.nova.iptv.domain.model.Episode
import com.nova.iptv.domain.model.VodItem
import com.nova.iptv.domain.model.WatchHistory
import com.nova.iptv.domain.model.WatchKind

/** Why an episode is on the "New Episodes" row. */
enum class EpisodeBadge { NEW, NEXT }

/** One card of the "New Episodes" row: the episode to watch next in a series the viewer follows. */
data class NewEpisodePick(
    val series: VodItem,
    val episode: Episode,
    val badge: EpisodeBadge,
    /** When the viewer last watched any episode of this series. */
    val lastWatchedMs: Long,
) {
    /** "S02E05". */
    val code: String get() = episodeCode(episode.season, episode.episode)
}

fun episodeCode(season: Int, episode: Int): String =
    "S" + season.toString().padStart(2, '0') + "E" + episode.toString().padStart(2, '0')

/**
 * Finds the next unwatched episode of every series the viewer has been watching, from data already
 * on the device: the watch history and the episode lists stored in the catalogue. No network.
 *
 * Rules:
 * - Parental first: a series [ParentalGate] blocks is never returned.
 * - The viewer's furthest point in a series is the highest season/episode they watched. If they are
 *   still in the middle of it, the series is left to Continue Watching.
 * - The pick is the first episode after that point that they have not finished.
 * - It is [EpisodeBadge.NEW] when it became available after they last watched the series: it aired
 *   later, or the provider changed the series later ([SeriesProgress.providerUpdatedMs]).
 *   Otherwise it is [EpisodeBadge.NEXT].
 * - New ones first, then the series watched most recently. One card per series.
 */
object NewEpisodeDetector {

    /** How much of an episode counts as watched. */
    const val FINISHED_FRACTION = 0.9

    /** `S2:E4`, `s02e04`, `S2 E4`: the label the player writes into [WatchHistory.subtitle]. */
    private val SUBTITLE_LABEL = Regex("""[Ss](\d+)\s*:?\s*[Ee](\d+)""")

    data class SeriesProgress(
        val series: VodItem,
        /** The series' episodes as stored locally, any order. */
        val episodes: List<Episode>,
        /** This viewer's history rows for episodes of this series. */
        val history: List<WatchHistory>,
        /** When the provider last changed the series (Xtream `last_modified`), 0 when unknown. */
        val providerUpdatedMs: Long = 0L,
    )

    fun detect(series: List<SeriesProgress>, parental: ParentalGate, limit: Int = 12): List<NewEpisodePick> {
        if (limit <= 0) return emptyList()
        val picks = ArrayList<NewEpisodePick>()
        val seen = HashSet<String>()
        for (progress in series) {
            if (!seen.add(progress.series.id)) continue
            if (parental.isVodBlocked(progress.series)) continue
            pick(progress)?.let(picks::add)
        }
        return picks
            .sortedWith(compareBy<NewEpisodePick> { it.badge != EpisodeBadge.NEW }.thenByDescending { it.lastWatchedMs })
            .take(limit)
    }

    private class Watched(val season: Int, val episode: Int, val finished: Boolean, val atMs: Long)

    private fun pick(progress: SeriesProgress): NewEpisodePick? {
        val episodes = progress.episodes
            .filter { it.season >= 0 && it.episode > 0 }
            .distinctBy { it.season to it.episode }
            .sortedWith(compareBy<Episode> { it.season }.thenBy { it.episode })
        if (episodes.isEmpty()) return null
        val byId = episodes.associateBy { it.id }
        val watched = progress.history
            .filter { it.kind == WatchKind.SERIES }
            .mapNotNull { entry ->
                val position = byId[entry.targetId]?.let { it.season to it.episode } ?: seasonEpisodeOf(entry)
                position?.let { (season, number) ->
                    val finished = entry.durationMs > 0 && entry.positionMs.toDouble() / entry.durationMs >= FINISHED_FRACTION
                    Watched(season, number, finished, entry.watchedAt)
                }
            }
        if (watched.isEmpty()) return null
        val furthest = watched.maxWith(compareBy<Watched> { it.season }.thenBy { it.episode }.thenBy { it.finished })
        // Still inside that episode: Continue Watching already offers it.
        if (!furthest.finished) return null
        val finished = watched.filter { it.finished }.map { it.season to it.episode }.toSet()
        val next = episodes.firstOrNull { ep ->
            (ep.season > furthest.season || (ep.season == furthest.season && ep.episode > furthest.episode)) &&
                (ep.season to ep.episode) !in finished
        } ?: return null
        val lastWatched = watched.maxOf { it.atMs }
        val isNew = next.airMs > lastWatched || progress.providerUpdatedMs > lastWatched
        return NewEpisodePick(progress.series, next, if (isNew) EpisodeBadge.NEW else EpisodeBadge.NEXT, lastWatched)
    }

    /** The entry's season and episode: the explicit fields when set, else the `S…:E…` label. */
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
 * Which recently watched Xtream series to re-download episode lists for during a playlist refresh.
 *
 * The bulk series list a refresh already downloads carries each series' `last_modified`. Only the
 * viewer's [MAX_TRACKED] most recently watched series are considered, and only those whose stamp
 * moved since the last refresh are fetched again, so a refresh costs at most that many extra small
 * requests and usually none. A series seen for the first time is only remembered (no fetch): there
 * is nothing to compare it with yet.
 */
object NewEpisodeRefreshPlan {

    const val MAX_TRACKED = 10

    data class Plan(
        /** Series ids to fetch episodes for, most recently watched first. */
        val fetch: List<String>,
        /** The stamps to remember after the fetches succeed (only tracked series are kept). */
        val remember: Map<String, Long>,
    )

    /**
     * @param recentlyWatched series ids, most recently watched first.
     * @param known stamps remembered after the previous refresh.
     * @param current stamps from the bulk list just downloaded; a series missing here is skipped.
     */
    fun plan(recentlyWatched: List<String>, known: Map<String, Long>, current: Map<String, Long>, max: Int = MAX_TRACKED): Plan {
        val tracked = recentlyWatched.asSequence().filter(String::isNotBlank).distinct().take(max).toList()
        val fetch = ArrayList<String>()
        val remember = LinkedHashMap<String, Long>()
        for (id in tracked) {
            val stamp = current[id]?.takeIf { it > 0 } ?: continue
            val before = known[id]
            if (before != null && stamp > before) fetch += id
            remember[id] = stamp
        }
        return Plan(fetch, remember)
    }
}
