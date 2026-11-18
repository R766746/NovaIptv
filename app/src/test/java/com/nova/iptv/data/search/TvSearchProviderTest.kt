package com.nova.iptv.data.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.sql.DriverManager

/**
 * Regression tests for BUG-29 (TvSearchProvider disabled-playlist filtering).
 */
class TvSearchProviderTest {

    @Test
    fun queryIncludesEnabledPlaylistJoinsForChannelsAndVod() {
        val statement = TvSearchProvider.buildQuery("Sports")
        assertNotNull(statement)
        val sql = statement!!.sql

        assertTrue(
            "Channel search must join enabled playlists",
            sql.contains("INNER JOIN playlists p ON p.id = c.playlistId AND p.enabled = 1"),
        )
        assertTrue(
            "VOD search must join enabled playlists",
            sql.contains("INNER JOIN playlists p ON p.id = v.playlistId AND p.enabled = 1"),
        )
    }

    @Test
    fun disabledPlaylistsAreExcludedFromSearchExecution() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { conn ->
            conn.createStatement().use { stmt ->
                stmt.execute(
                    """
                    CREATE TABLE playlists (
                        id TEXT PRIMARY KEY,
                        enabled INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                stmt.execute(
                    """
                    CREATE TABLE channels (
                        pk INTEGER PRIMARY KEY,
                        id TEXT NOT NULL,
                        playlistId TEXT NOT NULL,
                        name TEXT NOT NULL,
                        groupName TEXT,
                        logoUrl TEXT,
                        hidden INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent(),
                )
                stmt.execute("CREATE VIRTUAL TABLE channel_fts USING fts4(name)")
                stmt.execute(
                    """
                    CREATE TABLE channel_overrides (
                        channelId TEXT PRIMARY KEY,
                        customGroupName TEXT
                    )
                    """.trimIndent(),
                )
                stmt.execute(
                    """
                    CREATE TABLE vod (
                        pk INTEGER PRIMARY KEY,
                        id TEXT NOT NULL,
                        playlistId TEXT NOT NULL,
                        title TEXT NOT NULL,
                        kind TEXT NOT NULL,
                        posterUrl TEXT
                    )
                    """.trimIndent(),
                )
                stmt.execute("CREATE VIRTUAL TABLE vod_fts USING fts4(title)")

                // Insert Playlists: p1 is enabled, p2 is disabled
                stmt.execute("INSERT INTO playlists (id, enabled) VALUES ('p1', 1)")
                stmt.execute("INSERT INTO playlists (id, enabled) VALUES ('p2', 0)")

                // Channels: one in p1 (enabled), one in p2 (disabled)
                stmt.execute("INSERT INTO channels (pk, id, playlistId, name, groupName, logoUrl, hidden) VALUES (1, 'ch1', 'p1', 'Sky Sports News', 'Sports', '', 0)")
                stmt.execute("INSERT INTO channel_fts (rowid, name) VALUES (1, 'Sky Sports News')")

                stmt.execute("INSERT INTO channels (pk, id, playlistId, name, groupName, logoUrl, hidden) VALUES (2, 'ch2', 'p2', 'Sky Sports Main', 'Sports', '', 0)")
                stmt.execute("INSERT INTO channel_fts (rowid, name) VALUES (2, 'Sky Sports Main')")

                // VODs: one in p1 (enabled), one in p2 (disabled)
                stmt.execute("INSERT INTO vod (pk, id, playlistId, title, kind, posterUrl) VALUES (10, 'v1', 'p1', 'Sports Highlights', 'MOVIE', '')")
                stmt.execute("INSERT INTO vod_fts (rowid, title) VALUES (10, 'Sports Highlights')")

                stmt.execute("INSERT INTO vod (pk, id, playlistId, title, kind, posterUrl) VALUES (20, 'v2', 'p2', 'Sports Legends', 'MOVIE', '')")
                stmt.execute("INSERT INTO vod_fts (rowid, title) VALUES (20, 'Sports Legends')")
            }

            val statement = TvSearchProvider.buildQuery("Sports")!!
            val foundTitles = mutableListOf<String>()

            conn.prepareStatement(statement.sql).use { ps ->
                statement.args.forEachIndexed { index, arg ->
                    ps.setObject(index + 1, arg)
                }
                ps.executeQuery().use { rs ->
                    while (rs.next()) {
                        foundTitles.add(rs.getString("title"))
                    }
                }
            }

            // Results must ONLY come from enabled playlist p1
            assertEquals(listOf("Sky Sports News", "Sports Highlights"), foundTitles)
        }
    }
}
