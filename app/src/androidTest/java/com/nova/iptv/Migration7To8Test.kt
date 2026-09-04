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
class Migration7To8Test {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        NovaDatabase::class.java,
    )

    @Test
    fun migrationAddsDurableProgramReminders() {
        helper.createDatabase(DB_NAME, 7).close()

        helper.runMigrationsAndValidate(DB_NAME, 8, true, NovaDatabase.MIGRATION_7_8).use { database ->
            database.execSQL(
                """
                INSERT INTO program_reminders
                    (id, channelId, programId, title, channelName, startMs, notifyAtMs)
                VALUES
                    ('reminder', 'channel', 'program', 'Programme', 'Channel', 2000, 1000)
                """.trimIndent(),
            )
            database.query(
                "SELECT title, channelName, startMs, notifyAtMs FROM program_reminders WHERE id = 'reminder'",
            ).use { cursor ->
                cursor.moveToFirst()
                assertEquals("Programme", cursor.getString(0))
                assertEquals("Channel", cursor.getString(1))
                assertEquals(2000L, cursor.getLong(2))
                assertEquals(1000L, cursor.getLong(3))
            }
        }
    }

    companion object {
        private const val DB_NAME = "migration-reminders-test"
    }
}
