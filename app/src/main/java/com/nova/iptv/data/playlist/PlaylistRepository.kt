package com.nova.iptv.data.playlist

import android.content.Context
import com.nova.iptv.core.util.newId
import com.nova.iptv.core.util.GenreSimilarity
import com.nova.iptv.core.perf.MultiViewQualityMatcher
import com.nova.iptv.data.local.FtsSearchQuery
import com.nova.iptv.data.local.NovaDatabase
import com.nova.iptv.data.local.PasswordVault
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.data.recordings.RecordingRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import com.nova.iptv.data.local.entity.ChannelEntity
import com.nova.iptv.data.local.entity.ChannelOverrideEntity
import com.nova.iptv.data.local.entity.EpisodeEntity
import com.nova.iptv.data.local.entity.PlaylistEntity
import com.nova.iptv.data.local.entity.VodEntity
import com.nova.iptv.data.local.entity.WatchHistoryEntity
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.ChannelEditorItem
import com.nova.iptv.domain.model.ChannelEditorFilter
import com.nova.iptv.domain.model.ChannelOverride
import com.nova.iptv.domain.model.ChannelLocalState
import com.nova.iptv.domain.model.CatalogSort
import com.nova.iptv.domain.model.CatalogGroup
import com.nova.iptv.domain.model.Episode
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.SearchHit
import com.nova.iptv.domain.model.VodItem
import com.nova.iptv.domain.model.WatchHistory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.flowOn
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import androidx.room.withTransaction
import androidx.sqlite.db.SimpleSQLiteQuery
import javax.inject.Inject
import javax.inject.Singleton
import timber.log.Timber

private const val SAVE_BATCH = 500

interface PlaylistRepository {
    fun playlists(): Flow<List<Playlist>>
    fun enabledPlaylists(): Flow<List<Playlist>>
    fun channels(playlistId: String): Flow<List<Channel>>
    fun channelsByGroup(playlistId: String, group: String): Flow<List<Channel>>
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
    fun favorites(playlistId: String): Flow<List<Channel>>
    fun groups(playlistId: String): Flow<List<String>>
    fun channelGroups(playlistId: String): Flow<List<CatalogGroup>>
    fun channelCount(playlistId: String): Flow<Int>
    fun favoriteCount(playlistId: String): Flow<Int>
    fun recentChannelCount(playlistId: String): Flow<Int>
    fun vod(playlistId: String, kind: String): Flow<List<VodItem>>
    fun pagedVod(
        playlistId: String,
        kind: String,
        genre: String? = null,
        continueWatching: Boolean = false,
        watchlist: Boolean = false,
        query: String = "",
        sort: CatalogSort = CatalogSort.PROVIDER,
    ): Flow<PagingData<VodItem>>
    fun vodGroups(playlistId: String, kind: String): Flow<List<CatalogGroup>>
    fun vodCount(playlistId: String, kind: String): Flow<Int>
    suspend fun similarVod(item: VodItem, limit: Int = 8): List<VodItem>
    suspend fun missingWithoutPoster(playlistId: String, limit: Int): List<VodItem>
    suspend fun countMissingPosters(playlistId: String): Int
    fun watchlistCount(playlistId: String, kind: String): Flow<Int>
    suspend fun favoriteIdsIncludingHidden(playlistId: String): List<String>
    suspend fun watchlistIds(playlistId: String): List<String>
    fun episodes(seriesId: String): Flow<List<Episode>>
    fun history(limit: Int = 20): Flow<List<WatchHistory>>
    fun continueWatchingHistory(limit: Int = 20): Flow<List<WatchHistory>>
    fun recentChannels(playlistId: String): Flow<List<Channel>>
    fun searchAll(playlistId: String, query: String): Flow<List<SearchHit>>

