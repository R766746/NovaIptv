package com.nova.iptv

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nova.iptv.data.local.NovaDatabase
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Migration12To13Test {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        NovaDatabase::class.java,
    )

    @Test
    fun migrationRebuildsAllPrefixIndexesWithoutLosingCatalogRows() {
        helper.createDatabase(DB_NAME, 12).use { database ->
            database.execSQL(
                """
                INSERT INTO channels (
                    id, playlistId, number, name, groupName, logoUrl, logoText, logoColor,
                    streamUrl, epgId, catchup, catchupDays, catchupSource, timeshift,
                    userAgent, referrer, favorite, hidden, locked, userOrder, xtreamStreamId
                ) VALUES (
                    'channel', 'playlist', 1, 'தமிழ் செய்திகள்', 'News', '', 'TS', 0,
                    'https://example.test/live.m3u8', '', 0, 0, '', '',
                    '', '', 0, 0, 0, 1, ''
                )
                """.trimIndent(),
            )
            database.execSQL(
                """
                INSERT INTO programs (
                    id, channelId, title, description, category, startMs, endMs, catchup,
                    sourceId, syncToken, subTitle, episode, rating, categoriesCsv
                ) VALUES (
                    'program', 'channel', 'Morning Bulletin', 'Daily headlines', 'News',
                    1000, 2000, 0, 'source', 'sync', '', '', '', 'News'
                )
                """.trimIndent(),
            )
            database.execSQL(
                """
                INSERT INTO vod (
                    id, playlistId, kind, title, year, rating, durationMin, genresCsv,
                    posterUrl, backdropUrl, description, castCsv, director, streamUrl,
                    tmdbId, watchlist, localRating, xtreamId, addedMs, releaseMs,
                    metadataGenresCsv
                ) VALUES (
                    'vod', 'playlist', 'MOVIE', 'Space Adventure', 2026, '', 90, 'Action',
                    '', '', 'A journey through space', '', '', 'https://example.test/movie.mp4',
                    '', 0, 0, '', 0, 0, 'Action'
                )
                """.trimIndent(),
            )
        }

        helper.runMigrationsAndValidate(DB_NAME, 13, true, NovaDatabase.MIGRATION_12_13).use { database ->
            assertEquals(1, matchCount(database, "channel_fts", "name", "தமிழ்*"))
            assertEquals(1, matchCount(database, "program_fts", "title", "Bullet*"))
            assertEquals(1, matchCount(database, "vod_fts", "title", "Space*"))
            assertEquals(1, rowCount(database, "channels"))
            assertEquals(1, rowCount(database, "programs"))
            assertEquals(1, rowCount(database, "vod"))
        }
    }

    private fun matchCount(
        database: androidx.sqlite.db.SupportSQLiteDatabase,
        table: String,
        column: String,
        query: String,
    ): Int = database.query("SELECT COUNT(*) FROM $table WHERE $column MATCH ?", arrayOf(query)).use { cursor ->
        cursor.moveToFirst()
        cursor.getInt(0)
    }

    private fun rowCount(database: androidx.sqlite.db.SupportSQLiteDatabase, table: String): Int =
        database.query("SELECT COUNT(*) FROM $table").use { cursor ->
            cursor.moveToFirst()
            cursor.getInt(0)
        }

    companion object {
        private const val DB_NAME = "migration-search-index-test"
    }
}
