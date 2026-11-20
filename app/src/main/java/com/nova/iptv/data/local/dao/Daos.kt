package com.nova.iptv.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.RawQuery
import androidx.paging.PagingSource
import androidx.sqlite.db.SupportSQLiteQuery
import com.nova.iptv.data.local.entity.ChannelEntity
import com.nova.iptv.data.local.entity.ChannelGroupPositionEntity
import com.nova.iptv.data.local.entity.ChannelOverrideEntity
import com.nova.iptv.data.local.entity.DiagnosticsEntity
import com.nova.iptv.data.local.entity.EpgSourceEntity
import com.nova.iptv.data.local.entity.EpisodeEntity
import com.nova.iptv.data.local.entity.PlaylistEntity
import com.nova.iptv.data.local.entity.PlaylistLibraryEntity
import com.nova.iptv.data.local.entity.PlaylistLibrarySourceEntity
import com.nova.iptv.data.local.entity.ProgramEntity
import com.nova.iptv.data.local.entity.RecordingEntity
import com.nova.iptv.data.local.entity.RecordingRuleEntity
import com.nova.iptv.data.local.entity.SeriesRecordingRuleEntity
import com.nova.iptv.data.local.entity.ProgramReminderEntity
import com.nova.iptv.data.local.entity.VirtualGroupChannelEntity
import com.nova.iptv.data.local.entity.VirtualGroupEntity
import com.nova.iptv.data.local.entity.VodEntity
import com.nova.iptv.data.local.entity.WatchHistoryEntity
import com.nova.iptv.data.local.entity.XmltvChannelEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY sortOrder, name")
    fun observeAll(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists ORDER BY sortOrder, name")
    suspend fun all(): List<PlaylistEntity>

    @Query("SELECT id FROM playlists WHERE enabled = 1")
    suspend fun enabledIds(): List<String>

    @Query("SELECT * FROM playlists WHERE id = :id LIMIT 1")
    suspend fun byId(id: String): PlaylistEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: PlaylistEntity): Long

    @Update
    suspend fun update(entity: PlaylistEntity)

    @Transaction
    suspend fun upsert(entity: PlaylistEntity) {
        if (insert(entity) == -1L) {
            val existing = byId(entity.id) ?: return
            update(entity.copy(pk = existing.pk))
        }
    }

    @Query("UPDATE playlists SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun updateSortOrder(id: String, sortOrder: Int)

    @Query("UPDATE playlists SET username = '' WHERE id = :id")
    suspend fun clearUsername(id: String)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT COUNT(*) FROM playlists")
    suspend fun count(): Int
}

@Dao
interface ChannelDao {
    data class GroupCount(val name: String, val count: Int)

    @RawQuery(observedEntities = [ChannelEntity::class, ChannelOverrideEntity::class, WatchHistoryEntity::class])
    fun pagingSource(query: SupportSQLiteQuery): PagingSource<Int, ChannelEntity>

    @RawQuery
    suspend fun queryIds(query: SupportSQLiteQuery): List<String>

    /**
     * Cursor variant of the search lanes, for Android's synchronous
     * [android.content.ContentProvider.query] (TV global search suggestions).
     *
     * Raw by necessity: the provider needs a `Cursor`, and the statement it binds is a
     * hand-written UNION of the two FTS lanes. It must keep the
     * `pk IN (SELECT rowid FROM …_fts WHERE … MATCH ?)` shape - see [searchFtsByName].
     */
    @RawQuery
    fun searchCursor(query: SupportSQLiteQuery): android.database.Cursor

    @Query("SELECT * FROM channels WHERE playlistId = :playlistId AND hidden = 0 ORDER BY userOrder, number, name")
    fun observeByPlaylist(playlistId: String): Flow<List<ChannelEntity>>

    @Query("SELECT * FROM channels WHERE playlistId = :playlistId AND hidden = 0 ORDER BY userOrder, number, name")
    suspend fun byPlaylist(playlistId: String): List<ChannelEntity>

    @Query("SELECT * FROM channels WHERE playlistId = :playlistId ORDER BY userOrder, number, name")
    suspend fun allByPlaylist(playlistId: String): List<ChannelEntity>

    @Query("SELECT * FROM channels WHERE playlistId = :playlistId AND hidden = 0 ORDER BY userOrder, number, name LIMIT :limit")
    suspend fun byPlaylistLimited(playlistId: String, limit: Int): List<ChannelEntity>

    @Query(
        """
        SELECT COALESCE(NULLIF(o.customGroupName, ''), c.groupName) AS name, COUNT(*) AS count
        FROM channels c
        LEFT JOIN channel_overrides o ON o.channelId = c.id
        WHERE c.playlistId = :playlistId AND c.hidden = 0
          AND COALESCE(NULLIF(o.customGroupName, ''), c.groupName) != ''
        GROUP BY COALESCE(NULLIF(o.customGroupName, ''), c.groupName)
        ORDER BY MIN(c.pk)
        """,
    )
    fun observeGroupCounts(playlistId: String): Flow<List<GroupCount>>

