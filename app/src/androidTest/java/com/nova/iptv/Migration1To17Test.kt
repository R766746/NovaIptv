package com.nova.iptv

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nova.iptv.data.local.NovaDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The upgrade a user on the very first release actually takes: schema 1 straight to the current
 * schema, through the same migration list the app registers ([NovaDatabase.migrations]).
 *
 * The per-step tests (Migration1To4Test ... Migration17To18Test) each start from a fresh database
 * at their own version. Only a chained run proves that data written at version 1 survives every
 * later step, including the ones that rebuild tables (6->7 playlists, 12->13 search indexes).
 */
@RunWith(AndroidJUnit4::class)
class Migration1To17Test {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        NovaDatabase::class.java,
    )

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun chainHasNoGapsAndEndsAtTheCompiledVersion() {
        val steps = NovaDatabase.migrations { _, _ -> }.map { it.startVersion to it.endVersion }
        val compiled = Room.inMemoryDatabaseBuilder(context, NovaDatabase::class.java).build()
        val current = try {
            compiled.openHelper.writableDatabase.version
        } finally {
            compiled.close()
        }
        assertEquals((1 until current).map { it to it + 1 }, steps)
    }

    @Test
    fun version1UserDataSurvivesTheWholeChain() {
        helper.createDatabase(DB_NAME, 1).use { db ->
            db.execSQL(
                """
                INSERT INTO playlists (id, name, type, url, username, passwordEnc, epgUrl, userAgent,
                    referrer, lastUpdate, autoUpdate, updateIntervalHours)
                VALUES ('playlist-1', 'Provider', 'XTREAM', 'https://example.com', 'user',
                    'plaintext-secret', 'https://example.com/epg.xml', 'agent', 'referrer', 123, 1, 12)
                """.trimIndent(),
            )
            db.execSQL(
                """
                INSERT INTO channels (id, playlistId, number, name, groupName, logoUrl, logoText, logoColor,
                    streamUrl, epgId, catchup, catchupDays, catchupSource, timeshift, userAgent, referrer,
                    favorite, hidden, locked, userOrder, xtreamStreamId)
                VALUES ('ch-1', 'playlist-1', 7, 'Arena Sports', 'Sport', '', 'AS', 0,
                    'https://example.com/1.ts', 'arena.sports', 1, 3, '', '', '', '',
                    1, 0, 1, 7, '1001')
                """.trimIndent(),
            )
            db.execSQL(
                """
                INSERT INTO programs (id, channelId, title, description, category, startMs, endMs, catchup)
                VALUES ('prog-1', 'ch-1', 'Evening Bulletin', 'Headlines', 'News', 1000, 2000, 1)
                """.trimIndent(),
            )
            db.execSQL(
                """
                INSERT INTO vod (id, playlistId, kind, title, year, rating, durationMin, genresCsv, posterUrl,
                    backdropUrl, description, castCsv, director, streamUrl, tmdbId, watchlist, localRating, xtreamId)
                VALUES ('vod-1', 'playlist-1', 'MOVIE', 'Nebula Rising', 2024, '7.1', 118, 'Sci-Fi', '',
                    '', 'A crew adrift', '', '', 'https://example.com/v.mp4', '42', 1, 4.5, '2002')
                """.trimIndent(),
            )
            db.execSQL(
                """
                INSERT INTO episodes (id, seriesId, season, episode, title, durationMin, description, streamUrl, progress)
                VALUES ('ep-1', 'series-1', 1, 2, 'Pilot Part 2', 45, '', 'https://example.com/e.mp4', 0.5)
                """.trimIndent(),
            )
            db.execSQL(
                """
                INSERT INTO recordings (id, title, channelId, programId, startMs, endMs, status, fileUri, bytes)
                VALUES ('rec-1', 'Evening Bulletin', 'ch-1', 'prog-1', 1000, 2000, 'FAILED', '', 0)
                """.trimIndent(),
            )
            db.execSQL(
                """
                INSERT INTO watch_history (id, kind, refId, title, subtitle, positionMs, durationMs, atMs, artwork)
                VALUES ('h-1', 'VOD', 'vod-1', 'Nebula Rising', '', 600000, 7080000, 5000, '')
                """.trimIndent(),
            )
            db.execSQL(
                """
                INSERT INTO epg_sources (id, playlistId, url, enabled, timeShiftHours, name)
                VALUES ('src-1', 'playlist-1', 'https://example.com/extra.xml', 1, -1, 'Extra')
                """.trimIndent(),
            )
        }

        val securedPasswords = mutableMapOf<String, String>()
        val migrations = NovaDatabase.migrations { id, password -> securedPasswords[id] = password }
        val latest = migrations.last().endVersion

        helper.runMigrationsAndValidate(DB_NAME, latest, true, *migrations).use { db ->
            // 6->7 moved the password out of the table; 14->15 added enabled/sortOrder.
            db.query("PRAGMA table_info(playlists)").use { cursor ->
                val name = cursor.getColumnIndexOrThrow("name")
                val columns = buildSet { while (cursor.moveToNext()) add(cursor.getString(name)) }
                assertFalse("passwordEnc must be gone", "passwordEnc" in columns)
            }
            db.query(
                "SELECT name, username, epgUrl, userAgent, referrer, lastUpdate, autoUpdate, " +
                    "updateIntervalHours, enabled, sortOrder FROM playlists WHERE id = 'playlist-1'",
            ).use { c ->
                assertTrue("playlist row must survive", c.moveToFirst())
                assertEquals("Provider", c.getString(0))
                assertEquals("user", c.getString(1))
                assertEquals("https://example.com/epg.xml", c.getString(2))
                assertEquals("agent", c.getString(3))
                assertEquals("referrer", c.getString(4))
                assertEquals(123L, c.getLong(5))
                assertEquals(1, c.getInt(6))
                assertEquals(12, c.getInt(7))
                assertEquals(1, c.getInt(8))
                assertEquals(Int.MAX_VALUE, c.getInt(9))
            }
            db.query(
                "SELECT name, number, favorite, locked, userOrder, catchupDays, xtreamStreamId " +
                    "FROM channels WHERE id = 'ch-1'",
            ).use { c ->
                assertTrue("channel row must survive", c.moveToFirst())
                assertEquals("Arena Sports", c.getString(0))
                assertEquals(7, c.getInt(1))
                assertEquals("favourite flag", 1, c.getInt(2))
                assertEquals("parental lock", 1, c.getInt(3))
                assertEquals(7, c.getInt(4))
                assertEquals(3, c.getInt(5))
                assertEquals("1001", c.getString(6))
            }
            // 4->5 copied the single category into categoriesCsv.
            db.query("SELECT title, category, categoriesCsv FROM programs WHERE id = 'prog-1'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("Evening Bulletin", c.getString(0))
                assertEquals("News", c.getString(1))
                assertEquals("News", c.getString(2))
            }
            db.query("SELECT title, watchlist, localRating FROM vod WHERE id = 'vod-1'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("Nebula Rising", c.getString(0))
                assertEquals("watchlist flag", 1, c.getInt(1))
                assertEquals(4.5, c.getDouble(2), 0.0001)
            }
            db.query("SELECT progress FROM episodes WHERE id = 'ep-1'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(0.5, c.getDouble(0), 0.0001)
            }
            // 11->12 gave pre-existing failures an explicit reason.
            db.query("SELECT status, failureReason, retryCount FROM recordings WHERE id = 'rec-1'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("FAILED", c.getString(0))
                assertEquals("UNKNOWN", c.getString(1))
                assertEquals(0, c.getInt(2))
            }
            db.query("SELECT positionMs, durationMs FROM watch_history WHERE id = 'h-1'").use { c ->
                assertTrue("resume position must survive", c.moveToFirst())
                assertEquals(600_000L, c.getLong(0))
                assertEquals(7_080_000L, c.getLong(1))
            }
            db.query("SELECT url, timeShiftHours FROM epg_sources WHERE id = 'src-1'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("https://example.com/extra.xml", c.getString(0))
                assertEquals(-1, c.getInt(1))
            }
            // 12->13 dropped and rebuilt the search indexes; version-1 rows must be findable,
            // including by the 2-character prefix type-ahead uses.
            assertEquals("Arena Sports", ftsHit(db, "SELECT c.name FROM channels c JOIN channel_fts f ON f.rowid = c.pk WHERE channel_fts MATCH 'ar*'"))
            assertEquals("Nebula Rising", ftsHit(db, "SELECT v.title FROM vod v JOIN vod_fts f ON f.rowid = v.pk WHERE vod_fts MATCH 'neb*'"))
            assertEquals("Evening Bulletin", ftsHit(db, "SELECT p.title FROM programs p JOIN program_fts f ON f.rowid = p.pk WHERE program_fts MATCH 'bulletin'"))
        }
        assertEquals("plaintext-secret", securedPasswords["playlist-1"])

        // Finally open it the way the app does. Room checks the stored identity hash against the
        // compiled schema, so a stale exported schema JSON fails here, not on a user's device.
        val room = Room.databaseBuilder(context, NovaDatabase::class.java, DB_NAME)
            .addMigrations(*NovaDatabase.migrations { _, _ -> error("already migrated") })
            .build()
        try {
            val playlists = runBlocking { room.playlists().all() }
            assertEquals(listOf("playlist-1"), playlists.map { it.id })
            assertTrue(playlists.single().enabled)
        } finally {
            room.close()
        }
    }

    private fun ftsHit(db: androidx.sqlite.db.SupportSQLiteDatabase, sql: String): String? =
        db.query(sql).use { c -> if (c.moveToFirst()) c.getString(0) else null }

    companion object {
        private const val DB_NAME = "migration-1-to-17-test"
    }
}
