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
class Migration13To14Test {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        NovaDatabase::class.java,
    )

    @Test
    fun migrationAddsRecordingHeartbeatWithoutLosingRows() {
        helper.createDatabase(DB_NAME, 13).use { database ->
            database.execSQL(
                """
                INSERT INTO recordings (
                    id, title, channelId, programId, startMs, endMs, status,
                    fileUri, bytes, ruleId, failureReason, retryCount, failedAtMs
                ) VALUES (
                    'recording', 'News', 'channel', 'program', 1000, 10000,
                    'RECORDING', 'file:///recording.ts', 500, '', 'NONE', 0, 0
                )
                """.trimIndent(),
            )
        }

        helper.runMigrationsAndValidate(DB_NAME, 14, true, NovaDatabase.MIGRATION_13_14).use { database ->
            database.query(
                "SELECT status, bytes, lastProgressAtMs FROM recordings WHERE id = 'recording'",
            ).use { cursor ->
                cursor.moveToFirst()
                assertEquals("RECORDING", cursor.getString(0))
                assertEquals(500L, cursor.getLong(1))
                assertEquals(0L, cursor.getLong(2))
            }
        }
    }

    companion object {
        private const val DB_NAME = "migration-recording-heartbeat-test"
    }
}