    @Query("SELECT COUNT(*) FROM channels WHERE playlistId = :playlistId AND hidden = 0")
    fun observeCount(playlistId: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM channels WHERE playlistId = :playlistId AND favorite = 1 AND hidden = 0")
    fun observeFavoriteCount(playlistId: String): Flow<Int>

    @Query("SELECT COUNT(DISTINCT c.id) FROM channels c INNER JOIN watch_history h ON h.refId = c.id WHERE c.playlistId = :playlistId AND c.hidden = 0 AND h.kind = 'LIVE'")
    fun observeRecentCount(playlistId: String): Flow<Int>

    @Query(
        """
        SELECT c.* FROM channels c
        LEFT JOIN channel_overrides o ON o.channelId = c.id
        WHERE c.playlistId = :playlistId AND c.hidden = 0
          AND COALESCE(NULLIF(o.customGroupName, ''), c.groupName) = :group
        ORDER BY c.userOrder, c.number, COALESCE(NULLIF(o.displayName, ''), c.name)
        """,
    )
    fun observeByGroup(playlistId: String, group: String): Flow<List<ChannelEntity>>

    @Query(
        """
        SELECT c.* FROM channels c
        LEFT JOIN channel_overrides o ON o.channelId = c.id
        WHERE c.playlistId = :playlistId
          AND COALESCE(NULLIF(o.customGroupName, ''), c.groupName) = :group
        ORDER BY c.userOrder, c.number, COALESCE(NULLIF(o.displayName, ''), c.name)
        """,
    )
    suspend fun allByEffectiveGroup(playlistId: String, group: String): List<ChannelEntity>

    @Query(
        """
        SELECT * FROM channels
        WHERE playlistId = :playlistId AND hidden = 0
          AND (
            groupName = :group
            OR (:epgId != '' AND epgId = :epgId)
            OR (:nameToken != '' AND name LIKE '%' || :nameToken || '%' COLLATE NOCASE)
          )
        ORDER BY
          CASE
            WHEN :epgId != '' AND epgId = :epgId THEN 0
            WHEN :nameToken != '' AND name LIKE '%' || :nameToken || '%' COLLATE NOCASE THEN 1
            ELSE 2
          END,
          userOrder, number, name
        LIMIT 300
        """,
    )
    suspend fun qualityCandidates(
        playlistId: String,
        group: String,
        epgId: String,
        nameToken: String,
    ): List<ChannelEntity>

    @Query("SELECT * FROM channels WHERE playlistId = :playlistId AND favorite = 1 AND hidden = 0 ORDER BY userOrder, number, name")
    fun observeFavorites(playlistId: String): Flow<List<ChannelEntity>>

    @Query("SELECT id FROM channels WHERE playlistId = :playlistId AND favorite = 1")
    suspend fun favoriteIdsIncludingHidden(playlistId: String): List<String>

    @Query("SELECT * FROM channels WHERE id = :id LIMIT 1")
    suspend fun byId(id: String): ChannelEntity?

    /** Id, playlist, name and guide id of every visible channel in an enabled playlist (backup lookup). */
    @Query(
        "SELECT c.id AS id, c.playlistId AS playlistId, c.name AS name, c.epgId AS epgId FROM channels c " +
            "INNER JOIN playlists p ON p.id = c.playlistId WHERE p.enabled = 1 AND c.hidden = 0",
    )
    suspend fun identityRows(): List<com.nova.iptv.core.util.ChannelIdentity>

    /** Id, playlist, name and guide id of visible channels in enabled playlists matching [epgId], excluding [excludeId]. */
    @Query(
        "SELECT c.id AS id, c.playlistId AS playlistId, c.name AS name, c.epgId AS epgId FROM channels c " +
            "INNER JOIN playlists p ON p.id = c.playlistId " +
            "WHERE p.enabled = 1 AND c.hidden = 0 AND c.id != :excludeId AND c.epgId = :epgId COLLATE NOCASE",
    )
    suspend fun identityRowsByEpgId(epgId: String, excludeId: String): List<com.nova.iptv.core.util.ChannelIdentity>

    /** Id, playlist, name and guide id of visible channels in enabled playlists matching [groupName], excluding [excludeId]. */
    @Query(
        "SELECT c.id AS id, c.playlistId AS playlistId, c.name AS name, c.epgId AS epgId FROM channels c " +
            "INNER JOIN playlists p ON p.id = c.playlistId " +
            "WHERE p.enabled = 1 AND c.hidden = 0 AND c.id != :excludeId AND c.groupName = :groupName",
    )
    suspend fun identityRowsByGroup(groupName: String, excludeId: String): List<com.nova.iptv.core.util.ChannelIdentity>

    @Query("SELECT * FROM channels WHERE id IN (:ids)")
    suspend fun byIds(ids: List<String>): List<ChannelEntity>

    @Query("SELECT * FROM channels WHERE id IN (:ids)")
    fun observeByIds(ids: List<String>): Flow<List<ChannelEntity>>

    @Query("SELECT * FROM channels WHERE id IN (:ids) AND hidden = 0")
    fun observeVisibleByIds(ids: List<String>): Flow<List<ChannelEntity>>

    @Query(
        """
        SELECT c.* FROM channels c
        LEFT JOIN channel_overrides o ON o.channelId = c.id
        WHERE c.playlistId IN (:playlistIds)
          AND c.hidden = 0
          AND COALESCE(o.customNumber, c.number) = :number
        LIMIT 1
        """
    )
    suspend fun byResolvedNumberIn(playlistIds: List<String>, number: Int): ChannelEntity?

    /**
     * Live-TV search lane 1 of 2: provider-indexed channel **names**.
     *
     * The `pk IN (SELECT rowid FROM channel_fts WHERE name MATCH ?)` shape is deliberate and
     * must not be rewritten as `JOIN channel_fts ON c.pk = fts.rowid ... WHERE ... MATCH ?`.
     * The join form lets SQLite drive the scan from `channels` (via `index_channels_playlistId`)
     * and probe the FTS b-tree once per catalog row, so cost grows with the catalog instead of
     * the number of matches. The `IN (subquery)` form materialises the FTS match list once and
     * then probes `channels` by rowid, i.e. cost grows with matches only.
     *
     * Measured on 60k channels / 57k VOD / 1.44M programmes (SQLite 3.40, 8 MB cache):
     * 7 ms for this shape, 261 ms-2.5 s for the join shape, 22 s for a join-shaped COUNT(*).
     *
     * Scope-wide `playlistId IN (...)` also removes the old per-playlist query fan-out:
     * one statement serves a whole library scope.
     */
    @Query(
        """
        SELECT c.* FROM channels c
        WHERE c.pk IN (SELECT rowid FROM channel_fts WHERE name MATCH :match)
          AND c.playlistId IN (:playlistIds)
          AND c.hidden = 0
        ORDER BY c.favorite DESC, c.userOrder, c.number, c.name, c.pk
        LIMIT :limit
        """,
    )
    suspend fun searchFtsByName(
        playlistIds: List<String>,
        match: String,
        limit: Int,
    ): List<ChannelEntity>

    /**
     * Live-TV search lane 2 of 2: provider channel **groups** ("Sports", "Tamil", ...).
     *
     * Kept separate from the name lane so that a popular group can never push the best name
     * matches out of the limited result set. Same plan guarantees as [searchFtsByName].
     */
    @Query(
        """
        SELECT c.* FROM channels c
        WHERE c.pk IN (SELECT rowid FROM channel_fts WHERE groupName MATCH :match)
          AND c.playlistId IN (:playlistIds)
          AND c.hidden = 0
        ORDER BY c.favorite DESC, c.userOrder, c.number, c.name, c.pk
        LIMIT :limit
        """,
    )
    suspend fun searchFtsByGroup(
        playlistIds: List<String>,
        match: String,
        limit: Int,
    ): List<ChannelEntity>

    @Query(
        """
        SELECT DISTINCT COALESCE(NULLIF(o.customGroupName, ''), c.groupName)
        FROM channels c
        LEFT JOIN channel_overrides o ON o.channelId = c.id
        WHERE c.playlistId = :playlistId AND c.hidden = 0
        ORDER BY COALESCE(NULLIF(o.customGroupName, ''), c.groupName)
        """,
    )
    fun observeGroups(playlistId: String): Flow<List<String>>

    @Query(
        """
        SELECT DISTINCT COALESCE(NULLIF(o.customGroupName, ''), c.groupName)
        FROM channels c
        LEFT JOIN channel_overrides o ON o.channelId = c.id
        WHERE c.playlistId = :playlistId AND c.hidden = 0
        ORDER BY COALESCE(NULLIF(o.customGroupName, ''), c.groupName)
        """,
    )
    suspend fun groups(playlistId: String): List<String>

    @Query(
        """
        SELECT COUNT(*) FROM channels c
        LEFT JOIN channel_overrides o ON o.channelId = c.id
        WHERE c.playlistId = :playlistId AND c.hidden = 0
          AND COALESCE(NULLIF(o.customGroupName, ''), c.groupName) = :group
        """,
    )
    suspend fun countInGroup(playlistId: String, group: String): Int

    @Query("SELECT COUNT(*) FROM channels WHERE playlistId = :playlistId AND hidden = 0")
    suspend fun count(playlistId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<ChannelEntity>)

    @Update
    suspend fun update(entity: ChannelEntity)

    @Update
    suspend fun updateAll(items: List<ChannelEntity>)

    @Query("DELETE FROM channels WHERE playlistId = :playlistId")
    suspend fun deleteByPlaylist(playlistId: String)

    @Query("UPDATE channels SET favorite = :fav WHERE id = :id")
    suspend fun setFavorite(id: String, fav: Boolean)

    @Query("UPDATE channels SET favorite = :favorite WHERE id IN (:ids)")
    suspend fun setFavoriteByIds(ids: List<String>, favorite: Boolean)

    @Query("UPDATE channels SET favorite = 0 WHERE favorite = 1")
    suspend fun clearFavorites()

    @Query("UPDATE channels SET hidden = 1 WHERE id = :id")
    suspend fun hide(id: String)

    @Query("UPDATE channels SET hidden = 0 WHERE id = :id")
    suspend fun unhide(id: String)

    @Query("UPDATE channels SET hidden = 0 WHERE playlistId = :playlistId AND hidden = 1")
    suspend fun unhideAll(playlistId: String)

    @Query("UPDATE channels SET hidden = :hidden WHERE id IN (:ids)")
    suspend fun setHiddenByIds(ids: List<String>, hidden: Boolean)

    @Query("UPDATE channels SET epgId = :epgId WHERE id = :id")
    suspend fun setEpgId(id: String, epgId: String)

    @Query("UPDATE channels SET locked = :locked WHERE id = :id")
    suspend fun setLocked(id: String, locked: Boolean)

    @Query("UPDATE channels SET locked = :locked WHERE id IN (:ids)")
    suspend fun setLockedByIds(ids: List<String>, locked: Boolean)

    @Query("DELETE FROM channels WHERE playlistId = :playlistId AND id NOT IN (:keptIds)")
    suspend fun deleteOrphans(playlistId: String, keptIds: List<String>)

    @Query("DELETE FROM channels WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("SELECT id FROM channels WHERE playlistId = :playlistId")
    suspend fun idsByPlaylist(playlistId: String): List<String>

    @Transaction
    suspend fun replacePlaylistChannels(
        playlistId: String,
        items: List<ChannelEntity>,
        previous: Collection<ChannelEntity> = emptyList(),
    ) {
        val keep = items.mapTo(HashSet(items.size)) { it.id }
        val obsolete = idsByPlaylist(playlistId).filterNot { it in keep }
        // An identical stored row needs no write; rewriting it only churns the search index.
        val stored = previous.associateBy { it.pk }
        val changed = items.filter { it.pk == 0L || stored[it.pk] != it }
        // A stored row is UPDATEd: INSERT OR REPLACE deletes the old row without firing the
        // delete trigger (SQLite skips it unless recursive triggers are on), so the search index
        // would keep the old row's words.
        val (updates, inserts) = changed.partition { it.pk != 0L && stored.containsKey(it.pk) }
        obsolete.chunked(SQL_BATCH_SIZE).forEach { deleteByIds(it) }
        updates.chunked(SQL_BATCH_SIZE).forEach { updateAll(it) }
        inserts.chunked(SQL_BATCH_SIZE).forEach { upsertAll(it) }
    }
}

@Dao
interface ChannelOverrideDao {
    @Query("SELECT * FROM channel_overrides WHERE playlistId = :playlistId")
    fun observeByPlaylist(playlistId: String): Flow<List<ChannelOverrideEntity>>

    @Query("SELECT * FROM channel_overrides")
    fun observeAll(): Flow<List<ChannelOverrideEntity>>

    @Query("SELECT * FROM channel_overrides WHERE channelId IN (:channelIds)")
    fun observeByChannelIds(channelIds: List<String>): Flow<List<ChannelOverrideEntity>>

    @Query("SELECT * FROM channel_overrides WHERE playlistId = :playlistId")
    suspend fun byPlaylist(playlistId: String): List<ChannelOverrideEntity>

    @Query("SELECT * FROM channel_overrides WHERE channelId = :channelId LIMIT 1")
    suspend fun byChannelId(channelId: String): ChannelOverrideEntity?

    @Query("SELECT * FROM channel_overrides WHERE channelId IN (:channelIds)")
    suspend fun byChannelIds(channelIds: List<String>): List<ChannelOverrideEntity>

    /**
     * Live-TV search lane 3: user-owned renames and custom groups.
     *
     * This deliberately scans only `channel_overrides` (a few hundred rows in practice, an
     * index on `playlistId` still prunes it) and returns ids. The old code OR-ed this
     * `LIKE '%…%'` branch into the same statement as the FTS branch and wrapped the pair in a
     * `UNION`, which forced SQLite to de-duplicate and sort the union in a temp B-tree before
     * the LIMIT could apply. Splitting the lane keeps both statements index-driven and lets
     * the repository rank the three lanes explicitly.
     *
     * ### Bound parameters
     * [like] is a `%escaped%` pattern built by `PlaylistRepository.escapeLike`, bound with
     * `ESCAPE '\'` so user input can never widen the pattern.
     */
    @Query(
        """
        SELECT channelId FROM channel_overrides
        WHERE playlistId IN (:playlistIds)
          AND (displayName LIKE :like ESCAPE '\' COLLATE NOCASE
               OR customGroupName LIKE :like ESCAPE '\' COLLATE NOCASE)
        LIMIT :limit
        """,
    )
    suspend fun searchIds(
        playlistIds: List<String>,
        like: String,
        limit: Int,
    ): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ChannelOverrideEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<ChannelOverrideEntity>)

    @Query("DELETE FROM channel_overrides WHERE channelId = :channelId")
    suspend fun delete(channelId: String)

    @Query("DELETE FROM channel_overrides WHERE channelId IN (:channelIds)")
    suspend fun deleteByChannelIds(channelIds: List<String>)

    @Query("DELETE FROM channel_overrides WHERE playlistId = :playlistId")
    suspend fun deleteByPlaylist(playlistId: String)

    @Transaction
    suspend fun reassign(fromChannelId: String, toChannelId: String, playlistId: String) {
        if (fromChannelId == toChannelId) return
        val source = byChannelId(fromChannelId) ?: return
        val target = byChannelId(toChannelId)
        upsert(
            source.copy(
                channelId = toChannelId,
                playlistId = playlistId,
                displayName = target?.displayName?.ifBlank { source.displayName } ?: source.displayName,
                customGroupName = target?.customGroupName?.ifBlank { source.customGroupName }
                    ?: source.customGroupName,
                customNumber = target?.customNumber ?: source.customNumber,
                updatedAtMs = maxOf(source.updatedAtMs, target?.updatedAtMs ?: 0L),
            ),
        )
        delete(fromChannelId)
    }
}

@Dao
interface ChannelGroupPositionDao {
    @Query("SELECT * FROM channel_group_positions WHERE playlistId = :playlistId AND groupName = :groupName ORDER BY position ASC")
    fun observePositions(playlistId: String, groupName: String): Flow<List<ChannelGroupPositionEntity>>

