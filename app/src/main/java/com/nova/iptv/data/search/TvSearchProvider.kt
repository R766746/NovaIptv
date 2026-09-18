package com.nova.iptv.data.search

import android.app.SearchManager
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import androidx.sqlite.db.SimpleSQLiteQuery
import com.nova.iptv.data.local.NovaDatabase
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

class TvSearchProvider : ContentProvider() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface SearchProviderEntryPoint {
        fun database(): NovaDatabase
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
        val db = EntryPointAccessors
            .fromApplication(ctx, SearchProviderEntryPoint::class.java)
            .database()

        // Use @RawQuery DAO — db.query(SupportSQLiteQuery) is @RestrictTo(LIBRARY_GROUP_PREFIX)
        // Column names are camelCase — Room does not apply snake_case by default (no @ColumnInfo)
        val sql = "SELECT id, name, groupName, logoUrl FROM channels WHERE name LIKE ? AND hidden = 0 LIMIT 20"
        val cursor = db.channels().searchRaw(SimpleSQLiteQuery(sql, arrayOf("%$query%")))

        cursor.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                val name = c.getString(1)
                val groupName = c.getString(2)
                val logoUrl = c.getString(3)
                matrix.addRow(arrayOf(id, name, groupName, logoUrl, "video/mp4", 1920, 1080))
            }
        }
        return matrix
    }

    override fun getType(uri: Uri): String? = SearchManager.SUGGEST_MIME_TYPE
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?): Int = 0
}
