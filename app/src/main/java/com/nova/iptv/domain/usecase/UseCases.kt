package com.nova.iptv.domain.usecase

import java.time.ZoneId
import java.time.LocalDate
import java.time.Instant
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.delay
import kotlinx.coroutines.ExperimentalCoroutinesApi
import com.nova.iptv.ui.mobile.parental.asLockSettings
import com.nova.iptv.ui.mobile.parental.MobileParentalPolicy
import com.nova.iptv.domain.smart.SmartSearchInterpreter
import com.nova.iptv.domain.smart.SearchKind
import com.nova.iptv.domain.smart.SearchIntent
import com.nova.iptv.domain.model.VodKind
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.data.epg.EpgRepository
import com.nova.iptv.data.player.CatchupUrlBuilder
import com.nova.iptv.data.playlist.PlaylistImporter
import com.nova.iptv.data.playlist.PlaylistRepository
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.ImportProgress
import com.nova.iptv.domain.model.NowNext
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.PlaylistType
import com.nova.iptv.domain.model.Program
import com.nova.iptv.domain.model.SearchHit
import com.nova.iptv.domain.contract.CatalogSearch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GetNowNextUseCase @Inject constructor(
    private val epg: EpgRepository,
) {
    suspend operator fun invoke(channelId: String, nowMs: Long = System.currentTimeMillis()): NowNext =
        epg.nowAndNext(channelId, nowMs)
}

@Singleton
class ImportPlaylistUseCase @Inject constructor(
    private val importer: PlaylistImporter,
) {
    suspend fun importM3u(
        name: String,
        url: String,
        epgUrl: String,
        userAgent: String,
        onProgress: (ImportProgress) -> Unit,
    ): Result<Playlist> = importer.importRemoteM3u(name, url, epgUrl, userAgent, onProgress = onProgress)

    suspend fun importXtream(
        name: String,
        portal: String,
        username: String,
        password: String,
        onProgress: (ImportProgress) -> Unit,
    ): Result<Playlist> = importer.importXtream(name, portal, username, password, onProgress = onProgress)

    suspend fun importFile(
        name: String,
        uri: String,
        onProgress: (ImportProgress) -> Unit,
    ): Result<Playlist> = importer.importLocalFile(name, uri, onProgress = onProgress)
}

@Singleton
class MatchEpgUseCase @Inject constructor(
    private val epg: EpgRepository,
) {
    suspend operator fun invoke(playlistId: String): Int = epg.autoMatch(playlistId)

    suspend fun assign(channelId: String, xmltvId: String) = epg.assignEpg(channelId, xmltvId)

    suspend fun searchDisplayNames(query: String) = epg.searchXmltvNames(query)
}

@Singleton
class ZapChannelUseCase @Inject constructor(
    private val playlists: PlaylistRepository,
) {
    suspend fun next(playlistId: String, currentId: String, delta: Int, groupId: String? = null): Channel? {
        val all = playlists.snapshotChannels(playlistId)
        val scoped = when {
            groupId == "favorites" -> playlists.favorites(playlistId).first()
            groupId == "recent" -> playlists.recentChannels(playlistId).first()
            groupId?.startsWith("g:") == true -> all.filter { it.groupName == groupId.removePrefix("g:") }
            else -> all
        }
        val list = scoped.filter { !it.hidden }
        if (list.isEmpty()) return null
        val idx = list.indexOfFirst { it.id == currentId }.let { if (it < 0) 0 else it }
        val next = (idx + delta).mod(list.size)
        return list[next]
    }

    suspend fun byNumber(playlistId: String, number: Int): Channel? =
        playlists.channelByNumber(playlistId, number)
}

@Singleton
class BuildCatchupUrlUseCase @Inject constructor(
    private val playlists: PlaylistRepository,
    private val builder: CatchupUrlBuilder,
) {
    suspend operator fun invoke(channel: Channel, program: Program, playlist: Playlist?): String? {
        val pl = playlist ?: playlists.getPlaylist(channel.playlistId)
        return builder.build(channel, program, pl)
    }
}