    @Query("SELECT * FROM channel_group_positions WHERE playlistId = :playlistId AND groupName = :groupName ORDER BY position ASC")
    suspend fun byGroup(playlistId: String, groupName: String): List<ChannelGroupPositionEntity>

    @Query("SELECT * FROM channel_group_positions WHERE playlistId = :playlistId")
    suspend fun byPlaylist(playlistId: String): List<ChannelGroupPositionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<ChannelGroupPositionEntity>)

    @Query("DELETE FROM channel_group_positions WHERE playlistId = :playlistId AND groupName = :groupName")
    suspend fun deleteByGroup(playlistId: String, groupName: String)

    @Query("DELETE FROM channel_group_positions WHERE playlistId = :playlistId AND channelId = :channelId")
    suspend fun deleteByChannel(playlistId: String, channelId: String)

    @Query("DELETE FROM channel_group_positions WHERE playlistId = :playlistId")
    suspend fun deleteByPlaylist(playlistId: String)

    @Transaction
    suspend fun reassign(fromChannelId: String, toChannelId: String, playlistId: String) {
        if (fromChannelId == toChannelId) return
        val current = byPlaylist(playlistId).filter { it.channelId == fromChannelId }
        if (current.isEmpty()) return
        deleteByChannel(playlistId, fromChannelId)
        val updated = current.map { it.copy(channelId = toChannelId) }
        upsertAll(updated)
    }
}

