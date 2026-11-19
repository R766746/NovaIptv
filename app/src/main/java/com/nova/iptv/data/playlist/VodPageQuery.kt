package com.nova.iptv.data.playlist

import com.nova.iptv.data.local.FtsSearchQuery
import com.nova.iptv.domain.model.BrowsingScopeId
import com.nova.iptv.domain.model.CatalogSort
import com.nova.iptv.domain.model.VodKind

/**
 * Builds the paging statement behind every VOD list (Movies, Series, My List).
 *
 * This lives outside [PlaylistRepositoryImpl] because it is the one part of the catalog that can be
 * asserted without a database: the paging source is a raw query, so a wrong clause or a `?` bound in
 * the wrong order fails silently at runtime instead of at compile time.
 *
 * Rules kept in one place on purpose:
 * - scoping is a `playlistId` match, or a subquery over `playlist_library_sources` for a library;
 * - `kind == null` means every kind, which is what the cross-catalog My List rail needs;
 * - the search lane stays `pk IN (SELECT rowid FROM vod_fts WHERE title MATCH ?)`;
 * - `?` placeholders appear in SQL order, so the ORDER BY source-position argument is appended last.
 */
internal object VodPageQuery {
    /** `v.genresCsv` trimmed, with the spaces around each comma removed. */
    private const val NORMALISED_GENRES =
        "REPLACE(REPLACE(REPLACE(TRIM(v.genresCsv), ' ,', ','), ', ', ','), ', ', ',')"

    /** The same normalisation for a genre or folder name. */
    internal fun normaliseGenres(value: String): String =
        value.trim().split(',').joinToString(",") { it.trim() }

    /** A statement plus the arguments that fill its `?` placeholders, in SQL order. */
    data class Page(val sql: String, val args: List<Any>)

    fun build(
        scopeId: String,
        kind: String?,
        genre: String? = null,
        continueWatching: Boolean = false,
        watchlistOnly: Boolean = false,
        query: String = "",
        sort: CatalogSort = CatalogSort.PROVIDER,
    ): Page {
        val libraryId = BrowsingScopeId.libraryId(scopeId)
        val clauses = mutableListOf<String>()
        val args = mutableListOf<Any>()
        if (libraryId == null) {
            clauses += "v.playlistId = ?"
            args += scopeId
        } else {
            clauses += """v.playlistId IN (
                SELECT s.playlistId FROM playlist_library_sources s
                INNER JOIN playlists p ON p.id = s.playlistId
                WHERE s.libraryId = ? AND p.enabled = 1
            )""".trimIndent()
            args += libraryId
        }
        kind?.takeIf(String::isNotBlank)?.let {
            clauses += "v.kind = ?"
            args += it
        }
        genre?.takeIf(String::isNotBlank)?.let {
            // Folder names are a title's whole genre text ("Action, Adventure"); a title may list
            // several genres. Both sides drop the spaces around commas, then the folder name must
            // appear as whole comma-separated tokens: "Action" matches "Action, Thriller", and
            // "Action, Adventure" matches its own folder. instr() rather than LIKE, so a "%" or "_"
            // in a provider's category name is an ordinary character, not a wildcard.
            clauses += "instr(',' || $NORMALISED_GENRES || ',', ',' || ? || ',') > 0"
            args += normaliseGenres(it)
        }
        if (continueWatching) {
            // `String?` will not go into `MutableList<Any>`, so take the non-null form once instead of
            // asserting on each use: a blank kind can never equal "SERIES", so the two arms are the same
            // two arms as before.
            val historyKind = kind.orEmpty()
            if (historyKind == VodKind.SERIES.name) {
                clauses += """v.id IN (
                    SELECT refId FROM watch_history WHERE kind = ?
                    UNION
                    SELECT seriesId FROM episodes WHERE id IN (SELECT refId FROM watch_history WHERE kind = ?)
                )"""
                args += historyKind
                args += historyKind
            } else {
                clauses += "v.id IN (SELECT refId FROM watch_history WHERE kind = ?)"
                args += historyKind
            }
        }
        if (watchlistOnly) clauses += "v.watchlist = 1"
        query.trim().takeIf(String::isNotBlank)?.let {
            val fts = FtsSearchQuery.prefix(it)
            if (fts.isBlank()) {
                clauses += "0"
            } else {
                clauses += "v.pk IN (SELECT rowid FROM vod_fts WHERE title MATCH ?)"
                args += fts
            }
        }
        val sourceOrder = libraryId?.let {
            "(SELECT position FROM playlist_library_sources WHERE libraryId = ? AND playlistId = v.playlistId), "
        }.orEmpty()
        val order = when (sort) {
            CatalogSort.PROVIDER -> "${sourceOrder}v.pk"
            CatalogSort.TITLE -> "${sourceOrder}v.title COLLATE NOCASE, v.pk"
            CatalogSort.NEWEST ->
                "${sourceOrder}v.addedMs DESC, CASE WHEN v.xtreamId GLOB '[0-9]*' " +
                    "THEN CAST(v.xtreamId AS INTEGER) ELSE 0 END DESC, v.pk DESC"
        }
        if (libraryId != null) args += libraryId
        return Page("SELECT v.* FROM vod v WHERE ${clauses.joinToString(" AND ")} ORDER BY $order", args)
    }
}
