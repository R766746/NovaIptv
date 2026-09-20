package com.nova.iptv.domain.contract

import com.nova.iptv.domain.model.SearchHit
import kotlinx.coroutines.flow.Flow

/**
 * Pure domain contract for searching across playlists, live channels, VOD, and series.
 */
interface CatalogSearch {
    fun searchAll(playlistId: String, query: String): Flow<List<SearchHit>>
    fun searchCategory(playlistId: String, query: String, category: String): Flow<List<SearchHit>>
}
