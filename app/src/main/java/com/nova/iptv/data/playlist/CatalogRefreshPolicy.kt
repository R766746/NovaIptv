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
}
