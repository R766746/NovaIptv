package com.nova.iptv.ui.home

/**
 * The phone Home rails whose page is collected lazily, listed in the order they appear on the screen.
 *
 * The plan's performance budget says rows must not be *data-collected* until they are near the
 * viewport: the screen now carries seven paging streams, and instantiating all of them eagerly is the
 * main risk to the first frame. The keys are the `LazyColumn` item keys, because the list is the only
 * thing that knows what "near the viewport" means.
 *
 * TV never touches this: `HomeScreen.kt` renders its own panes and reads none of these streams.
 */
enum class HomeRail(val key: String) {
    MY_LIST("my-list"),
    LIVE("live"),
    NEW_ON_PROVIDER("new-on-provider"),
    MOVIES("movies"),
    SERIES("series"),
    GENRE_MOVIES("genre-movies"),
    GENRE_SERIES("genre-series"),
    RECORDINGS("recordings"),
}

/**
 * Turns the list's visible item keys into the set of rails that should be open.
 *
 * Latched by the caller: opening is one-way, so scrolling back up never re-fetches, and a rail is
 * prepared one step past the viewport so a fling does not land on a strip that is still empty.
 */
internal object RailVisibilityPolicy {

    /** Rails within this many positions of the viewport are prepared too. */
    const val PREPARE_AHEAD = 1

    fun openUpTo(visibleKeys: Collection<String>, ahead: Int = PREPARE_AHEAD): Set<HomeRail> {
        val maxIndex = HomeRail.entries.indexOfLast { it.key in visibleKeys }
        if (maxIndex < 0) return emptySet()
        return HomeRail.entries
            .take((maxIndex + 1 + ahead).coerceAtMost(HomeRail.entries.size))
            .toSet()
    }
}
