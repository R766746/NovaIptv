package com.nova.iptv.ui.player

/**
 * How a SERIES play target finds what to play. The target id is either an episode id (from an
 * episode list or Continue Watching) or the series' own id (from a series card, hero slide or
 * detail page's Play button).
 *
 * Two steps, so the parental gate can run between them on the series row:
 * 1. [lookup] finds the series and, for an episode id, the episode.
 * 2. [episodeToPlay] returns that episode, or the series' first episode when the target was the
 *    series itself. Without step 2 a series-id target had nothing to play and no next-episode queue.
 */
internal object SeriesTargetResolver {

    data class Lookup<V, E>(
        /** Set when the target id is a series row. */
        val directSeries: V?,
        /** Set when the target id is an episode (or resolves to one); null for a series-id target. */
        val episode: E?,
    )

    suspend fun <V, E> lookup(
        targetId: String,
        getVod: suspend (String) -> V?,
        getEpisode: suspend (String) -> E?,
        firstEpisodeOf: suspend (String) -> E?,
    ): Lookup<V, E> {
        val directSeries = getVod(targetId)
        if (directSeries != null) return Lookup(directSeries, null)
        val episode = getEpisode(targetId) ?: firstEpisodeOf(targetId)
        return Lookup(null, episode)
    }

    suspend fun <V, E> episodeToPlay(
        lookup: Lookup<V, E>,
        targetId: String,
        firstEpisodeOf: suspend (String) -> E?,
    ): E? = lookup.episode ?: if (lookup.directSeries != null) firstEpisodeOf(targetId) else null
}
