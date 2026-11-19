package com.nova.iptv.data.playlist

import com.nova.iptv.domain.model.CatalogSort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The VOD paging statement is raw SQL, so a wrong clause, a missing argument or a `?` filled out of
 * order only shows up at runtime as a wrong list (or a crash in SQLite). These tests pin the shapes
 * the app actually asks for — including the cross-kind My List query, which has no `kind` clause.
 */
class VodPageQueryTest {

    private fun flat(sql: String) = sql.replace(Regex("\\s+"), " ").trim()

    private fun assertBound(query: VodPageQuery.Page) {
        assertEquals(
            "placeholder count must match the argument count",
            query.sql.count { it == '?' },
            query.args.size,
        )
    }

    @Test
    fun playlistScopeWithOneKindKeepsTheExistingStatement() {
        val query = VodPageQuery.build(scopeId = "pl1", kind = "MOVIE")
        assertBound(query)
        assertEquals(
            "SELECT v.* FROM vod v WHERE v.playlistId = ? AND v.kind = ? ORDER BY v.pk",
            flat(query.sql),
        )
        assertEquals(listOf<Any>("pl1", "MOVIE"), query.args)
    }

    @Test
    fun myListSpansEveryKind() {
        val query = VodPageQuery.build(scopeId = "pl1", kind = null, watchlistOnly = true)
        assertBound(query)
        assertFalse("a cross-kind rail must not filter on kind", query.sql.contains("v.kind = ?"))
        assertTrue(query.sql.contains("v.watchlist = 1"))
        assertEquals(listOf<Any>("pl1"), query.args)
    }

    @Test
    fun libraryScopePutsTheOrderByArgumentLast() {
        val query = VodPageQuery.build(scopeId = "library:lib9", kind = null, watchlistOnly = true, sort = CatalogSort.TITLE)
        assertBound(query)
        assertEquals(
            "SELECT v.* FROM vod v WHERE v.playlistId IN ( " +
                "SELECT s.playlistId FROM playlist_library_sources s " +
                "INNER JOIN playlists p ON p.id = s.playlistId " +
                "WHERE s.libraryId = ? AND p.enabled = 1 ) AND v.watchlist = 1 " +
                "ORDER BY (SELECT position FROM playlist_library_sources WHERE libraryId = ? " +
                "AND playlistId = v.playlistId), v.title COLLATE NOCASE, v.pk",
            flat(query.sql),
        )
        // One argument for the WHERE subquery, one for the ORDER BY subquery, in that order.
        assertEquals(listOf<Any>("lib9", "lib9"), query.args)
    }

    @Test
    fun genreIsTrimmedAndBound() {
        val query = VodPageQuery.build(scopeId = "pl1", kind = "MOVIE", genre = "  Action  ")
        assertBound(query)
        assertTrue(query.sql.contains("instr(',' || REPLACE(REPLACE(REPLACE(TRIM(v.genresCsv), ' ,', ','), ', ', ','), ', ', ',') || ',', ',' || ? || ',') > 0"))
        assertEquals(listOf<Any>("pl1", "MOVIE", "Action"), query.args)
    }

