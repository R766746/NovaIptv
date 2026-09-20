package com.nova.iptv.domain.contract

import com.nova.iptv.domain.model.SearchHit
import kotlinx.coroutines.flow.Flow

/**
 * Pure domain contract for searching across playlists, live channels, VOD, and series.
 *
 * Implementations must keep search O(matches), never O(catalog):
 *
 * - every category is served by index-driven FTS lanes with an explicit `LIMIT`;
 * - one statement covers the whole browsing scope instead of one statement per playlist;
 * - programme/EPG rows are never joined into a catalog query (see the guide's own search);
 * - results are emitted progressively so the first category can paint before the last one
 *   finishes.
 */
interface CatalogSearch {
    /**
     * Search every category. Implementations may emit more than once per query: each emission
     * is the accumulated result of the categories resolved so far, so a UI can render Live TV
     * while Movies and Series are still running.
     */
    fun searchAll(
        playlistId: String,
        query: String,
        perCategoryLimit: Int = DEFAULT_SEARCH_LIMIT,
    ): Flow<List<SearchHit>>

    /**
     * Search a single category ("channel", "movie", "series") with a hard result cap.
     * When the UI can scroll past [limit], page instead of raising it: see
     * `PlaylistRepository.searchCategoryPaged`, which streams the same FTS lane through Paging 3.
     */
    fun searchCategory(
        playlistId: String,
        query: String,
        category: String,
        limit: Int = DEFAULT_SEARCH_LIMIT,
    ): Flow<List<SearchHit>>

    companion object {
        const val DEFAULT_SEARCH_LIMIT = 30
    }
}