    suspend fun snapshotChannels(playlistId: String): List<Channel>
    suspend fun snapshotChannelsLimited(playlistId: String, limit: Int): List<Channel>
    suspend fun getPlaylist(id: String): Playlist?
    suspend fun getChannel(id: String): Channel?
    suspend fun resolveMultiViewChannel(channel: Channel): Channel
    suspend fun getVod(id: String): VodItem?
    suspend fun getEpisode(id: String): Episode?
    suspend fun upsertPlaylist(playlist: Playlist)
    suspend fun movePlaylist(id: String, direction: Int)
    suspend fun deletePlaylist(id: String)
    suspend fun saveImported(
        playlist: Playlist,
        channels: List<Channel>,
        vod: List<VodItem>,
        episodes: List<Episode> = emptyList(),
        plaintextPassword: String = "",
        replaceVod: Boolean = true,
        onKindProgress: ((live: Int, movies: Int, series: Int, liveTotal: Int, moviesTotal: Int, seriesTotal: Int) -> Unit)? = null,
    )
    suspend fun toggleFavorite(channelId: String)
    suspend fun clearFavorites()
    suspend fun hideChannel(channelId: String)
    suspend fun unhideChannel(channelId: String)
    suspend fun unhideAllChannels(playlistId: String)
    suspend fun setEpgId(channelId: String, epgId: String)
    suspend fun renameChannel(channelId: String, displayName: String)
    suspend fun moveChannelToGroup(channelId: String, groupName: String)
    suspend fun clearChannelOverrides(channelId: String)
    suspend fun setChannelsFavorite(channelIds: Set<String>, favorite: Boolean)
    suspend fun setChannelsHidden(channelIds: Set<String>, hidden: Boolean)
    suspend fun setChannelsLocked(channelIds: Set<String>, locked: Boolean)
    suspend fun moveChannelsToGroup(channelIds: Set<String>, groupName: String)
    suspend fun renameChannelGroup(playlistId: String, fromGroupName: String, toGroupName: String)
    suspend fun snapshotChannelOverrides(playlistId: String): List<ChannelOverride>
    suspend fun snapshotChannelStates(playlistId: String): List<ChannelLocalState>
    suspend fun setWatchlist(id: String, flag: Boolean)
    suspend fun setRating(id: String, rating: Float)
    /** Null preserves cached episodes; a non-null list is an exact provider snapshot. */
    suspend fun saveVodDetails(item: VodItem, episodes: List<Episode>? = null)
    suspend fun updateVodMetadataGenres(
        playlistId: String,
        kind: String,
        genresByXtreamId: Map<String, List<String>>,
    )
    suspend fun recordWatch(history: WatchHistory)
    suspend fun clearHistory()
    suspend fun genres(playlistId: String, kind: String): List<String>
    suspend fun resolvedPassword(playlist: Playlist): String
}