/** One `addedMs` value and how many catalogue rows carry it. */
data class AddedStampCount(val stampMs: Long, val count: Int)

data class VirtualGroupWithCount(
    val id: String,
    val name: String,
    val sortOrder: Int,
    val createdAtMs: Long,
    val channelCount: Int,
)

@Dao
interface VirtualGroupDao {
    @Query(
        """
        SELECT vg.id, vg.name, vg.sortOrder, vg.createdAtMs, COUNT(vgc.channelId) AS channelCount
        FROM virtual_groups vg
        LEFT JOIN virtual_group_channels vgc ON vgc.groupId = vg.id
        GROUP BY vg.id
        ORDER BY vg.sortOrder ASC, vg.name ASC
        """,
    )
    fun observeAllWithCounts(): Flow<List<VirtualGroupWithCount>>

    @Query("SELECT * FROM virtual_groups ORDER BY sortOrder ASC, name ASC")
    fun observeAll(): Flow<List<VirtualGroupEntity>>

    @Query("SELECT * FROM virtual_groups ORDER BY sortOrder ASC, name ASC")
    suspend fun all(): List<VirtualGroupEntity>

    @Query("SELECT * FROM virtual_groups WHERE id = :id LIMIT 1")
    suspend fun byId(id: String): VirtualGroupEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: VirtualGroupEntity)

    @Update
    suspend fun update(entity: VirtualGroupEntity)

    @Query("DELETE FROM virtual_groups WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT * FROM virtual_group_channels WHERE groupId = :groupId ORDER BY position ASC")
    fun observeChannels(groupId: String): Flow<List<VirtualGroupChannelEntity>>

    @Query("SELECT * FROM virtual_group_channels WHERE groupId = :groupId ORDER BY position ASC")
    suspend fun channelsByGroup(groupId: String): List<VirtualGroupChannelEntity>

    @Query("SELECT * FROM virtual_group_channels WHERE channelId = :channelId")
    suspend fun groupsForChannel(channelId: String): List<VirtualGroupChannelEntity>

    @Query("SELECT groupId FROM virtual_group_channels WHERE channelId = :channelId")
    fun observeGroupsForChannel(channelId: String): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChannel(entity: VirtualGroupChannelEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChannels(entities: List<VirtualGroupChannelEntity>)

    @Query("DELETE FROM virtual_group_channels WHERE groupId = :groupId AND channelId = :channelId")
    suspend fun removeChannel(groupId: String, channelId: String)

    @Query("DELETE FROM virtual_group_channels WHERE channelId = :channelId")
    suspend fun removeChannelFromAll(channelId: String)

    @Query("DELETE FROM virtual_group_channels WHERE playlistId = :playlistId")
    suspend fun deleteByPlaylist(playlistId: String)

    @Query("SELECT COUNT(*) FROM virtual_group_channels WHERE groupId = :groupId")
    suspend fun countChannels(groupId: String): Int

    @Transaction
    suspend fun reassignChannelId(fromChannelId: String, toChannelId: String, playlistId: String) {
        if (fromChannelId == toChannelId) return
        val current = groupsForChannel(fromChannelId)
        if (current.isEmpty()) return
        removeChannelFromAll(fromChannelId)
        val updated = current.map { it.copy(channelId = toChannelId, playlistId = playlistId) }
        insertChannels(updated)
    }
}

@Dao
interface ProgramDao {
    @Query("DELETE FROM programs")
    suspend fun deleteAll()
    @Query(
        """
        SELECT * FROM programs
        WHERE channelId = :channelId AND startMs < :toMs AND endMs > :fromMs
        ORDER BY startMs
        """,
    )
    suspend fun overlapping(channelId: String, fromMs: Long, toMs: Long): List<ProgramEntity>

    @Query(
        """
        SELECT * FROM programs
        WHERE channelId = :channelId AND startMs < :toMs AND endMs > :fromMs
        ORDER BY startMs
        """,
    )
    fun observeOverlapping(channelId: String, fromMs: Long, toMs: Long): Flow<List<ProgramEntity>>

    /**
     * One observable query for the complete visible guide window. Joining the
     * channel table keeps filtering in SQLite and avoids one query per row.
     * Empty [group] means every group; [favoritesOnly] selects the Favorites rail.
     */
    @Query(
        """
        SELECT p.* FROM programs p
        INNER JOIN channels c ON c.id = p.channelId
        LEFT JOIN channel_overrides o ON o.channelId = c.id
        WHERE c.playlistId = :playlistId
          AND c.hidden = 0
          AND (:group = '' OR COALESCE(NULLIF(o.customGroupName, ''), c.groupName) = :group)
          AND (:favoritesOnly = 0 OR c.favorite = 1)
          AND p.startMs < :toMs
          AND p.endMs > :fromMs
        ORDER BY c.userOrder, c.number, c.name, p.startMs
        """,
    )
    fun observeGuideWindow(
        playlistId: String,
        group: String,
        favoritesOnly: Boolean,
        fromMs: Long,
        toMs: Long,
    ): Flow<List<ProgramEntity>>

