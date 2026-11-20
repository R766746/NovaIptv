package com.nova.iptv.domain.smart

import com.nova.iptv.domain.model.VodItem

/**
 * The "New from Provider" row: movies and series the provider added most recently, newest first.
 *
 * `addedMs` is the provider's own "added" time (Xtream), or, when a playlist has none (most M3U),
 * the moment Vesper first saw the title during a sync. A first import stamps the whole catalogue
 * with the same moment, which says nothing about what is new, so that stamp is ignored
 * ([bulkStamp]).
 *
 * Rules:
 * - Parental first: titles [ParentalGate] blocks never appear.
 * - Titles without a time, with a time in the future, or older than [maxAgeMs] are left out.
 * - Titles the viewer already watched are left out ([Input.watchedIds]).
 * - The same title from two playlists appears once (the newer copy).
 */
object NewFromProvider {

    /** Anything added more than this long ago is not "new". */
    const val DEFAULT_MAX_AGE_MS = 90L * 24 * 60 * 60 * 1000

    private const val FUTURE_SLACK_MS = 24L * 60 * 60 * 1000

    data class Source(
        /** The newest titles of one playlist (any order). */
        val items: List<VodItem>,
        /** The stamp shared by the playlist's first import, if any; see [bulkStamp]. */
        val bulkStampMs: Long? = null,
    )

    data class Input(
        val nowMs: Long,
        val sources: List<Source>,
        val parental: ParentalGate,
        val watchedIds: Set<String> = emptySet(),
        val limit: Int = 20,
        val maxAgeMs: Long = DEFAULT_MAX_AGE_MS,
    )

    fun rank(input: Input): List<VodItem> {
        if (input.limit <= 0) return emptyList()
        val oldest = input.nowMs - input.maxAgeMs
        val newestAllowed = input.nowMs + FUTURE_SLACK_MS
        val candidates = input.sources.flatMap { source ->
            source.items.filter { item ->
                item.addedMs > 0 &&
                    item.addedMs != source.bulkStampMs &&
                    item.addedMs in oldest..newestAllowed
            }
        }
        val titles = HashSet<String>()
        val out = ArrayList<VodItem>()
        for (item in candidates.sortedWith(compareByDescending<VodItem> { it.addedMs }.thenBy { it.title })) {
            if (out.size >= input.limit) break
            if (item.id in input.watchedIds) continue
            if (input.parental.isVodBlocked(item)) continue
            val key = item.kind.name + ":" + TextSimilarity.normalize(item.title)
            if (!titles.add(key)) continue
            out += item
        }
        return out
    }

    /**
     * The stamp a first import gave a large part of a playlist at once: [stampMs] when [count] of the
     * playlist's [total] titles share it and that is at least 30 % of them (and more than one),
     * otherwise null. Providers do add batches, but never a third of their catalogue in the same
     * millisecond.
     */
    fun bulkStamp(stampMs: Long, count: Int, total: Int): Long? =
        stampMs.takeIf { it > 0 && count >= 2 && total > 0 && count * 10L >= total * 3L }
}