    @Test
    fun multiGenreExactTokenMatchingInSqlite() {
        // BUG-29: Verify exact token matching matches "Action" and "Thriller" in "Action, Thriller",
        // but does NOT match substring "Act".
        java.sql.DriverManager.getConnection("jdbc:sqlite::memory:").use { conn ->
            conn.createStatement().use { stmt ->
                stmt.execute(
                    """
                    CREATE TABLE vod (
                        pk INTEGER PRIMARY KEY,
                        playlistId TEXT,
                        kind TEXT,
                        genresCsv TEXT,
                        watchlist INTEGER,
                        title TEXT,
                        addedMs INTEGER,
                        xtreamId TEXT
                    )
                    """.trimIndent(),
                )
                stmt.execute(
                    """
                    INSERT INTO vod (pk, playlistId, kind, genresCsv, watchlist, title, addedMs, xtreamId)
                    VALUES (1, 'pl1', 'MOVIE', 'Action, Thriller', 0, 'Die Hard', 0, '101')
                    """.trimIndent(),
                )
                stmt.execute(
                    """
                    INSERT INTO vod (pk, playlistId, kind, genresCsv, watchlist, title, addedMs, xtreamId)
                    VALUES (2, 'pl1', 'MOVIE', 'Drama', 0, 'The Godfather', 0, '102')
                    """.trimIndent(),
                )
            }

            fun queryGenre(genre: String): List<String> {
                val page = VodPageQuery.build(scopeId = "pl1", kind = "MOVIE", genre = genre)
                val results = mutableListOf<String>()
                conn.prepareStatement(page.sql).use { ps ->
                    page.args.forEachIndexed { index, arg ->
                        ps.setObject(index + 1, arg)
                    }
                    ps.executeQuery().use { rs ->
                        while (rs.next()) {
                            results.add(rs.getString("title"))
                        }
                    }
                }
                return results
            }

            assertEquals(listOf("Die Hard"), queryGenre("Action"))
            assertEquals(listOf("Die Hard"), queryGenre("Thriller"))
            assertEquals(emptyList<String>(), queryGenre("Act"))
            assertEquals(emptyList<String>(), queryGenre("ill"))
            assertEquals(listOf("The Godfather"), queryGenre("Drama"))

            // A folder whose name has a comma opens with its own titles (it used to open empty).
            assertEquals(listOf("Die Hard"), queryGenre("Action, Thriller"))
            assertEquals(listOf("Die Hard"), queryGenre("Action ,Thriller"))
            assertEquals(emptyList<String>(), queryGenre("Thriller, Action"))
            // LIKE wildcards in a category name are plain characters.
            assertEquals(emptyList<String>(), queryGenre("%"))
            assertEquals(emptyList<String>(), queryGenre("_rama"))
        }
    }

    @Test
    fun searchUsesTheFtsLaneAndNotAJoin() {
        val query = VodPageQuery.build(scopeId = "pl1", kind = "SERIES", query = "The Bear")
        assertBound(query)
        assertTrue(query.sql.contains("v.pk IN (SELECT rowid FROM vod_fts WHERE title MATCH ?)"))
        assertFalse("the join form of the FTS lookup is the slow one that was removed", query.sql.contains("JOIN vod_fts"))
        // FtsSearchQuery adds a `*` to every token and lowercases the result.
        assertEquals(listOf<Any>("pl1", "SERIES", "the* bear*"), query.args)
    }

    @Test
    fun punctuationOnlySearchMatchesNothingWithoutBindingAnEmptyPrefix() {
        val query = VodPageQuery.build(scopeId = "pl1", kind = "MOVIE", query = "!!!")
        assertBound(query)
        assertTrue(query.sql.endsWith("AND 0 ORDER BY v.pk"))
        assertEquals(listOf<Any>("pl1", "MOVIE"), query.args)
    }

    @Test
    fun continueWatchingBindsTheKindPerArm() {
        val movie = VodPageQuery.build(scopeId = "pl1", kind = "MOVIE", continueWatching = true)
        assertBound(movie)
        assertEquals(listOf<Any>("pl1", "MOVIE", "MOVIE"), movie.args)

        val series = VodPageQuery.build(scopeId = "pl1", kind = "SERIES", continueWatching = true)
        assertBound(series)
        assertTrue(series.sql.contains("SELECT seriesId FROM episodes WHERE id IN"))
        assertEquals(listOf<Any>("pl1", "SERIES", "SERIES", "SERIES"), series.args)
    }

    @Test
    fun newestSortOrdersByAddedThenProviderId() {
        val query = VodPageQuery.build(scopeId = "pl1", kind = "MOVIE", sort = CatalogSort.NEWEST)
        assertBound(query)
        assertTrue(query.sql.endsWith("ORDER BY v.addedMs DESC, CASE WHEN v.xtreamId GLOB '[0-9]*' THEN CAST(v.xtreamId AS INTEGER) ELSE 0 END DESC, v.pk DESC"))
    }
}