    @Query(
        """
        SELECT * FROM programs
        WHERE channelId IN (:channelIds)
          AND startMs < :toMs
          AND endMs > :fromMs
        ORDER BY channelId, startMs
        """,
    )
    fun observeGuideWindowForChannels(
        channelIds: List<String>,
        fromMs: Long,
        toMs: Long,
    ): Flow<List<ProgramEntity>>

    @Query(
        """
        SELECT COUNT(DISTINCT p.channelId) FROM programs p
        INNER JOIN channels c ON c.id = p.channelId
        LEFT JOIN channel_overrides o ON o.channelId = c.id
        WHERE c.playlistId = :playlistId
          AND c.hidden = 0
          AND (:group = '' OR COALESCE(NULLIF(o.customGroupName, ''), c.groupName) = :group)
          AND (:favoritesOnly = 0 OR c.favorite = 1)
          AND p.startMs < :toMs
          AND p.endMs > :fromMs
        """,
    )
    fun observeGuideMatchedChannelCount(
        playlistId: String,
        group: String,
        favoritesOnly: Boolean,
        fromMs: Long,
        toMs: Long,
    ): Flow<Int>

    @Query(
        """
        SELECT * FROM programs
        WHERE channelId = :channelId AND startMs <= :now AND endMs > :now
        LIMIT 1
        """,
    )
    suspend fun now(channelId: String, now: Long): ProgramEntity?

    @Query(
        """
        SELECT * FROM programs
        WHERE channelId = :channelId AND startMs > :now
        ORDER BY startMs LIMIT 1
        """,
    )
    suspend fun next(channelId: String, now: Long): ProgramEntity?

    @Query("SELECT * FROM programs WHERE channelId = :channelId AND endMs > :afterMs ORDER BY startMs LIMIT :limit")
    suspend fun futureForChannel(channelId: String, afterMs: Long, limit: Int): List<ProgramEntity>

    /**
     * Programme/EPG search lane.
     *
     * Guide search must never be part of catalog search: `programs` is the one table that
     * grows into the millions, so it is only ever touched through this FTS lane with a
     * mandatory time window. Same `IN (SELECT rowid ...)` rule as the catalog lanes, and the
     * window is applied to the matched rows only, never as a table scan.
     */
    @Query(
        """
        SELECT p.* FROM programs p
        WHERE p.pk IN (SELECT rowid FROM program_fts WHERE title MATCH :q)
          AND p.startMs < :toMs AND p.endMs > :fromMs
        LIMIT :limit
        """,
    )
    suspend fun searchTitles(
        q: String,
        fromMs: Long,
        toMs: Long,
        limit: Int = 40,
    ): List<ProgramEntity>

    @RawQuery(observedEntities = [ProgramEntity::class, ChannelEntity::class, ChannelOverrideEntity::class])
    suspend fun searchTitlesRaw(query: SupportSQLiteQuery): List<ProgramEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<ProgramEntity>)

    @Query(
        """
        DELETE FROM programs
        WHERE sourceId = :sourceId AND syncToken != :syncToken AND startMs >= :fromMs
        """,
    )
    suspend fun deleteStaleFutureForSource(sourceId: String, syncToken: String, fromMs: Long): Int

    @Query("DELETE FROM programs WHERE sourceId = :sourceId")
    suspend fun deleteBySource(sourceId: String)

    @Query("DELETE FROM programs WHERE channelId = :channelId")
    suspend fun deleteForChannel(channelId: String)

    @Query("DELETE FROM programs WHERE channelId IN (SELECT id FROM channels WHERE playlistId = :playlistId)")
    suspend fun deleteByPlaylist(playlistId: String)

    @Query("DELETE FROM programs WHERE endMs < :cutoff")
    suspend fun pruneBefore(cutoff: Long): Int

    @Query("SELECT COUNT(*) FROM programs")
    suspend fun count(): Int

    @Query("SELECT * FROM programs WHERE id = :id LIMIT 1")
    suspend fun byId(id: String): ProgramEntity?
}

@Dao
interface VodDao {
    data class GroupCount(val name: String, val count: Int)

    @RawQuery(observedEntities = [VodEntity::class])
    fun pagingSource(query: SupportSQLiteQuery): PagingSource<Int, VodEntity>

    @RawQuery
    suspend fun searchRaw(query: SupportSQLiteQuery): List<VodEntity>

    @Query(
        """
        SELECT TRIM(genresCsv) AS name, COUNT(*) AS count
        FROM vod
        WHERE playlistId = :playlistId AND kind = :kind AND TRIM(genresCsv) != ''
        GROUP BY TRIM(genresCsv)
        ORDER BY MIN(pk)
        """,
    )
    fun observeGroupCounts(playlistId: String, kind: String): Flow<List<GroupCount>>

