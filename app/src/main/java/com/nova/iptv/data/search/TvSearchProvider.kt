package com.nova.iptv.data.search

import android.app.SearchManager
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import androidx.sqlite.db.SimpleSQLiteQuery
import com.nova.iptv.core.util.ParentalSearchPolicy
import com.nova.iptv.data.local.FtsSearchQuery
import com.nova.iptv.data.local.NovaDatabase
import com.nova.iptv.data.local.SettingsRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

class TvSearchProvider : ContentProvider() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface SearchProviderEntryPoint {
        fun database(): NovaDatabase
        fun settingsRepository(): SettingsRepository
    }

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<String>?,
        selection: String?,
        selectionArgs: Array<String>?,
        sortOrder: String?,
    ): Cursor {
        val query = uri.lastPathSegment ?: return MatrixCursor(emptyArray())

        val columns = arrayOf(
            SearchManager.SUGGEST_COLUMN_INTENT_DATA_ID,
            SearchManager.SUGGEST_COLUMN_TEXT_1,
            SearchManager.SUGGEST_COLUMN_TEXT_2,
            SearchManager.SUGGEST_COLUMN_RESULT_CARD_IMAGE,
            SearchManager.SUGGEST_COLUMN_CONTENT_TYPE,
            SearchManager.SUGGEST_COLUMN_VIDEO_WIDTH,
            SearchManager.SUGGEST_COLUMN_VIDEO_HEIGHT,
        )

        val matrix = MatrixCursor(columns)
        // Android TV sends "search_suggest_query" as the last segment for the initial empty ping
        if (query.isBlank() || query == "search_suggest_query") return matrix

        // Use applicationContext explicitly — required for Hilt EntryPointAccessors on some OEM ROMs
        val ctx = context?.applicationContext ?: return matrix
        val entryPoint = EntryPointAccessors.fromApplication(ctx, SearchProviderEntryPoint::class.java)
        val db = entryPoint.database()
        val settingsRepo = entryPoint.settingsRepository()
        val appSettings = runBlocking {
            withTimeoutOrNull(500L) {
                settingsRepo.loadedSettings.filterNotNull().first()
            } ?: settingsRepo.settings.value
        }

        val statement = buildQuery(
            query = query,
            parentalEnabled = appSettings.parentalEnabled,
            lockedGroups = appSettings.lockedGroups,
        ) ?: return matrix
        val cursor = db.channels().searchCursor(SimpleSQLiteQuery(statement.sql, statement.args))

        cursor.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                val name = c.getString(1)
                val groupName = c.getString(2)
                val rawImage = c.getString(3)
                val itemType = c.getString(4)
                val image = rawImage.takeIf { !it.isNullOrBlank() }
                val dataId = "$itemType:$id"
                matrix.addRow(arrayOf(dataId, name, groupName, image, "video/mp4", 1920, 1080))
            }
        }
        return matrix
    }

    override fun getType(uri: Uri): String? = SearchManager.SUGGEST_MIME_TYPE
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?): Int = 0

    companion object {
        data class SearchStatement(val sql: String, val args: Array<Any>)

        fun buildQuery(
            query: String,
            parentalEnabled: Boolean = false,
            lockedGroups: Set<String> = emptySet(),
        ): SearchStatement? {
            val match = FtsSearchQuery.prefix(query)
            if (match.isBlank()) return null

            val (parentalClause, parentalArgs) = ParentalSearchPolicy.channelWhereClause(
                parentalEnabled = parentalEnabled,
                lockedGroups = lockedGroups,
            )
            val (vodParentalClause, vodParentalArgs) = ParentalSearchPolicy.vodWhereClause(
                parentalEnabled = parentalEnabled,
                lockedGroups = lockedGroups,
                tableAlias = "v",
            )

            val sql = """
                SELECT c.id, c.name AS title, COALESCE(NULLIF(o.customGroupName, ''), c.groupName) AS subtitle, c.logoUrl AS image, 'channel' AS itemType
                FROM channels c
                INNER JOIN playlists p ON p.id = c.playlistId AND p.enabled = 1
                LEFT JOIN channel_overrides o ON o.channelId = c.id
                WHERE c.pk IN (SELECT rowid FROM channel_fts WHERE channel_fts MATCH ?) AND c.hidden = 0 $parentalClause
                UNION ALL
                SELECT v.id, v.title,
                       CASE WHEN v.kind = 'SERIES' THEN 'Series' ELSE 'Movie' END,
                       v.posterUrl,
                       CASE WHEN v.kind = 'SERIES' THEN 'series' ELSE 'movie' END
                FROM vod v
                INNER JOIN playlists p ON p.id = v.playlistId AND p.enabled = 1
                WHERE v.pk IN (SELECT rowid FROM vod_fts WHERE title MATCH ?) $vodParentalClause
                LIMIT 30
            """.trimIndent()
            val args = arrayOf<Any>(
                match,
                *parentalArgs.toTypedArray(),
                match,
                *vodParentalArgs.toTypedArray(),
            )
            return SearchStatement(sql, args)
        }
    }
}
