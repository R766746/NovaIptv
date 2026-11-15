package com.nova.iptv.data.local

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps the search indexes from growing without bound.
 *
 * Each guide refresh replaces every programme, and FTS4 keeps the replaced entries in older index
 * segments until a merge that includes the oldest one, which in practice never happened. Measured on
 * an Onn TV: 465 MB of `program_fts` for 31 MB of programmes, in a 579 MB database. `optimize`
 * merges an index back to its live size (there: 15.5 MB, file 121 MB, same row counts).
 *
 * No VACUUM is needed: Android creates databases with auto_vacuum on, so pages freed by the merge
 * are returned to the file system at commit (free-page count read 0 throughout).
 *
 * The first merge on a bloated install is slow (about 7 minutes on the Onn) and holds the write
 * connection; readers keep working (WAL). Later merges only rewrite a live-sized index.
 */
@Singleton
class DatabaseMaintenance @Inject constructor(
    private val db: NovaDatabase,
) {
    private val mutex = Mutex()

    /** After a guide import: merge the guide search index. Returns the indexes merged. */
    suspend fun afterGuideIngest(): List<String> = optimize(listOf(PROGRAM_FTS))

    /** After a movie/series refresh had to rewrite rows: merge the catalog search index. */
    suspend fun afterCatalogRewrite(): List<String> = optimize(listOf(VOD_FTS))

    /** The Diagnostics "Compact now" action: merge every search index. */
    suspend fun compactNow(): List<String> = optimize(ALL_FTS)

    private suspend fun optimize(tables: List<String>): List<String> = withContext(Dispatchers.IO) {
        mutex.withLock { tables.filter { optimize(it) } }
    }

    private fun optimize(table: String): Boolean = try {
        val started = System.currentTimeMillis()
        db.openHelper.writableDatabase.execSQL("INSERT INTO $table($table) VALUES('optimize')")
        Timber.i("optimized %s in %d ms", table, System.currentTimeMillis() - started)
        true
    } catch (e: Exception) {
        // Not fatal: the index keeps working, only larger, and the next run tries again.
        Timber.w(e, "could not optimize %s", table)
        false
    }

    companion object {
        const val PROGRAM_FTS = "program_fts"
        const val VOD_FTS = "vod_fts"
        val ALL_FTS = listOf(PROGRAM_FTS, VOD_FTS, "channel_fts")
    }
}
