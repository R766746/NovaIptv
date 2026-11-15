package com.nova.iptv.data.local

import com.nova.iptv.data.local.StorageBreakdown.SchemaObject
import com.nova.iptv.domain.model.StorageReport
import com.nova.iptv.domain.model.TableUsage
import org.junit.Assert.assertEquals
import org.junit.Test

class StorageBreakdownTest {
    private val schema = listOf(
        SchemaObject("vod", "table", "vod", "CREATE TABLE vod (pk INTEGER PRIMARY KEY)"),
        SchemaObject("index_vod_title", "index", "vod", "CREATE INDEX index_vod_title ON vod(title)"),
        SchemaObject("sqlite_autoindex_vod_1", "index", "vod", null),
        SchemaObject(
            "vod_fts",
            "table",
            "vod_fts",
            "CREATE VIRTUAL TABLE vod_fts USING FTS4(title TEXT, content=`vod`)",
        ),
        SchemaObject("vod_fts_segments", "table", "vod_fts_segments", "CREATE TABLE 'vod_fts_segments'(blockid INTEGER PRIMARY KEY, block BLOB)"),
        SchemaObject("vod_fts_segdir", "table", "vod_fts_segdir", "CREATE TABLE 'vod_fts_segdir'(level, idx, root, PRIMARY KEY(level, idx))"),
        SchemaObject("sqlite_autoindex_vod_fts_segdir_1", "index", "vod_fts_segdir", null),
        SchemaObject("vod_fts_docsize", "table", "vod_fts_docsize", "CREATE TABLE 'vod_fts_docsize'(docid INTEGER PRIMARY KEY, size BLOB)"),
        SchemaObject("vod_fts_stat", "table", "vod_fts_stat", "CREATE TABLE 'vod_fts_stat'(id INTEGER PRIMARY KEY, value BLOB)"),
        SchemaObject("programs", "table", "programs", "CREATE TABLE programs (pk INTEGER PRIMARY KEY)"),
        SchemaObject("room_master_table", "table", "room_master_table", "CREATE TABLE room_master_table (id INTEGER)"),
        SchemaObject("android_metadata", "table", "android_metadata", "CREATE TABLE android_metadata (locale TEXT)"),
        SchemaObject("sqlite_sequence", "table", "sqlite_sequence", "CREATE TABLE sqlite_sequence(name,seq)"),
        SchemaObject("vod_fts_BEFORE_UPDATE", "trigger", "vod", "CREATE TRIGGER ..."),
    )

    @Test
    fun `virtual tables are found from their create statement`() {
        assertEquals(setOf("vod_fts"), StorageBreakdown.virtualTables(schema))
    }

    @Test
    fun `indexes and hidden fts tables are credited to their owner`() {
        val bytes = StorageBreakdown.groupBytes(
            mapOf(
                "vod" to 1_000L,
                "index_vod_title" to 200L,
                "sqlite_autoindex_vod_1" to 100L,
                "vod_fts_segments" to 5_000L,
                "vod_fts_segdir" to 300L,
                "sqlite_autoindex_vod_fts_segdir_1" to 50L,
                "vod_fts_docsize" to 400L,
                "vod_fts_stat" to 4L,
                "programs" to 7_000L,
                "sqlite_schema" to 8L,
            ),
            schema,
        )
        assertEquals(
            mapOf(
                "vod" to 1_300L,
                "vod_fts" to 5_754L,
                "programs" to 7_000L,
                "sqlite_master" to 8L,
            ),
            bytes,
        )
    }

    @Test
    fun `only real content tables are row counted`() {
        assertEquals(listOf("vod", "programs"), StorageBreakdown.countableTables(schema))
    }

    @Test
    fun `a table whose name only resembles a shadow table keeps its own name`() {
        val virtual = setOf("vod_fts")
        assertEquals(null, StorageBreakdown.ftsOwner("vod_fts_segments_backup", virtual))
        assertEquals("vod_fts", StorageBreakdown.ftsOwner("vod_fts_segments", virtual))
    }

    @Test
    fun `merge sorts measured tables by size then unmeasured by rows`() {
        val merged = StorageBreakdown.merge(
            rows = mapOf("vod" to 84_000L, "programs" to 28_900L, "channels" to 14_898L),
            bytes = mapOf("vod_fts" to 9_000L, "programs" to 7_000L),
            virtualTables = setOf("vod_fts"),
        )
        assertEquals(
            listOf(
                TableUsage("vod_fts", rows = null, bytes = 9_000L),
                TableUsage("programs", rows = 28_900L, bytes = 7_000L),
                TableUsage("vod", rows = 84_000L, bytes = null),
                TableUsage("channels", rows = 14_898L, bytes = null),
            ),
            merged,
        )
    }

    @Test
    fun `free space is reported as a share of pages`() {
        val report = StorageReport(
            fileBytes = 4096L * 1000,
            walBytes = 0,
            pageSize = 4096,
            pageCount = 1000,
            freePages = 250,
            journalMode = "wal",
            tables = emptyList(),
            bytesExact = true,
        )
        assertEquals(25, report.freePercent)
        assertEquals(4096L * 250, report.freeBytes)
        assertEquals(0, report.copy(pageCount = 0).freePercent)
    }
}