/**
 * Catalog search entry point for TV and phone.
 *
 * - A plain query ("breaking bad", "bbc one") runs exactly as before through [PlaylistRepository.searchAll].
 *   Only when that finishes sparse (fewer than [SPARSE_RESULTS] hits) are typo-tolerant suggestions
 *   appended after it ([PlaylistRepository.fuzzySearchHits]).
 * - A natural-language query ("live football right now", "90s sci-fi movies", "kids shows tonight")
 *   is interpreted on the device by [SmartSearchInterpreter]: guide programmes in the asked window
 *   and filtered catalogue titles come first, followed by the plain keyword results for the same
 *   text, so nothing the old search found is lost.
 *
 * Programme search is bounded (FTS on titles, a time window, a hard limit) and parental filtering
 * applies to every lane. Nothing leaves the device.
 */
@Singleton
class SearchCatalogUseCase @Inject constructor(
    private val playlists: PlaylistRepository,
    private val epg: EpgRepository,
    private val settings: SettingsRepository,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    fun query(
        playlistId: String,
        raw: String,
        perCategoryLimit: Int = CatalogSearch.DEFAULT_SEARCH_LIMIT,
    ): Flow<List<SearchHit>> {
        val intent = SmartSearchInterpreter.interpret(raw, LocalDate.now().year)
        val merged = if (!intent.isNaturalLanguage) {
            playlists.searchAll(playlistId, raw, perCategoryLimit)
        } else {
            val smart = flow {
                emit(emptyList())
                emit(smartHits(playlistId, intent, perCategoryLimit))
            }
            combine(smart, playlists.searchAll(playlistId, raw, perCategoryLimit).onStart { emit(emptyList()) }) { a, b ->
                (a + b).distinctBy { it.kind to it.id }
            }
        }
        val fuzzyText = intent.keywordQuery.ifBlank { if (intent.isNaturalLanguage) "" else raw }.trim()
        return merged.transformLatest { hits ->
            emit(hits)
            // Typo help only once the exact lanes have settled and found little; a newer emission
            // (the next category arriving) cancels this wait.
            if (hits.size < SPARSE_RESULTS && fuzzyText.length >= MIN_FUZZY_LENGTH) {
                delay(FUZZY_SETTLE_MS)
                val extra = playlists.fuzzySearchHits(playlistId, fuzzyText, perCategoryLimit)
                if (extra.isNotEmpty()) emit((hits + extra).distinctBy { it.kind to it.id })
            }
        }
    }

    private suspend fun smartHits(playlistId: String, intent: SearchIntent, limit: Int): List<SearchHit> {
        val hits = ArrayList<SearchHit>()
        val kind = intent.kindFilter
        val lock = settings.settings.value.asLockSettings()
        val now = System.currentTimeMillis()
        // Words to look for in programme titles / channel names: the keyword, else the genre words.
        val terms = buildList {
            if (intent.keywordQuery.isNotBlank()) add(intent.keywordQuery)
            intent.genreTokens.forEach { genre ->
                SmartSearchInterpreter.genreAliases[genre].orEmpty().filter { ' ' !in it && '-' !in it }.take(3).forEach(::add)
            }
        }.distinct()

        if (kind == null || kind == SearchKind.LIVE) {
            val window = intent.timeWindow(now, ZoneId.systemDefault())
                ?: if (kind == SearchKind.LIVE) now..now + LIVE_LOOKAHEAD_MS else null
            if (window != null) {
                val programs = terms.flatMap { epg.searchTitles(it, window.first, window.last + 1) }
                    .distinctBy { it.id }
                    .sortedBy { it.startMs }
                val seen = HashSet<String>()
                for (program in programs) {
                    if (hits.size >= limit) break
                    if (!seen.add(program.channelId)) continue
                    val channel = playlists.getChannel(program.channelId) ?: continue
                    if (MobileParentalPolicy.isLocked(channel, lock)) continue
                    hits += SearchHit("channel", channel.id, channel.name, programLabel(program, now), channel.logoUrl, channel.logoColor)
                }
            }
            if (kind == SearchKind.LIVE) {
                if (intent.keywordQuery.isNotBlank() && intent.genreTokens.isNotEmpty()) {
                    // "sky sports": channels named like the keyword, preferring those that also
                    // match the genre in their name or group, never every sports channel.
                    val named = playlists.searchCategory(playlistId, intent.keywordQuery, "channel", limit).first()
                    val genreMatches = named.filter { hit ->
                        intent.genreTokens.any { SmartSearchInterpreter.matchesGenre(it, listOf(hit.title, hit.subtitle)) }
                    }
                    hits += genreMatches
                    hits += named
                } else {
                    for (term in terms) {
                        hits += playlists.searchCategory(playlistId, term, "channel", limit).first()
                    }
                }
            }
        }

        if (kind != SearchKind.LIVE && intent.timeIntent == null) {
            val kinds = when (kind) {
                SearchKind.MOVIE -> listOf(VodKind.MOVIE.name)
                SearchKind.SERIES -> listOf(VodKind.SERIES.name)
                else -> listOf(VodKind.MOVIE.name, VodKind.SERIES.name)
            }
            for (k in kinds) {
                hits += playlists.smartVodHits(
                    playlistId = playlistId,
                    kind = k,
                    keyword = intent.keywordQuery,
                    genreTokens = intent.genreTokens,
                    yearRange = intent.yearRange,
                    limit = limit,
                )
            }
        }
        return hits.distinctBy { it.kind to it.id }
    }

    /** "Now · Match of the Day" or "21:00 · Match of the Day" (local time). */
    private fun programLabel(program: Program, now: Long): String {
        val time = if (program.startMs <= now) "Now" else {
            val local = Instant.ofEpochMilli(program.startMs).atZone(ZoneId.systemDefault()).toLocalTime()
            if (settings.settings.value.clock24h) "%02d:%02d".format(local.hour, local.minute)
            else local.format(java.time.format.DateTimeFormatter.ofPattern("h:mm a"))
        }
        return "$time · ${program.title}"
    }

    /**
     * The search box inside one TV tab (Live TV, Movies or Series), interpreted for that tab only:
     * "90s comedy" in Movies filters movies by decade and genre, "sports" in Live TV lists sports
     * channels, and a misspelt title gets close matches when the exact search finds little.
     *
     * Returns null when the tab's normal folder search should run unchanged (a plain title with
     * enough exact matches). Results pass the same parental filters as the global search.
     */
    suspend fun categoryHits(
        playlistId: String,
        raw: String,
        scope: SearchKind,
        limit: Int = CATEGORY_LIMIT,
    ): List<SearchHit>? {
        val query = raw.trim()
        if (playlistId.isBlank() || query.length < MIN_CATEGORY_LENGTH) return null
        val intent = SmartSearchInterpreter.interpret(query, LocalDate.now().year, scope)
        val category = when (scope) {
            SearchKind.LIVE -> "channel"
            SearchKind.MOVIE -> "movie"
            SearchKind.SERIES -> "series"
        }
        val exact = playlists.searchCategory(playlistId, query, category, limit).first()
        val merged = if (intent.isNaturalLanguage) {
            (exact + smartHits(playlistId, intent, limit).filter { it.kind == category }).distinctBy { it.id }
        } else {
            exact
        }
        val fuzzyText = intent.keywordQuery.trim()
        val withFuzzy = if (merged.size < SPARSE_RESULTS && fuzzyText.length >= MIN_FUZZY_LENGTH) {
            (merged + playlists.fuzzySearchHits(playlistId, fuzzyText, limit).filter { it.kind == category })
                .distinctBy { it.id }
        } else {
            merged
        }
        if (!intent.isNaturalLanguage && withFuzzy.size == exact.size) return null
        return withFuzzy.take(limit)
    }

    fun queryCategory(
        playlistId: String,
        raw: String,
        category: String,
        limit: Int = CatalogSearch.DEFAULT_SEARCH_LIMIT,
    ): Flow<List<SearchHit>> = playlists.searchCategory(playlistId, raw, category, limit)

    private companion object {
        const val SPARSE_RESULTS = 3
        const val MIN_FUZZY_LENGTH = 4
        const val FUZZY_SETTLE_MS = 350L
        const val LIVE_LOOKAHEAD_MS = 3 * 60 * 60_000L
        const val CATEGORY_LIMIT = 80
        const val MIN_CATEGORY_LENGTH = 2
    }
}

fun PlaylistType.label(): String = name