@Singleton
class PlaylistRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: NovaDatabase,
    private val vault: PasswordVault,
    private val settings: SettingsRepository,
    private val recordingRepository: RecordingRepository,
) : PlaylistRepository {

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
        val e = db.playlists().byId(playlistId) ?: return XtreamCreds.None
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
        return XtreamUrls.creds(e.type, e.username, pass, e.url)
    }

    private fun credsFlow(playlistId: String): Flow<XtreamCreds> = kotlinx.coroutines.flow.flow {
        emit(loadCreds(playlistId))
        kotlinx.coroutines.awaitCancellation()
    }

    override fun playlists(): Flow<List<Playlist>> =
        db.playlists().observeAll().map { it.map { e -> e.toModel() } }

    override fun enabledPlaylists(): Flow<List<Playlist>> =
        playlists().map { rows -> rows.filter(Playlist::enabled) }

    override fun channels(playlistId: String): Flow<List<Channel>> =
        if (playlistId.isBlank()) kotlinx.coroutines.flow.flowOf(emptyList())
        else combine(
            db.channels().observeByPlaylist(playlistId),
            overrideFlow(playlistId),
            credsFlow(playlistId),
        ) { rows, overrides, creds ->
            rows.map { resolvedChannel(it, overrides, creds) }
        }

    override fun channelsByGroup(playlistId: String, group: String): Flow<List<Channel>> =
        if (playlistId.isBlank()) kotlinx.coroutines.flow.flowOf(emptyList())
        else combine(
            db.channels().observeByGroup(playlistId, group),
            overrideFlow(playlistId),
            credsFlow(playlistId),
        ) { rows, overrides, creds ->
            rows.map { resolvedChannel(it, overrides, creds) }
        }

    override fun pagedChannels(playlistId: String, groupId: String, query: String, sort: CatalogSort): Flow<PagingData<Channel>> {
        if (playlistId.isBlank()) return kotlinx.coroutines.flow.flowOf(PagingData.empty())
        val effectiveName = "COALESCE(NULLIF(o.displayName, ''), c.name)"
        val effectiveGroup = "COALESCE(NULLIF(o.customGroupName, ''), c.groupName)"
        if (groupId == "recent") {
            val search = channelSearchClause(query, playlistId, includeGroups = false)
            val args = mutableListOf<Any>(playlistId)
            args.addAll(search.args)
            val order = when (sort) {
                CatalogSort.PROVIDER -> "h.atMs DESC"
                CatalogSort.TITLE -> "$effectiveName COLLATE NOCASE, h.atMs DESC"
                CatalogSort.NEWEST -> "c.number, $effectiveName COLLATE NOCASE"
            }
            val sql = """
                SELECT c.* FROM channels c
                INNER JOIN watch_history h ON h.refId = c.id
                LEFT JOIN channel_overrides o ON o.channelId = c.id
                WHERE c.playlistId = ? AND c.hidden = 0 AND h.kind = 'LIVE'
                ${search.sql}
                ORDER BY $order
            """.trimIndent()
            return combine(
                Pager(
                    PagingConfig(
                        pageSize = 80,
                        initialLoadSize = 160,
                        prefetchDistance = 80,
                        enablePlaceholders = false,
                        maxSize = PagingConfig.MAX_SIZE_UNBOUNDED,
                    ),
                ) { db.channels().pagingSource(SimpleSQLiteQuery(sql, args.toTypedArray())) }.flow,
                overrideFlow(playlistId),
                credsFlow(playlistId),
            ) { page, overrides, creds -> page.map { resolvedChannel(it, overrides, creds) } }
        }
        val args = mutableListOf<Any>(playlistId)
        val filter = when {
            groupId == "favorites" -> "AND c.favorite = 1"
            groupId.startsWith("g:") -> {
                args += groupId.removePrefix("g:")
                "AND $effectiveGroup = ?"
            }
            else -> ""
        }
        val search = channelSearchClause(query, playlistId, includeGroups = false)
        args.addAll(search.args)
        val order = when (sort) {
            CatalogSort.PROVIDER -> "c.userOrder, c.number, $effectiveName"
            CatalogSort.TITLE -> "$effectiveName COLLATE NOCASE, c.userOrder"
            CatalogSort.NEWEST -> "c.number, $effectiveName COLLATE NOCASE"
        }
        val sql = """
            SELECT c.* FROM channels c
            LEFT JOIN channel_overrides o ON o.channelId = c.id
            WHERE c.playlistId = ? AND c.hidden = 0 $filter ${search.sql}
            ORDER BY $order
        """.trimIndent()
        return combine(
            Pager(
                PagingConfig(
                    pageSize = 80,
                    initialLoadSize = 160,
                    prefetchDistance = 80,
                    enablePlaceholders = false,
                    maxSize = PagingConfig.MAX_SIZE_UNBOUNDED,
                ),
            ) { db.channels().pagingSource(SimpleSQLiteQuery(sql, args.toTypedArray())) }.flow,
            overrideFlow(playlistId),
            credsFlow(playlistId),
        ) { page, overrides, creds -> page.map { resolvedChannel(it, overrides, creds) } }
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
        val search = channelSearchClause(query, playlistId, includeGroups = true)
        args.addAll(search.args)
        val sql = """
            SELECT c.* FROM channels c
            LEFT JOIN channel_overrides o ON o.channelId = c.id
            WHERE c.playlistId = ? $visibilityClause ${search.sql}
            ORDER BY COALESCE(NULLIF(o.customGroupName, ''), c.groupName) COLLATE NOCASE,
                COALESCE(NULLIF(o.displayName, ''), c.name) COLLATE NOCASE
        """.trimIndent()
        return combine(
            Pager(
                PagingConfig(
                    pageSize = 60,
                    initialLoadSize = 120,
                    prefetchDistance = 40,
                    enablePlaceholders = false,
                ),
            ) { db.channels().pagingSource(SimpleSQLiteQuery(sql, args.toTypedArray())) }.flow,
            overrideFlow(playlistId),
            credsFlow(playlistId),
        ) { page, overrides, creds ->
            page.map { row ->
                val override = overrides[row.id]
                ChannelEditorItem(
                    channel = resolvedChannel(row, overrides, creds),
                    providerName = row.name,
                    providerGroupName = row.groupName,
                    nameOverridden = override?.displayName?.isNotBlank() == true,
                    groupOverridden = override?.customGroupName?.isNotBlank() == true,
                )
            }
        }
    }

    override fun favorites(playlistId: String): Flow<List<Channel>> =
        if (playlistId.isBlank()) kotlinx.coroutines.flow.flowOf(emptyList())
        else combine(
            db.channels().observeFavorites(playlistId),
            overrideFlow(playlistId),
            credsFlow(playlistId),
        ) { rows, overrides, creds ->
            rows.map { resolvedChannel(it, overrides, creds) }
        }

    override fun groups(playlistId: String): Flow<List<String>> =
        if (playlistId.isBlank()) kotlinx.coroutines.flow.flowOf(emptyList())
        else db.channels().observeGroups(playlistId)

    override fun channelGroups(playlistId: String): Flow<List<CatalogGroup>> =
        if (playlistId.isBlank()) kotlinx.coroutines.flow.flowOf(emptyList())
        else db.channels().observeGroupCounts(playlistId).map { rows -> rows.map { CatalogGroup(it.name, it.count) } }

    override fun channelCount(playlistId: String): Flow<Int> =
        if (playlistId.isBlank()) kotlinx.coroutines.flow.flowOf(0) else db.channels().observeCount(playlistId)

    override fun favoriteCount(playlistId: String): Flow<Int> =
        if (playlistId.isBlank()) kotlinx.coroutines.flow.flowOf(0) else db.channels().observeFavoriteCount(playlistId)

    override fun recentChannelCount(playlistId: String): Flow<Int> =
        if (playlistId.isBlank()) kotlinx.coroutines.flow.flowOf(0) else db.channels().observeRecentCount(playlistId)

    override fun vod(playlistId: String, kind: String): Flow<List<VodItem>> =
        if (playlistId.isBlank()) kotlinx.coroutines.flow.flowOf(emptyList())
        else combine(db.vod().observe(playlistId, kind), credsFlow(playlistId)) { rows, creds ->
            rows.map { XtreamUrls.playable(it.toModel(), creds) }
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
    ): Flow<PagingData<VodItem>> {
        if (playlistId.isBlank()) return kotlinx.coroutines.flow.flowOf(PagingData.empty())
        val clauses = mutableListOf("playlistId = ?", "kind = ?")
        val args = mutableListOf<Any>(playlistId, kind)
        genre?.takeIf(String::isNotBlank)?.let {
            // Exact folder match. LIKE '%Tamil 2026%' also pulled
            // "Tamil 2026 Cam" into the parent folder.
            clauses += "TRIM(genresCsv) = ?"
            args += it.trim()
        }
        if (continueWatching) {
            if (kind == "SERIES") {
                // History refId is the episode id, not the series vod id.
                clauses += """id IN (
                    SELECT refId FROM watch_history WHERE kind = ?
                    UNION
                    SELECT seriesId FROM episodes WHERE id IN (SELECT refId FROM watch_history WHERE kind = ?)
                )"""
                args += kind
                args += kind
            } else {
                clauses += "id IN (SELECT refId FROM watch_history WHERE kind = ?)"
                args += kind
            }
        }
        if (watchlist) clauses += "watchlist = 1"
        query.trim().takeIf(String::isNotBlank)?.let {
            val fts = FtsSearchQuery.prefix(it)
            if (fts.isBlank()) {
                clauses += "0"
            } else {
                clauses += "pk IN (SELECT rowid FROM vod_fts WHERE title MATCH ?)"
                args += fts
            }
        }
        val order = when (sort) {
            CatalogSort.PROVIDER -> "pk"
            CatalogSort.TITLE -> "title COLLATE NOCASE, pk"
            // Recently added first. addedMs is the provider timestamp when
            // known; Xtream stream ids climb over time so they break ties
            // (and cover libraries imported before addedMs existed).
            CatalogSort.NEWEST ->
                "addedMs DESC, CASE WHEN xtreamId GLOB '[0-9]*' THEN CAST(xtreamId AS INTEGER) ELSE 0 END DESC, pk DESC"
        }
        val sql = "SELECT * FROM vod WHERE ${clauses.joinToString(" AND ")} ORDER BY $order"
        return combine(
            Pager(
                PagingConfig(
                    pageSize = 160,
                    initialLoadSize = 320,
                    prefetchDistance = 160,
                    enablePlaceholders = false,
                    maxSize = PagingConfig.MAX_SIZE_UNBOUNDED,
                ),
            ) { db.vod().pagingSource(SimpleSQLiteQuery(sql, args.toTypedArray())) }.flow,
            credsFlow(playlistId),
        ) { page, creds -> page.map { XtreamUrls.playable(it.toModel(), creds) } }
    }

    override fun vodGroups(playlistId: String, kind: String): Flow<List<CatalogGroup>> =
        if (playlistId.isBlank()) kotlinx.coroutines.flow.flowOf(emptyList())
        else db.vod().observeGroupCounts(playlistId, kind).map { groups ->
            groups.map { CatalogGroup(it.name, it.count) }
        }

    override fun vodCount(playlistId: String, kind: String): Flow<Int> =
        if (playlistId.isBlank()) kotlinx.coroutines.flow.flowOf(0)
        else db.vod().observeCount(playlistId, kind)

    override suspend fun similarVod(item: VodItem, limit: Int): List<VodItem> {
        if (item.playlistId.isBlank() || limit <= 0) return emptyList()
        val creds = loadCreds(item.playlistId)
        val semanticGenres = item.metadataGenres
        if (semanticGenres.isNotEmpty()) {
            val candidateLimit = (limit * 6).coerceAtLeast(48)
            val candidates = semanticGenres.take(6).flatMap { genre ->
                db.vod().similarByMetadataGenre(
                    playlistId = item.playlistId,
                    kind = item.kind.name,
                    genre = genre,
                    excludedId = item.id,
                    limit = candidateLimit,
                )
            }.distinctBy { it.id }.map(VodEntity::toModel)

            if (candidates.isNotEmpty()) {
                return candidates.sortedWith(
                    compareByDescending<VodItem> { GenreSimilarity.score(item, it) }
                        .thenByDescending { it.rating.toFloatOrNull() ?: 0f }
                        .thenByDescending { it.year }
                        .thenBy { it.title.lowercase() },
                ).take(limit).map { XtreamUrls.playable(it, creds) }
            }
        }
        if (item.genresCsv.isBlank()) return emptyList()
        return db.vod().similar(
            playlistId = item.playlistId,
            kind = item.kind.name,
            genresCsv = item.genresCsv,
            excludedId = item.id,
            limit = limit,
        ).map { XtreamUrls.playable(it.toModel(), creds) }
    }

    override suspend fun missingWithoutPoster(playlistId: String, limit: Int): List<VodItem> {
        val creds = loadCreds(playlistId)
        return db.vod().missingPosters(playlistId, limit).map { XtreamUrls.playable(it.toModel(), creds) }
    }

    override suspend fun countMissingPosters(playlistId: String): Int =
        db.vod().missingPosterCount(playlistId)

    override fun watchlistCount(playlistId: String, kind: String): Flow<Int> =
        if (playlistId.isBlank()) kotlinx.coroutines.flow.flowOf(0)
        else db.vod().observeWatchlistCount(playlistId, kind)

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
        playlistId: String,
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
                        WHERE playlistId = ? AND ($overrideCondition)
                    )
                )
            """.trimIndent(),
            args = buildList {
                add(fts)
                add(playlistId)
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
        else combine(
            db.history().observeRecentChannels(playlistId),
            overrideFlow(playlistId),
            credsFlow(playlistId),
        ) { rows, overrides, creds ->
            rows.map { resolvedChannel(it, overrides, creds) }
        }

    override fun searchAll(playlistId: String, query: String): Flow<List<SearchHit>> = flow {
        if (playlistId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val q = FtsSearchQuery.prefix(query)
        if (q.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val now = System.currentTimeMillis()
        val hits = coroutineScope {
            val overrides = overrideMap(playlistId)
            val channels = async {
                db.channels().searchResolved(
                    playlistId = playlistId,
                    ftsQuery = q,
                    likeQuery = "%${escapeLike(query.trim())}%",
                )
            }
            val programs = async { db.programs().searchTitles(q, now - 8 * 3600_000L, now + 8 * 3600_000L) }
            val vod = async { db.vod().search(playlistId, q) }
            buildList {
                channels.await().forEach { row ->
                    val channel = overrides[row.id]?.applyTo(row.toModel()) ?: row.toModel()
                    add(
                        SearchHit(
                            "channel",
                            channel.id,
                            channel.name,
                            channel.groupName,
                            channel.logoUrl,
                            channel.logoColor,
                        ),
                    )
                }
                programs.await().forEach {
                    add(SearchHit("program", it.id, it.title, it.channelId))
                }
                vod.await().forEach {
                    add(SearchHit(it.kind.lowercase(), it.id, it.title, it.year.toString(), it.posterUrl))
                }
            }.distinctBy { it.kind to it.id }.take(150)
        }
        emit(hits)
    }.flowOn(Dispatchers.IO)

    override suspend fun snapshotChannels(playlistId: String): List<Channel> {
        val creds = loadCreds(playlistId)
        val overrides = overrideMap(playlistId)
        return db.channels().byPlaylist(playlistId).map { resolvedChannel(it, overrides, creds) }
    }

    override suspend fun snapshotChannelsLimited(playlistId: String, limit: Int): List<Channel> {
        val creds = loadCreds(playlistId)
        val overrides = overrideMap(playlistId)
        return db.channels().byPlaylistLimited(playlistId, limit).map { resolvedChannel(it, overrides, creds) }
    }

    override suspend fun getPlaylist(id: String): Playlist? = db.playlists().byId(id)?.toModel()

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
        if (playlist.resolvedPassword.isNotBlank()) {
            check(
                vault.getPassword(playlist.id) == playlist.resolvedPassword ||
                    (vault.putPassword(playlist.id, playlist.resolvedPassword) &&
                        vault.getPassword(playlist.id) == playlist.resolvedPassword),
            ) { "Secure credential storage is unavailable" }
        }
        db.playlists().upsert(PlaylistEntity.from(playlist))
    }

    override suspend fun movePlaylist(id: String, direction: Int) {
        if (direction == 0) return
        db.withTransaction {
            val ordered = db.playlists().all()
            val from = ordered.indexOfFirst { it.id == id }
            if (from < 0) return@withTransaction
            val to = (from + direction.coerceIn(-1, 1)).coerceIn(0, ordered.lastIndex)
            if (from == to) return@withTransaction
            val moved = ordered.toMutableList().apply { add(to, removeAt(from)) }
            moved.forEachIndexed { index, playlist ->
                db.playlists().updateSortOrder(playlist.id, index)
            }
        }
    }

    override suspend fun deletePlaylist(id: String) {
        val scheduledRecordings = db.recordings().byPlaylist(id)
        val recurringRules = db.recordingRules().byPlaylist(id)
        val seriesRules = db.seriesRecordingRules().byPlaylist(id)
        val sources = db.epgSources().byPlaylist(id)
        val playlist = db.playlists().byId(id)
        db.withTransaction {
            db.programs().deleteByPlaylist(id)
            db.history().deleteByPlaylist(id)
            db.episodes().deleteByPlaylist(id)
            db.recordings().deleteByPlaylist(id)
            recurringRules.forEach { rule -> db.recordingRules().delete(rule.id) }
            seriesRules.forEach { rule -> db.seriesRecordingRules().delete(rule.id) }
            sources.forEach { src ->
                db.xmltvChannels().deleteBySource("$id\u0000${src.url}".hashCode().toString())
            }
            playlist?.epgUrl?.takeIf { it.isNotBlank() }?.let { epgUrl ->
                db.xmltvChannels().deleteBySource("$id\u0000$epgUrl".hashCode().toString())
            }
            db.epgSources().deleteByPlaylist(id)
            db.channelOverrides().deleteByPlaylist(id)
            db.channels().deleteByPlaylist(id)
            db.vod().deleteByPlaylist(id)
            db.playlists().delete(id)
        }
        vault.deletePassword(id)
        settings.clearProviderConnectionLimits(id)
        scheduledRecordings.forEach { rec -> recordingRepository.cancelScheduledTrigger(rec.id) }
        val remaining = db.playlists().all().firstOrNull { it.enabled }?.id.orEmpty()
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

    override suspend fun saveImported(
        playlist: Playlist,
        channels: List<Channel>,
        vod: List<VodItem>,
        episodes: List<Episode>,
        plaintextPassword: String,
        replaceVod: Boolean,
        onKindProgress: ((live: Int, movies: Int, series: Int, liveTotal: Int, moviesTotal: Int, seriesTotal: Int) -> Unit)?,
    ) {
        // Refresh reconciliation must include hidden rows; otherwise a refresh
        // silently unhides them and loses their preserved local state.
        val existing = db.channels().allByPlaylist(playlist.id)
        val existingPlaylist = db.playlists().byId(playlist.id)?.toModel()
        val pass = plaintextPassword.ifBlank { vault.getPassword(playlist.id) }
        if (playlist.type == com.nova.iptv.domain.model.PlaylistType.XTREAM && pass.isNotBlank()) {
            check(
                vault.getPassword(playlist.id) == pass ||
                    (vault.putPassword(playlist.id, pass) && vault.getPassword(playlist.id) == pass),
            ) { "Secure credential storage is unavailable" }
        }
        val storedChannels = if (playlist.type == com.nova.iptv.domain.model.PlaylistType.XTREAM) {
            channels.map { it.copy(streamUrl = XtreamUrls.redact(it.streamUrl, playlist.username, pass)) }
        } else channels
        val storedVod = if (playlist.type == com.nova.iptv.domain.model.PlaylistType.XTREAM) {
            vod.map { it.copy(streamUrl = XtreamUrls.redact(it.streamUrl, playlist.username, pass)) }
        } else vod
        val storedEpisodes = if (playlist.type == com.nova.iptv.domain.model.PlaylistType.XTREAM) {
            episodes.map { it.copy(streamUrl = XtreamUrls.redact(it.streamUrl, playlist.username, pass)) }
        } else episodes
        val importedPlaylist = if (playlist.type == com.nova.iptv.domain.model.PlaylistType.XTREAM) {
            playlist.copy(
                epgUrl = XtreamUrls.redact(playlist.epgUrl, playlist.username, pass),
                resolvedPassword = "",
            )
        } else playlist
        val storedPlaylist = PlaylistImportSettingsPolicy.preserve(importedPlaylist, existingPlaylist)
        val byId = existing.associateBy { it.id }
        val byKey = existing.associateBy { XtreamUrls.redact(it.streamUrl, playlist.username, pass) + "|" + it.name }
        val overrideMoves = linkedSetOf<Pair<String, String>>()
        val merged = storedChannels.map { ch ->
            val prev = byId[ch.id] ?: byKey[ch.streamUrl + "|" + ch.name]
            if (prev != null) {
                if (prev.id != ch.id) overrideMoves += prev.id to ch.id
                ChannelEntity.from(ch).copy(
                    pk = prev.pk,
                    favorite = prev.favorite,
                    hidden = prev.hidden,
                    userOrder = ch.userOrder,
                    locked = prev.locked,
                    epgId = ch.epgId.ifBlank { prev.epgId },
                )
            } else {
                ChannelEntity.from(ch)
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
        val mergedVod = storedVod.map { v ->
            val p = keep[v.id]
            VodEntity.from(v).copy(
                pk = p?.pk ?: 0,
                watchlist = p?.watchlist == true,
                localRating = p?.localRating ?: 0f,
                addedMs = v.addedMs.takeIf { it > 0 } ?: p?.addedMs?.takeIf { it > 0 } ?: now,
                releaseMs = v.releaseMs.takeIf { it > 0 } ?: p?.releaseMs ?: 0L,
                posterUrl = v.posterUrl.ifBlank { p?.posterUrl.orEmpty() },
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
            db.playlists().upsert(PlaylistEntity.from(storedPlaylist.copy(lastUpdate = System.currentTimeMillis())))
            overrideMoves.forEach { (fromId, toId) ->
                db.channelOverrides().reassign(fromId, toId, playlist.id)
            }
            db.channels().replacePlaylistChannels(playlist.id, dedupedChannels)
            report(liveTotal, 0, 0)
            if (replaceVod) {
                removedSeriesIds.chunked(SAVE_BATCH).forEach { db.episodes().deleteForSeriesIds(it) }
                db.vod().deleteByPlaylist(playlist.id)
                movies.chunked(SAVE_BATCH).forEachIndexed { index, chunk ->
                    db.vod().upsertAll(chunk.map { it.copy(pk = 0) })
                    report(liveTotal, ((index + 1) * SAVE_BATCH).coerceAtMost(movieTotal), 0)
                }
                series.chunked(SAVE_BATCH).forEachIndexed { index, chunk ->
                    db.vod().upsertAll(chunk.map { it.copy(pk = 0) })
                    report(liveTotal, movieTotal, ((index + 1) * SAVE_BATCH).coerceAtMost(seriesTotal))
                }
            }
            report(liveTotal, movieTotal, seriesTotal)
            if (storedEpisodes.isNotEmpty()) {
                storedEpisodes.groupBy { it.seriesId }.forEach { (sid, eps) ->
                    db.episodes().replaceSeriesEpisodes(sid, eps.map { EpisodeEntity.from(it) })
                }
            }
            db.diagnostics().upsert(
                com.nova.iptv.data.local.entity.DiagnosticsEntity(
                    lastPlaylistSize = merged.size,
                ),
            )
        }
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

    override suspend fun moveChannelToGroup(channelId: String, groupName: String) {
        updateChannelOverride(channelId) { row, channel ->
            row.withCustomGroup(channel.groupName, groupName)
        }
    }

    override suspend fun clearChannelOverrides(channelId: String) {
        db.channelOverrides().delete(channelId)
    }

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
            db.vod().upsertAll(
                listOf(
                    VodEntity.from(storedItem).copy(
                        pk = existing?.pk ?: 0,
                        genresCsv = existing?.genresCsv ?: item.genresCsv,
                        metadataGenresCsv = item.metadataGenresCsv.ifBlank { existing?.metadataGenresCsv.orEmpty() },
                        watchlist = existing?.watchlist ?: item.watchlist,
                        localRating = existing?.localRating ?: item.localRating,
                        addedMs = item.addedMs.takeIf { it > 0 } ?: existing?.addedMs ?: 0L,
                        releaseMs = item.releaseMs.takeIf { it > 0 } ?: existing?.releaseMs ?: 0L,
                    ),
                ),
            )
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
                .forEach { db.vod().upsertAll(it) }
        }
    }

    override suspend fun recordWatch(history: WatchHistory) {
        val existing = db.history().byRef(history.refId)
        val merged = history.mergePreservingProgress(existing?.toModel())
        val entity = WatchHistoryEntity.from(merged).copy(pk = existing?.pk ?: 0, id = existing?.id ?: merged.id)
        db.history().upsert(entity)
    }

    override suspend fun clearHistory() = db.history().deleteAll()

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

}

private data class SearchClause(
    val sql: String = "",
    val args: List<Any> = emptyList(),
)
