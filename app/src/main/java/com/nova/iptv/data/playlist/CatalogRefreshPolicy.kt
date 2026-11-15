package com.nova.iptv.data.playlist

/** Pure reconciliation rules shared by provider catalog refreshes. */
internal object CatalogRefreshPolicy {
    /** Movies and Series are replaced together, so both endpoint calls must succeed. */
    fun shouldReplaceVod(moviesSucceeded: Boolean, seriesSucceeded: Boolean): Boolean =
        moviesSucceeded && seriesSucceeded

    /**
     * A successful catalog response is authoritative, including an empty response.
     * A failed response is not authoritative and must retain the last-known-good rows.
     */
    fun removedSeriesIds(
        previousSeriesIds: Collection<String>,
        incomingSeriesIds: Collection<String>,
        responseSucceeded: Boolean,
    ): List<String> {
        if (!responseSucceeded) return emptyList()
        val incoming = incomingSeriesIds.toHashSet()
        return previousSeriesIds.distinct().filterNot(incoming::contains)
    }

    /**
     * Whether one kind's refreshed rows can be written in place: stored rows keep their pks and
     * new rows get fresh, higher pks in incoming order.
     *
     * Movie and series screens are grouped by category; inside a category the provider sort is pk
     * order, and categories are ordered by their lowest pk. Writing in place is allowed when that
     * gives (nearly) the order a full rewrite would:
     * - categories' lowest pks rise in order of first appearance, and
     * - within categories, at most [MISPLACED_ROWS_PERCENT]% of the rows (at least one) are out of
     *   incoming order; those keep their previous position.
     *
     * The tolerance exists because providers return rows with equal sort keys in a different order
     * on each request (measured: one movie out of 66,381 moved on every back-to-back refresh), and
     * an exact rule would then rewrite the whole catalog every time. The ungrouped provider-sorted
     * list can also differ: a new row sits at the end, not inside its category's block.
     *
     * [incoming] is (id, category) in provider order; [previousPks] holds this kind's stored rows.
     */
    fun canUpdateInPlace(previousPks: Map<String, Long>, incoming: List<Pair<String, String>>): Boolean {
        var nextNewPk = (previousPks.values.maxOrNull() ?: 0L) + 1
        val pksByCategory = LinkedHashMap<String, MutableList<Long>>()
        for ((id, category) in incoming) {
            pksByCategory.getOrPut(category) { ArrayList() } += previousPks[id] ?: nextNewPk++
        }
        val lowest = pksByCategory.values.map { it.min() }
        if (lowest.zipWithNext().any { (a, b) -> a >= b }) return false
        val misplaced = pksByCategory.values.sumOf { it.size - longestRisingRun(it) }
        return misplaced <= maxOf(1, incoming.size * MISPLACED_ROWS_PERCENT / 100)
    }

    const val MISPLACED_ROWS_PERCENT = 1

    /** Length of the longest strictly rising subsequence (patience sorting, n log n). */
    private fun longestRisingRun(values: List<Long>): Int {
        val tails = ArrayList<Long>()
        for (v in values) {
            var lo = 0
            var hi = tails.size
            while (lo < hi) {
                val mid = (lo + hi) ushr 1
                if (tails[mid] < v) lo = mid + 1 else hi = mid
            }
            if (lo == tails.size) tails += v else tails[lo] = v
        }
        return tails.size
    }
}
