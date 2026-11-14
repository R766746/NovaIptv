package com.nova.iptv.domain.model

/**
 * What the app database is made of, for the Diagnostics screen.
 *
 * Long-lived installs were found with 200 MB to 1 GB databases while a fresh import of the same
 * catalog is about 116 MB. This report shows which table (with its indexes) holds the space and
 * how much of the file is free pages that only a compaction would return.
 */
data class StorageReport(
    val fileBytes: Long,
    val walBytes: Long,
    val pageSize: Long,
    val pageCount: Long,
    val freePages: Long,
    val journalMode: String,
    /** Largest first. */
    val tables: List<TableUsage>,
    /**
     * True when every table's size was measured (SQLite `dbstat`). False when the device's SQLite
     * lacks it: then only the search indexes have a byte size and other tables show rows only.
     */
    val bytesExact: Boolean,
) {
    val freeBytes: Long get() = freePages * pageSize
    val freePercent: Int get() = if (pageCount <= 0) 0 else ((freePages * 100) / pageCount).toInt()
}

/** One table together with its indexes; for a search index, its storage tables. */
data class TableUsage(
    val name: String,
    /** Null for a search index, whose row count mirrors its content table. */
    val rows: Long?,
    /** Null when the size could not be measured on this device. */
    val bytes: Long?,
)
