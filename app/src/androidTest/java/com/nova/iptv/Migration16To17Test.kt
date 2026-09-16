package com.nova.iptv

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nova.iptv.data.local.NovaDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Migration16To17Test {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        NovaDatabase::class.java,
    )

    @Test
    fun migrationAddsChannelOrderingAndVirtualGroupTables() {
        helper.createDatabase(DB_NAME, 16).use { database ->
            database.execSQL(
                """
                INSERT INTO channel_overrides (
                    channelId, customName, customLogoUrl, customGroup
                ) VALUES (
                    'chan-1', 'Custom BBC', 'https://example.com/logo.png', 'Favorites'
                )
                """.trimIndent(),
            )
        }

        helper.runMigrationsAndValidate(DB_NAME, 17, true, NovaDatabase.MIGRATION_16_17).use { database ->
            database.query("SELECT channelId, customName, customLogoUrl, customGroup, customNumber FROM channel_overrides WHERE channelId = 'chan-1'").use { cursor ->
                cursor.moveToFirst()
                assertEquals("chan-1", cursor.getString(0))
                assertEquals("Custom BBC", cursor.getString(1))
                assertEquals("https://example.com/logo.png", cursor.getString(2))
                assertEquals("Favorites", cursor.getString(3))
                assertNull(cursor.getString(4))
            }

            database.query("SELECT COUNT(*) FROM channel_group_positions").use { cursor ->
                cursor.moveToFirst()
                assertEquals(0, cursor.getInt(0))
            }

            database.query("SELECT COUNT(*) FROM virtual_groups").use { cursor ->
                cursor.moveToFirst()
                assertEquals(0, cursor.getInt(0))
            }

            database.query("SELECT COUNT(*) FROM virtual_group_channels").use { cursor ->
                cursor.moveToFirst()
                assertEquals(0, cursor.getInt(0))
            }
        }
    }

    companion object {
        private const val DB_NAME = "migration-16-17-test"
    }
}
