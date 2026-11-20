package com.nova.iptv.domain.smart

import com.nova.iptv.domain.model.VodKind
import com.nova.iptv.domain.model.WatchHistory
import com.nova.iptv.domain.model.WatchKind

/**
 * The Live / Movies / Shows filter at the top of Home; it applies to every row at once. [ALL]
 * (nothing selected) shows the mixed rows. Pressing the selected filter again goes back to [ALL].
 */
enum class HomeRowFilter {
    ALL, LIVE, MOVIES, SERIES;

    /** Whether rows of live channels (and guide programmes) are shown under this filter. */
    val includesLive: Boolean get() = this == ALL || this == LIVE

    /** Whether rows of movies are shown under this filter. */
    val includesMovies: Boolean get() = this == ALL || this == MOVIES

    /** Whether rows of series (shows) are shown under this filter. */
    val includesSeries: Boolean get() = this == ALL || this == SERIES

    /** The filter after the viewer presses [pressed]: that type, or [ALL] when it was already on. */
    fun toggle(pressed: HomeRowFilter): HomeRowFilter = if (pressed == this) ALL else pressed

    fun matches(kind: WatchKind): Boolean = when (this) {
        ALL -> true
        // Catch-up and recordings are TV programmes: they belong with live channels.
        LIVE -> kind == WatchKind.LIVE || kind == WatchKind.CATCHUP || kind == WatchKind.RECORDING
        MOVIES -> kind == WatchKind.MOVIE
        SERIES -> kind == WatchKind.SERIES
    }

    fun matches(kind: VodKind): Boolean = when (this) {
        ALL -> true
        LIVE -> false
        MOVIES -> kind == VodKind.MOVIE
        SERIES -> kind == VodKind.SERIES
    }

    fun matches(history: WatchHistory): Boolean = matches(history.kind)

    fun matches(pick: TonightPick): Boolean = when (pick) {
        is TonightPick.Live -> this == ALL || this == LIVE
        is TonightPick.Vod -> matches(pick.vod.kind)
    }

    companion object {
        /** The three buttons, top to bottom. */
        val BUTTONS = listOf(LIVE, MOVIES, SERIES)

        /**
         * The first [limit] items of [items] that [filter] keeps, in their order. The Home view model
         * supplies enough of every type so a filtered row is not empty while the viewer has such
         * items.
         */
        fun <T> apply(items: List<T>, filter: HomeRowFilter, limit: Int, matches: HomeRowFilter.(T) -> Boolean): List<T> {
            if (limit <= 0) return emptyList()
            val out = ArrayList<T>(minOf(limit, items.size))
            for (item in items) {
                if (filter.matches(item)) out += item
                if (out.size >= limit) break
            }
            return out
        }
    }
}
