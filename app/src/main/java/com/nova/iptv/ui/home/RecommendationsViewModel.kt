package com.nova.iptv.ui.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import com.nova.iptv.data.playlist.PlaylistRepository
import com.nova.iptv.data.remote.ArtworkResolver
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.HomeCategory
import com.nova.iptv.domain.model.RecommendationChannel
import com.nova.iptv.domain.model.RecommendationGenres
import com.nova.iptv.domain.model.RecommendationSection
import com.nova.iptv.domain.model.RecommendationSource
import com.nova.iptv.domain.model.RecommendationVod
import com.nova.iptv.domain.model.VodItem
import com.nova.iptv.domain.model.WatchHistory
import com.nova.iptv.domain.model.WatchKind
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@Immutable
data class RecommendationsUiState(
    val sections: List<RecommendationSection> = emptyList(),
    val isLoading: Boolean = true,
)

@HiltViewModel
class RecommendationsViewModel @Inject constructor(
    private val playlists: PlaylistRepository,
    private val artwork: ArtworkResolver,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private val _state = MutableStateFlow(RecommendationsUiState())
    val state: StateFlow<RecommendationsUiState> = _state

    fun refresh() {
        viewModelScope.launch {
            _state.value = _state.value.copy(isLoading = true)
            val sections = withContext(Dispatchers.IO) { generateRecommendations() }
            _state.value = RecommendationsUiState(sections = sections, isLoading = false)
        }
    }

    private suspend fun generateRecommendations(): List<RecommendationSection> {
        val playlistId = playlists.playlists().first().firstOrNull()?.id.orEmpty()
        if (playlistId.isBlank()) return emptyList()

        val history = playlists.history(200).first()
        val liveHistory = history.filter { it.kind == WatchKind.LIVE }
        val vodHistory = history.filter { it.kind in listOf(WatchKind.MOVIE, WatchKind.SERIES) }

        // Fetch the VOD catalog once and share it across genre + trend sections.
        // Re-reading the whole table once per genre was ~10 full scans per refresh.
        val allVod = playlists.vod(playlistId, "MOVIE").first() +
            playlists.vod(playlistId, "SERIES").first()

        val sections = mutableListOf<RecommendationSection>()

        // 1. Continue Watching (in-progress VOD from history)
        val continueWatching = buildContinueWatching(vodHistory)
        if (continueWatching.isNotEmpty()) {
            sections.add(RecommendationSection(
                title = "Continue Watching",
                subtitle = "Pick up where you left off",
                items = continueWatching,
            ))
        }

        // 2. Recommended Live Channels (based on watch history affinity)
        val liveRecs = buildLiveRecommendations(liveHistory, playlistId)
        if (liveRecs.isNotEmpty()) {
            sections.add(RecommendationSection(
                title = "Recommended Live",
                subtitle = "Based on your viewing habits",
                items = liveRecs,
            ))
        }

        // 3. Recently Watched Channels (quick access)
        val recentChannels = buildRecentChannels(liveHistory, playlistId)
        if (recentChannels.isNotEmpty()) {
            sections.add(RecommendationSection(
                title = "Recently Watched",
                subtitle = "Quick access to your recent channels",
                items = recentChannels,
            ))
        }

        // 4. Genre-based Movie/Series recommendations (curated genres)
        val genreSections = buildGenreRecommendations(vodHistory, allVod)
        sections.addAll(genreSections)

        // 5. Trending/Popular from provider catalog (fallback)
        val trending = buildTrendingFromProvider(allVod)
        if (trending.isNotEmpty()) {
            sections.add(RecommendationSection(
                title = "Popular on Your Provider",
                subtitle = "Trending in your playlist",
                items = trending,
            ))
        }

        return sections
    }

    private suspend fun buildContinueWatching(history: List<WatchHistory>): List<RecommendationVod> {
        val continueItems = history
            .filter { it.isContinueCandidate() }
            .distinctBy { it.refId }
            .take(10)
            .mapNotNull { h ->
                playlists.getVod(h.refId)?.let { vod ->
                    RecommendationVod(
                        vodItem = vod,
                        reason = "Resume at ${h.positionMs / 60000} min",
                        source = RecommendationSource.CONTINUE_WATCHING,
                    )
                }
            }
        return continueItems
    }

    private suspend fun buildLiveRecommendations(liveHistory: List<WatchHistory>, playlistId: String): List<RecommendationChannel> {
        // Analyze group/genre affinity from watch history
        val groupAffinity = mutableMapOf<String, Int>()
        val channelFrequency = mutableMapOf<String, Int>()

        liveHistory.forEach { h ->
            val channel = playlists.getChannel(h.refId)
            channel?.let { ch ->
                groupAffinity[ch.groupName] = groupAffinity.getOrDefault(ch.groupName, 0) + 1
                channelFrequency[ch.id] = channelFrequency.getOrDefault(ch.id, 0) + 1
            }
        }

        if (groupAffinity.isEmpty()) return emptyList()

        // Get channels from top groups
        val topGroups = groupAffinity.entries.sortedByDescending { it.value }.take(3).map { it.key }
        val topGroup = topGroups.maxByOrNull { groupAffinity[it] ?: 0 } ?: ""
        val allChannels = playlists.snapshotChannels(playlistId)

        val recommended = allChannels
            .filter { it.groupName in topGroups }
            .filterNot { channelFrequency.containsKey(it.id) } // Exclude already watched
            .sortedByDescending { groupAffinity[it.groupName] ?: 0 }
            .take(12)
            .map { ch ->
                RecommendationChannel(
                    channel = ch,
                    reason = "From $topGroup",
                    affinityScore = (groupAffinity[ch.groupName] ?: 0).toDouble(),
                )
            }
        return recommended
    }

    private suspend fun buildRecentChannels(liveHistory: List<WatchHistory>, playlistId: String): List<RecommendationChannel> {
        val recentChannelIds = liveHistory
            .distinctBy { it.refId }
            .take(8)
            .map { it.refId }

        return recentChannelIds
            .mapNotNull { playlists.getChannel(it) }
            .map { ch ->
                RecommendationChannel(
                    channel = ch,
                    reason = "Watched recently",
                    affinityScore = 1.0,
                )
            }
    }

    private suspend fun buildGenreRecommendations(vodHistory: List<WatchHistory>, allVod: List<VodItem>): List<RecommendationSection> {
        val sections = mutableListOf<RecommendationSection>()

        // Analyze genre affinity from VOD watch history
        val genreAffinity = mutableMapOf<String, Int>()
        vodHistory.forEach { h ->
            val vod = playlists.getVod(h.refId)
            vod?.genres?.forEach { genre ->
                genreAffinity[genre] = genreAffinity.getOrDefault(genre, 0) + 1
            }
        }

        // For each curated genre, get items from provider catalog matching that genre
        for (genreInfo in RecommendationGenres.CURATED_GENRES) {
            val affinity = genreAffinity.entries
                .filter { it.key.contains(genreInfo.name, ignoreCase = true) }
                .sumOf { it.value }

            // Get items from provider catalog matching this genre
            val genreItems = getVodItemsForGenre(genreInfo.name, allVod)

            if (genreItems.isNotEmpty()) {
                val reason = if (affinity > 0) "You watch $affinity ${genreInfo.name.lowercase()} titles" else "Popular ${genreInfo.name.lowercase()}"
                val items = genreItems.take(12).map { vod ->
                    RecommendationVod(
                        vodItem = vod,
                        reason = reason,
                        source = RecommendationSource.TMDB_GENRE,
                    )
                }
                sections.add(RecommendationSection(
                    title = genreInfo.name,
                    subtitle = reason,
                    items = items,
                    actionLabel = "View all ${genreInfo.name}",
                    actionId = "genre:${genreInfo.name}",
                ))
            }
        }

        return sections
    }

    private fun getVodItemsForGenre(genre: String, allVod: List<VodItem>): List<VodItem> {
        return allVod
            .filter { it.genres.any { it.contains(genre, ignoreCase = true) } }
            .sortedByDescending { it.rating.toDoubleOrNull() ?: 0.0 }
            .take(50) // Limit for performance
    }

    private fun buildTrendingFromProvider(allVod: List<VodItem>): List<RecommendationVod> {
        // Get recently added / highest rated items from provider catalog
        val trending = allVod
            .filter { it.posterUrl.isNotBlank() } // Only items with artwork
            .sortedByDescending { it.rating.toDoubleOrNull() ?: 0.0 }
            .take(20)

        return trending.map { vod ->
            RecommendationVod(
                vodItem = vod,
                reason = "Popular on your provider",
                source = RecommendationSource.PROVIDER_CATALOG,
            )
        }
    }
}