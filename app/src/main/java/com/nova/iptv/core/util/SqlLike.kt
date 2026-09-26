package com.nova.iptv.core.util

/**
 * Builds SQLite `LIKE` patterns from user-typed text.
 *
 * Pair every pattern with `ESCAPE '\'` in the query. Without escaping, a user who types `%` matches
 * every row and `_` matches any single character (a search for "BBC_One" also matches "BBC-One").
 */
internal object SqlLike {
    /** Escapes `\`, `%` and `_` so they match literally. */
    fun escape(value: String): String = value
        .replace("\\", "\\\\")
        .replace("%", "\\%")
        .replace("_", "\\_")

    /** A substring pattern (`%text%`) for [value]. */
    fun contains(value: String): String = "%${escape(value)}%"
}
