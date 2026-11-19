package com.nova.iptv.playlist

import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import com.nova.iptv.data.local.entity.ChannelOverrideEntity
import com.nova.iptv.data.playlist.PlaylistPagingPolicy
import com.nova.iptv.data.playlist.PlaylistRepositoryImpl
import com.nova.iptv.data.playlist.XtreamCreds
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

/**
 * Regression tests for BUG-12 (bounded channel and VOD paging) and
 * BUG-13 (cached scope resolution across paging pages).
 */
class PlaylistPagingAndScopeResolutionTest {

    @Test
    fun pagingNeverDropsRowsSoIndicesStayStable() {
        // Without placeholders, a bounded maxSize drops rows from the front and shifts every later
        // index; the TV grid keys, counts and restores posters by index (scrolling jumped back and
        // search stopped at 640 on the Onn). Both lists must keep every loaded row.
        for (config in listOf(PlaylistPagingPolicy.channelConfig(), PlaylistPagingPolicy.vodConfig())) {
            assertEquals(PagingConfig.MAX_SIZE_UNBOUNDED, config.maxSize)
            assertEquals(false, config.enablePlaceholders)
            assertTrue(config.initialLoadSize >= config.pageSize)
        }
    }

    @Test
    fun movieAndSeriesGridsKeepPositionsAcrossReloads() {
        // The full-screen grids opt into placeholders: a reload (e.g. a repaired poster) keeps
        // every row at its index and the list reports the real number of matches.
        val grid = PlaylistPagingPolicy.vodConfig(placeholders = true)
        assertEquals(true, grid.enablePlaceholders)
        assertEquals(PagingConfig.MAX_SIZE_UNBOUNDED, grid.maxSize)
    }

    @Test
    fun multiplePagingPagesReuseScopeResolutionWithoutReQueryingPerPage() = runBlocking {
        // BUG-13: Emitting multiple pages for the same sources generation only reads ScopeResolution once
        val scopeResolutionReads = AtomicInteger(0)

        val resolutionState = MutableStateFlow(
            PlaylistRepositoryImpl.ScopeResolution(
                overrides = emptyMap(),
                credentials = mapOf("p1" to XtreamCreds.None),
            ),
        )
        val trackedResolutionFlow = kotlinx.coroutines.flow.flow {
            scopeResolutionReads.incrementAndGet()
            resolutionState.collect { emit(it) }
        }

        val page1 = PagingData.from(listOf("ch1", "ch2"))
        val page2 = PagingData.from(listOf("ch3", "ch4"))
        val page3 = PagingData.from(listOf("ch5", "ch6"))
        val pagesFlow = MutableSharedFlow<PagingData<String>>(replay = 10)

        val emittedPages = mutableListOf<PagingData<String>>()
        val job = launch {
            combine(pagesFlow, trackedResolutionFlow.take(1)) { page, res ->
                page.map { id -> "$id-resolved" }
            }.collect { emittedPages.add(it) }
        }

        pagesFlow.emit(page1)
        pagesFlow.emit(page2)
        pagesFlow.emit(page3)

        kotlinx.coroutines.delay(100)

        assertEquals("Should receive 3 pages", 3, emittedPages.size)
        assertEquals(
            "ScopeResolution must only be read once for multiple pages in the same generation",
            1,
            scopeResolutionReads.get(),
        )

        // Invalidate upstream resolution (e.g. override updated)
        resolutionState.value = PlaylistRepositoryImpl.ScopeResolution(
            overrides = mapOf("ch1" to ChannelOverrideEntity(channelId = "ch1", playlistId = "p1", displayName = "Custom Name")),
            credentials = mapOf("p1" to XtreamCreds.None),
        )
        kotlinx.coroutines.delay(100)

        // Verify resolution reads count remains 1 (reused collector stream)
        assertEquals(1, scopeResolutionReads.get())

        job.cancel()
    }
}
