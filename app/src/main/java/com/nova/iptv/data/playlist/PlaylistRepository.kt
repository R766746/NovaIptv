package com.nova.iptv.data.playlist

import java.util.Locale
import kotlinx.coroutines.withContext
import com.nova.iptv.domain.smart.TextSimilarity
import com.nova.iptv.domain.smart.SmartSearchInterpreter
import android.content.Context
import com.nova.iptv.core.util.ParentalSearchPolicy
import com.nova.iptv.core.util.newId
import com.nova.iptv.core.util.GenreSimilarity
import com.nova.iptv.core.util.SimilarTitles
import com.nova.iptv.core.perf.MultiViewQualityMatcher
import com.nova.iptv.data.local.FtsSearchQuery
import com.nova.iptv.data.local.NovaDatabase
import com.nova.iptv.data.local.deletePlaylistRows
import com.nova.iptv.data.local.PasswordVault
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.data.recordings.RecordingRepository
import androidx.room.withTransaction
import dagger.hilt.android.qualifiers.ApplicationContext
import com.nova.iptv.data.local.entity.ChannelEntity
import com.nova.iptv.data.local.entity.ChannelGroupPositionEntity
import com.nova.iptv.data.local.entity.ChannelOverrideEntity
import com.nova.iptv.data.local.entity.EpisodeEntity
import com.nova.iptv.data.local.entity.PlaylistEntity
import com.nova.iptv.data.local.entity.VirtualGroupChannelEntity
import com.nova.iptv.data.local.entity.VirtualGroupEntity
import com.nova.iptv.data.local.entity.VodEntity
import com.nova.iptv.data.local.entity.WatchHistoryEntity
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.ChannelEditorItem
import com.nova.iptv.domain.model.ChannelEditorFilter
import com.nova.iptv.domain.model.ChannelOverride
import com.nova.iptv.domain.model.ChannelLocalState
import com.nova.iptv.domain.model.CatalogSort
import com.nova.iptv.domain.model.CatalogGroup
import com.nova.iptv.domain.model.isXtreamLike
import com.nova.iptv.domain.model.Episode
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.PlaylistLibrary
import com.nova.iptv.domain.model.BrowsingScope
import com.nova.iptv.domain.model.BrowsingScopeId
import com.nova.iptv.domain.model.SearchHit
import com.nova.iptv.domain.model.VirtualGroup
import com.nova.iptv.domain.model.*
import com.nova.iptv.domain.model.WatchHistory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.flatMapLatest
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import androidx.room.withTransaction
import androidx.sqlite.db.SimpleSQLiteQuery
import javax.inject.Inject
import javax.inject.Singleton
import timber.log.Timber
import com.nova.iptv.core.util.cancellableRunCatching
import com.nova.iptv.data.local.DatabaseMaintenance
import java.util.concurrent.ConcurrentHashMap

import com.nova.iptv.domain.contract.CatalogSearch
import com.nova.iptv.domain.contract.CredentialStore
import com.nova.iptv.domain.contract.PlaylistCatalog
import com.nova.iptv.domain.contract.SecureStorageException
import com.nova.iptv.data.local.dao.PlaylistDao

private const val SAVE_BATCH = 500

/** Stored in the genre IDF map: the share of the catalog that has semantic genres at all. */
private const val GENRE_COVERAGE_KEY = "#coverage"
/** Below this share, semantic genres only cover titles that were opened, so they are not used. */
private const val MIN_GENRE_COVERAGE = 0.2
/** Same-category rows read for the fallback list, before duplicates are dropped. */
private const val CATEGORY_POOL = 200

/**
 * Search budget per category for the instant preview rails. Big enough to be useful, small
 * enough that every lane stays a single-digit-millisecond FTS probe.
 */
private const val SEARCH_PREVIEW_LIMIT = 30
private const val FUZZY_PROBE_LIMIT = 200
private const val FUZZY_MIN_SCORE = 0.86
private const val MAX_YEAR_PATTERNS = 10
private val TITLE_YEAR = Regex("""\(((?:19|20)\d{2})\)""")

/** Extra live channels matched by *group* name, appended behind the provider name matches. */
private const val SEARCH_LIVE_GROUP_LIMIT = 10

/** Local renames/custom groups considered per query; the override table is small by nature. */
private const val SEARCH_OVERRIDE_LIMIT = 20

/** Page size for the "See all" category feed. */
private const val SEARCH_PAGE_SIZE = 30

private const val CATEGORY_COUNT = 3
private const val CATEGORY_LIVE = "channel"
private const val CATEGORY_MOVIE = "movie"
private const val VOD_KIND_MOVIE = "MOVIE"
private const val VOD_KIND_SERIES = "SERIES"

interface PlaylistRepository : PlaylistCatalog, CatalogSearch {
    suspend fun heroVod(playlistId: String, kind: String, minRating: Float = 6f, candidates: Int = 12): VodItem?

    /**
     * The newest movies and series of every source in the scope, one [NewFromProvider.Source] per
     * source with its first-import stamp, for the "New from Provider" row. Local data only.
     */
    suspend fun newFromProviderSources(playlistId: String, perKind: Int): List<com.nova.iptv.domain.smart.NewFromProvider.Source> = emptyList()

    override fun playlists(): Flow<List<Playlist>>
    override fun enabledPlaylists(): Flow<List<Playlist>>
    override fun libraries(): Flow<List<PlaylistLibrary>>
    override fun browsingScopes(): Flow<List<BrowsingScope>>
    override fun channels(playlistId: String): Flow<List<Channel>>
    override fun channelsByGroup(playlistId: String, group: String): Flow<List<Channel>>
    fun pagedChannels(
        playlistId: String,
        groupId: String,
        query: String = "",
        sort: CatalogSort = CatalogSort.PROVIDER,
    ): Flow<PagingData<Channel>>
    fun editableChannels(
        playlistId: String,
        query: String = "",
        filter: ChannelEditorFilter = ChannelEditorFilter.ALL,
    ): Flow<PagingData<ChannelEditorItem>>
    suspend fun editableChannelIds(
        playlistId: String,
        query: String = "",
        filter: ChannelEditorFilter = ChannelEditorFilter.ALL,
    ): Set<String>
    override fun favorites(playlistId: String): Flow<List<Channel>>
    override fun groups(playlistId: String): Flow<List<String>>
    override fun channelGroups(playlistId: String): Flow<List<CatalogGroup>>
    override fun channelCount(playlistId: String): Flow<Int>
    override fun favoriteCount(playlistId: String): Flow<Int>
    override fun recentChannelCount(playlistId: String): Flow<Int>
    override fun vod(playlistId: String, kind: String): Flow<List<VodItem>>
    fun pagedVod(
        playlistId: String,
        kind: String,
        genre: String? = null,
        continueWatching: Boolean = false,
        watchlist: Boolean = false,
        query: String = "",
        sort: CatalogSort = CatalogSort.PROVIDER,
        /** True for the full-screen Movies/Series grids: see [PlaylistPagingPolicy.vodConfig]. */
        stablePositions: Boolean = false,
        /** Holds catalog changes back while the grid is behind another screen. */
        invalidationGate: PagingInvalidationGate? = null,
    ): Flow<PagingData<VodItem>>

    /**
     * One paged list across **every** kind, watchlist entries only — the phone Home "My List" rail.
     * [pagedVod] takes a single [kind], so a rail that mixes movies and series cannot use it.
     */
    fun pagedWatchlist(
        playlistId: String,
        query: String = "",
        sort: CatalogSort = CatalogSort.PROVIDER,
    ): Flow<PagingData<VodItem>>

    override fun vodGroups(playlistId: String, kind: String): Flow<List<CatalogGroup>>
    override fun vodCount(playlistId: String, kind: String): Flow<Int>
    suspend fun similarVod(item: VodItem, limit: Int = 8): List<VodItem>

    /** Catalog items of [kind] in [playlistId] whose title matches each of [titles] (search index). */
    suspend fun vodByTitles(playlistId: String, kind: String, titles: List<String>, perTitle: Int = 60): List<VodItem>
    suspend fun missingWithoutPoster(playlistId: String, limit: Int): List<VodItem>

    /**
     * Titles needing a poster, newest first: no poster link, or one on an image server known to be
     * down ([deadHostPrefixes], such as "http://host:8080/"). [playlistId] "" means every playlist.
     */
    suspend fun posterCandidates(playlistId: String, deadHostPrefixes: List<String>, limit: Int, offset: Int = 0): List<VodItem>
    suspend fun countPosterCandidates(playlistId: String, deadHostPrefixes: List<String>): Int

    /** Saves looked-up artwork for several titles in one transaction. */
    suspend fun saveArtwork(items: List<VodItem>)
    suspend fun countMissingPosters(playlistId: String): Int
    override fun watchlistCount(playlistId: String, kind: String): Flow<Int>
    suspend fun favoriteIdsIncludingHidden(playlistId: String): List<String>
    suspend fun watchlistIds(playlistId: String): List<String>
    override fun episodes(seriesId: String): Flow<List<Episode>>
    override fun history(limit: Int): Flow<List<WatchHistory>>
    override fun continueWatchingHistory(limit: Int): Flow<List<WatchHistory>>
    override fun recentChannels(playlistId: String): Flow<List<Channel>>
    override fun searchAll(
        playlistId: String,
        query: String,
        perCategoryLimit: Int,
    ): Flow<List<SearchHit>>

    /**
     * "Ask Vesper" catalogue lane: movies or series ([kind]) filtered by genre words (matched on
     * provider and metadata genres, alias-aware), a year range and an optional title keyword. Same
     * browsing scope and parental filtering as [searchAll]. Best-rated first.
     */
    suspend fun smartVodHits(
        playlistId: String,
        kind: String,
        keyword: String,
        genreTokens: Set<String>,
        yearRange: IntRange?,
        limit: Int,
    ): List<SearchHit>

    /**
     * Typo-tolerant fallback for when the exact search finds little: candidates sharing the first
     * letters of a query word are re-ranked by similarity ("breking bad" → "Breaking Bad").
     * Bounded FTS probes only, never a catalogue scan; parental filtering applies.
     */
    suspend fun fuzzySearchHits(playlistId: String, query: String, limit: Int): List<SearchHit>
    override fun searchCategory(
        playlistId: String,
        query: String,
        category: String,
        limit: Int,
    ): Flow<List<SearchHit>>

    /** Paged "See all" feed for one search category, backed by the same FTS lane as the preview. */
    fun searchCategoryPaged(
        playlistId: String,
        query: String,
        category: String,
    ): Flow<PagingData<SearchHit>>

    suspend fun snapshotChannels(playlistId: String): List<Channel>
    override suspend fun snapshotChannelsLimited(playlistId: String, limit: Int): List<Channel>
    override suspend fun getPlaylist(id: String): Playlist?
    override suspend fun getChannel(id: String): Channel?
    suspend fun resolveMultiViewChannel(channel: Channel): Channel
    override suspend fun getVod(id: String): VodItem?
    override suspend fun getEpisode(id: String): Episode?
    override suspend fun upsertPlaylist(playlist: Playlist)
    override suspend fun movePlaylist(id: String, direction: Int)
    override suspend fun saveLibrary(id: String?, name: String, playlistIds: List<String>): String
    override suspend fun deleteLibrary(id: String)
    override suspend fun deletePlaylist(id: String)
    suspend fun saveImported(
        playlist: Playlist,
        channels: List<Channel>,
        vod: List<VodItem>,
        episodes: List<Episode> = emptyList(),
        plaintextPassword: String = "",
        replaceVod: Boolean = true,
        isNew: Boolean = false,
        onKindProgress: ((live: Int, movies: Int, series: Int, liveTotal: Int, moviesTotal: Int, seriesTotal: Int) -> Unit)? = null,
    )
    override suspend fun toggleFavorite(channelId: String)
    override suspend fun clearFavorites()
    override suspend fun hideChannel(channelId: String)
    override suspend fun unhideChannel(channelId: String)
    override suspend fun unhideAllChannels(playlistId: String)
    override suspend fun setEpgId(channelId: String, epgId: String)
    override suspend fun renameChannel(channelId: String, displayName: String)
    override suspend fun setChannelNumber(channelId: String, number: Int?)
    suspend fun channelByNumber(playlistId: String, number: Int): Channel?

