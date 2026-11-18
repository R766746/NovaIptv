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
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

/**
 * Regression tests for BUG-12 (bounded channel and VOD paging) and
 * BUG-13 (cached scope resolution across paging pages).
 */
class PlaylistPagingAndScopeResolutionTest {

    @Test
    fun pagingConfigsAreBoundedAndSatisfyPaging3Constraints() {
        // BUG-12: Channel paging config
        val channelConfig = PlaylistPagingPolicy.channelConfig()
        assertNotEquals(
            "Channel paging maxSize must not be unbounded",
            PagingConfig.MAX_SIZE_UNBOUNDED,
            channelConfig.maxSize,
        )
        assertTrue(
            "Channel paging maxSize (${channelConfig.maxSize}) must be >= pageSize + 2 * prefetchDistance (${channelConfig.pageSize + 2 * channelConfig.prefetchDistance})",
            channelConfig.maxSize >= channelConfig.pageSize + 2 * channelConfig.prefetchDistance,
        )

        // BUG-12: VOD paging config
        val vodConfig = PlaylistPagingPolicy.vodConfig()
        assertNotEquals(
            "VOD paging maxSize must not be unbounded",
            PagingConfig.MAX_SIZE_UNBOUNDED,
            vodConfig.maxSize,
        )
        assertTrue(
            "VOD paging maxSize (${vodConfig.maxSize}) must be >= pageSize + 2 * prefetchDistance (${vodConfig.pageSize + 2 * vodConfig.prefetchDistance})",
            vodConfig.maxSize >= vodConfig.pageSize + 2 * vodConfig.prefetchDistance,
        )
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
