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
class Migration1To4Test {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        NovaDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Test
    @Throws(IOException::class)
    fun migration1to4() {
        helper.createDatabase(DB_NAME, 1).close()

        helper.runMigrationsAndValidate(DB_NAME, 2, true, NovaDatabase.MIGRATION_1_2).close()
        helper.runMigrationsAndValidate(DB_NAME, 3, true, NovaDatabase.MIGRATION_2_3).close()
        helper.runMigrationsAndValidate(DB_NAME, 4, true, NovaDatabase.MIGRATION_3_4).close()
    }

    companion object {
        private const val DB_NAME = "migration-1-to-4-test"
    }
}
