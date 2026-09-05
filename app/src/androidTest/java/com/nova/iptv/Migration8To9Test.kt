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
class Migration8To9Test {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        NovaDatabase::class.java,
    )

    @Test
    fun migrationAddsRefreshSafeChannelOverrides() {
        helper.createDatabase(DB_NAME, 8).close()

        helper.runMigrationsAndValidate(DB_NAME, 9, true, NovaDatabase.MIGRATION_8_9).use { database ->
            database.execSQL(
                """
                INSERT INTO channel_overrides
                    (channelId, playlistId, displayName, customGroupName, updatedAtMs)
                VALUES
                    ('channel', 'playlist', 'My News', 'My Favourites', 1234)
                """.trimIndent(),
            )
            database.query(
                "SELECT displayName, customGroupName, updatedAtMs FROM channel_overrides " +
                    "WHERE channelId = 'channel'",
            ).use { cursor ->
                cursor.moveToFirst()
                assertEquals("My News", cursor.getString(0))
                assertEquals("My Favourites", cursor.getString(1))
                assertEquals(1234L, cursor.getLong(2))
            }
        }
    }

    companion object {
        private const val DB_NAME = "migration-channel-overrides-test"
    }
}
