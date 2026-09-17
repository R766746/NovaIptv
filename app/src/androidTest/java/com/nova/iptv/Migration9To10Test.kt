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
class Migration9To10Test {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        NovaDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Test
    @Throws(IOException::class)
    fun migrationAddsRecordingRules() {
        helper.createDatabase(DB_NAME, 9).use { db ->
            // Database is at version 9
        }

        helper.runMigrationsAndValidate(DB_NAME, 10, true, NovaDatabase.MIGRATION_9_10).use { database ->
            val cursor = database.query("SELECT * FROM recording_rules")
            cursor.use {
                // Table created successfully, should be empty initially
                assert(it.count == 0)
            }
        }
    }

    companion object {
        private const val DB_NAME = "migration-recording-rules-test"
    }
}
