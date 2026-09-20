package com.nova.iptv.ui.mobile.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.nova.iptv.core.util.ActivePlaylistPolicy
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.data.playlist.PlaylistRepository
import com.nova.iptv.domain.model.SearchHit
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject

/**
 * "See all" feed for one search category.
 *
 * Unlike the previous version this does not load 500 rows in one statement and render them in a
 * plain grid: the FTS lane is streamed through Paging 3, so opening "See all" costs one 30-row
 * page no matter how popular the query is. The query travels in the route arguments, so the
 * screen never re-runs a debounced search on every recomposition.
 */
@HiltViewModel
class MobileSearchCategoryViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    playlists: PlaylistRepository,
    settings: SettingsRepository,
) : ViewModel() {
    val kind: String = checkNotNull(savedStateHandle["kind"])
    val query: String = checkNotNull(savedStateHandle.get<String>("query")).trim()

    val results: Flow<PagingData<SearchHit>> = combine(
        settings.settings,
        playlists.browsingScopes(),
    ) { current, available ->
        ActivePlaylistPolicy.resolve(current.lastPlaylistId, available.map { it.id })
    }
        .distinctUntilChanged()
        .flatMapLatest { scopeId ->
            if (scopeId.isBlank() || query.length < MIN_SEARCH_LENGTH) {
                flowOf(PagingData.empty())
            } else {
                playlists.searchCategoryPaged(scopeId, query, kind)
            }
        }
        .cachedIn(viewModelScope)
}

