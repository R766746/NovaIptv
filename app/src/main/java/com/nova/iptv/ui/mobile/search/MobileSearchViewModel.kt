package com.nova.iptv.ui.mobile.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nova.iptv.core.util.ActivePlaylistPolicy
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.data.playlist.PlaylistRepository
import com.nova.iptv.domain.model.SearchHit
import com.nova.iptv.domain.usecase.SearchCatalogUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * Everything the search screen renders, already split into the three categories.
 *
 * The split happens once per result emission in the ViewModel rather than three times per
 * recomposition in the composition, which is what the previous screen did.
 */
data class SearchUiState(
    val query: String = "",
    val live: List<SearchHit> = emptyList(),
    val movies: List<SearchHit> = emptyList(),
    val series: List<SearchHit> = emptyList(),
    val searching: Boolean = false,
) {
    val hasQuery: Boolean get() = query.isNotBlank()
    val tooShort: Boolean get() = query.trim().length in 1 until MIN_SEARCH_LENGTH
    val isEmpty: Boolean get() = live.isEmpty() && movies.isEmpty() && series.isEmpty()
}

/** Below this length an FTS prefix has to scan the term list instead of a prefix index. */
internal const val MIN_SEARCH_LENGTH = 2

/** Matches the window users perceive as "instant" while still collapsing keystroke storms. */
internal const val SEARCH_DEBOUNCE_MS = 220L

/**
 * Mobile catalog search.
 *
 * Three behaviours keep search instant:
 * 1. **Debounce + cancel.** Keystrokes settle for [SEARCH_DEBOUNCE_MS]; `flatMapLatest` cancels
 *    the in-flight query, and Room's suspending queries observe coroutine cancellation, so an
 *    abandoned search stops instead of competing with the next one.
 * 2. **A stable scope.** The browsing scope is `distinctUntilChanged`, so unrelated settings
 *    writes (clock format, playback preferences, ...) no longer restart the whole search.
 * 3. **One subscription.** `WhileSubscribed` keeps a single upstream query alive per screen.
 */
@OptIn(FlowPreview::class)
@HiltViewModel
class MobileSearchViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    search: SearchCatalogUseCase,
    settings: SettingsRepository,
    playlists: PlaylistRepository,
) : ViewModel() {

    private val queryFlow = MutableStateFlow(savedStateHandle.get<String>(KEY_QUERY).orEmpty())

    private val settledQuery: Flow<String> = queryFlow
        .map(String::trim)
        .debounce(SEARCH_DEBOUNCE_MS)
        .distinctUntilChanged()

    private val scopeId: Flow<String> = combine(
        settings.settings,
        playlists.browsingScopes(),
    ) { current, available ->
        ActivePlaylistPolicy.resolve(current.lastPlaylistId, available.map { it.id })
    }.distinctUntilChanged()

    private val hitsByKind: Flow<Map<String, List<SearchHit>>> = combine(
        settledQuery,
        scopeId,
    ) { query, scope -> query to scope }
        .flatMapLatest { (query, scope) ->
            if (query.length < MIN_SEARCH_LENGTH || scope.isBlank()) {
                flowOf(emptyList())
            } else {
                search.query(scope, query).catch { emit(emptyList()) }
            }
        }
        .map { hits -> hits.groupBy(SearchHit::kind) }
        .flowOn(Dispatchers.IO)

    val state: StateFlow<SearchUiState> = combine(
        queryFlow,
        settledQuery,
        hitsByKind,
    ) { typed, settled, byKind ->
        val trimmed = typed.trim()
        SearchUiState(
            query = typed,
            live = byKind[KIND_LIVE].orEmpty(),
            movies = byKind[KIND_MOVIE].orEmpty(),
            series = byKind[KIND_SERIES].orEmpty(),
            searching = trimmed.length >= MIN_SEARCH_LENGTH &&
                (trimmed != settled || byKind.isEmpty()),
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS),
        SearchUiState(),
    )

    fun onQueryChange(value: String) {
        savedStateHandle[KEY_QUERY] = value
        queryFlow.value = value
    }

    fun clear() = onQueryChange("")

    private companion object {
        const val KEY_QUERY = "search_query"
        const val SUBSCRIPTION_TIMEOUT_MS = 5_000L
    }
}

internal const val KIND_LIVE = "channel"
internal const val KIND_MOVIE = "movie"
internal const val KIND_SERIES = "series"