    /**
     * One channel by id, resolved the same way the lists are (renames, custom groups, credentials).
     *
     * Exists for gates that hold a channel *id* rather than a channel - the phone's parental check runs
     * on a playback target, which carries the id and nothing else.
     */
    suspend fun channelById(id: String): Channel?
    override suspend fun moveChannelToGroup(channelId: String, groupName: String)
    override suspend fun clearChannelOverrides(channelId: String)
    suspend fun reorderGroupChannels(playlistId: String, groupName: String, channelIds: List<String>)
    override suspend fun moveChannelPosition(playlistId: String, groupName: String, channelId: String, newPosition: Int)
    override fun virtualGroups(): Flow<List<VirtualGroup>>
    override fun virtualGroupChannels(groupId: String): Flow<List<Channel>>
    override suspend fun createVirtualGroup(name: String): String
    suspend fun renameVirtualGroup(groupId: String, name: String)
    suspend fun deleteVirtualGroup(groupId: String)
    override suspend fun addChannelToVirtualGroup(groupId: String, channelId: String, playlistId: String)
    override suspend fun removeChannelFromVirtualGroup(groupId: String, channelId: String)
    suspend fun isChannelInVirtualGroup(groupId: String, channelId: String): Boolean
    override fun channelVirtualGroupIds(channelId: String): Flow<List<String>>
    override suspend fun setChannelsFavorite(channelIds: Set<String>, favorite: Boolean)
    override suspend fun setChannelsHidden(channelIds: Set<String>, hidden: Boolean)
    override suspend fun setChannelsLocked(channelIds: Set<String>, locked: Boolean)
    override suspend fun moveChannelsToGroup(channelIds: Set<String>, groupName: String)
    override suspend fun renameChannelGroup(playlistId: String, fromGroupName: String, toGroupName: String)
    suspend fun snapshotChannelOverrides(playlistId: String): List<ChannelOverride>
    suspend fun snapshotChannelStates(playlistId: String): List<ChannelLocalState>
    suspend fun snapshotChannelPositions(playlistId: String): List<ChannelGroupPositionEntity>
    suspend fun snapshotVirtualGroups(): List<Pair<VirtualGroupEntity, List<VirtualGroupChannelEntity>>>
    suspend fun restoreChannelOverrides(overrides: List<ChannelOverrideEntity>)
    suspend fun restoreChannelPositions(positions: List<ChannelGroupPositionEntity>)
    suspend fun restoreVirtualGroups(groups: List<Pair<VirtualGroupEntity, List<VirtualGroupChannelEntity>>>)
    suspend fun setWatchlist(id: String, flag: Boolean)
    suspend fun setRating(id: String, rating: Float)
    /** Null preserves cached episodes; a non-null list is an exact provider snapshot. */
    suspend fun saveVodDetails(item: VodItem, episodes: List<Episode>? = null)
    suspend fun updateVodMetadataGenres(
        playlistId: String,
        kind: String,
        genresByXtreamId: Map<String, List<String>>,
    )
    override suspend fun recordWatch(history: WatchHistory)
    override suspend fun clearHistory()

    /**
     * Drops a single history row — Continue Watching's "remove". A view change, not data loss: the
     * row comes back the moment the title is played again.
     */
    suspend fun removeHistory(id: String)
    suspend fun genres(playlistId: String, kind: String): List<String>
    override suspend fun resolvedPassword(playlist: Playlist): String
    suspend fun migrateStalkerMacsToVault(): Int
}

/**
 * Paging for the channel list and the movie/series grid.
 *
 * Placeholders are off and pages are never dropped (`MAX_SIZE_UNBOUNDED`). Dropping pages without
 * placeholders removes rows from the front of the list, so every later row changes index; the TV
 * grid keys posters by index, shows "position / total" by index and returns to the poster you
 * opened by index. A bounded `maxSize` made scrolling jump backwards and stopped search results
 * at 640 (BUG-12 follow-up, seen on the Onn). Rows are small; a long scroll keeps a few thousand.
 */
object PlaylistPagingPolicy {
    fun channelConfig(
        pageSize: Int = 80,
        initialLoadSize: Int = 160,
        prefetchDistance: Int = 80,
    ): PagingConfig = PagingConfig(
        pageSize = pageSize,
        initialLoadSize = initialLoadSize,
        prefetchDistance = prefetchDistance,
        enablePlaceholders = false,
        maxSize = PagingConfig.MAX_SIZE_UNBOUNDED,
    )

    /**
     * [placeholders] is for the full-screen Movies/Series grids. Without placeholders, a reload of
     * the list (Room reloads it whenever a movie row changes, e.g. when a poster is repaired while
     * you browse) restarts the list at the item you were on, so every index shifts: scrolling
     * jumped backwards and the "n / total" counter dropped. With placeholders the list always has
     * the real number of rows and each row keeps its position; rows not loaded yet are null. Short
     * rails keep the old behaviour so they do not become catalogue-long rows of blanks.
     */
    fun vodConfig(
        pageSize: Int = 160,
        initialLoadSize: Int = 320,
        prefetchDistance: Int = 160,
        placeholders: Boolean = false,
    ): PagingConfig = PagingConfig(
        pageSize = pageSize,
        initialLoadSize = initialLoadSize,
        prefetchDistance = prefetchDistance,
        enablePlaceholders = placeholders,
        maxSize = PagingConfig.MAX_SIZE_UNBOUNDED,
    )
}

