package com.nova.iptv

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nova.iptv.data.local.NovaDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Migration6To7Test {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        NovaDatabase::class.java,
    )

    @Test
    fun migrationSecuresPasswordThenRemovesColumnWithoutChangingPlaylist() {
        helper.createDatabase(DB_NAME, 6).apply {
            execSQL(
                """
                INSERT INTO playlists
                    (id, name, type, url, username, passwordEnc, epgUrl, userAgent,
                     referrer, lastUpdate, autoUpdate, updateIntervalHours)
                VALUES
                    ('playlist', 'Provider', 'XTREAM', 'https://example.com', 'user',
                     'plaintext-secret', '', 'agent', 'referrer', 123, 1, 12)
                """.trimIndent(),
            )
            close()
        }

        val migratedPasswords = mutableMapOf<String, String>()
        val migration = NovaDatabase.migration6To7 { id, password ->
            migratedPasswords[id] = password
        }
        helper.runMigrationsAndValidate(DB_NAME, 7, true, migration).use { database ->
            database.query("PRAGMA table_info(playlists)").use { cursor ->
                val nameColumn = cursor.getColumnIndexOrThrow("name")
                val columns = buildSet {
                    while (cursor.moveToNext()) add(cursor.getString(nameColumn))
                }
                assertFalse(columns.contains("passwordEnc"))
            }
            database.query(
                "SELECT id, name, username, userAgent, referrer, lastUpdate, autoUpdate, updateIntervalHours " +
                    "FROM playlists WHERE id = 'playlist'",
            ).use { cursor ->
                cursor.moveToFirst()
                assertEquals("Provider", cursor.getString(1))
                assertEquals("user", cursor.getString(2))
                assertEquals("agent", cursor.getString(3))
                assertEquals("referrer", cursor.getString(4))
                assertEquals(123L, cursor.getLong(5))
                assertEquals(1, cursor.getInt(6))
                assertEquals(12, cursor.getInt(7))
            }
        }
        assertEquals("plaintext-secret", migratedPasswords["playlist"])
    }

    companion object {
        private const val DB_NAME = "migration-password-test"
    }
}