    @Query("SELECT COUNT(*) FROM vod WHERE playlistId = :playlistId AND kind = :kind")
    fun observeCount(playlistId: String, kind: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM vod WHERE playlistId = :playlistId AND kind = :kind AND watchlist = 1")
    fun observeWatchlistCount(playlistId: String, kind: String): Flow<Int>

    @Query("SELECT id FROM vod WHERE playlistId = :playlistId AND watchlist = 1")
    suspend fun watchlistIds(playlistId: String): List<String>

    @Query("SELECT * FROM vod WHERE playlistId = :playlistId AND kind = :kind ORDER BY pk")
    fun observe(playlistId: String, kind: String): Flow<List<VodEntity>>

    @Query("SELECT * FROM vod WHERE playlistId = :playlistId AND kind = :kind ORDER BY pk")
    suspend fun byKind(playlistId: String, kind: String): List<VodEntity>

    @Query("SELECT * FROM vod WHERE id = :id LIMIT 1")
    suspend fun byId(id: String): VodEntity?

    /**
     * Movies/Series search lane. Same `IN (SELECT rowid ...)` rule as the channel lanes:
     * the join form of this query is the single most expensive statement in the app because
     * `index_vod_kind` becomes the driving loop and every catalog row probes the FTS index.
     * A `LIMIT 500` on that shape measured 2.45 s on one playlist and ~7 s across a library
     * scope, which is exactly the multi-second global-search stall on device.
     */
    @Query(
        """
        SELECT v.* FROM vod v
        WHERE v.pk IN (SELECT rowid FROM vod_fts WHERE title MATCH :match)
          AND v.playlistId IN (:playlistIds)
          AND v.kind = :kind
        ORDER BY v.title COLLATE NOCASE, v.pk
        LIMIT :limit
        """,
    )
    suspend fun searchFts(
        playlistIds: List<String>,
        kind: String,
        match: String,
        limit: Int,
    ): List<VodEntity>

    @Query("SELECT * FROM vod WHERE playlistId = :playlistId AND kind = :kind AND TRIM(genresCsv) = TRIM(:genre) ORDER BY title")
    suspend fun byGenre(playlistId: String, kind: String, genre: String): List<VodEntity>

    @Query(
        """
        SELECT * FROM vod
        WHERE playlistId = :playlistId
          AND kind = :kind
          AND id != :excludedId
          AND TRIM(genresCsv) = TRIM(:genresCsv)
        ORDER BY pk
        LIMIT :limit
        """,
    )
    suspend fun similar(
        playlistId: String,
        kind: String,
        genresCsv: String,
        excludedId: String,
        limit: Int,
    ): List<VodEntity>

    @Query(
        """
        SELECT * FROM vod
        WHERE playlistId = :playlistId
          AND kind = :kind
          AND id != :excludedId
          AND INSTR(
              ',' || LOWER(REPLACE(metadataGenresCsv, ', ', ',')) || ',',
              ',' || LOWER(:genre) || ','
          ) > 0
        ORDER BY pk DESC
        LIMIT :limit
        """,
    )
    suspend fun candidatesByMetadataGenre(
        playlistId: String,
        kind: String,
        genre: String,
        excludedId: String,
        limit: Int,
    ): List<VodEntity>

    /**
     * Newest rows that actually have artwork, for the Home spotlight. `rating` is a provider
     * string, so the (LIMIT-bounded) result is ranked in Kotlin instead of trusting a SQL cast.
     */
    @Query("SELECT * FROM vod WHERE playlistId = :playlistId AND kind = :kind AND posterUrl != '' ORDER BY addedMs DESC, pk DESC LIMIT :limit")
    suspend fun recentWithPoster(playlistId: String, kind: String, limit: Int): List<VodEntity>

    /** Newest rows of one kind by `addedMs` (index-ordered, LIMIT-bounded), for "New from Provider". */
    @Query("SELECT * FROM vod WHERE playlistId = :playlistId AND kind = :kind AND addedMs > 0 ORDER BY addedMs DESC, pk DESC LIMIT :limit")
    suspend fun newestAdded(playlistId: String, kind: String, limit: Int): List<VodEntity>

    /** The `addedMs` most titles of a playlist share, with how many share it (see NewFromProvider.bulkStamp). */
    @Query("SELECT addedMs AS stampMs, COUNT(*) AS count FROM vod WHERE playlistId = :playlistId GROUP BY addedMs ORDER BY count DESC LIMIT 1")
    suspend fun commonestAddedStamp(playlistId: String): AddedStampCount?

    @Query("SELECT COUNT(*) FROM vod WHERE playlistId = :playlistId")
    suspend fun countForPlaylist(playlistId: String): Int

    @Query("SELECT metadataGenresCsv FROM vod WHERE playlistId = :playlistId AND kind = :kind")
    suspend fun getAllMetadataGenresCsv(playlistId: String, kind: String): List<String>

    @Query("SELECT * FROM vod WHERE (:playlistId = '' OR playlistId = :playlistId) AND posterUrl = '' ORDER BY pk LIMIT :limit")
    suspend fun missingPosters(playlistId: String, limit: Int): List<VodEntity>

    @Query("SELECT COUNT(*) FROM vod WHERE (:playlistId = '' OR playlistId = :playlistId) AND posterUrl = ''")
    suspend fun missingPosterCount(playlistId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<VodEntity>)

    @Update
    suspend fun update(entity: VodEntity)

    @Update
    suspend fun updateAll(items: List<VodEntity>)

    /** Rows that need a poster; built by the repository (empty link or a dead image server). */
    @RawQuery
    suspend fun posterCandidates(query: SupportSQLiteQuery): List<VodEntity>

    @RawQuery
    suspend fun countRaw(query: SupportSQLiteQuery): Int

    /** A looked-up poster; other artwork fields are only filled when empty or newly found. */
    @Query(
        """
        UPDATE vod SET
            posterUrl = :posterUrl,
            backdropUrl = CASE WHEN :backdropUrl = '' THEN backdropUrl ELSE :backdropUrl END,
            tmdbId = CASE WHEN tmdbId = '' THEN :tmdbId ELSE tmdbId END,
            rating = CASE WHEN rating = '' THEN :rating ELSE rating END
        WHERE id = :id
        """,
    )
    suspend fun setArtwork(id: String, posterUrl: String, backdropUrl: String, tmdbId: String, rating: String)

    @Query("DELETE FROM vod WHERE playlistId = :playlistId")
    suspend fun deleteByPlaylist(playlistId: String)

    @Query("UPDATE vod SET watchlist = :flag WHERE id = :id")
    suspend fun setWatchlist(id: String, flag: Boolean)

    @Query("UPDATE vod SET watchlist = 0 WHERE watchlist = 1")
    suspend fun clearWatchlist()

    @Query("UPDATE vod SET localRating = :rating WHERE id = :id")
    suspend fun setRating(id: String, rating: Float)

    @Query("DELETE FROM vod WHERE playlistId = :playlistId AND id NOT IN (:keptIds)")
    suspend fun deleteOrphans(playlistId: String, keptIds: List<String>)

    @Query("DELETE FROM vod WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Transaction
    suspend fun syncVod(playlistId: String, items: List<VodEntity>) {
        val keep = items.mapTo(HashSet(items.size)) { it.id }
        val existing = byKind(playlistId, "MOVIE") + byKind(playlistId, "SERIES")
        val obsolete = existing.map { it.id }.filterNot { it in keep }
        items.chunked(SQL_BATCH_SIZE).forEach { upsertAll(it) }
        obsolete.chunked(SQL_BATCH_SIZE).forEach { deleteByIds(it) }
    }

    @Transaction
    suspend fun replacePlaylistVod(playlistId: String, items: List<VodEntity>) {
        deleteByPlaylist(playlistId)
        items.chunked(SQL_BATCH_SIZE).forEach { chunk ->
            upsertAll(chunk.map { it.copy(pk = 0) })
        }
    }

    @Query("SELECT DISTINCT genresCsv FROM vod WHERE playlistId = :playlistId AND kind = :kind")
    suspend fun genreRows(playlistId: String, kind: String): List<String>
}

@Dao
interface EpisodeDao {
    @Query("SELECT * FROM episodes WHERE seriesId = :seriesId ORDER BY season, episode")
    fun observe(seriesId: String): Flow<List<EpisodeEntity>>

    @Query("SELECT * FROM episodes WHERE seriesId = :seriesId ORDER BY season, episode")
    suspend fun bySeries(seriesId: String): List<EpisodeEntity>

    @Query("SELECT * FROM episodes WHERE id = :id LIMIT 1")
    suspend fun byId(id: String): EpisodeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<EpisodeEntity>)

    @Query("DELETE FROM episodes WHERE seriesId = :seriesId")
    suspend fun deleteForSeries(seriesId: String)

    @Query("DELETE FROM episodes WHERE seriesId IN (:seriesIds)")
    suspend fun deleteForSeriesIds(seriesIds: List<String>)

    @Query("DELETE FROM episodes WHERE seriesId IN (SELECT id FROM vod WHERE playlistId = :playlistId)")
    suspend fun deleteByPlaylist(playlistId: String)

    @Query("UPDATE episodes SET progress = :progress WHERE id = :id")
    suspend fun setProgress(id: String, progress: Float)

    /**
     * Applies one successful provider detail response as an exact episode snapshot.
     * An empty list therefore clears stale rows, while callers that did not request
     * episode details must not invoke this method. Existing local progress wins.
     */
    @Transaction
    suspend fun replaceSeriesEpisodes(seriesId: String, items: List<EpisodeEntity>) {
        val previous = bySeries(seriesId).associateBy { it.id }
        deleteForSeries(seriesId)
        items.distinctBy { it.id }
            .map { incoming ->
                incoming.copy(
                    pk = 0,
                    seriesId = seriesId,
                    progress = maxOf(incoming.progress, previous[incoming.id]?.progress ?: 0f),
                )
            }
            .chunked(SQL_BATCH_SIZE)
            .forEach { upsertAll(it) }
    }
}

@Dao
interface PlaylistLibraryDao {
    @Query("SELECT * FROM playlist_libraries ORDER BY name COLLATE NOCASE, id")
    fun observeAll(): Flow<List<PlaylistLibraryEntity>>