@Singleton
class PlaylistRepositoryImpl(
    db: NovaDatabase? = null,
    private val vault: CredentialStore,
    settings: SettingsRepository? = null,
    recordingRepository: RecordingRepository? = null,
    private val gate: PlaylistOperationGate = PlaylistOperationGate(),
    maintenance: DatabaseMaintenance? = db?.let { DatabaseMaintenance(it) },
    private val posterHosts: com.nova.iptv.data.remote.PosterHostHealthStore? = null,
    playlistDao: PlaylistDao? = db?.playlists(),
) : PlaylistRepository {
    private val dbInstance: NovaDatabase? = db
    private val db: NovaDatabase get() = checkNotNull(dbInstance) { "NovaDatabase is required" }
    private val pDao: PlaylistDao = playlistDao ?: dbInstance?.playlists() ?: error("PlaylistDao is required")
    private val settingsInstance: SettingsRepository? = settings
    private val settings: SettingsRepository get() = checkNotNull(settingsInstance) { "SettingsRepository is required" }
    private val recordingRepositoryInstance: RecordingRepository? = recordingRepository
    private val recordingRepository: RecordingRepository get() = checkNotNull(recordingRepositoryInstance) { "RecordingRepository is required" }
    private val maintenanceInstance: DatabaseMaintenance? = maintenance
    private val maintenance: DatabaseMaintenance get() = checkNotNull(maintenanceInstance) { "DatabaseMaintenance is required" }

    @Inject constructor(
        @ApplicationContext context: Context,
        db: NovaDatabase,
        vault: PasswordVault,
        settings: SettingsRepository,
        recordingRepository: RecordingRepository,
        gate: PlaylistOperationGate = PlaylistOperationGate(),
        maintenance: DatabaseMaintenance = DatabaseMaintenance(db),
        posterHosts: com.nova.iptv.data.remote.PosterHostHealthStore? = null,
    ) : this(db, vault, settings, recordingRepository, gate, maintenance, posterHosts)

    /**
     * True when a refresh should keep the stored poster: the provider still lists a poster on an
     * image server known to be down, and the stored one (looked up elsewhere) is on a live server.
     */
    private fun keepsRepairedPoster(incoming: String, stored: String?): Boolean {
        val hosts = posterHosts ?: return false
        if (stored.isNullOrBlank() || stored == incoming) return false
        return hosts.isDeadUrl(incoming) && !hosts.isDeadUrl(stored)
    }

    private val credsCache = ConcurrentHashMap<String, XtreamCreds>()
    private val macCache = ConcurrentHashMap<String, String>()
    private val scopeResolutionCache = ConcurrentHashMap<String, Flow<ScopeResolution>>()

    private fun overrideFlow(playlistId: String): Flow<Map<String, ChannelOverrideEntity>> =
        db.channelOverrides().observeByPlaylist(playlistId).map { rows -> rows.associateBy { it.channelId } }

    private suspend fun overrideMap(playlistId: String): Map<String, ChannelOverrideEntity> =
        db.channelOverrides().byPlaylist(playlistId).associateBy { it.channelId }

    private fun resolvedChannel(
        row: ChannelEntity,
        overrides: Map<String, ChannelOverrideEntity>,
        creds: XtreamCreds,
    ): Channel {
        val model = overrides[row.id]?.applyTo(row.toModel()) ?: row.toModel()
        return XtreamUrls.playable(model, creds)
    }

    private suspend fun loadCreds(playlistId: String): XtreamCreds {
        if (playlistId.isBlank()) return XtreamCreds.None
        credsCache[playlistId]?.let { return it }
        val e = pDao.byId(playlistId) ?: return XtreamCreds.None
        var pass = vault.getPassword(playlistId)
        if (pass.isBlank() && e.username.isNotBlank()) {
            val sample = db.channels().byPlaylistLimited(playlistId, 8)
                .map { it.streamUrl }
                .firstNotNullOfOrNull { XtreamUrls.extractPassword(it, e.username).takeIf(String::isNotBlank) }
                .orEmpty()
            if (sample.isNotBlank()) {
                pass = sample
                vault.putPassword(playlistId, sample)
            }
        }
        val creds = XtreamUrls.creds(e.type, e.username, pass, e.url)
        credsCache[playlistId] = creds
        return creds
    }

    private fun credsFlow(playlistId: String): Flow<XtreamCreds> = kotlinx.coroutines.flow.flow {
        emit(loadCreds(playlistId))
        kotlinx.coroutines.awaitCancellation()
    }

    private fun mapPlaylistEntity(e: PlaylistEntity): Playlist {
        val model = e.toModel()
        return if (model.type == PlaylistType.STALKER) {
            val mac = macCache.computeIfAbsent(model.id) { id ->
                vault.getMac(id).ifBlank { model.username }
            }
            model.copy(resolvedMac = mac)
        } else {
            model
        }
    }

    override fun playlists(): Flow<List<Playlist>> =
        pDao.observeAll().map { list -> list.map { e -> mapPlaylistEntity(e) } }

    override fun enabledPlaylists(): Flow<List<Playlist>> =
        playlists().map { rows -> rows.filter(Playlist::enabled) }

    override fun libraries(): Flow<List<PlaylistLibrary>> = combine(
        db.playlistLibraries().observeAll(),
        db.playlistLibraries().observeAllMemberships(),
    ) { libraries, memberships ->
        val byLibrary = memberships.groupBy { it.libraryId }
        libraries.map { library ->
            PlaylistLibrary(
                id = library.id,
                name = library.name,
                playlistIds = byLibrary[library.id].orEmpty()
                    .sortedBy { it.position }
                    .map { it.playlistId },
            )
        }
    }

    override fun browsingScopes(): Flow<List<BrowsingScope>> = combine(
        enabledPlaylists(),
        libraries(),
    ) { playlists, libraries ->
        val enabledIds = playlists.mapTo(linkedSetOf(), Playlist::id)
        playlists.map { source ->
            BrowsingScope(source.id, source.name, library = false, sourceCount = 1)
        } + libraries.mapNotNull { library ->
            val count = library.playlistIds.count(enabledIds::contains)
            if (count == 0) null else BrowsingScope(
                id = BrowsingScopeId.library(library.id),
                name = library.name,
                library = true,
                sourceCount = count,
            )
        }
    }

    private fun scopePlaylists(scopeId: String): Flow<List<Playlist>> {
        val libraryId = BrowsingScopeId.libraryId(scopeId)
        return if (libraryId == null) {
            playlists().map { rows -> rows.filter { it.id == scopeId && it.enabled } }
        } else {
            db.playlistLibraries().observeEnabledSources(libraryId).map { rows -> rows.map { it.toModel() } }
        }
    }

    private fun <T> mergeScopeLists(
        scopeId: String,
        source: (String) -> Flow<List<T>>,
    ): Flow<List<T>> = scopePlaylists(scopeId).flatMapLatest { playlists ->
        val flows = playlists.map { source(it.id) }
        if (flows.isEmpty()) kotlinx.coroutines.flow.flowOf(emptyList())
        else combine(flows) { values -> values.flatMap { it } }
    }

    private fun singleChannels(playlistId: String): Flow<List<Channel>> = combine(
        db.channels().observeByPlaylist(playlistId),
        overrideFlow(playlistId),
        credsFlow(playlistId),
    ) { rows, overrides, creds ->
        rows.map { resolvedChannel(it, overrides, creds) }
    }

    internal data class ScopeResolution(
        val overrides: Map<String, ChannelOverrideEntity>,
        val credentials: Map<String, XtreamCreds>,
    )

    private fun scopeResolution(sources: List<Playlist>): Flow<ScopeResolution> {
        val flows = sources.map { source ->
            combine(overrideFlow(source.id), credsFlow(source.id)) { overrides, credentials ->
                Triple(source.id, overrides, credentials)
            }
        }
        return if (flows.isEmpty()) {
            kotlinx.coroutines.flow.flowOf(ScopeResolution(emptyMap(), emptyMap()))
        } else {
            combine(flows) { values ->
                ScopeResolution(
                    overrides = values.flatMap { it.second.values }.associateBy(ChannelOverrideEntity::channelId),
                    credentials = values.associate { it.first to it.third },
                )
            }
        }
    }

    internal fun cachedScopeResolution(sources: List<Playlist>): Flow<ScopeResolution> {
        val key = sources.joinToString(";") { "${it.id}:${it.enabled}:${it.username}:${it.url}" }
        return scopeResolutionCache.computeIfAbsent(key) {
            scopeResolution(sources)
        }
    }

    private fun channelScopeClause(scopeId: String): Pair<String, List<Any>> {
        val libraryId = BrowsingScopeId.libraryId(scopeId)
        return if (libraryId == null) {
            "c.playlistId = ?" to listOf(scopeId)
        } else {
            """c.playlistId IN (
                SELECT s.playlistId FROM playlist_library_sources s
                INNER JOIN playlists p ON p.id = s.playlistId
                WHERE s.libraryId = ? AND p.enabled = 1
            )""".trimIndent() to listOf(libraryId)
        }
    }

    override fun channels(playlistId: String): Flow<List<Channel>> =
        if (playlistId.isBlank()) kotlinx.coroutines.flow.flowOf(emptyList())
        else mergeScopeLists(playlistId, ::singleChannels)

    override fun channelsByGroup(playlistId: String, group: String): Flow<List<Channel>> =
        if (playlistId.isBlank()) kotlinx.coroutines.flow.flowOf(emptyList())
        else mergeScopeLists(playlistId) { sourceId ->
            combine(
                db.channels().observeByGroup(sourceId, group),
                overrideFlow(sourceId),
                credsFlow(sourceId),
            ) { rows, overrides, creds -> rows.map { resolvedChannel(it, overrides, creds) } }
        }

    override fun pagedChannels(playlistId: String, groupId: String, query: String, sort: CatalogSort): Flow<PagingData<Channel>> {
        if (playlistId.isBlank()) return kotlinx.coroutines.flow.flowOf(PagingData.empty())
        return scopePlaylists(playlistId).flatMapLatest { sources ->
            if (sources.isEmpty()) return@flatMapLatest kotlinx.coroutines.flow.flowOf(PagingData.empty())
            val effectiveName = "COALESCE(NULLIF(o.displayName, ''), c.name)"
            val effectiveGroup = "COALESCE(NULLIF(o.customGroupName, ''), c.groupName)"
            val (scopeClause, scopeArgs) = channelScopeClause(playlistId)
            val args = scopeArgs.toMutableList()
            val search = channelSearchClause(query, includeGroups = false)
            val sql = if (groupId == "recent") {
                args.addAll(search.args)
                val order = when (sort) {
                    CatalogSort.PROVIDER -> "h.atMs DESC"
                    CatalogSort.TITLE -> "$effectiveName COLLATE NOCASE, h.atMs DESC"
                    CatalogSort.NEWEST -> "c.number, $effectiveName COLLATE NOCASE"
                }
                """
                    SELECT c.* FROM channels c
                    INNER JOIN watch_history h ON h.refId = c.id
                    LEFT JOIN channel_overrides o ON o.channelId = c.id
                    WHERE $scopeClause AND c.hidden = 0 AND h.kind = 'LIVE'
                    ${search.sql}
                    ORDER BY $order
                """.trimIndent()
            } else {
                val filter = when {
                    groupId == "favorites" -> "AND c.favorite = 1"
                    groupId.startsWith("g:") -> {
                        args += groupId.removePrefix("g:")
                        "AND $effectiveGroup = ?"
                    }
                    else -> ""
                }
                args.addAll(search.args)
                val sourceOrder = BrowsingScopeId.libraryId(playlistId)?.let {
                    "(SELECT position FROM playlist_library_sources WHERE libraryId = ? AND playlistId = c.playlistId), "
                }.orEmpty()
                if (sourceOrder.isNotEmpty()) args += BrowsingScopeId.libraryId(playlistId)!!
                val order = when (sort) {
                    CatalogSort.PROVIDER -> "$sourceOrder c.userOrder, c.number, $effectiveName"
                    CatalogSort.TITLE -> "$effectiveName COLLATE NOCASE, $sourceOrder c.userOrder"
                    CatalogSort.NEWEST -> "c.number, $effectiveName COLLATE NOCASE, $sourceOrder c.userOrder"
                }
                """
                    SELECT c.* FROM channels c
                    LEFT JOIN channel_overrides o ON o.channelId = c.id
                    WHERE $scopeClause AND c.hidden = 0 $filter ${search.sql}
                    ORDER BY $order
                """.trimIndent()
            }
            LiveResolvedPaging.flow(
                config = PlaylistPagingPolicy.channelConfig(),
                resolution = cachedScopeResolution(sources),
                sourceFactory = { db.channels().pagingSource(SimpleSQLiteQuery(sql, args.toTypedArray())) },
            ) { row, resolution ->
                resolvedChannel(
                    row,
                    resolution.overrides,
                    resolution.credentials[row.playlistId] ?: XtreamCreds.None,
                )
            }
        }
    }

    override fun editableChannels(
        playlistId: String,
        query: String,
        filter: ChannelEditorFilter,
    ): Flow<PagingData<ChannelEditorItem>> {
        if (playlistId.isBlank()) return kotlinx.coroutines.flow.flowOf(PagingData.empty())
        val args = mutableListOf<Any>(playlistId)
        val visibilityClause = when (filter) {
            ChannelEditorFilter.ALL -> ""
            ChannelEditorFilter.VISIBLE -> "AND c.hidden = 0"
            ChannelEditorFilter.HIDDEN -> "AND c.hidden = 1"
        }
        val search = channelSearchClause(query, includeGroups = true)
        args.addAll(search.args)
        val sql = """
            SELECT c.* FROM channels c
            LEFT JOIN channel_overrides o ON o.channelId = c.id
            WHERE c.playlistId = ? $visibilityClause ${search.sql}
            ORDER BY COALESCE(NULLIF(o.customGroupName, ''), c.groupName) COLLATE NOCASE,
                COALESCE(NULLIF(o.displayName, ''), c.name) COLLATE NOCASE
        """.trimIndent()
        return Pager(
            PagingConfig(
                pageSize = 60,
                initialLoadSize = 120,
                prefetchDistance = 40,
                enablePlaceholders = false,
            ),
        ) { db.channels().pagingSource(SimpleSQLiteQuery(sql, args.toTypedArray())) }.flow.map { page ->
            val overrides = overrideFlow(playlistId).first()
            val creds = credsFlow(playlistId).first()
            page.map { row ->
                val override = overrides[row.id]
                ChannelEditorItem(
                    channel = resolvedChannel(row, overrides, creds),
                    providerName = row.name,
                    providerGroupName = row.groupName,
                    providerNumber = row.number,
                    nameOverridden = override?.displayName?.isNotBlank() == true,
                    groupOverridden = override?.customGroupName?.isNotBlank() == true,
                    numberOverridden = override?.customNumber != null,
                )
            }
        }
    }

    override suspend fun editableChannelIds(
        playlistId: String,
        query: String,
        filter: ChannelEditorFilter,
    ): Set<String> {
        if (playlistId.isBlank()) return emptySet()
        val args = mutableListOf<Any>(playlistId)
        val visibilityClause = when (filter) {
            ChannelEditorFilter.ALL -> ""
            ChannelEditorFilter.VISIBLE -> "AND c.hidden = 0"
            ChannelEditorFilter.HIDDEN -> "AND c.hidden = 1"
        }
        val search = channelSearchClause(query, includeGroups = true)
        args.addAll(search.args)
        val sql = """
            SELECT c.id FROM channels c
            LEFT JOIN channel_overrides o ON o.channelId = c.id
            WHERE c.playlistId = ? $visibilityClause ${search.sql}
        """.trimIndent()
        return db.channels().queryIds(SimpleSQLiteQuery(sql, args.toTypedArray())).toSet()
    }

    override fun favorites(playlistId: String): Flow<List<Channel>> =
        if (playlistId.isBlank()) kotlinx.coroutines.flow.flowOf(emptyList())
        else mergeScopeLists(playlistId) { sourceId ->
            combine(
                db.channels().observeFavorites(sourceId),
                overrideFlow(sourceId),
                credsFlow(sourceId),
            ) { rows, overrides, creds -> rows.map { resolvedChannel(it, overrides, creds) } }
        }

    override fun groups(playlistId: String): Flow<List<String>> =
        if (playlistId.isBlank()) kotlinx.coroutines.flow.flowOf(emptyList())
        else mergeScopeLists(playlistId, db.channels()::observeGroups).map { it.distinct() }

    override fun channelGroups(playlistId: String): Flow<List<CatalogGroup>> =
        if (playlistId.isBlank()) kotlinx.coroutines.flow.flowOf(emptyList())
        else mergeScopeLists(playlistId) { sourceId ->
            db.channels().observeGroupCounts(sourceId).map { rows -> rows.map { CatalogGroup(it.name, it.count) } }
        }.map { groups ->
            groups.groupBy(CatalogGroup::name).map { (name, rows) -> CatalogGroup(name, rows.sumOf { it.count }) }
        }

    override fun channelCount(playlistId: String): Flow<Int> =
        if (playlistId.isBlank()) kotlinx.coroutines.flow.flowOf(0)
        else scopePlaylists(playlistId).flatMapLatest { sources ->
            val flows = sources.map { db.channels().observeCount(it.id) }
            if (flows.isEmpty()) kotlinx.coroutines.flow.flowOf(0) else combine(flows) { it.sum() }
        }

    override fun favoriteCount(playlistId: String): Flow<Int> =
        if (playlistId.isBlank()) kotlinx.coroutines.flow.flowOf(0)
        else scopePlaylists(playlistId).flatMapLatest { sources ->
            val flows = sources.map { db.channels().observeFavoriteCount(it.id) }
            if (flows.isEmpty()) kotlinx.coroutines.flow.flowOf(0) else combine(flows) { it.sum() }
        }

    override fun recentChannelCount(playlistId: String): Flow<Int> =
        if (playlistId.isBlank()) kotlinx.coroutines.flow.flowOf(0)
        else scopePlaylists(playlistId).flatMapLatest { sources ->
            val flows = sources.map { db.channels().observeRecentCount(it.id) }
            if (flows.isEmpty()) kotlinx.coroutines.flow.flowOf(0) else combine(flows) { it.sum() }
        }

    override fun vod(playlistId: String, kind: String): Flow<List<VodItem>> =
        if (playlistId.isBlank()) kotlinx.coroutines.flow.flowOf(emptyList())
        else mergeScopeLists(playlistId) { sourceId ->
            combine(db.vod().observe(sourceId, kind), credsFlow(sourceId)) { rows, creds ->
                rows.map { XtreamUrls.playable(it.toModel(), creds) }
            }
        // Large Xtream catalogs can contain tens of thousands of rows. Room
        // delivers the rows off-main, but combine executes this URL/model
        // transformation in the collector context unless it is shifted here.
        }.flowOn(Dispatchers.Default)

    override fun pagedVod(
        playlistId: String,
        kind: String,
        genre: String?,
        continueWatching: Boolean,
        watchlist: Boolean,
        query: String,
        sort: CatalogSort,
        stablePositions: Boolean,
        invalidationGate: PagingInvalidationGate?,
    ): Flow<PagingData<VodItem>> = pagedVodFlow(
        invalidationGate = invalidationGate,
        playlistId = playlistId,
        kind = kind,
        genre = genre,
        continueWatching = continueWatching,
        watchlistOnly = watchlist,
        query = query,
        sort = sort,
        stablePositions = stablePositions,
    )

    override fun pagedWatchlist(
        playlistId: String,
        query: String,
        sort: CatalogSort,
    ): Flow<PagingData<VodItem>> = pagedVodFlow(
        playlistId = playlistId,
        kind = null,
        genre = null,
        continueWatching = false,
        watchlistOnly = true,
        query = query,
        sort = sort,
    )

    /**
     * Shared tail for [pagedVod] and [pagedWatchlist]: scope to the active playlists (or library),
     * build the statement with [VodPageQuery], page it, then make each row playable with its own
     * source's credentials. Credentials are resolved per page, not per row, so one page costs one
     * vault read per source.
     */
    private fun pagedVodFlow(
        playlistId: String,
        kind: String?,
        genre: String?,
        continueWatching: Boolean,
        watchlistOnly: Boolean,
        query: String,
        sort: CatalogSort,
        stablePositions: Boolean = false,
        invalidationGate: PagingInvalidationGate? = null,
    ): Flow<PagingData<VodItem>> {
        if (playlistId.isBlank()) return kotlinx.coroutines.flow.flowOf(PagingData.empty())
        return scopePlaylists(playlistId).flatMapLatest { sources ->
            if (sources.isEmpty()) return@flatMapLatest kotlinx.coroutines.flow.flowOf(PagingData.empty())
            val pageQuery = VodPageQuery.build(
                scopeId = playlistId,
                kind = kind,
                genre = genre,
                continueWatching = continueWatching,
                watchlistOnly = watchlistOnly,
                query = query,
                sort = sort,
            )
            LiveResolvedPaging.flow(
                config = PlaylistPagingPolicy.vodConfig(placeholders = stablePositions),
                resolution = cachedScopeResolution(sources),
                sourceFactory = {
                    val source = db.vod().pagingSource(SimpleSQLiteQuery(pageQuery.sql, pageQuery.args.toTypedArray()))
                    invalidationGate?.wrap(source) ?: source
                },
            ) { row, resolution ->
                XtreamUrls.playable(
                    row.toModel(),
                    resolution.credentials[row.playlistId] ?: XtreamCreds.None,
                )
            }
        }
    }

    override fun vodGroups(playlistId: String, kind: String): Flow<List<CatalogGroup>> =
        if (playlistId.isBlank()) kotlinx.coroutines.flow.flowOf(emptyList())
        else mergeScopeLists(playlistId) { sourceId ->
            db.vod().observeGroupCounts(sourceId, kind).map { groups ->
                groups.map { CatalogGroup(it.name, it.count) }
            }
        }.map { groups ->
            groups.groupBy(CatalogGroup::name).map { (name, rows) -> CatalogGroup(name, rows.sumOf { it.count }) }
        }

    override fun vodCount(playlistId: String, kind: String): Flow<Int> =
        if (playlistId.isBlank()) kotlinx.coroutines.flow.flowOf(0)
        else scopePlaylists(playlistId).flatMapLatest { sources ->
            val flows = sources.map { db.vod().observeCount(it.id, kind) }
            if (flows.isEmpty()) kotlinx.coroutines.flow.flowOf(0) else combine(flows) { it.sum() }
        }

    /**
     * One spotlight title for the mobile Home hero: the newest rows that have artwork, preferring a
     * provider rating. Deterministic (no shuffle), one LIMIT-bounded query per source, and `null`
     * when the scope has nothing usable so the caller can fall back to the live slide.
     */
    override suspend fun heroVod(playlistId: String, kind: String, minRating: Float, candidates: Int): VodItem? {
        if (playlistId.isBlank()) return null
        val sources = scopePlaylists(playlistId).first()
        if (sources.isEmpty()) return null
        val credentials = scopeResolution(sources).first().credentials
        val rows = sources.flatMap { source -> db.vod().recentWithPoster(source.id, kind, candidates) }
        if (rows.isEmpty()) return null
        val ranked = rows.sortedByDescending { it.rating.toFloatOrNull() ?: 0f }
        val pick = ranked.firstOrNull { (it.rating.toFloatOrNull() ?: 0f) >= minRating } ?: ranked.first()
        return XtreamUrls.playable(pick.toModel(), credentials[pick.playlistId] ?: XtreamCreds.None)
    }

    override suspend fun newFromProviderSources(playlistId: String, perKind: Int): List<com.nova.iptv.domain.smart.NewFromProvider.Source> {
        if (playlistId.isBlank() || perKind <= 0) return emptyList()
        val sources = scopePlaylists(playlistId).first()
        if (sources.isEmpty()) return emptyList()
        val credentials = scopeResolution(sources).first().credentials
        return sources.map { source ->
            val rows = db.vod().newestAdded(source.id, VOD_KIND_MOVIE, perKind) +
                db.vod().newestAdded(source.id, VOD_KIND_SERIES, perKind)
            val commonest = db.vod().commonestAddedStamp(source.id)
            val bulk = commonest?.let {
                com.nova.iptv.domain.smart.NewFromProvider.bulkStamp(it.stampMs, it.count, db.vod().countForPlaylist(source.id))
            }
            val creds = credentials[source.id] ?: XtreamCreds.None
            com.nova.iptv.domain.smart.NewFromProvider.Source(
                items = rows.map { XtreamUrls.playable(it.toModel(), creds) },
                bulkStampMs = bulk,
            )
        }
    }

    private val genreIdfCache = java.util.concurrent.ConcurrentHashMap<String, Map<String, Double>>()

    override suspend fun similarVod(item: VodItem, limit: Int): List<VodItem> {
        if (item.playlistId.isBlank() || limit <= 0) return emptyList()
        val creds = loadCreds(item.playlistId)
        val semanticGenres = item.metadataGenres
        if (semanticGenres.isNotEmpty()) {
            val cacheKey = "${item.playlistId}_${item.kind.name}"
            var idfMap = genreIdfCache[cacheKey]
            if (idfMap == null) {
                val csvList = db.vod().getAllMetadataGenresCsv(item.playlistId, item.kind.name)
                val df = mutableMapOf<String, Int>()
                var total = 0
                csvList.forEach { csv ->
                    if (csv.isNotBlank()) {
                        total++
                        csv.split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct().forEach {
                            df[it] = (df[it] ?: 0) + 1
                        }
                    }
                }
                val newIdf = mutableMapOf<String, Double>()
                for ((genre, count) in df) {
                    newIdf[genre] = kotlin.math.ln(1.0 + total.toDouble() / count.toDouble())
                }
                newIdf[GENRE_COVERAGE_KEY] = if (csvList.isEmpty()) 0.0 else total.toDouble() / csvList.size
                idfMap = newIdf
                genreIdfCache[cacheKey] = idfMap
            }

            val candidateLimit = 500
            val candidates = semanticGenres.take(6).flatMap { genre ->
                db.vod().candidatesByMetadataGenre(
                    playlistId = item.playlistId,
                    kind = item.kind.name,
                    genre = genre,
                    excludedId = item.id,
                    limit = candidateLimit,
                )
            }.distinctBy { it.id }.map(VodEntity::toModel)

            // Providers that only list genres for titles someone opened (their details call
            // fills it in) would make this "the titles you opened lately". Measured: 1 of
            // 66,384 movies had genres in the catalog. Below the threshold, genres are ignored.
            val coverage = idfMap[GENRE_COVERAGE_KEY] ?: 0.0
            if (candidates.isNotEmpty() && coverage >= MIN_GENRE_COVERAGE) {
                val scored = candidates.sortedWith(
                    compareByDescending<VodItem> { GenreSimilarity.score(item, it, idfMap) }
                        .thenByDescending { it.rating.toFloatOrNull() ?: 0f }
                        .thenByDescending { it.year }
                        .thenBy { it.title.lowercase() },
                )
                if (GenreSimilarity.score(item, scored.first(), idfMap) > 0.0) {
                    return SimilarTitles.distinctFilms(item, scored).take(limit).map { XtreamUrls.playable(it, creds) }
                }
            }
        }
        if (item.genresCsv.isBlank()) return emptyList()
        // Same provider category (often just a language and year bucket). Fetch a wider slice
        // than needed, drop copies of this film and duplicates, and show the best rated first
        // instead of whatever happens to come first in the category.
        val sameCategory = db.vod().similar(
            playlistId = item.playlistId,
            kind = item.kind.name,
            genresCsv = item.genresCsv,
            excludedId = item.id,
            limit = (limit * 8).coerceAtMost(CATEGORY_POOL),
        ).map(VodEntity::toModel)
        return SimilarTitles.distinctFilms(item, sameCategory)
            .sortedByDescending { it.rating.toFloatOrNull() ?: 0f }
            .take(limit)
            .map { XtreamUrls.playable(it, creds) }
    }

    override suspend fun vodByTitles(playlistId: String, kind: String, titles: List<String>, perTitle: Int): List<VodItem> {
        if (playlistId.isBlank() || titles.isEmpty()) return emptyList()
        val creds = loadCreds(playlistId)
        return titles
            .map(SimilarTitles::key)
            .filter(String::isNotBlank)
            .distinct()
            .flatMap { key ->
                val match = FtsSearchQuery.prefix(key)
                if (match.isBlank()) emptyList()
                else cancellableRunCatching { db.vod().searchFts(listOf(playlistId), kind, match, perTitle) }.getOrDefault(emptyList())
            }
            .distinctBy { it.id }
            .map { XtreamUrls.playable(it.toModel(), creds) }
            .toList()
    }

    private fun posterCandidateFilter(playlistId: String, deadHostPrefixes: List<String>): Pair<String, List<Any>> {
        val args = ArrayList<Any>()
        val conditions = ArrayList<String>()
        conditions += "posterUrl = ''"
        deadHostPrefixes.forEach { prefix ->
            conditions += "posterUrl LIKE ? ESCAPE '\\'"
            args += escapeLike(prefix) + "%"
        }
        val scope = if (playlistId.isBlank()) "" else "AND playlistId = ?"
        if (playlistId.isNotBlank()) args += playlistId
        return "WHERE (${conditions.joinToString(" OR ")}) $scope" to args
    }

    override suspend fun posterCandidates(playlistId: String, deadHostPrefixes: List<String>, limit: Int, offset: Int): List<VodItem> {
        val (where, args) = posterCandidateFilter(playlistId, deadHostPrefixes)
        val rows = db.vod().posterCandidates(
            SimpleSQLiteQuery("SELECT * FROM vod $where ORDER BY addedMs DESC, pk DESC LIMIT ? OFFSET ?", (args + limit + offset).toTypedArray()),
        )
        val creds = HashMap<String, XtreamCreds>()
        return rows.map { XtreamUrls.playable(it.toModel(), creds.getOrPut(it.playlistId) { loadCreds(it.playlistId) }) }
    }

    override suspend fun countPosterCandidates(playlistId: String, deadHostPrefixes: List<String>): Int {
        val (where, args) = posterCandidateFilter(playlistId, deadHostPrefixes)
        return db.vod().countRaw(SimpleSQLiteQuery("SELECT COUNT(*) FROM vod $where", args.toTypedArray()))
    }

    override suspend fun saveArtwork(items: List<VodItem>) {
        if (items.isEmpty()) return
        db.withTransaction {
            items.forEach { db.vod().setArtwork(it.id, it.posterUrl, it.backdropUrl, it.tmdbId, it.rating) }
        }
    }

    override suspend fun missingWithoutPoster(playlistId: String, limit: Int): List<VodItem> {
        val creds = loadCreds(playlistId)
        return db.vod().missingPosters(playlistId, limit).map { XtreamUrls.playable(it.toModel(), creds) }
    }

    override suspend fun countMissingPosters(playlistId: String): Int =
        db.vod().missingPosterCount(playlistId)

    override fun watchlistCount(playlistId: String, kind: String): Flow<Int> =
        if (playlistId.isBlank()) kotlinx.coroutines.flow.flowOf(0)
        else scopePlaylists(playlistId).flatMapLatest { sources ->
            val flows = sources.map { db.vod().observeWatchlistCount(it.id, kind) }
            if (flows.isEmpty()) kotlinx.coroutines.flow.flowOf(0) else combine(flows) { it.sum() }
        }

    override suspend fun favoriteIdsIncludingHidden(playlistId: String): List<String> =
        if (playlistId.isBlank()) emptyList() else db.channels().favoriteIdsIncludingHidden(playlistId)

    override suspend fun watchlistIds(playlistId: String): List<String> =
        if (playlistId.isBlank()) emptyList() else db.vod().watchlistIds(playlistId)

    private fun escapeLike(value: String): String = value
        .replace("\\", "\\\\")
        .replace("%", "\\%")
        .replace("_", "\\_")

    private fun channelSearchClause(
        rawQuery: String,
        includeGroups: Boolean,
    ): SearchClause {
        val trimmed = rawQuery.trim()
        if (trimmed.isBlank()) return SearchClause()
        val fts = FtsSearchQuery.prefix(trimmed)
        if (fts.isBlank()) return SearchClause(sql = "AND 0")

        val ftsTarget = if (includeGroups) "channel_fts" else "name"
        val overrideCondition = if (includeGroups) {
            """
            displayName LIKE ? ESCAPE '\' COLLATE NOCASE
            OR customGroupName LIKE ? ESCAPE '\' COLLATE NOCASE
            """.trimIndent()
        } else {
            """displayName LIKE ? ESCAPE '\' COLLATE NOCASE"""
        }
        val like = "%${escapeLike(trimmed)}%"
        return SearchClause(
            sql = """
                AND (
                    c.pk IN (SELECT rowid FROM channel_fts WHERE $ftsTarget MATCH ?)
                    OR c.id IN (
                        SELECT channelId FROM channel_overrides
                        WHERE ($overrideCondition)
                    )
                )
            """.trimIndent(),
            args = buildList {
                add(fts)
                add(like)
                if (includeGroups) add(like)
            },
        )
    }

    override fun episodes(seriesId: String): Flow<List<Episode>> = flow {
        val vod = db.vod().byId(seriesId)
        val creds = loadCreds(vod?.playlistId.orEmpty())
        db.episodes().observe(seriesId).collect { rows ->
            emit(rows.map { XtreamUrls.playable(it.toModel(), creds) })
        }
    }.flowOn(Dispatchers.IO)

    override fun history(limit: Int): Flow<List<WatchHistory>> =
        db.history().observeRecent(limit).map { it.map { e -> e.toModel() } }

    override fun continueWatchingHistory(limit: Int): Flow<List<WatchHistory>> =
        db.history().observeContinueWatching(limit).map { it.map { e -> e.toModel() } }

    override fun recentChannels(playlistId: String): Flow<List<Channel>> =
        if (playlistId.isBlank()) kotlinx.coroutines.flow.flowOf(emptyList())
        else mergeScopeLists(playlistId) { sourceId ->
            combine(
                db.history().observeRecentChannels(sourceId),
                overrideFlow(sourceId),
                credsFlow(sourceId),
            ) { rows, overrides, creds -> rows.map { resolvedChannel(it, overrides, creds) } }
        }

    /**
     * Global catalog search across the three user-facing categories.
     *
     * The rules that keep this instant as the catalog grows:
     *
     * 1. **Lane queries.** Each category runs a small, fixed number of index-driven statements
     *    (FTS by name, FTS by group, user overrides) instead of one statement that OR-s the same
     *    predicates together. The OR/`UNION` form is what let SQLite fall back to catalog sweeps.
     * 2. **Scope-wide.** One statement covers every playlist in the browsing scope through
     *    `playlistId IN (...)`, so a five-source library costs the same as a single playlist
     *    instead of five round trips per lane.
     * 3. **Progressive emission.** Live TV is emitted before the VOD lanes run, so the first
     *    rail paints in a few milliseconds while the other categories fill in behind it.
     * 4. **Bounded.** Every lane has a LIMIT; no statement materialises an unbounded result set.
     * 5. **No EPG.** Programme rows are searched only from the guide, never from catalog search.
     */
    override fun searchAll(
        playlistId: String,
        query: String,
        perCategoryLimit: Int,
    ): Flow<List<SearchHit>> {
        if (playlistId.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        return scopePlaylists(playlistId).flatMapLatest { sources ->
            flow {
                val match = FtsSearchQuery.prefix(query)
                if (match.isBlank() || sources.isEmpty()) {
                    emit(emptyList())
                    return@flow
                }
                val scopeIds = sources.map(Playlist::id)
                val escaped = escapeLike(query.trim())
                val hits = ArrayList<SearchHit>(perCategoryLimit * CATEGORY_COUNT)
                hits += liveHitLane(scopeIds, match, escaped, perCategoryLimit)
                emit(hits.toList())
                hits += vodHitLane(scopeIds, VOD_KIND_MOVIE, match, perCategoryLimit)
                emit(hits.toList())
                hits += vodHitLane(scopeIds, VOD_KIND_SERIES, match, perCategoryLimit)
                emit(hits.toList())
            }.flowOn(Dispatchers.IO)
        }
    }

    override fun searchCategory(
        playlistId: String,
        query: String,
        category: String,
        limit: Int,
    ): Flow<List<SearchHit>> {
        if (playlistId.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        return scopePlaylists(playlistId).flatMapLatest { sources ->
            flow {
                val match = FtsSearchQuery.prefix(query)
                if (match.isBlank() || sources.isEmpty()) {
                    emit(emptyList())
                    return@flow
                }
                val scopeIds = sources.map(Playlist::id)
                val escaped = escapeLike(query.trim())
                emit(
                    when (category) {
                        CATEGORY_LIVE -> liveHitLane(scopeIds, match, escaped, limit)
                        CATEGORY_MOVIE -> vodHitLane(scopeIds, VOD_KIND_MOVIE, match, limit)
                        else -> vodHitLane(scopeIds, VOD_KIND_SERIES, match, limit)
                    },
                )
            }.flowOn(Dispatchers.IO)
        }
    }

    /**
     * Paged feed behind "See all" on a category rail.
     *
     * Runs the same FTS lane as the preview, but streams it through Paging 3 (Room appends
     * `LIMIT`/`OFFSET` to the raw lane SQL) instead of loading hundreds of rows at once. The
     * lane stays a pure FTS match so every page remains an index probe whose cost depends on
     * the number of matches rather than on the size of the catalog. Local renames/custom groups
     * are merged into the preview rails; see the ranking note in [liveHitLane].
     */
    override fun searchCategoryPaged(
        playlistId: String,
        query: String,
        category: String,
    ): Flow<PagingData<SearchHit>> {
        if (playlistId.isBlank()) return kotlinx.coroutines.flow.flowOf(PagingData.empty())
        return scopePlaylists(playlistId).flatMapLatest { sources ->
            val match = FtsSearchQuery.prefix(query)
            val scopeIds = sources.map(Playlist::id)
            if (match.isBlank() || scopeIds.isEmpty()) {
                return@flatMapLatest kotlinx.coroutines.flow.flowOf(PagingData.empty())
            }
            val placeholders = scopeIds.joinToString(",") { "?" }
            val config = PagingConfig(
                pageSize = SEARCH_PAGE_SIZE,
                initialLoadSize = SEARCH_PAGE_SIZE,
                prefetchDistance = SEARCH_PAGE_SIZE,
                enablePlaceholders = false,
            )
            if (category == CATEGORY_LIVE) {
                val s = settings.settings.value
                val (parentalClause, parentalArgs) = ParentalSearchPolicy.channelWhereClause(
                    parentalEnabled = s.parentalEnabled,
                    lockedGroups = s.lockedGroups,
                )
                val sql = """
                    SELECT c.* FROM channels c
                    LEFT JOIN channel_overrides o ON o.channelId = c.id
                    WHERE c.pk IN (SELECT rowid FROM channel_fts WHERE channel_fts MATCH ?)
                      AND c.playlistId IN ($placeholders)
                      AND c.hidden = 0
                      $parentalClause
                    ORDER BY c.favorite DESC, c.userOrder, c.number, c.name, c.pk
                """.trimIndent()
                val args = arrayOf<Any>(match, *scopeIds.toTypedArray(), *parentalArgs.toTypedArray())
                val overrides = scopeResolution(sources).first().overrides
                Pager(config) {
                    db.channels().pagingSource(SimpleSQLiteQuery(sql, args))
                }.flow.map { page -> page.map { row -> channelHit(row, overrides) } }
            } else {
                val kind = if (category == CATEGORY_MOVIE) VOD_KIND_MOVIE else VOD_KIND_SERIES
                val s = settings.settings.value
                val (vodParentalClause, vodParentalArgs) = ParentalSearchPolicy.vodWhereClause(
                    parentalEnabled = s.parentalEnabled,
                    lockedGroups = s.lockedGroups,
                    tableAlias = "v",
                )
                val sql = """
                    SELECT v.* FROM vod v
                    WHERE v.pk IN (SELECT rowid FROM vod_fts WHERE title MATCH ?)
                      AND v.playlistId IN ($placeholders)
                      AND v.kind = ?
                      $vodParentalClause
                    ORDER BY v.title COLLATE NOCASE, v.pk
                """.trimIndent()
                val args = arrayOf<Any>(
                    match,
                    *scopeIds.toTypedArray(),
                    kind,
                    *vodParentalArgs.toTypedArray(),
                )
                Pager(config) {
                    db.vod().pagingSource(SimpleSQLiteQuery(sql, args))
                }.flow.map { page ->
                    page.map { row ->
                        SearchHit(category, row.id, row.title, row.year.toString(), row.posterUrl)
                    }
                }
            }
        }
    }

    /**
     * Live-TV lane merge. Rank order is explicit and never left to SQLite:
     * provider name matches, then the user's own renames/groups, then provider group matches.
     */
    private suspend fun liveHitLane(
        scopeIds: List<String>,
        match: String,
        escapedLike: String,
        limit: Int = SEARCH_PREVIEW_LIMIT,
    ): List<SearchHit> {
        val byName = db.channels().searchFtsByName(scopeIds, match, limit)
        val overrideIds = db.channelOverrides().searchIds(
            playlistIds = scopeIds,
            like = "%$escapedLike%",
            limit = SEARCH_OVERRIDE_LIMIT,
        )
        val byOverride = if (overrideIds.isEmpty()) {
            emptyList()
        } else {
            // `byIds` is scope-agnostic, so re-apply visibility and the browsing scope here.
            val scope = scopeIds.toHashSet()
            db.channels().byIds(overrideIds).filterNot { it.hidden || it.playlistId !in scope }
        }
        val byGroup = db.channels().searchFtsByGroup(scopeIds, match, SEARCH_LIVE_GROUP_LIMIT)
        val merged = LinkedHashMap<String, ChannelEntity>(limit.coerceAtLeast(1))
        for (row in byName) merged.putIfAbsent(row.id, row)
        for (row in byOverride) merged.putIfAbsent(row.id, row)
        for (row in byGroup) merged.putIfAbsent(row.id, row)
        val candidates = merged.values.toList()
        if (candidates.isEmpty()) return emptyList()
        val overrides = db.channelOverrides()
            .byChannelIds(candidates.map(ChannelEntity::id))
            .associateBy(ChannelOverrideEntity::channelId)
        val s = settings.settings.value
        val allowed = candidates.filter { row ->
            val effectiveGroup = ParentalSearchPolicy.effectiveGroup(overrides[row.id]?.customGroupName, row.groupName)
            ParentalSearchPolicy.isChannelAllowed(
                parentalEnabled = s.parentalEnabled,
                channelLocked = row.locked,
                effectiveGroup = effectiveGroup,
                lockedGroups = s.lockedGroups,
            )
        }.take(limit)
        return allowed.map { channelHit(it, overrides) }
    }

    private suspend fun vodHitLane(
        scopeIds: List<String>,
        kind: String,
        match: String,
        limit: Int = SEARCH_PREVIEW_LIMIT,
    ): List<SearchHit> {
        if (scopeIds.isEmpty()) return emptyList()
        val s = settings.settings.value
        val (vodParentalClause, vodParentalArgs) = ParentalSearchPolicy.vodWhereClause(
            parentalEnabled = s.parentalEnabled,
            lockedGroups = s.lockedGroups,
            tableAlias = "v",
        )
        val rows = if (vodParentalClause.isEmpty()) {
            db.vod().searchFts(scopeIds, kind, match, limit)
        } else {
            val placeholders = scopeIds.joinToString(",") { "?" }
            val sql = """
                SELECT v.* FROM vod v
                WHERE v.pk IN (SELECT rowid FROM vod_fts WHERE title MATCH ?)
                  AND v.playlistId IN ($placeholders)
                  AND v.kind = ?
                  $vodParentalClause
                ORDER BY v.title COLLATE NOCASE, v.pk
                LIMIT ?
            """.trimIndent()
            val args = arrayOf<Any>(
                match,
                *scopeIds.toTypedArray(),
                kind,
                *vodParentalArgs.toTypedArray(),
                limit,
            )
            db.vod().searchRaw(SimpleSQLiteQuery(sql, args))
        }
        return rows.map { row ->
            SearchHit(
                kind.lowercase(),
                row.id,
                row.title,
                // Providers that leave the year unset showed "0" under every title.
                row.year.takeIf { it > 0 }?.toString().orEmpty(),
                row.posterUrl,
            )
        }
    }

    override suspend fun smartVodHits(
        playlistId: String,
        kind: String,
        keyword: String,
        genreTokens: Set<String>,
        yearRange: IntRange?,
        limit: Int,
    ): List<SearchHit> = withContext(Dispatchers.IO) {
        val sources = scopePlaylists(playlistId).first()
        if (sources.isEmpty() || (keyword.isBlank() && genreTokens.isEmpty() && yearRange == null)) {
            return@withContext emptyList()
        }
        val scopeIds = sources.map(Playlist::id)
        val s = settings.settings.value
        val (parentalClause, parentalArgs) = ParentalSearchPolicy.vodWhereClause(
            parentalEnabled = s.parentalEnabled,
            lockedGroups = s.lockedGroups,
            tableAlias = "v",
        )
        val clauses = ArrayList<String>()
        val args = ArrayList<Any>()
        val match = FtsSearchQuery.prefix(keyword)
        if (match.isNotBlank()) {
            clauses += "v.pk IN (SELECT rowid FROM vod_fts WHERE title MATCH ?)"
            args += match
        }
        clauses += "v.playlistId IN (${scopeIds.joinToString(",") { "?" }})"
        args.addAll(scopeIds)
        clauses += "v.kind = ?"
        args += kind
        if (yearRange != null) {
            // Many providers leave `year` at 0 and put it in the title ("Heat (1995)"), so a
            // missing year falls back to "(YYYY)" in the title. Ranges are at most a decade.
            val years = yearRange.take(MAX_YEAR_PATTERNS)
            clauses += "(v.year BETWEEN ? AND ? OR (v.year = 0 AND (" +
                years.joinToString(" OR ") { "v.title LIKE ?" } + ")))"
            args += yearRange.first
            args += yearRange.last
            years.forEach { args += "%($it)%" }
        }
        // Coarse SQL pre-filter on any alias; the exact word-boundary check runs below.
        val aliases = genreTokens.flatMap { g -> SmartSearchInterpreter.genreAliases[g].orEmpty() + g }
            .map { it.lowercase(Locale.ROOT) }
            .distinct()
        if (aliases.isNotEmpty()) {
            clauses += aliases.joinToString(" OR ", prefix = "(", postfix = ")") {
                "LOWER(v.genresCsv || ',' || v.metadataGenresCsv) LIKE ? ESCAPE '\\'"
            }
            aliases.forEach { args += "%${escapeLike(it)}%" }
        }
        val sql = """
            SELECT v.* FROM vod v
            WHERE ${clauses.joinToString(" AND ")}
            $parentalClause
            ORDER BY CAST(v.rating AS REAL) DESC, v.title COLLATE NOCASE, v.pk
            LIMIT ?
        """.trimIndent()
        args.addAll(parentalArgs)
        args += limit * 4
        db.vod().searchRaw(SimpleSQLiteQuery(sql, args.toTypedArray()))
            .asSequence()
            .filter { row ->
                genreTokens.all { g ->
                    SmartSearchInterpreter.matchesGenre(g, row.genresCsv.split(',') + row.metadataGenresCsv.split(','))
                }
            }
            .take(limit)
            .map { row ->
                val year = row.year.takeIf { it > 0 } ?: TITLE_YEAR.find(row.title)?.groupValues?.get(1)?.toInt() ?: 0
                SearchHit(kind.lowercase(), row.id, row.title, if (year > 0) year.toString() else "", row.posterUrl)
            }
            .toList()
    }

    override suspend fun fuzzySearchHits(playlistId: String, query: String, limit: Int): List<SearchHit> =
        withContext(Dispatchers.IO) {
            val sources = scopePlaylists(playlistId).first()
            val words = TextSimilarity.tokens(query).filter { it.length >= 3 }
            if (sources.isEmpty() || words.isEmpty()) return@withContext emptyList()
            val scopeIds = sources.map(Playlist::id)
            // Probe with the first three letters of each word: a typo later in the word still finds
            // the title, and every probe is an FTS index lookup with a hard limit.
            val probe = words.take(3).joinToString(" OR ") { "${it.take(3)}*" }
            val scored = ArrayList<Pair<Double, SearchHit>>()
            for (hit in liveHitLane(scopeIds, probe, escapeLike(query.trim()), FUZZY_PROBE_LIMIT)) {
                scored += TextSimilarity.queryInTitle(query, hit.title) to hit
            }
            for (kind in listOf(VOD_KIND_MOVIE, VOD_KIND_SERIES)) {
                for (hit in vodHitLane(scopeIds, kind, probe, FUZZY_PROBE_LIMIT)) {
                    scored += TextSimilarity.queryInTitle(query, hit.title) to hit
                }
            }
            scored.filter { it.first >= FUZZY_MIN_SCORE }
                .sortedByDescending { it.first }
                .distinctBy { it.second.kind to it.second.id }
                .take(limit)
                .map { it.second }
        }

    /** Applies the user's local rename/group to a provider row before it becomes a search hit. */
    private fun channelHit(
        row: ChannelEntity,
        overrides: Map<String, ChannelOverrideEntity>,
    ): SearchHit {
        val channel = overrides[row.id]?.applyTo(row.toModel()) ?: row.toModel()
        return SearchHit(
            CATEGORY_LIVE,
            channel.id,
            channel.name,
            channel.groupName,
            channel.logoUrl,
            channel.logoColor,
        )
    }

    override suspend fun snapshotChannels(playlistId: String): List<Channel> {
        return scopePlaylists(playlistId).first().flatMap { source ->
            val creds = loadCreds(source.id)
            val overrides = overrideMap(source.id)
            db.channels().byPlaylist(source.id).map { resolvedChannel(it, overrides, creds) }
        }
    }

    override suspend fun snapshotChannelsLimited(playlistId: String, limit: Int): List<Channel> {
        if (limit <= 0) return emptyList()
        val result = ArrayList<Channel>(limit)
        scopePlaylists(playlistId).first().forEach { source ->
            if (result.size >= limit) return@forEach
            val creds = loadCreds(source.id)
            val overrides = overrideMap(source.id)
            db.channels().byPlaylistLimited(source.id, limit - result.size)
                .mapTo(result) { resolvedChannel(it, overrides, creds) }
        }
        return result
    }

    override suspend fun getPlaylist(id: String): Playlist? = pDao.byId(id)?.let { mapPlaylistEntity(it) }

    override suspend fun getChannel(id: String): Channel? {
        val e = db.channels().byId(id) ?: return null
        val override = db.channelOverrides().byChannelId(id)
        val model = override?.applyTo(e.toModel()) ?: e.toModel()
        return XtreamUrls.playable(model, loadCreds(e.playlistId))
    }

    override suspend fun resolveMultiViewChannel(channel: Channel): Channel {
        val stored = db.channels().byId(channel.id)
        val matchingChannel = stored?.toModel() ?: channel
        val candidates = db.channels().qualityCandidates(
            playlistId = channel.playlistId,
            group = matchingChannel.groupName,
            epgId = matchingChannel.epgId,
            nameToken = MultiViewQualityMatcher.searchToken(matchingChannel.name),
        )
            .map(ChannelEntity::toModel)
        val alternative = MultiViewQualityMatcher.bestAlternative(matchingChannel, candidates) ?: return channel
        Timber.i("Multi-view selected lower-quality sibling for %s", channel.name)
        val override = db.channelOverrides().byChannelId(alternative.id)
        return XtreamUrls.playable(override?.applyTo(alternative) ?: alternative, loadCreds(channel.playlistId))
    }

    override suspend fun getVod(id: String): VodItem? {
        val e = db.vod().byId(id) ?: return null
        return XtreamUrls.playable(e.toModel(), loadCreds(e.playlistId))
    }

    override suspend fun getEpisode(id: String): Episode? {
        val e = db.episodes().byId(id) ?: return null
        val vod = db.vod().byId(e.seriesId)
        return XtreamUrls.playable(e.toModel(), loadCreds(vod?.playlistId.orEmpty()))
    }

    override suspend fun upsertPlaylist(playlist: Playlist) {
        credsCache.remove(playlist.id)
        macCache.remove(playlist.id)
        scopeResolutionCache.clear()
        if (playlist.resolvedPassword.isNotBlank()) {
            val currentPw = vault.getPassword(playlist.id)
            if (currentPw != playlist.resolvedPassword) {
                val ok = vault.putPassword(playlist.id, playlist.resolvedPassword) &&
                    vault.getPassword(playlist.id) == playlist.resolvedPassword
                if (!ok) {
                    throw SecureStorageException("Secure credential storage is unavailable")
                }
            }
        }
        val entityToSave = if (playlist.type == PlaylistType.STALKER) {
            val mac = playlist.resolvedMac.ifBlank { playlist.username }
            if (mac.isNotBlank()) {
                val currentMac = vault.getMac(playlist.id)
                if (currentMac != mac) {
                    val ok = vault.putMac(playlist.id, mac)
                    if (!ok) {
                        throw SecureStorageException("Secure credential storage is unavailable")
                    }
                }
            }
            playlist.copy(username = "", resolvedMac = mac)
        } else {
            playlist
        }
        pDao.upsert(PlaylistEntity.from(entityToSave))
    }

    override suspend fun movePlaylist(id: String, direction: Int) {
        if (direction == 0) return
        db.withTransaction {
            val ordered = pDao.all()
            val from = ordered.indexOfFirst { it.id == id }
            if (from < 0) return@withTransaction
            val to = (from + direction.coerceIn(-1, 1)).coerceIn(0, ordered.lastIndex)
            if (from == to) return@withTransaction
            val moved = ordered.toMutableList().apply { add(to, removeAt(from)) }
            moved.forEachIndexed { index, playlist ->
                pDao.updateSortOrder(playlist.id, index)
            }
        }
    }

    override suspend fun saveLibrary(id: String?, name: String, playlistIds: List<String>): String {
        val libraryId = id?.takeIf(String::isNotBlank) ?: newId()
        val cleanName = name.trim().take(80)
        require(cleanName.isNotBlank()) { "library_name_required" }
        val existingIds = pDao.all().mapTo(hashSetOf()) { it.id }
        val members = playlistIds.distinct().filter(existingIds::contains)
        require(members.isNotEmpty()) { "library_source_required" }
        db.withTransaction {
            db.playlistLibraries().upsertLibrary(
                com.nova.iptv.data.local.entity.PlaylistLibraryEntity(libraryId, cleanName),
            )
            db.playlistLibraries().deleteSources(libraryId)
            db.playlistLibraries().insertSources(
                members.mapIndexed { index, playlistId ->
                    com.nova.iptv.data.local.entity.PlaylistLibrarySourceEntity(
                        libraryId = libraryId,
                        playlistId = playlistId,
                        position = index,
                    )
                },
            )
        }
        return libraryId
    }

    override suspend fun deleteLibrary(id: String) {
        db.playlistLibraries().deleteLibrary(id)
        val scopeId = BrowsingScopeId.library(id)
        val fallback = enabledPlaylists().first().firstOrNull()?.id.orEmpty()
        settings.update { current ->
            if (current.lastPlaylistId != scopeId) current else current.copy(
                lastPlaylistId = fallback,
                lastChannelId = "",
                lastGroup = "all",
            )
        }
    }

    override suspend fun deletePlaylist(id: String) {
        gate.withDeletionAdmission(id) {
            credsCache.remove(id)
            macCache.remove(id)
            scopeResolutionCache.clear()
            genreIdfCache.keys.removeIf { it.startsWith("$id:") || it.startsWith("${id}_") }
            val scheduledRecordings = db.recordings().byPlaylist(id)
            db.deletePlaylistRows(id)
            vault.deletePassword(id)
            vault.deleteMac(id)
            settings.clearProviderConnectionLimits(id)
            settings.clearPendingRestoreFlags(id)
            scheduledRecordings.forEach { rec -> recordingRepository.cancelScheduledTrigger(rec.id) }
            val remaining = pDao.all().firstOrNull { it.enabled }?.id.orEmpty()
            settings.update { s ->
                s.copy(
                    lastPlaylistId = if (s.lastPlaylistId == id) remaining else s.lastPlaylistId,
                    lastChannelId = if (s.lastPlaylistId == id) "" else s.lastChannelId,
                    lastGroup = if (s.lastPlaylistId == id) "all" else s.lastGroup,
                    multiViewPlaylistId = if (s.multiViewPlaylistId == id) "" else s.multiViewPlaylistId,
                    multiViewChannel1Id = if (s.multiViewPlaylistId == id) "" else s.multiViewChannel1Id,
                    multiViewChannel2Id = if (s.multiViewPlaylistId == id) "" else s.multiViewChannel2Id,
                    multiViewChannel3Id = if (s.multiViewPlaylistId == id) "" else s.multiViewChannel3Id,
                    multiViewChannel4Id = if (s.multiViewPlaylistId == id) "" else s.multiViewChannel4Id,
                )
            }
        }
    }

    override suspend fun saveImported(
        playlist: Playlist,
        channels: List<Channel>,
        vod: List<VodItem>,
        episodes: List<Episode>,
        plaintextPassword: String,
        replaceVod: Boolean,
        isNew: Boolean,
        onKindProgress: ((live: Int, movies: Int, series: Int, liveTotal: Int, moviesTotal: Int, seriesTotal: Int) -> Unit)?,
    ) {
        gate.withImportAdmission(playlist.id) {
            if (!isNew && pDao.byId(playlist.id) == null) {
                throw kotlinx.coroutines.CancellationException("Playlist ${playlist.id} does not exist in database")
            }
        credsCache.remove(playlist.id)
        macCache.remove(playlist.id)
        scopeResolutionCache.clear()
        genreIdfCache.keys.removeIf { it.startsWith("${playlist.id}:") || it.startsWith("${playlist.id}_") }
        // Refresh reconciliation must include hidden rows; otherwise a refresh
        // silently unhides them and loses their preserved local state.
        val existing = db.channels().allByPlaylist(playlist.id)
        val existingPlaylist = pDao.byId(playlist.id)?.toModel()
        val pass = plaintextPassword.ifBlank { vault.getPassword(playlist.id) }
        val isXtreamLike = playlist.type.isXtreamLike
        if (isXtreamLike && pass.isNotBlank()) {
            val currentPw = vault.getPassword(playlist.id)
            if (currentPw != pass) {
                val ok = vault.putPassword(playlist.id, pass) && vault.getPassword(playlist.id) == pass
                if (!ok) {
                    throw SecureStorageException("Secure credential storage is unavailable")
                }
            }
        }
        val storedChannels = if (isXtreamLike) {
            channels.map { it.copy(streamUrl = XtreamUrls.redact(it.streamUrl, playlist.username, pass)) }
        } else channels
        val storedEpisodes = if (isXtreamLike) {
            episodes.map { it.copy(streamUrl = XtreamUrls.redact(it.streamUrl, playlist.username, pass)) }
        } else episodes
        val importedPlaylist = if (isXtreamLike) {
            playlist.copy(
                epgUrl = XtreamUrls.redact(playlist.epgUrl, playlist.username, pass),
                resolvedPassword = "",
            )
        } else if (playlist.type == PlaylistType.STALKER) {
            val mac = playlist.resolvedMac.ifBlank { playlist.username }
            if (mac.isNotBlank()) {
                val currentMac = vault.getMac(playlist.id)
                if (currentMac != mac) {
                    val ok = vault.putMac(playlist.id, mac)
                    if (!ok) {
                        throw SecureStorageException("Secure credential storage is unavailable")
                    }
                }
            }
            playlist.copy(username = "", resolvedMac = mac)
        } else playlist
        val storedPlaylist = PlaylistImportSettingsPolicy.preserve(importedPlaylist, existingPlaylist)
        val pendingRestore = settings.getPendingRestoreFlags(playlist.id)
        val pendingFavorites = pendingRestore?.favoriteChannelIds.orEmpty()
        val pendingHidden = pendingRestore?.hiddenChannelIds.orEmpty()
        val pendingLocked = pendingRestore?.lockedChannelIds.orEmpty()
        val pendingWatchlist = pendingRestore?.watchlistVodIds.orEmpty()
        val byId = existing.associateBy { it.id }
        val byKey = existing.associateBy { XtreamUrls.redact(it.streamUrl, playlist.username, pass) + "|" + it.name }
        val overrideMoves = linkedSetOf<Pair<String, String>>()
        val merged = storedChannels.map { ch ->
            val prev = byId[ch.id] ?: byKey[ch.streamUrl + "|" + ch.name]
            val fav = (prev?.favorite == true) || (ch.id in pendingFavorites)
            val hid = (prev?.hidden == true) || (ch.id in pendingHidden)
            val lck = (prev?.locked == true) || (ch.id in pendingLocked)
            if (prev != null) {
                if (prev.id != ch.id) overrideMoves += prev.id to ch.id
                ChannelEntity.from(ch).copy(
                    pk = prev.pk,
                    favorite = fav,
                    hidden = hid,
                    userOrder = ch.userOrder,
                    locked = lck,
                    epgId = ch.epgId.ifBlank { prev.epgId },
                )
            } else {
                ChannelEntity.from(ch).copy(
                    favorite = fav,
                    hidden = hid,
                    locked = lck,
                )
            }
        }
        // Providers routinely return duplicate rows (same stream repeated).
        // Duplicate primary ids would crash lazy lists ("key already used").
        val dedupedChannels = merged.distinctBy { it.id }
        val prevVod = if (replaceVod) {
            db.vod().byKind(playlist.id, "MOVIE") + db.vod().byKind(playlist.id, "SERIES")
        } else emptyList()
        val keep = prevVod.associateBy { it.id }
        val now = System.currentTimeMillis()
        // Redacted while merging, so no second full copy of the catalog is held.
        val mergedVod = vod.map { item ->
            val v = if (isXtreamLike) {
                item.copy(streamUrl = XtreamUrls.redact(item.streamUrl, playlist.username, pass))
            } else item
            val p = keep[v.id]
            VodEntity.from(v).copy(
                pk = p?.pk ?: 0,
                watchlist = (p?.watchlist == true) || (v.id in pendingWatchlist),
                localRating = p?.localRating ?: 0f,
                addedMs = v.addedMs.takeIf { it > 0 } ?: p?.addedMs?.takeIf { it > 0 } ?: now,
                releaseMs = v.releaseMs.takeIf { it > 0 } ?: p?.releaseMs ?: 0L,
                posterUrl = if (v.posterUrl.isBlank() || keepsRepairedPoster(v.posterUrl, p?.posterUrl)) {
                    p?.posterUrl.orEmpty()
                } else {
                    v.posterUrl
                },
                backdropUrl = v.backdropUrl.ifBlank { p?.backdropUrl.orEmpty() },
                tmdbId = v.tmdbId.ifBlank { p?.tmdbId.orEmpty() },
                description = v.description.ifBlank { p?.description.orEmpty() },
                metadataGenresCsv = v.metadataGenresCsv.ifBlank { p?.metadataGenresCsv.orEmpty() },
            )
        }.distinctBy { it.id }
        val movies = mergedVod.filter { it.kind == "MOVIE" }
        val series = mergedVod.filter { it.kind == "SERIES" }
        val removedSeriesIds = CatalogRefreshPolicy.removedSeriesIds(
            previousSeriesIds = prevVod.filter { it.kind == "SERIES" }.map { it.id },
            incomingSeriesIds = series.map { it.id },
            responseSucceeded = replaceVod,
        )
        val liveTotal = dedupedChannels.size
        val movieTotal = movies.size
        val seriesTotal = series.size
        fun report(live: Int, movie: Int, show: Int) {
            onKindProgress?.invoke(live, movie, show, liveTotal, movieTotal, seriesTotal)
        }
        report(0, 0, 0)
        db.withTransaction {
            if (!isNew && pDao.byId(playlist.id) == null) {
                throw kotlinx.coroutines.CancellationException("Playlist ${playlist.id} does not exist in database")
            }
            pDao.upsert(PlaylistEntity.from(storedPlaylist.copy(lastUpdate = System.currentTimeMillis())))
            overrideMoves.forEach { (fromId, toId) ->
                db.channelOverrides().reassign(fromId, toId, playlist.id)
                db.channelGroupPositions().reassign(fromId, toId, playlist.id)
                db.virtualGroups().reassignChannelId(fromId, toId, playlist.id)
            }
            db.channels().replacePlaylistChannels(playlist.id, dedupedChannels, previous = existing)
        }
        report(liveTotal, 0, 0)
        kotlinx.coroutines.yield()
        if (gate.isDeleting(playlist.id)) throw kotlinx.coroutines.CancellationException("Playlist ${playlist.id} is being deleted")

        if (replaceVod) {
            removedSeriesIds.chunked(SAVE_BATCH).forEach { ids ->
                db.withTransaction {
                    db.episodes().deleteForSeriesIds(ids)
                }
                kotlinx.coroutines.yield()
                if (gate.isDeleting(playlist.id)) throw kotlinx.coroutines.CancellationException("Playlist ${playlist.id} is being deleted")
            }
            // Rows that left the catalog go first, so an interrupted refresh never hides kept rows.
            val incomingIds = mergedVod.mapTo(HashSet(mergedVod.size)) { it.id }
            prevVod.map { it.id }.filterNot(incomingIds::contains).chunked(SAVE_BATCH).forEach { ids ->
                db.withTransaction { db.vod().deleteByIds(ids) }
                kotlinx.coroutines.yield()
                if (gate.isDeleting(playlist.id)) throw kotlinx.coroutines.CancellationException("Playlist ${playlist.id} is being deleted")
            }
            val rewroteMovies = writeVodKind(playlist.id, "MOVIE", movies, prevVod) { done ->
                report(liveTotal, done, 0)
            }
            val rewroteSeries = writeVodKind(playlist.id, "SERIES", series, prevVod) { done ->
                report(liveTotal, movieTotal, done)
            }
            if (rewroteMovies || rewroteSeries) {
                cancellableRunCatching { maintenance.afterCatalogRewrite() }
                    .onFailure { Timber.w(it, "Catalog index maintenance failed") }
            }
        }
        report(liveTotal, movieTotal, seriesTotal)
        if (storedEpisodes.isNotEmpty()) {
            storedEpisodes.groupBy { it.seriesId }.forEach { (sid, eps) ->
                db.withTransaction {
                    db.episodes().replaceSeriesEpisodes(sid, eps.map { EpisodeEntity.from(it) })
                }
                kotlinx.coroutines.yield()
                if (gate.isDeleting(playlist.id)) throw kotlinx.coroutines.CancellationException("Playlist ${playlist.id} is being deleted")
            }
        }
        db.withTransaction {
            db.diagnostics().upsert(
                com.nova.iptv.data.local.entity.DiagnosticsEntity(
                    lastPlaylistSize = merged.size,
                ),
            )
        }
        if (pendingRestore != null && !pendingRestore.isEmpty) {
            settings.clearPendingRestoreFlags(playlist.id, keepWatchlist = !replaceVod)
        }
        }
    }

    /**
     * Writes one kind's refreshed rows. Returns true when it had to rewrite the whole kind.
     *
     * Normally rows are written in place: unchanged rows are skipped, changed rows keep their pk and
     * new rows are appended, so the catalog never empties and the search index barely changes (an
     * unchanged 66k-movie refresh on an Onn TV wrote 0 rows). When the provider really reordered rows
     * ([CatalogRefreshPolicy.canUpdateInPlace]), only a rewrite keeps provider (pk) order.
     *
     * The rewrite replaces rows in provider order, [SAVE_BATCH] per short transaction: each row's old
     * copy is deleted and a new one appended. Every row exists throughout, and an interrupted rewrite
     * only leaves the order mixed until the next refresh. (One transaction for the whole kind held the
     * write lock for about 85 s for 17,945 series on an Onn TV, stalling every other write.)
     *
     * Changed rows are UPDATEd, never INSERT OR REPLACEd: a replace deletes without firing the delete
     * trigger, so the search index would keep the old row's words.
     */
    private suspend fun writeVodKind(
        playlistId: String,
        kind: String,
        rows: List<VodEntity>,
        previousRows: List<VodEntity>,
        onProgress: (done: Int) -> Unit,
    ): Boolean {
        val previous = HashMap<String, VodEntity>()
        previousRows.forEach { if (it.kind == kind) previous[it.id] = it }
        val inPlace = CatalogRefreshPolicy.canUpdateInPlace(
            previous.mapValues { it.value.pk },
            rows.map { it.id to it.genresCsv.trim() },
        )
        fun checkNotDeleting() {
            if (gate.isDeleting(playlistId)) throw kotlinx.coroutines.CancellationException("Playlist $playlistId is being deleted")
        }
        if (inPlace) {
            // A row stored under the other kind is new here: it gets a fresh pk at the end.
            val changed = rows.mapNotNull { row ->
                val stored = previous[row.id]
                when {
                    stored == null -> row.copy(pk = 0)
                    stored == row -> null
                    else -> row.copy(pk = stored.pk)
                }
            }
            Timber.i("%s refresh: %d of %d rows changed, written in place", kind, changed.size, rows.size)
            changed.chunked(SAVE_BATCH).forEachIndexed { index, chunk ->
                val (updates, inserts) = chunk.partition { it.pk != 0L }
                db.withTransaction {
                    if (updates.isNotEmpty()) db.vod().updateAll(updates)
                    if (inserts.isNotEmpty()) {
                        // A row stored under the other kind: removed first so its index entry goes too.
                        db.vod().deleteByIds(inserts.map { it.id })
                        db.vod().upsertAll(inserts)
                    }
                }
                val written = ((index + 1) * SAVE_BATCH).coerceAtMost(changed.size)
                onProgress((rows.size.toLong() * written / changed.size).toInt())
                kotlinx.coroutines.yield()
                checkNotDeleting()
            }
            onProgress(rows.size)
            return false
        }
        Timber.i("%s refresh: provider order changed, rewriting %d rows", kind, rows.size)
        rows.chunked(SAVE_BATCH).forEachIndexed { index, chunk ->
            db.withTransaction {
                db.vod().deleteByIds(chunk.map { it.id })
                db.vod().upsertAll(chunk.map { it.copy(pk = 0) })
            }
            onProgress(((index + 1) * SAVE_BATCH).coerceAtMost(rows.size))
            kotlinx.coroutines.yield()
            checkNotDeleting()
        }
        return true
    }

    override suspend fun toggleFavorite(channelId: String) {
        val ch = db.channels().byId(channelId) ?: return
        db.channels().setFavorite(channelId, !ch.favorite)
    }

    override suspend fun clearFavorites() = db.withTransaction {
        db.channels().clearFavorites()
        db.vod().clearWatchlist()
    }

    override suspend fun hideChannel(channelId: String) {
        db.channels().hide(channelId)
    }

    override suspend fun unhideChannel(channelId: String) {
        db.channels().unhide(channelId)
    }

    override suspend fun unhideAllChannels(playlistId: String) {
        db.channels().unhideAll(playlistId)
    }

    override suspend fun setEpgId(channelId: String, epgId: String) {
        db.channels().setEpgId(channelId, epgId)
    }

    override suspend fun renameChannel(channelId: String, displayName: String) {
        updateChannelOverride(channelId) { row, channel ->
            row.withDisplayName(channel.name, displayName)
        }
    }

    override suspend fun setChannelNumber(channelId: String, number: Int?) {
        updateChannelOverride(channelId) { row, channel ->
            row.withCustomNumber(channel.number, number)
        }
    }

    override suspend fun channelById(id: String): Channel? {
        val entity = db.channels().byId(id) ?: return null
        val override = db.channelOverrides().byChannelId(entity.id)
        val overrideMap = override?.let { mapOf(it.channelId to it) } ?: emptyMap()
        val creds = loadCreds(entity.playlistId)
        return resolvedChannel(entity, overrideMap, creds)
    }

    override suspend fun channelByNumber(playlistId: String, number: Int): Channel? {
        val scopeIds = BrowsingScopeId.libraryId(playlistId)
            ?.let { db.playlistLibraries().enabledSourceIds(it) }
            ?: if (playlistId == "all") pDao.enabledIds() else listOf(playlistId)
        if (scopeIds.isEmpty()) return null
        
        val entity = db.channels().byResolvedNumberIn(scopeIds, number) ?: return null
        val override = db.channelOverrides().byChannelId(entity.id)
        val overrideMap = override?.let { mapOf(it.channelId to it) } ?: emptyMap()
        val creds = loadCreds(entity.playlistId)
        return resolvedChannel(entity, overrideMap, creds)
    }

    override suspend fun moveChannelToGroup(channelId: String, groupName: String) {
        updateChannelOverride(channelId) { row, channel ->
            row.withCustomGroup(channel.groupName, groupName)
        }
    }

    override suspend fun clearChannelOverrides(channelId: String) {
        db.channelOverrides().delete(channelId)
    }

    override suspend fun reorderGroupChannels(
        playlistId: String,
        groupName: String,
        channelIds: List<String>,
    ) {
        if (playlistId.isBlank() || groupName.isBlank() || channelIds.isEmpty()) return
        val entities = channelIds.mapIndexed { index, chId ->
            ChannelGroupPositionEntity(
                playlistId = playlistId,
                groupName = groupName,
                channelId = chId,
                position = index + 1,
            )
        }
        db.withTransaction {
            db.channelGroupPositions().deleteByGroup(playlistId, groupName)
            db.channelGroupPositions().upsertAll(entities)
        }
    }

    override suspend fun moveChannelPosition(
        playlistId: String,
        groupName: String,
        channelId: String,
        newPosition: Int,
    ) {
        if (playlistId.isBlank() || groupName.isBlank() || channelId.isBlank()) return
        val currentChannels = db.channels().allByEffectiveGroup(playlistId, groupName).map { it.id }
        val currentPositions = db.channelGroupPositions().byGroup(playlistId, groupName).associateBy { it.channelId }
        val sortedIds = currentChannels.sortedBy { currentPositions[it]?.position ?: Int.MAX_VALUE }.toMutableList()
        val currentIndex = sortedIds.indexOf(channelId)
        if (currentIndex < 0) return
        sortedIds.removeAt(currentIndex)
        val targetIndex = (newPosition - 1).coerceIn(0, sortedIds.size)
        sortedIds.add(targetIndex, channelId)
        reorderGroupChannels(playlistId, groupName, sortedIds)
    }

    override fun virtualGroups(): Flow<List<VirtualGroup>> =
        db.virtualGroups().observeAllWithCounts().map { groups ->
            groups.map { vg ->
                VirtualGroup(
                    id = vg.id,
                    name = vg.name,
                    sortOrder = vg.sortOrder,
                    channelCount = vg.channelCount,
                    createdAtMs = vg.createdAtMs,
                )
            }
        }

    override fun virtualGroupChannels(groupId: String): Flow<List<Channel>> =
        db.virtualGroups().observeChannels(groupId).flatMapLatest { vgcList ->
            if (vgcList.isEmpty()) kotlinx.coroutines.flow.flowOf(emptyList())
            else {
                val ids = vgcList.map { it.channelId }
                val positionMap = vgcList.associate { it.channelId to it.position }
                combine(
                    db.channels().observeVisibleByIds(ids),
                    db.channelOverrides().observeByChannelIds(ids),
                ) { channels, overrides ->
                    val overrideMap = overrides.associateBy { it.channelId }
                    val playlistIds = channels.map { it.playlistId }.distinct()
                    val credsMap = playlistIds.associateWith { loadCreds(it) }
                    channels.sortedBy { positionMap[it.id] ?: Int.MAX_VALUE }
                        .map { row ->
                            resolvedChannel(row, overrideMap, credsMap[row.playlistId] ?: XtreamCreds.None)
                        }
                }
            }
        }

    override suspend fun createVirtualGroup(name: String): String {
        val safeName = name.trim().take(80).ifBlank { "Virtual Group" }
        val id = "vg:" + java.util.UUID.randomUUID().toString().take(8)
        val maxOrder = db.virtualGroups().all().maxOfOrNull { it.sortOrder } ?: 0
        db.virtualGroups().insert(
            VirtualGroupEntity(
                id = id,
                name = safeName,
                sortOrder = maxOrder + 1,
            )
        )
        return id
    }

    override suspend fun renameVirtualGroup(groupId: String, name: String) {
        val group = db.virtualGroups().byId(groupId) ?: return
        val safeName = name.trim().take(80)
        if (safeName.isNotBlank()) {
            db.virtualGroups().update(group.copy(name = safeName))
        }
    }

    override suspend fun deleteVirtualGroup(groupId: String) {
        db.virtualGroups().delete(groupId)
    }

    override suspend fun addChannelToVirtualGroup(groupId: String, channelId: String, playlistId: String) {
        val currentCount = db.virtualGroups().countChannels(groupId)
        db.virtualGroups().insertChannel(
            VirtualGroupChannelEntity(
                groupId = groupId,
                channelId = channelId,
                playlistId = playlistId,
                position = currentCount + 1,
            )
        )
    }

    override suspend fun removeChannelFromVirtualGroup(groupId: String, channelId: String) {
        db.virtualGroups().removeChannel(groupId, channelId)
    }

    override suspend fun isChannelInVirtualGroup(groupId: String, channelId: String): Boolean =
        db.virtualGroups().channelsByGroup(groupId).any { it.channelId == channelId }

    override fun channelVirtualGroupIds(channelId: String): Flow<List<String>> =
        db.virtualGroups().observeGroupsForChannel(channelId)

    override suspend fun setChannelsFavorite(channelIds: Set<String>, favorite: Boolean) {
        updateChannelFlags(channelIds) { ids -> db.channels().setFavoriteByIds(ids, favorite) }
    }

    override suspend fun setChannelsHidden(channelIds: Set<String>, hidden: Boolean) {
        updateChannelFlags(channelIds) { ids -> db.channels().setHiddenByIds(ids, hidden) }
    }

    override suspend fun setChannelsLocked(channelIds: Set<String>, locked: Boolean) {
        updateChannelFlags(channelIds) { ids -> db.channels().setLockedByIds(ids, locked) }
    }

    override suspend fun moveChannelsToGroup(channelIds: Set<String>, groupName: String) {
        if (channelIds.isEmpty()) return
        val targetGroup = groupName.trim().take(120)
        val now = System.currentTimeMillis()
        db.withTransaction {
            channelIds.chunked(SAVE_BATCH).forEach { ids ->
                val channels = db.channels().byIds(ids)
                val overrides = db.channelOverrides().byChannelIds(ids).associateBy { it.channelId }
                val updated = channels.map { channel ->
                    val current = overrides[channel.id] ?: ChannelOverrideEntity(
                        channelId = channel.id,
                        playlistId = channel.playlistId,
                    )
                    current.withCustomGroup(channel.groupName, targetGroup, now)
                }
                val (empty, retained) = updated.partition(ChannelOverrideEntity::isEmpty)
                if (retained.isNotEmpty()) db.channelOverrides().upsertAll(retained)
                if (empty.isNotEmpty()) {
                    db.channelOverrides().deleteByChannelIds(empty.map(ChannelOverrideEntity::channelId))
                }
            }
        }
    }

    override suspend fun renameChannelGroup(
        playlistId: String,
        fromGroupName: String,
        toGroupName: String,
    ) {
        val source = fromGroupName.trim().take(120)
        val target = toGroupName.trim().take(120)
        if (playlistId.isBlank() || source.isBlank() || target.isBlank() || source == target) return
        val channelIds = db.channels().allByEffectiveGroup(playlistId, source).mapTo(linkedSetOf()) { it.id }
        moveChannelsToGroup(channelIds, target)
    }

    private suspend fun updateChannelFlags(
        channelIds: Set<String>,
        update: suspend (List<String>) -> Unit,
    ) {
        if (channelIds.isEmpty()) return
        db.withTransaction {
            channelIds.chunked(SAVE_BATCH).forEach { update(it) }
        }
    }

    override suspend fun snapshotChannelOverrides(playlistId: String): List<ChannelOverride> =
        db.channelOverrides().byPlaylist(playlistId).map(ChannelOverrideEntity::toModel)

    override suspend fun snapshotChannelStates(playlistId: String): List<ChannelLocalState> =
        db.channels().allByPlaylist(playlistId).mapNotNull { channel ->
            if (!channel.hidden && !channel.locked) return@mapNotNull null
            ChannelLocalState(
                channelId = channel.id,
                playlistId = channel.playlistId,
                hidden = channel.hidden,
                locked = channel.locked,
            )
        }

    override suspend fun snapshotChannelPositions(playlistId: String): List<ChannelGroupPositionEntity> =
        db.channelGroupPositions().byPlaylist(playlistId)

    override suspend fun snapshotVirtualGroups(): List<Pair<VirtualGroupEntity, List<VirtualGroupChannelEntity>>> {
        val groups = db.virtualGroups().all()
        return groups.map { g ->
            g to db.virtualGroups().channelsByGroup(g.id)
        }
    }

    override suspend fun restoreChannelOverrides(overrides: List<ChannelOverrideEntity>) {
        if (overrides.isEmpty()) return
        overrides.filterNot { it.isEmpty }
            .chunked(SAVE_BATCH)
            .forEach { db.channelOverrides().upsertAll(it) }
    }

    override suspend fun restoreChannelPositions(positions: List<ChannelGroupPositionEntity>) {
        if (positions.isEmpty()) return
        db.channelGroupPositions().upsertAll(positions)
    }

    override suspend fun restoreVirtualGroups(groups: List<Pair<VirtualGroupEntity, List<VirtualGroupChannelEntity>>>) {
        if (groups.isEmpty()) return
        groups.forEach { (group, channels) ->
            db.virtualGroups().insert(group)
            channels.forEach { ch ->
                db.virtualGroups().insertChannel(ch)
            }
        }
    }

    private suspend fun updateChannelOverride(
        channelId: String,
        transform: (ChannelOverrideEntity, ChannelEntity) -> ChannelOverrideEntity,
    ) {
        val channel = db.channels().byId(channelId) ?: return
        val current = db.channelOverrides().byChannelId(channelId) ?: ChannelOverrideEntity(
            channelId = channelId,
            playlistId = channel.playlistId,
        )
        val updated = transform(current, channel)
        if (updated.isEmpty) db.channelOverrides().delete(channelId) else db.channelOverrides().upsert(updated)
    }

    override suspend fun setWatchlist(id: String, flag: Boolean) = db.vod().setWatchlist(id, flag)

    override suspend fun setRating(id: String, rating: Float) = db.vod().setRating(id, rating)

    override suspend fun saveVodDetails(item: VodItem, episodes: List<Episode>?) {
        val existing = db.vod().byId(item.id)
        val creds = loadCreds(item.playlistId)
        val storedItem = if (creds.xtream) {
            item.copy(streamUrl = XtreamUrls.redact(item.streamUrl, creds.user, creds.pass))
        } else item
        val storedEpisodes = episodes?.let { rows ->
            if (creds.xtream) {
                rows.map { it.copy(streamUrl = XtreamUrls.redact(it.streamUrl, creds.user, creds.pass)) }
            } else rows
        }
        db.withTransaction {
            val row = VodEntity.from(storedItem).copy(
                pk = existing?.pk ?: 0,
                genresCsv = existing?.genresCsv ?: item.genresCsv,
                metadataGenresCsv = item.metadataGenresCsv.ifBlank { existing?.metadataGenresCsv.orEmpty() },
                watchlist = existing?.watchlist ?: item.watchlist,
                localRating = existing?.localRating ?: item.localRating,
                addedMs = item.addedMs.takeIf { it > 0 } ?: existing?.addedMs ?: 0L,
                releaseMs = item.releaseMs.takeIf { it > 0 } ?: existing?.releaseMs ?: 0L,
            )
            // An existing row is UPDATEd: INSERT OR REPLACE would skip the search-index delete trigger.
            if (existing != null) {
                if (row != existing) db.vod().updateAll(listOf(row))
            } else {
                db.vod().upsertAll(listOf(row))
            }
            storedEpisodes?.let { rows ->
                db.episodes().replaceSeriesEpisodes(item.id, rows.map { EpisodeEntity.from(it) })
            }
        }
    }

    override suspend fun updateVodMetadataGenres(
        playlistId: String,
        kind: String,
        genresByXtreamId: Map<String, List<String>>,
    ) {
        if (playlistId.isBlank() || genresByXtreamId.isEmpty()) return
        db.withTransaction {
            db.vod().byKind(playlistId, kind)
                .mapNotNull { entity ->
                    val genres = genresByXtreamId[entity.xtreamId].orEmpty()
                    val csv = genres.joinToString(",")
                    entity.takeIf { csv.isNotBlank() && csv != entity.metadataGenresCsv }
                        ?.copy(metadataGenresCsv = csv)
                }
                .chunked(SAVE_BATCH)
                // Existing rows: UPDATE, not INSERT OR REPLACE. REPLACE deletes the row without
                // running the vod_fts delete trigger (recursive triggers are off), leaving stale
                // search-index entries behind.
                .forEach { db.vod().updateAll(it) }
        }
    }

    override suspend fun recordWatch(history: WatchHistory) {
        val existing = db.history().byRef(history.targetId)
        val merged = history.mergePreservingProgress(existing?.toModel())
        val entity = WatchHistoryEntity.from(merged).copy(pk = existing?.pk ?: 0, id = existing?.id ?: merged.id)
        db.history().upsert(entity)
    }

    override suspend fun clearHistory() = db.history().deleteAll()

    override suspend fun removeHistory(id: String) = db.history().delete(id)

    override suspend fun genres(playlistId: String, kind: String): List<String> {
        if (playlistId.isBlank()) return emptyList()
        return db.vod().genreRows(playlistId, kind)
            .flatMap { it.split(',') }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()
    }

    override suspend fun resolvedPassword(playlist: Playlist): String =
        vault.getPassword(playlist.id).ifBlank { playlist.resolvedPassword }

    override suspend fun resolvedMac(playlist: Playlist): String =
        macCache.computeIfAbsent(playlist.id) { id ->
            vault.getMac(id).ifBlank { playlist.resolvedMac.ifBlank { playlist.username } }
        }

    override suspend fun migrateStalkerMacsToVault(): Int {
        val allPlaylists = pDao.all()
        var migrated = 0
        for (p in allPlaylists) {
            if (p.type == "STALKER" && p.username.isNotBlank()) {
                val mac = p.username
                if (vault.putMac(p.id, mac)) {
                    pDao.clearUsername(p.id)
                    macCache.remove(p.id)
                    credsCache.remove(p.id)
                    migrated++
                    Timber.i("Migrated STALKER playlist MAC into vault for %s", p.id)
                }
            }
        }
        return migrated
    }

}

private data class SearchClause(
    val sql: String = "",
    val args: List<Any> = emptyList(),
)





