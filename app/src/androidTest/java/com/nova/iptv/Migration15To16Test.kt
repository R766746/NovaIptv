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
class Migration15To16Test {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        NovaDatabase::class.java,
    )

    @Test
    fun migrationAddsEmptyVirtualLibraryTablesWithoutChangingSources() {
        helper.createDatabase(DB_NAME, 15).use { database ->
            database.execSQL(
                """
                INSERT INTO playlists (
                    id, name, type, url, username, epgUrl, userAgent, referrer,
                    lastUpdate, autoUpdate, updateIntervalHours, enabled, sortOrder
                ) VALUES (
                    'source', 'News', 'M3U', 'https://example.test/list', '', '',
                    'ua', '', 100, 1, 24, 1, 2
                )
                """.trimIndent(),
            )
        }

        helper.runMigrationsAndValidate(DB_NAME, 16, true, NovaDatabase.MIGRATION_15_16).use { database ->
            database.query("SELECT name, enabled, sortOrder FROM playlists WHERE id = 'source'").use { cursor ->
                cursor.moveToFirst()
                assertEquals("News", cursor.getString(0))
                assertEquals(1, cursor.getInt(1))
                assertEquals(2, cursor.getInt(2))
            }
            database.query("SELECT COUNT(*) FROM playlist_libraries").use { cursor ->
                cursor.moveToFirst()
                assertEquals(0, cursor.getInt(0))
            }
        }
    }

    companion object {
        private const val DB_NAME = "migration-playlist-library-test"
    }
}
