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
class Migration4To5Test {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        NovaDatabase::class.java,
    )

    @Test
    fun migrationPreservesProgramsAndAddsGuideMetadata() {
        helper.createDatabase(DB_NAME, 4).apply {
            execSQL(
                """
                INSERT INTO programs
                    (id, channelId, title, description, category, startMs, endMs, catchup, sourceId, syncToken)
                VALUES
                    ('program', 'channel', 'Show', 'Description', 'Drama', 1000, 2000, 0, 'source', 'token')
                """.trimIndent(),
            )
            close()
        }

        helper.runMigrationsAndValidate(DB_NAME, 5, true, NovaDatabase.MIGRATION_4_5).use { database ->
            database.query(
                "SELECT title, category, categoriesCsv, subTitle, episode, rating FROM programs WHERE id = 'program'",
            ).use { cursor ->
                cursor.moveToFirst()
                assertEquals("Show", cursor.getString(0))
                assertEquals("Drama", cursor.getString(1))
                assertEquals("Drama", cursor.getString(2))
                assertEquals("", cursor.getString(3))
                assertEquals("", cursor.getString(4))
                assertEquals("", cursor.getString(5))
            }
        }
    }

    companion object {
        private const val DB_NAME = "migration-guide-test"
    }
}
