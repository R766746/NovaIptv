package com.nova.iptv.data.remote

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class ArtworkEnrichmentTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test
    fun `enqueueing beyond capacity evicts dropped items from queued allowing re-request`() {
        val testDispatcher = StandardTestDispatcher()
        val enrichment = ArtworkEnrichment(
            context = null,
            playlists = null,
            artwork = null,
            settings = null,
            posterHosts = null,
            maintenance = null,
            cacheDir = tmp.root,
            ioDispatcher = testDispatcher,
        )

        // Capacity is 64. Enqueue 100 distinct items without advancing the dispatcher (before draining).
        for (i in 0 until 100) {
            val accepted = enrichment.request("vod-$i")
            assertTrue("Item $i should be accepted into queue", accepted)
        }

        // Capacity is 64 with DROP_OLDEST, so the first 36 items ("vod-0" .. "vod-35") should have been dropped.
        // Dropped items must be evicted from the internal `queued` set via onUndeliveredElement.
        // Therefore, requesting "vod-0" again should succeed.
        assertTrue(
            "Dropped item vod-0 must be evicted from queued and allowed to be re-requested",
            enrichment.request("vod-0"),
        )

        // Conversely, an item still buffered in the queue (e.g. "vod-99") should NOT be re-accepted.
        assertFalse(
            "Buffered item vod-99 is still queued and should be rejected",
            enrichment.request("vod-99"),
        )
    }

    @Test
    fun `blank id or duplicate active id returns false`() {
        val testDispatcher = StandardTestDispatcher()
        val enrichment = ArtworkEnrichment(
            context = null,
            playlists = null,
            artwork = null,
            settings = null,
            posterHosts = null,
            maintenance = null,
            cacheDir = tmp.root,
            ioDispatcher = testDispatcher,
        )

        assertFalse(enrichment.request(""))
        assertFalse(enrichment.request("   "))

        assertTrue(enrichment.request("vod-single"))
        assertFalse("Duplicate request while still queued should return false", enrichment.request("vod-single"))
    }
}
