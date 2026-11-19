package com.nova.iptv.playlist

import androidx.paging.PagingConfig
import androidx.paging.PagingSource
import androidx.paging.PagingState
import androidx.paging.testing.asSnapshot
import com.nova.iptv.data.local.entity.ChannelOverrideEntity
import com.nova.iptv.data.playlist.LiveResolvedPaging
import com.nova.iptv.data.playlist.PlaylistRepositoryImpl.ScopeResolution
import com.nova.iptv.data.playlist.XtreamCreds
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

/**
 * Channel overrides (renames, logos, numbers, groups) must show in an open paged list as soon as
 * they are saved, while the overrides are still read once per list rather than once per page.
 */
class LiveResolvedPagingTest {

    private val rows = (1..300).map { "ch$it" }
    private val sourcesCreated = AtomicInteger(0)

    private inner class ListSource : PagingSource<Int, String>() {
        init {
            sourcesCreated.incrementAndGet()
        }

        override fun getRefreshKey(state: PagingState<Int, String>): Int? =
            state.anchorPosition?.let { (it - state.config.initialLoadSize / 2).coerceAtLeast(0) }

        override suspend fun load(params: PagingSource.LoadParams<Int>): PagingSource.LoadResult<Int, String> {
            val start = params.key ?: 0
            val end = (start + params.loadSize).coerceAtMost(rows.size)
            return PagingSource.LoadResult.Page(
                data = rows.subList(start, end),
                prevKey = if (start == 0) null else (start - params.loadSize).coerceAtLeast(0),
                nextKey = if (end >= rows.size) null else end,
            )
        }
    }

    private val config = PagingConfig(pageSize = 20, initialLoadSize = 40, prefetchDistance = 20, enablePlaceholders = false)

    private fun resolution(vararg renames: Pair<String, String>) = ScopeResolution(
        overrides = renames.associate { (id, name) ->
            id to ChannelOverrideEntity(channelId = id, playlistId = "p1", displayName = name)
        },
        credentials = mapOf("p1" to XtreamCreds.None),
    )

    private fun display(row: String, res: ScopeResolution): String =
        res.overrides[row]?.displayName?.takeIf(String::isNotBlank) ?: row

    @Test
    fun anOverrideSavedWhileTheListIsOpenShowsWithoutRebuildingTheScreen() = runTest {
        val state = MutableStateFlow(resolution())
        val resolutionCollections = AtomicInteger(0)
        val tracked = flow {
            resolutionCollections.incrementAndGet()
            state.collect { emit(it) }
        }

        val paged = LiveResolvedPaging.flow(config, tracked, { ListSource() }, ::display)

        val snapshot = paged.asSnapshot {
            // Scroll so several pages load, then rename the channel on screen.
            scrollTo(index = 120)
            state.value = resolution("ch121" to "Renamed")
        }

        // The reload keeps the viewer's place (it restarts around item 120, not at the top) and
        // shows the new name there.
        assertTrue("ch121 should be renamed in $snapshot", "Renamed" in snapshot && "ch121" !in snapshot)
        assertTrue("reload should keep the scroll position", "ch1" !in snapshot)
        // Read once for the life of the list, not once per page.
        assertEquals(1, resolutionCollections.get())
        // The rename reloaded the list once (one new PagingSource), rather than not at all.
        assertEquals(2, sourcesCreated.get())
    }

    @Test
    fun pagesBeforeAnyChangeUseTheCurrentValueAndDoNotReload() = runTest {
        val state = MutableStateFlow(resolution("ch1" to "First"))
        val paged = LiveResolvedPaging.flow(config, state, { ListSource() }, ::display)

        val snapshot = paged.asSnapshot { scrollTo(index = 150) }

        assertEquals("First", snapshot[0])
        assertEquals("ch150", snapshot[149])
        assertEquals(1, sourcesCreated.get())
    }

    @Test
    fun anUnchangedValueDoesNotReloadTheList() = runTest {
        val state = MutableStateFlow(resolution())
        val paged = LiveResolvedPaging.flow(config, state, { ListSource() }, ::display)

        paged.asSnapshot {
            scrollTo(index = 60)
            state.value = resolution() // equal value: no reload
        }

        assertEquals(1, sourcesCreated.get())
    }
}
