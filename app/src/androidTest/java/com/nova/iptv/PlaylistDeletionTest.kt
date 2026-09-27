package com.nova.iptv

import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nova.iptv.data.local.NovaDatabase
import com.nova.iptv.data.local.deletePlaylistRows
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Deleting a playlist must leave nothing of it behind (plan item C3: the schema has no foreign
 * keys, so every table is cleared by hand in [deletePlaylistRows]).
 *
 * The seed is generated from the live schema: one row per table for playlist A and one for B,
 * with every playlistId / channelId column pointing at that playlist or its channel. A table
 * added later with either column is therefore seeded and checked automatically; if
 * deletePlaylistRows forgets it, this test fails.
 */
@RunWith(AndroidJUnit4::class)
class PlaylistDeletionTest {
    private lateinit var database: NovaDatabase
    private val sql: SupportSQLiteDatabase get() = database.openHelper.writableDatabase

    @Before
    fun openDatabase() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            NovaDatabase::class.java,
        ).build()
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun deletingAPlaylistClearsEveryRowThatBelongsToIt() {
        val tables = userTables()
        assertTrue("schema discovery found too few tables: $tables", tables.size >= 10)
        seed(tables, owner = "A", n = 1)
        seed(tables, owner = "B", n = 2)

        runBlocking { database.deletePlaylistRows("A") }

        val checked = mutableListOf<String>()
        for (table in tables) {
            val columns = columnsOf(table).map { it.name }
            if ("playlistId" in columns) {
                assertEquals("$table rows of deleted playlist", 0, count(table, "playlistId", "A"))
                assertEquals("$table rows of the other playlist", 1, count(table, "playlistId", "B"))
                checked += "$table.playlistId"
            }
            if ("channelId" in columns) {
                assertEquals("$table rows for deleted playlist's channel", 0, count(table, "channelId", "ch-A"))
                assertEquals("$table rows for the other playlist's channel", 1, count(table, "channelId", "ch-B"))
                checked += "$table.channelId"
            }
        }
        // Tables that reach the playlist indirectly.
        assertEquals(0, count("playlists", "id", "A"))
        assertEquals(1, count("playlists", "id", "B"))
        assertEquals("episodes of the deleted playlist's series", 0, count("episodes", "seriesId", "vod-A"))
        assertEquals(1, count("episodes", "seriesId", "vod-B"))
        assertEquals("watch history of deleted channels", 0, count("watch_history", "refId", "ch-A"))
        assertEquals(1, count("watch_history", "refId", "ch-B"))
        assertEquals("XMLTV channel list of the deleted EPG", 0, count("xmltv_channels", "sourceId", xmltvSource("A")))
        assertEquals(1, count("xmltv_channels", "sourceId", xmltvSource("B")))

        // The tables this change was about; guards against schema discovery silently skipping them.
        for (expected in listOf(
            "channel_group_positions.playlistId",
            "virtual_group_channels.playlistId",
            "playlist_library_sources.playlistId",
            "program_reminders.channelId",
        )) {
            assertTrue("$expected was not checked; checked=$checked", expected in checked)
        }
    }

    private data class Column(val name: String, val type: String, val isRowIdPk: Boolean)

    private fun userTables(): List<String> =
        sql.query("SELECT name FROM sqlite_master WHERE type = 'table' ORDER BY name").use { c ->
            buildList {
                while (c.moveToNext()) {
                    val name = c.getString(0)
                    val internal = name.startsWith("sqlite_") || name == "room_master_table" ||
                        name == "android_metadata" || "_fts" in name
                    if (!internal) add(name)
                }
            }
        }

    private fun columnsOf(table: String): List<Column> =
        sql.query("PRAGMA table_info(`$table`)").use { c ->
            val name = c.getColumnIndexOrThrow("name")
            val type = c.getColumnIndexOrThrow("type")
            val pk = c.getColumnIndexOrThrow("pk")
            buildList {
                while (c.moveToNext()) {
                    val colName = c.getString(name)
                    val colType = c.getString(type).uppercase()
                    // Room's autoGenerate key: let SQLite assign it.
                    add(Column(colName, colType, isRowIdPk = c.getInt(pk) == 1 && colName == "pk" && colType == "INTEGER"))
                }
            }
        }

    private fun seed(tables: List<String>, owner: String, n: Int) {
        for (table in tables) {
            val columns = columnsOf(table).filterNot { it.isRowIdPk }
            val values: Array<Any?> = columns.map { valueFor(table, it, owner, n) }.toTypedArray()
            val names = columns.joinToString(", ") { "`${it.name}`" }
            val marks = columns.joinToString(", ") { "?" }
            sql.execSQL("INSERT INTO `$table` ($names) VALUES ($marks)", values)
        }
    }

    private fun valueFor(table: String, column: Column, owner: String, n: Int): Any = when {
        table == "playlists" && column.name == "id" -> owner
        table == "channels" && column.name == "id" -> "ch-$owner"
        table == "vod" && column.name == "id" -> "vod-$owner"
        column.name == "playlistId" -> owner
        column.name == "channelId" -> "ch-$owner"
        column.name == "seriesId" -> "vod-$owner"
        table == "watch_history" && column.name == "refId" -> "ch-$owner"
        table == "xmltv_channels" && column.name == "sourceId" -> xmltvSource(owner)
        column.type.startsWith("INT") -> n
        column.type == "REAL" -> n.toDouble()
        else -> "$owner-$table-${column.name}"
    }

    /** Same key PlaylistRepository/EpgRepository use for a playlist's own EPG url. */
    private fun xmltvSource(owner: String): String =
        "$owner\u0000$owner-playlists-epgUrl".hashCode().toString()

    private fun count(table: String, column: String, value: String): Int =
        sql.query("SELECT COUNT(*) FROM `$table` WHERE `$column` = ?", arrayOf<Any?>(value)).use { c ->
            c.moveToFirst()
            c.getInt(0)
        }
}
