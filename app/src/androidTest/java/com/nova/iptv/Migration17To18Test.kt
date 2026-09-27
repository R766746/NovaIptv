package com.nova.iptv

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nova.iptv.data.local.NovaDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 17 -> 18 swaps programs(channelId) for programs(channelId, startMs) (plan item C1).
 *
 * Besides the schema check done by runMigrationsAndValidate, this pins the reason for the change:
 * the per-channel guide queries must be answered from the new index without a sort step. If a
 * later schema change makes SQLite fall back to a TEMP B-TREE sort, this test says so.
 */
@RunWith(AndroidJUnit4::class)
class Migration17To18Test {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        NovaDatabase::class.java,
    )

    @Test
    fun migrationReplacesChannelIndexWithChannelStartIndex() {
        helper.createDatabase(DB_NAME, 17).use { db ->
            db.execSQL(
                """
                INSERT INTO programs (id, channelId, title, description, category, startMs, endMs, catchup,
                    sourceId, syncToken, subTitle, episode, rating, categoriesCsv)
                VALUES ('p-2', 'ch-1', 'Late News', '', 'News', 2000, 3000, 0, 'src', 't1', '', '', '', 'News'),
                       ('p-1', 'ch-1', 'Early News', '', 'News', 1000, 2000, 0, 'src', 't1', '', '', '', 'News'),
                       ('p-3', 'ch-2', 'Film', '', 'Movie', 1500, 4000, 0, 'src', 't1', '', '', '', 'Movie')
                """.trimIndent(),
            )
        }

        helper.runMigrationsAndValidate(DB_NAME, 18, true, NovaDatabase.MIGRATION_17_18).use { db ->
            val indexes = db.query("PRAGMA index_list(programs)").use { c ->
                val name = c.getColumnIndexOrThrow("name")
                buildSet { while (c.moveToNext()) add(c.getString(name)) }
            }
            assertTrue("new index must exist: $indexes", "index_programs_channelId_startMs" in indexes)
            assertFalse("old index must be dropped: $indexes", "index_programs_channelId" in indexes)

            // Rows are untouched.
            db.query("SELECT id FROM programs WHERE channelId = 'ch-1' ORDER BY startMs").use { c ->
                val ids = buildList { while (c.moveToNext()) add(c.getString(0)) }
                assertEquals(listOf("p-1", "p-2"), ids)
            }

            // Same shapes as ProgramDao.next / overlapping / now.
            assertUsesNewIndexWithoutSort(
                db,
                "SELECT * FROM programs WHERE channelId = 'ch-1' AND startMs > 1500 ORDER BY startMs LIMIT 1",
            )
            assertUsesNewIndexWithoutSort(
                db,
                "SELECT * FROM programs WHERE channelId = 'ch-1' AND startMs < 2500 AND endMs > 1500 ORDER BY startMs",
            )
            assertUsesNewIndexWithoutSort(
                db,
                "SELECT * FROM programs WHERE channelId = 'ch-1' AND startMs <= 1500 AND endMs > 1500 LIMIT 1",
            )
        }
    }

    @Test
    fun migrationRemovesRowsOrphanedByEarlierPlaylistDeletes() {
        helper.createDatabase(DB_NAME_ORPHANS, 17).use { db ->
            db.execSQL(
                """
                INSERT INTO playlists (id, name, type, url, username, epgUrl, userAgent, referrer,
                    lastUpdate, autoUpdate, updateIntervalHours, enabled, sortOrder)
                VALUES ('live', 'Live', 'M3U', 'https://example.com/a.m3u', '', '', '', '', 0, 0, 24, 1, 0)
                """.trimIndent(),
            )
            for (playlist in listOf("live", "gone")) {
                db.execSQL(
                    "INSERT INTO channel_group_positions (playlistId, groupName, channelId, position) " +
                        "VALUES ('$playlist', 'News', 'ch-$playlist', 1)",
                )
                db.execSQL(
                    "INSERT INTO virtual_group_channels (groupId, channelId, playlistId, position, addedAtMs) " +
                        "VALUES ('vg', 'ch-$playlist', '$playlist', 1, 0)",
                )
                db.execSQL(
                    "INSERT INTO playlist_library_sources (libraryId, playlistId, position) " +
                        "VALUES ('lib-$playlist', '$playlist', 0)",
                )
            }
            // A kept channel whose row is currently absent (dropped out of a refresh): kept.
            db.execSQL(
                "INSERT INTO virtual_group_channels (groupId, channelId, playlistId, position, addedAtMs) " +
                    "VALUES ('vg', 'ch-missing-but-playlist-live', 'live', 2, 0)",
            )
        }

        helper.runMigrationsAndValidate(DB_NAME_ORPHANS, 18, true, NovaDatabase.MIGRATION_17_18).use { db ->
            fun playlistsIn(table: String): List<String> =
                db.query("SELECT playlistId FROM $table ORDER BY playlistId").use { c ->
                    buildList { while (c.moveToNext()) add(c.getString(0)) }
                }
            assertEquals(listOf("live"), playlistsIn("channel_group_positions"))
            assertEquals(listOf("live", "live"), playlistsIn("virtual_group_channels"))
            assertEquals(listOf("live"), playlistsIn("playlist_library_sources"))
        }
    }

    private fun assertUsesNewIndexWithoutSort(db: SupportSQLiteDatabase, sql: String) {
        val plan = db.query("EXPLAIN QUERY PLAN $sql").use { c ->
            val detail = c.getColumnIndexOrThrow("detail")
            buildList { while (c.moveToNext()) add(c.getString(detail)) }
        }
        assertTrue("expected index_programs_channelId_startMs in plan $plan for: $sql",
            plan.any { "index_programs_channelId_startMs" in it })
        assertFalse("unexpected sort step in plan $plan for: $sql",
            plan.any { "TEMP B-TREE" in it })
    }

    companion object {
        private const val DB_NAME = "migration-17-18-test"
        private const val DB_NAME_ORPHANS = "migration-17-18-orphans-test"
    }
}