    @Query("SELECT * FROM playlist_library_sources ORDER BY libraryId, position")
    fun observeAllMemberships(): Flow<List<PlaylistLibrarySourceEntity>>

    @Query(
        """
        SELECT p.* FROM playlists p
        INNER JOIN playlist_library_sources s ON s.playlistId = p.id
        WHERE s.libraryId = :libraryId AND p.enabled = 1
        ORDER BY s.position
        """,
    )
    fun observeEnabledSources(libraryId: String): Flow<List<PlaylistEntity>>

    @Query(
        """
        SELECT s.playlistId FROM playlist_library_sources s
        INNER JOIN playlists p ON p.id = s.playlistId
        WHERE s.libraryId = :libraryId AND p.enabled = 1
        """
    )
    suspend fun enabledSourceIds(libraryId: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLibrary(entity: PlaylistLibraryEntity)

    @Query("DELETE FROM playlist_library_sources WHERE libraryId = :libraryId")
    suspend fun deleteSources(libraryId: String)

    @Insert
    suspend fun insertSources(entities: List<PlaylistLibrarySourceEntity>)

    @Query("DELETE FROM playlist_libraries WHERE id = :id")
    suspend fun deleteLibrary(id: String)
}

@Dao
interface RecordingDao {
    @Query("SELECT * FROM recordings ORDER BY startMs DESC")
    fun observeAll(): Flow<List<RecordingEntity>>

    @Query("SELECT * FROM recordings WHERE id = :id LIMIT 1")
    suspend fun byId(id: String): RecordingEntity?

    @Query("SELECT * FROM recordings WHERE channelId = :channelId AND programId = :programId AND status IN ('SCHEDULED', 'RECORDING') LIMIT 1")
    suspend fun activeForProgram(channelId: String, programId: String): RecordingEntity?

    @Query("SELECT * FROM recordings WHERE status = :status ORDER BY startMs")
    suspend fun byStatus(status: String): List<RecordingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: RecordingEntity)

    @Query("DELETE FROM recordings WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT * FROM recordings WHERE channelId IN (SELECT id FROM channels WHERE playlistId = :playlistId)")
    suspend fun byPlaylist(playlistId: String): List<RecordingEntity>

    @Query("DELETE FROM recordings WHERE channelId IN (SELECT id FROM channels WHERE playlistId = :playlistId)")
    suspend fun deleteByPlaylist(playlistId: String)

    @Query(
        "UPDATE recordings SET status = :status, fileUri = :uri, bytes = :bytes, " +
            "failureReason = CASE WHEN :status = 'FAILED' THEN failureReason ELSE 'NONE' END, " +
            "failedAtMs = CASE WHEN :status = 'FAILED' THEN failedAtMs ELSE 0 END, " +
            "lastProgressAtMs = :progressAtMs " +
            "WHERE id = :id AND status IN ('SCHEDULED', 'RECORDING')",
    )
    suspend fun updateProgressIfActive(
        id: String,
        status: String,
        uri: String,
        bytes: Long,
        progressAtMs: Long,
    ): Int

    @Query(
        "UPDATE recordings SET status = :status, fileUri = :uri, bytes = :bytes, " +
            "failureReason = :failureReason, failedAtMs = :failedAtMs " +
            "WHERE id = :id AND status IN ('SCHEDULED', 'RECORDING')",
    )
    suspend fun finishIfActive(
        id: String,
        status: String,
        uri: String,
        bytes: Long,
        failureReason: String,
        failedAtMs: Long,
    ): Int

    @Query(
        "UPDATE recordings SET status = 'FAILED', failureReason = :reason, failedAtMs = :failedAtMs " +
            "WHERE id = :id AND status IN ('SCHEDULED', 'RECORDING')",
    )
    suspend fun markFailedIfActive(id: String, reason: String, failedAtMs: Long): Int

    @Query(
        "UPDATE recordings SET status = 'FAILED', failureReason = 'OUTPUT_MISSING', failedAtMs = :failedAtMs " +
            "WHERE id = :id AND status = 'COMPLETED'",
    )
    suspend fun markOutputMissingIfCompleted(id: String, failedAtMs: Long): Int

    @Query(
        "UPDATE recordings SET status = 'COMPLETED', bytes = :bytes, failureReason = 'NONE', failedAtMs = 0 " +
            "WHERE id = :id AND status = 'FAILED' AND failureReason = 'OUTPUT_MISSING'",
    )
    suspend fun restoreCompletedIfOutputReturns(id: String, bytes: Long): Int

    @Query("SELECT * FROM recordings WHERE programId LIKE :programPrefix || '%' AND status IN ('SCHEDULED', 'RECORDING') ORDER BY startMs")
    suspend fun activeForProgramPrefix(programPrefix: String): List<RecordingEntity>

    @Query("SELECT * FROM recordings WHERE ruleId = :ruleId AND status IN ('SCHEDULED', 'RECORDING') ORDER BY startMs")
    suspend fun activeForRule(ruleId: String): List<RecordingEntity>

    @Query("SELECT programId FROM recordings WHERE channelId = :channelId")
    suspend fun programIdsForChannel(channelId: String): List<String>
}

@Dao
interface RecordingRuleDao {
    @Query("SELECT * FROM recording_rules ORDER BY nextStartMs")
    fun observeAll(): Flow<List<RecordingRuleEntity>>

    @Query("SELECT * FROM recording_rules WHERE enabled = 1 ORDER BY nextStartMs")
    suspend fun enabled(): List<RecordingRuleEntity>

