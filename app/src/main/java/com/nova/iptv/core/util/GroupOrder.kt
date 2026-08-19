package com.nova.iptv.core.util

/**
 * Persists a user-defined folder order per playlist and catalogue
 * (live / movies / series).
 *
 * Encoding is a compact text map so it can live in DataStore without a
 * Moshi dependency in settings:
 *
 *     live:playlistId=Sports\u001fNews
 *     movies:playlistId=Tamil\u001fHindi
 *
 * Unknown / newly imported folders are appended after the saved ones so a
 * playlist refresh never hides a category.
 */
object GroupOrder {
    const val KIND_LIVE = "live"
    const val KIND_MOVIES = "movies"
    const val KIND_SERIES = "series"

    private const val UNIT = '\u001f'

    val pinnedIds: Set<String> = setOf("all", "favorites", "recent", "watchlist", "continue")

    fun isPinned(id: String): Boolean = id in pinnedIds

    fun key(kind: String, playlistId: String): String = "$kind:$playlistId"

    fun parse(raw: String): Map<String, List<String>> {
        if (raw.isBlank()) return emptyMap()
        return raw.lineSequence().mapNotNull { line ->
            val eq = line.indexOf('=')
            if (eq <= 0) return@mapNotNull null
            val k = line.substring(0, eq)
            val ids = line.substring(eq + 1).split(UNIT).filter { it.isNotEmpty() }
            if (ids.isEmpty()) null else k to ids
        }.toMap()
    }

    fun encode(map: Map<String, List<String>>): String =
        map.entries
            .filter { it.value.isNotEmpty() }
            .joinToString("\n") { "${it.key}=${it.value.joinToString(UNIT.toString())}" }

    fun names(raw: String, kind: String, playlistId: String): List<String> =
        parse(raw)[key(kind, playlistId)].orEmpty()

    fun put(raw: String, kind: String, playlistId: String, ids: List<String>): String {
        val next = parse(raw).toMutableMap()
        val cleaned = ids.filter { it.isNotBlank() && !isPinned(it) }
        val k = key(kind, playlistId)
        if (cleaned.isEmpty()) next.remove(k) else next[k] = cleaned
        return encode(next)
    }

    fun <T> apply(items: List<T>, savedIds: List<String>, idOf: (T) -> String): List<T> {
        if (items.isEmpty()) return items
        val pinned = items.filter { isPinned(idOf(it)) }
        val user = items.filter { !isPinned(idOf(it)) }
        if (savedIds.isEmpty()) return pinned + user
        val byId = user.associateBy(idOf)
        val seen = HashSet<String>(savedIds.size)
        val ordered = ArrayList<T>(user.size)
        savedIds.forEach { id ->
            val item = byId[id] ?: return@forEach
            if (seen.add(id)) ordered += item
        }
        user.forEach { item ->
            if (seen.add(idOf(item))) ordered += item
        }
        return pinned + ordered
    }

    /**
     * Moves [id] by [delta] among the unpinned items. Pinned rows stay at the
     * top. Returns the original list when the move is a no-op.
     */
    fun <T> move(items: List<T>, id: String, delta: Int, idOf: (T) -> String): List<T> {
        if (delta == 0 || isPinned(id)) return items
        val pinned = items.filter { isPinned(idOf(it)) }
        val user = items.filter { !isPinned(idOf(it)) }.toMutableList()
        val from = user.indexOfFirst { idOf(it) == id }
        if (from < 0) return items
        val to = (from + delta).coerceIn(0, user.lastIndex)
        if (from == to) return items
        val item = user.removeAt(from)
        user.add(to, item)
        return pinned + user
    }
}
