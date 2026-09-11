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
class Migration14To15Test {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        NovaDatabase::class.java,
    )

    @Test
    fun migrationKeepsExistingSourcesEnabledAndInPreviousNameOrder() {
        helper.createDatabase(DB_NAME, 14).use { database ->
            database.execSQL(
                """
                INSERT INTO playlists (
                    id, name, type, url, username, epgUrl, userAgent, referrer,
                    lastUpdate, autoUpdate, updateIntervalHours
                ) VALUES (
                    'source', 'News', 'M3U', 'https://example.test/list', '', '',
                    'ua', '', 100, 1, 24
                )
                """.trimIndent(),
            )
        }

        helper.runMigrationsAndValidate(DB_NAME, 15, true, NovaDatabase.MIGRATION_14_15).use { database ->
            database.query(
                "SELECT name, enabled, sortOrder, autoUpdate, updateIntervalHours FROM playlists WHERE id = 'source'",
            ).use { cursor ->
                cursor.moveToFirst()
                assertEquals("News", cursor.getString(0))
                assertEquals(1, cursor.getInt(1))
                assertEquals(Int.MAX_VALUE, cursor.getInt(2))
                assertEquals(1, cursor.getInt(3))
                assertEquals(24, cursor.getInt(4))
            }
        }
    }

    companion object {
        private const val DB_NAME = "migration-playlist-source-management-test"
    }
}
