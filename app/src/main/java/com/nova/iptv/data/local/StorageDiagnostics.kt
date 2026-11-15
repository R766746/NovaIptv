package com.nova.iptv.data.local

import android.content.Context
import androidx.sqlite.db.SimpleSQLiteQuery
import com.nova.iptv.domain.model.StorageReport
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Measures what the app database is made of. Read-only: it never changes or compacts anything.
 *
 * Sizes come from SQLite's `dbstat` table when the device's SQLite has it. Without it only the
 * search indexes can be sized (from their stored blobs) and every other table reports rows only;
 * [StorageReport.bytesExact] says which case applied.
 */
@Singleton
class StorageDiagnostics @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: NovaDatabase,
) {
    suspend fun read(): StorageReport = withContext(Dispatchers.IO) {
        val file = context.getDatabasePath(db.openHelper.databaseName ?: DATABASE_NAME)
        val schema = schema()
        val virtual = StorageBreakdown.virtualTables(schema)
        val rows = StorageBreakdown.countableTables(schema).associateWith { table ->
            longOrNull("SELECT COUNT(*) FROM ${quote(table)}") ?: 0L
        }
        val btrees = dbstatBytes()
        val bytes = if (btrees != null) {
            StorageBreakdown.groupBytes(btrees, schema)
        } else {
            virtual.associateWith { ftsBlobBytes(it) }
        }
        StorageReport(
            fileBytes = file.lengthOrZero(),
            walBytes = File(file.path + "-wal").lengthOrZero(),
            pageSize = longOrNull("PRAGMA page_size") ?: 0L,
            pageCount = longOrNull("PRAGMA page_count") ?: 0L,
            freePages = longOrNull("PRAGMA freelist_count") ?: 0L,
            journalMode = stringOrNull("PRAGMA journal_mode").orEmpty(),
            tables = StorageBreakdown.merge(rows, bytes, virtual),
            bytesExact = btrees != null,
        )
    }

    private fun schema(): List<StorageBreakdown.SchemaObject> =
        db.query(SimpleSQLiteQuery("SELECT name, type, tbl_name, sql FROM sqlite_master")).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        StorageBreakdown.SchemaObject(
                            name = c.getString(0),
                            type = c.getString(1),
                            tableName = c.getString(2),
                            sql = if (c.isNull(3)) null else c.getString(3),
                        ),
                    )
                }
            }
        }

    /** Bytes per b-tree, or null when this SQLite build has no `dbstat` table. */
    private fun dbstatBytes(): Map<String, Long>? = try {
        db.query(SimpleSQLiteQuery("SELECT name, SUM(pgsize) FROM dbstat GROUP BY name")).use { c ->
            buildMap { while (c.moveToNext()) put(c.getString(0), c.getLong(1)) }
        }
    } catch (e: Exception) {
        Timber.i("dbstat unavailable; storage diagnostics will size search indexes only")
        null
    }

    /** Approximate size of an FTS4 index: its stored segment, root and document-size blobs. */
    private fun ftsBlobBytes(table: String): Long = listOf(
        "SELECT SUM(LENGTH(block)) FROM ${quote(table + "_segments")}",
        "SELECT SUM(LENGTH(root)) FROM ${quote(table + "_segdir")}",
        "SELECT SUM(LENGTH(size)) FROM ${quote(table + "_docsize")}",
    ).sumOf { longOrNull(it) ?: 0L }

    private fun longOrNull(sql: String): Long? = try {
        db.query(SimpleSQLiteQuery(sql)).use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null }
    } catch (e: Exception) {
        null
    }

    private fun stringOrNull(sql: String): String? = try {
        db.query(SimpleSQLiteQuery(sql)).use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getString(0) else null }
    } catch (e: Exception) {
        null
    }

    private fun quote(identifier: String) = "\"" + identifier.replace("\"", "\"\"") + "\""

    private fun File.lengthOrZero(): Long = if (exists()) length() else 0L

    companion object {
        const val DATABASE_NAME = "nova.db"
    }
}
