package com.nova.iptv

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nova.iptv.data.local.NovaDatabase
import com.nova.iptv.domain.contract.SecureStorageException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

    @Test
    fun migrationRollsBackCleanlyWhenSecuringPasswordFails() {
        helper.createDatabase(DB_NAME_ROLLBACK, 6).apply {
            execSQL(
                """
                INSERT INTO playlists
                    (id, name, type, url, username, passwordEnc, epgUrl, userAgent,
                     referrer, lastUpdate, autoUpdate, updateIntervalHours)
                VALUES
                    ('playlist-failed', 'Provider Failed', 'XTREAM', 'https://example.com', 'user',
                     'critical-plaintext-secret', '', 'agent', 'referrer', 123, 1, 12)
                """.trimIndent(),
            )
            close()
        }

        val failingMigration = NovaDatabase.migration6To7 { _, _ ->
            throw SecureStorageException("Simulated Keystore failure during migration")
        }

        val failed = runCatching {
            helper.runMigrationsAndValidate(DB_NAME_ROLLBACK, 7, true, failingMigration)
        }
        assertTrue("Migration 6->7 must fail when secure storage throws", failed.isFailure)

        // Verify the database transaction rolled back cleanly, remaining at v6 with passwordEnc intact
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbFile = context.getDatabasePath(DB_NAME_ROLLBACK)
        val db = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory()
            .create(
                androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
                    .name(dbFile.name)
                    .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(6) {
                        override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {}
                        override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                    })
                    .build(),
            ).readableDatabase

        db.use { database ->
            database.query("PRAGMA user_version").use { cursor ->
                cursor.moveToFirst()
                assertEquals(6, cursor.getInt(0))
            }
            database.query("PRAGMA table_info(playlists)").use { cursor ->
                val nameColumn = cursor.getColumnIndexOrThrow("name")
                val columns = buildSet {
                    while (cursor.moveToNext()) add(cursor.getString(nameColumn))
                }
                assertTrue("passwordEnc column must be preserved in rolled-back v6 table", columns.contains("passwordEnc"))
            }
            database.query(
                "SELECT id, name, passwordEnc FROM playlists WHERE id = 'playlist-failed'",
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("playlist-failed", cursor.getString(0))
                assertEquals("Provider Failed", cursor.getString(1))
                assertEquals("critical-plaintext-secret", cursor.getString(2))
            }
        }
    }

    companion object {
        private const val DB_NAME = "migration-password-test"
        private const val DB_NAME_ROLLBACK = "migration-password-rollback-test"
    }
}
