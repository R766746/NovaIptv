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
class Migration11To12Test {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        NovaDatabase::class.java,
    )

    @Test
    fun migrationAddsSafeFailureStateAndPreservesRecording() {
        helper.createDatabase(DB_NAME, 11).use { database ->
            database.execSQL(
                """
                INSERT INTO recordings
                    (id, title, channelId, programId, startMs, endMs, status, fileUri, bytes, ruleId)
                VALUES
                    ('recording', 'News', 'channel', 'program', 1000, 2000, 'FAILED', '', 0, 'rule')
                """.trimIndent(),
            )
        }

        helper.runMigrationsAndValidate(DB_NAME, 12, true, NovaDatabase.MIGRATION_11_12).use { database ->
            database.query(
                "SELECT title, ruleId, failureReason, retryCount, failedAtMs FROM recordings " +
                    "WHERE id = 'recording'",
            ).use { cursor ->
                cursor.moveToFirst()
                assertEquals("News", cursor.getString(0))
                assertEquals("rule", cursor.getString(1))
                assertEquals("UNKNOWN", cursor.getString(2))
                assertEquals(0, cursor.getInt(3))
                assertEquals(0L, cursor.getLong(4))
            }
        }
    }

    companion object {
        private const val DB_NAME = "migration-recording-failure-test"
    }
}