    @Query("SELECT * FROM recording_rules WHERE id = :id LIMIT 1")
    suspend fun byId(id: String): RecordingRuleEntity?

    @Query("SELECT * FROM recording_rules WHERE channelId IN (SELECT id FROM channels WHERE playlistId = :playlistId)")
    suspend fun byPlaylist(playlistId: String): List<RecordingRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: RecordingRuleEntity)

    @Query("UPDATE recording_rules SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean)

    @Query("UPDATE recording_rules SET nextStartMs = :nextStartMs WHERE id = :id")
    suspend fun setNextStart(id: String, nextStartMs: Long)

    @Query("DELETE FROM recording_rules WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface SeriesRecordingRuleDao {
    @Query("SELECT * FROM series_recording_rules ORDER BY enabled DESC, nextStartMs")
    fun observeAll(): Flow<List<SeriesRecordingRuleEntity>>

    @Query("SELECT * FROM series_recording_rules WHERE enabled = 1 ORDER BY nextStartMs")
    suspend fun enabled(): List<SeriesRecordingRuleEntity>

    @Query("SELECT * FROM series_recording_rules WHERE id = :id LIMIT 1")
    suspend fun byId(id: String): SeriesRecordingRuleEntity?

    @Query("SELECT * FROM series_recording_rules WHERE channelId = :channelId AND matchKey = :matchKey LIMIT 1")
    suspend fun byMatch(channelId: String, matchKey: String): SeriesRecordingRuleEntity?

    @Query("SELECT * FROM series_recording_rules WHERE channelId IN (SELECT id FROM channels WHERE playlistId = :playlistId)")
    suspend fun byPlaylist(playlistId: String): List<SeriesRecordingRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SeriesRecordingRuleEntity)

    @Query("UPDATE series_recording_rules SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean)

    @Query("UPDATE series_recording_rules SET nextStartMs = :nextStartMs WHERE id = :id")
    suspend fun setNextStart(id: String, nextStartMs: Long)

    @Query("UPDATE series_recording_rules SET lastHandledStartMs = :startMs, nextStartMs = :nextStartMs WHERE id = :id")
    suspend fun advance(id: String, startMs: Long, nextStartMs: Long)

    @Query("DELETE FROM series_recording_rules WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface ProgramReminderDao {
    @Query("SELECT * FROM program_reminders ORDER BY startMs")
    fun observeAll(): Flow<List<ProgramReminderEntity>>

    @Query("SELECT * FROM program_reminders WHERE id = :id LIMIT 1")
    suspend fun byId(id: String): ProgramReminderEntity?

    @Query("SELECT * FROM program_reminders ORDER BY startMs")
    suspend fun all(): List<ProgramReminderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ProgramReminderEntity)

    @Query("DELETE FROM program_reminders WHERE id = :id")
    suspend fun delete(id: String)

    /** Must run before the playlist's channels are deleted: it finds them through `channels`. */
    @Query("DELETE FROM program_reminders WHERE channelId IN (SELECT id FROM channels WHERE playlistId = :playlistId)")
    suspend fun deleteByPlaylist(playlistId: String)
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM watch_history ORDER BY atMs DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<WatchHistoryEntity>>

    @Query("SELECT * FROM watch_history WHERE kind IN ('MOVIE', 'SERIES') ORDER BY atMs DESC LIMIT :limit")
    fun observeContinueWatching(limit: Int): Flow<List<WatchHistoryEntity>>

    @Query("SELECT * FROM watch_history ORDER BY atMs DESC LIMIT :limit")
    suspend fun recent(limit: Int): List<WatchHistoryEntity>

    @Query("SELECT * FROM watch_history WHERE kind = :kind ORDER BY atMs DESC LIMIT :limit")
    fun observeByKind(kind: String, limit: Int): Flow<List<WatchHistoryEntity>>

    @Query("SELECT * FROM watch_history WHERE refId = :refId LIMIT 1")
    suspend fun byRef(refId: String): WatchHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: WatchHistoryEntity)

    @Query("DELETE FROM watch_history WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM watch_history")
    suspend fun deleteAll()

    @Query(
        """
        DELETE FROM watch_history WHERE refId IN (
            SELECT id FROM channels WHERE playlistId = :playlistId
            UNION
            SELECT id FROM vod WHERE playlistId = :playlistId
            UNION
            SELECT id FROM episodes WHERE seriesId IN (SELECT id FROM vod WHERE playlistId = :playlistId)
        )
        """,
    )
    suspend fun deleteByPlaylist(playlistId: String)

    @Query(
        """
        SELECT c.* FROM channels c
        INNER JOIN watch_history h ON h.refId = c.id
        WHERE c.playlistId = :playlistId AND h.kind = 'LIVE'
        ORDER BY h.atMs DESC
        LIMIT 40
        """,
    )
    fun observeRecentChannels(playlistId: String): Flow<List<ChannelEntity>>
}

@Dao
interface EpgSourceDao {
    @Query("SELECT * FROM epg_sources WHERE playlistId = :playlistId")
    fun observe(playlistId: String): Flow<List<EpgSourceEntity>>

    @Query("SELECT * FROM epg_sources WHERE playlistId = :playlistId")
    suspend fun byPlaylist(playlistId: String): List<EpgSourceEntity>

    @Query("SELECT * FROM epg_sources WHERE id = :id LIMIT 1")
    suspend fun byId(id: String): EpgSourceEntity?

    @Query("SELECT * FROM epg_sources WHERE enabled = 1")
    suspend fun enabled(): List<EpgSourceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: EpgSourceEntity)

    @Query("DELETE FROM epg_sources WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM epg_sources WHERE playlistId = :playlistId")
    suspend fun deleteByPlaylist(playlistId: String)
}

@Dao
interface XmltvChannelDao {
    @Query("DELETE FROM xmltv_channels")
    suspend fun deleteAll()
    @Query("SELECT * FROM xmltv_channels")
    suspend fun listAll(): List<XmltvChannelEntity>

    /** [like] is a `%escaped%` pattern from `SqlLike.contains`; user `%`/`_` never widen the match. */
    @Query("SELECT * FROM xmltv_channels WHERE displayName LIKE :like ESCAPE '\\' LIMIT 40")
    suspend fun search(like: String): List<XmltvChannelEntity>

    @Query("SELECT * FROM xmltv_channels WHERE xmltvId = :id LIMIT 1")
    suspend fun byXmltvId(id: String): XmltvChannelEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<XmltvChannelEntity>)

    @Query("DELETE FROM xmltv_channels WHERE sourceId = :sourceId")
    suspend fun deleteBySource(sourceId: String)
}

@Dao
interface DiagnosticsDao {
    @Query("SELECT * FROM diagnostics WHERE id = 1")
    suspend fun get(): DiagnosticsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DiagnosticsEntity)
}

private const val SQL_BATCH_SIZE = 500

