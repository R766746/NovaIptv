package com.nova.iptv

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nova.iptv.data.local.NovaDatabase
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

@RunWith(AndroidJUnit4::class)
class Migration10To11Test {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        NovaDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Test
    @Throws(IOException::class)
    fun migrationAddsSeriesRecordingRules() {
        helper.createDatabase(DB_NAME, 10).use { db ->
            // Database is at version 10
        }

        helper.runMigrationsAndValidate(DB_NAME, 11, true, NovaDatabase.MIGRATION_10_11).use { database ->
            val cursor = database.query("SELECT * FROM series_recording_rules")
            cursor.use {
                assert(it.count == 0)
            }
        }
    }

    companion object {
        private const val DB_NAME = "migration-series-recording-rules-test"
    }
}
