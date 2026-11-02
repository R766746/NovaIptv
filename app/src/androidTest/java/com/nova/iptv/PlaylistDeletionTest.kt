package com.nova.iptv

import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nova.iptv.data.local.NovaDatabase
import com.nova.iptv.data.local.deletePlaylistRows
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Deleting a playlist must leave nothing of it behind (plan item C3). Only
 * playlist_library_sources has a cascading foreign key to playlists; every other table is
 * cleared by hand in [deletePlaylistRows].
 *
 * The seed is generated from the live schema: one row per table for playlist A and one for B,
 * with every playlistId / channelId / foreign-key column pointing at that playlist's rows. A
 * table added later with either column is therefore seeded and checked automatically; if
 * deletePlaylistRows forgets it (and no cascade covers it), this test fails.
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
        // Room enables foreign keys; defer the checks to commit so table order does not matter.
        sql.beginTransaction()
        try {
            sql.execSQL("PRAGMA defer_foreign_keys = ON")
            seed(tables, owner = "A", n = 1)
            seed(tables, owner = "B", n = 2)
            sql.setTransactionSuccessful()
        } finally {
            sql.endTransaction()
        }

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

        // The tables the C3 review looked at (library sources via cascade); guards against schema
        // discovery silently skipping them.
        for (expected in listOf(
            "channel_group_positions.playlistId",
            "virtual_group_channels.playlistId",
            "playlist_library_sources.playlistId",
            "program_reminders.channelId",
        )) {
            assertTrue("$expected was not checked; checked=$checked", expected in checked)
        }
    }


    @Test
    fun deletingTheOnlyPlaylistClearsAllRows() {
        val tables = userTables()
        sql.beginTransaction()
        try {
            sql.execSQL("PRAGMA defer_foreign_keys = ON")
            seed(tables, owner = "A", n = 1)
            sql.setTransactionSuccessful()
        } finally {
            sql.endTransaction()
        }

        runBlocking { database.deletePlaylistRows("A") }

        for (table in tables) {
            val columns = columnsOf(table).map { it.name }
            if ("playlistId" in columns) {
                assertEquals("$table rows of deleted playlist", 0, count(table, "playlistId", "A"))
            }
            if ("channelId" in columns) {
                assertEquals("$table rows for deleted channel", 0, count(table, "channelId", "ch-A"))
            }
        }
        assertEquals(0, count("playlists", "id", "A"))
    }

    @Test
    fun failureDuringDeletionRollsBackTransaction() {
        val tables = userTables()
        sql.beginTransaction()
        try {
            sql.execSQL("PRAGMA defer_foreign_keys = ON")
            seed(tables, owner = "A", n = 1)
            sql.setTransactionSuccessful()
        } finally {
            sql.endTransaction()
        }

        // Install a SQLite trigger that aborts during channels deletion inside deletePlaylistRows()
        // deletePlaylistRows deletes programs, history, recordings etc. before channels.
        // Trigger abort forces a complete rollback of deletePlaylistRows() Room transaction.
        sql.execSQL("""
            CREATE TRIGGER fail_on_channels_delete
            BEFORE DELETE ON channels
            WHEN OLD.playlistId = 'A'
            BEGIN
                SELECT RAISE(ABORT, 'Simulated failure during channels deletion');
            END;
        """.trimIndent())

        var threw = false
        try {
            runBlocking {
                database.deletePlaylistRows("A")
            }
        } catch (e: Exception) {
            threw = true
        }
        assertTrue("deletePlaylistRows must throw when trigger aborts", threw)

        sql.execSQL("DROP TRIGGER IF EXISTS fail_on_channels_delete")

        // Assert atomic rollback: parent playlist and prior deleted child rows are all restored
        assertEquals("Parent playlist row must be restored", 1, count("playlists", "id", "A"))
        assertEquals("Channels row must still exist", 1, count("channels", "playlistId", "A"))
        assertEquals("Program row for deleted channel must be restored by rollback", 1, count("programs", "channelId", "ch-A"))
        assertEquals("History row (deleted before channels) must be restored by rollback", 1, count("watch_history", "refId", "ch-A"))
        assertEquals("Recordings row (deleted before channels) must be restored by rollback", 1, count("recordings", "playlistId", "A"))
    }

    @Test
    fun concurrentImportRacingWithDeletionCannotResurrectPlaylist() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val vault = com.nova.iptv.data.local.PasswordVault(context)
        val settings = com.nova.iptv.data.local.SettingsRepository(context, vault)
        val recordingRepo = com.nova.iptv.data.recordings.RecordingRepository(
            database,
            settings,
            com.nova.iptv.data.recordings.RecordingSessionRegistry(),
            context,
        )
        val gate = com.nova.iptv.data.playlist.PlaylistOperationGate()
        val repo = com.nova.iptv.data.playlist.PlaylistRepositoryImpl(
            context,
            database,
            vault,
            settings,
            recordingRepo,
            gate,
        )

        val tables = userTables()
        sql.beginTransaction()
        try {
            sql.execSQL("PRAGMA defer_foreign_keys = ON")
            seed(tables, owner = "A", n = 1)
            seed(tables, owner = "B", n = 2)
            sql.setTransactionSuccessful()
        } finally {
            sql.endTransaction()
        }

        val playlistA = com.nova.iptv.domain.model.Playlist(
            id = "A",
            name = "Playlist A",
            type = com.nova.iptv.domain.model.PlaylistType.M3U,
            url = "http://example.com/a.m3u",
        )
        val channelA = com.nova.iptv.domain.model.Channel(
            id = "ch-A-new",
            playlistId = "A",
            number = 1,
            name = "A Channel",
            groupName = "Group A",
            streamUrl = "http://example.com/stream-a",
        )
        val playlistB = com.nova.iptv.domain.model.Playlist(
            id = "B",
            name = "Playlist B",
            type = com.nova.iptv.domain.model.PlaylistType.M3U,
            url = "http://example.com/b.m3u",
        )
        val channelB = com.nova.iptv.domain.model.Channel(
            id = "ch-B-new",
            playlistId = "B",
            number = 99,
            name = "B Channel New",
            groupName = "Group B",
            streamUrl = "http://example.com/stream-b",
        )
        val vodB = com.nova.iptv.domain.model.VodItem(
            id = "vod-B-new",
            playlistId = "B",
            kind = com.nova.iptv.domain.model.VodKind.MOVIE,
            title = "B Movie",
            streamUrl = "http://example.com/vod-b",
        )

        runBlocking {
            val importInsidePersistence = kotlinx.coroutines.CompletableDeferred<Unit>()
            val allowImportToProceed = kotlinx.coroutines.CompletableDeferred<Unit>()
            var importThrewCancellation = false

            // 1. Launch concurrent in-flight saveImported for Playlist A
            val importJob = launch(Dispatchers.Default) {
                try {
                    repo.saveImported(
                        playlist = playlistA,
                        channels = listOf(channelA),
                        vod = emptyList(),
                        isNew = false,
                        onKindProgress = { _, _, _, _, _, _ ->
                            importInsidePersistence.complete(Unit)
                            kotlinx.coroutines.runBlocking { allowImportToProceed.await() }
                        },
                    )
                } catch (e: kotlinx.coroutines.CancellationException) {
                    importThrewCancellation = true
                }
            }

            // 2. Wait until saveImported has acquired admission and reached persistence
            importInsidePersistence.await()

            // 3. Concurrently invoke deletePlaylist("A") while saveImported is active
            val deleteJob = launch(Dispatchers.Default) {
                repo.deletePlaylist("A")
            }
            // Wait for the actual deletion reservation, not merely for the coroutine to be launched.
            withTimeout(5_000) {
                while (!gate.isDeleting("A")) yield()
            }

            // 4. Unblock saveImported only after deletion has marked A as unavailable.
            allowImportToProceed.complete(Unit)

            importJob.join()
            deleteJob.join()

            assertTrue("In-flight saveImported must be aborted via CancellationException", importThrewCancellation)

            // 5. Verify late import of A is rejected and cannot resurrect A
            var postDeleteThrew = false
            try {
                repo.saveImported(
                    playlist = playlistA,
                    channels = listOf(channelA),
                    vod = emptyList(),
                    isNew = false,
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                postDeleteThrew = true
            }
            assertTrue("Late import must throw and not resurrect deleted playlist", postDeleteThrew)

            // 6. Verify import for B succeeds unaffected
            repo.saveImported(
                playlist = playlistB,
                channels = listOf(channelB),
                vod = listOf(vodB),
                isNew = false,
            )
        }

        // 7. Verify final database state: A is gone, B is preserved and updated
        assertEquals("Playlist A must not exist", 0, count("playlists", "id", "A"))
        assertEquals("Channels of A must not exist", 0, count("channels", "playlistId", "A"))
        assertEquals("Playlist B must still exist", 1, count("playlists", "id", "B"))
        assertEquals("Channels of B must exist", 1, count("channels", "id", "ch-B-new"))
        assertEquals("B's imported VOD must still exist", 1, count("vod", "id", "vod-B-new"))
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

    /** Child column -> parent table, from the schema's declared foreign keys. */
    private fun foreignKeysOf(table: String): Map<String, String> =
        sql.query("PRAGMA foreign_key_list(`$table`)").use { c ->
            val from = c.getColumnIndexOrThrow("from")
            val parent = c.getColumnIndexOrThrow("table")
            buildMap { while (c.moveToNext()) put(c.getString(from), c.getString(parent)) }
        }

    private fun seed(tables: List<String>, owner: String, n: Int) {
        for (table in tables) {
            val columns = columnsOf(table).filterNot { it.isRowIdPk }
            val foreignKeys = foreignKeysOf(table)
            val values: Array<Any?> = columns.map { valueFor(table, it, owner, n, foreignKeys) }.toTypedArray()
            val names = columns.joinToString(", ") { "`${it.name}`" }
            val marks = columns.joinToString(", ") { "?" }
            sql.execSQL("INSERT INTO `$table` ($names) VALUES ($marks)", values)
        }
    }

    /** The text `id` of [owner]'s row in [table]; foreign keys and the special columns use it too. */
    private fun idFor(table: String, owner: String): String = when (table) {
        "playlists" -> owner
        "channels" -> "ch-$owner"
        "vod" -> "vod-$owner"
        else -> "$table-$owner"
    }

    private fun valueFor(
        table: String,
        column: Column,
        owner: String,
        n: Int,
        foreignKeys: Map<String, String>,
    ): Any = when {
        // Numeric first: e.g. diagnostics.id is an INTEGER primary key.
        column.type.startsWith("INT") -> n
        column.type == "REAL" -> n.toDouble()
        column.name in foreignKeys -> idFor(foreignKeys.getValue(column.name), owner)
        column.name == "id" -> idFor(table, owner)
        column.name == "playlistId" -> idFor("playlists", owner)
        column.name == "channelId" -> idFor("channels", owner)
        column.name == "seriesId" -> idFor("vod", owner)
        table == "watch_history" && column.name == "refId" -> idFor("channels", owner)
        table == "xmltv_channels" && column.name == "sourceId" -> xmltvSource(owner)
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
