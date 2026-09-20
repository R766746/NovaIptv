package com.nova.iptv.ui.mobile.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.data.playlist.PlaylistRepository
import com.nova.iptv.core.util.ActivePlaylistPolicy
import com.nova.iptv.domain.model.SearchHit
import com.nova.iptv.domain.usecase.SearchCatalogUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.flowOn
import javax.inject.Inject

@HiltViewModel
class MobileSearchCategoryViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    search: SearchCatalogUseCase,
    settings: SettingsRepository,
    playlists: PlaylistRepository,
) : ViewModel() {
    private val kind: String = checkNotNull(savedStateHandle["kind"])
    private val query: String = checkNotNull(savedStateHandle["query"])

    val results = combine(
        settings.settings,
        playlists.browsingScopes(),
    ) { current, available ->
        ActivePlaylistPolicy.resolve(current.lastPlaylistId, available.map { it.id })
    }.flatMapLatest { playlistId ->
        if (playlistId.isBlank() || query.isBlank()) flowOf(emptyList())
        else search.queryCategory(playlistId, query, kind)
    }
    .flowOn(Dispatchers.IO)
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(4_000), emptyList())
}
