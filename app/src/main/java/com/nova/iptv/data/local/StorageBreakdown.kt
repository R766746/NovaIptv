package com.nova.iptv.data.local

import com.nova.iptv.domain.model.TableUsage

/**
 * Pure grouping rules behind [StorageDiagnostics], kept free of Android so they are unit tested.
 *
 * SQLite stores every table and every index as its own b-tree, and an FTS4 search index as several
 * hidden tables (`vod_fts_segments`, `vod_fts_segdir`, ...). People care about "the movie table" or
 * "the movie search index", so each b-tree is credited to the table that owns it.
 */
internal object StorageBreakdown {
    /** One row of `sqlite_master`. */
    data class SchemaObject(val name: String, val type: String, val tableName: String, val sql: String?)

    private val FTS_SHADOW_SUFFIXES = listOf("_segments", "_segdir", "_docsize", "_stat", "_content")

    /** SQLite's and Room's own bookkeeping tables: sized, but not row-counted. */
    private val INTERNAL_TABLES = setOf("room_master_table", "android_metadata", "sqlite_sequence")

    fun virtualTables(schema: List<SchemaObject>): Set<String> = schema
        .filter { it.type == "table" && it.sql?.trimStart()?.startsWith("CREATE VIRTUAL TABLE", ignoreCase = true) == true }
        .mapTo(LinkedHashSet()) { it.name }

    /** The virtual table a hidden FTS table belongs to, or null if [name] is not one. */
    fun ftsOwner(name: String, virtualTables: Set<String>): String? = virtualTables.firstOrNull { vt ->
        FTS_SHADOW_SUFFIXES.any { suffix -> name == vt + suffix }
    }

    /** The user-facing table a b-tree (table, index or hidden FTS table) is credited to. */
    fun ownerOf(name: String, schema: Map<String, SchemaObject>, virtualTables: Set<String>): String {
        if (name == "sqlite_schema" || name == "sqlite_master") return "sqlite_master"
        val obj = schema[name]
        val table = if (obj != null && obj.type == "index") obj.tableName else name
        return ftsOwner(table, virtualTables) ?: table
    }

    /** Ordinary tables whose rows are worth counting: no hidden FTS tables, no bookkeeping. */
    fun countableTables(schema: List<SchemaObject>): List<String> {
        val virtual = virtualTables(schema)
        return schema
            .filter { it.type == "table" && it.name !in virtual }
            .map { it.name }
            .filter { !it.startsWith("sqlite_") && it !in INTERNAL_TABLES && ftsOwner(it, virtual) == null }
    }

    /** Sums per-b-tree bytes (from `dbstat`) into per-table bytes. */
    fun groupBytes(btreeBytes: Map<String, Long>, schema: List<SchemaObject>): Map<String, Long> {
        val byName = schema.associateBy { it.name }
        val virtual = virtualTables(schema)
        val out = LinkedHashMap<String, Long>()
        btreeBytes.forEach { (name, bytes) ->
            val owner = ownerOf(name, byName, virtual)
            out[owner] = (out[owner] ?: 0L) + bytes
        }
        return out
    }

    /**
     * Joins row counts and sizes into one list, largest first. Tables with no measured size sort
     * by row count after the measured ones.
     */
    fun merge(rows: Map<String, Long>, bytes: Map<String, Long>, virtualTables: Set<String>): List<TableUsage> {
        val names = LinkedHashSet<String>().apply {
            addAll(rows.keys)
            addAll(bytes.keys)
            addAll(virtualTables)
        }
        return names
            .map { name -> TableUsage(name = name, rows = rows[name], bytes = bytes[name]) }
            .sortedWith(
                compareByDescending<TableUsage> { it.bytes ?: -1L }
                    .thenByDescending { it.rows ?: -1L }
                    .thenBy { it.name },
            )
    }
}
