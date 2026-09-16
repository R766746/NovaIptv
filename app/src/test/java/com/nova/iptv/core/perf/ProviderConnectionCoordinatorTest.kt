package com.nova.iptv.core.perf

import com.nova.iptv.domain.model.ProviderConnectionLimits
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ProviderConnectionCoordinatorTest {

    private val limitsFlow = MutableStateFlow(ProviderConnectionLimits())
    private lateinit var coordinator: ProviderConnectionCoordinator

    @Before
    fun setup() {
        coordinator = ProviderConnectionCoordinator(limitsSupplier = { limitsFlow.value })
    }

    @Test
    fun blankPlaylistIdReturnsUnmanagedGrantedLease() = runBlocking {
        val result = coordinator.acquire(
            playlistId = "",
            source = ConnectionSource.FULLSCREEN_PLAYBACK,
            channelId = "ch1",
            label = "Direct Stream",
        )

        assertTrue(result is LeaseAcquireResult.Granted)
        val lease = result.lease
        assertNotNull(lease)
        assertEquals("", lease?.playlistId)
        assertEquals(0, coordinator.activeCount(""))
    }

    @Test
    fun acquireAndReleaseTracksLeaseLifecycle() = runBlocking {
        val res1 = coordinator.acquire(
            playlistId = "pl-1",
            source = ConnectionSource.FULLSCREEN_PLAYBACK,
            channelId = "ch1",
            label = "Channel 1",
        )
        assertTrue(res1 is LeaseAcquireResult.Granted)
        assertEquals(1, coordinator.activeCount("pl-1"))
        assertEquals("ch1", coordinator.leasesFor("pl-1").first().channelId)

        val res2 = coordinator.acquire(
            playlistId = "pl-1",
            source = ConnectionSource.BACKGROUND_RECORDING,
            channelId = "ch2",
            label = "Channel 2",
        )
        assertTrue(res2 is LeaseAcquireResult.Granted)
        assertEquals(2, coordinator.activeCount("pl-1"))

        coordinator.release(res1.lease)
        assertEquals(1, coordinator.activeCount("pl-1"))
        assertEquals("ch2", coordinator.leasesFor("pl-1").first().channelId)

        coordinator.release(res2.lease)
        assertEquals(0, coordinator.activeCount("pl-1"))
        assertTrue(coordinator.leasesFor("pl-1").isEmpty())
    }

    @Test
    fun reportedLimitTriggersAdvisoryWarningWhenExceeded() = runBlocking {
        limitsFlow.value = ProviderConnectionLimits(
            reported = mapOf("pl-1" to 1),
        )

        val res1 = coordinator.acquire("pl-1", ConnectionSource.FULLSCREEN_PLAYBACK, "ch1", "Ch 1")
        assertTrue(res1 is LeaseAcquireResult.Granted)

        val res2 = coordinator.acquire("pl-1", ConnectionSource.BACKGROUND_RECORDING, "ch2", "Ch 2")
        assertTrue(res2 is LeaseAcquireResult.Warning)
        val warn = res2 as LeaseAcquireResult.Warning
        assertEquals(1, warn.limit)
        assertEquals(2, warn.activeCount)
        assertNotNull(warn.lease)
        assertEquals(2, coordinator.activeCount("pl-1"))
    }

    @Test
    fun manualLimitBlocksStreamsUnlessForced() = runBlocking {
        limitsFlow.value = ProviderConnectionLimits(
            reported = mapOf("pl-1" to 4),
            manual = mapOf("pl-1" to 1),
        )

        val res1 = coordinator.acquire("pl-1", ConnectionSource.FULLSCREEN_PLAYBACK, "ch1", "Ch 1")
        assertTrue(res1 is LeaseAcquireResult.Granted)

        val res2 = coordinator.acquire("pl-1", ConnectionSource.MULTIVIEW_TILE, "ch2", "Ch 2")
        assertTrue(res2 is LeaseAcquireResult.Denied)
        val denied = res2 as LeaseAcquireResult.Denied
        assertEquals(1, denied.limit)
        assertEquals(1, denied.activeCount)
        assertNull(denied.lease)
        assertEquals(1, coordinator.activeCount("pl-1"))

        // With force = true
        val res3 = coordinator.acquire("pl-1", ConnectionSource.MULTIVIEW_TILE, "ch2", "Ch 2", force = true)
        assertTrue(res3 is LeaseAcquireResult.Warning)
        assertEquals(2, coordinator.activeCount("pl-1"))
    }

    @Test
    fun releaseAllForPlaylistClearsAllLeases() = runBlocking {
        coordinator.acquire("pl-1", ConnectionSource.FULLSCREEN_PLAYBACK, "ch1", "Ch 1")
        coordinator.acquire("pl-1", ConnectionSource.MULTIVIEW_TILE, "ch2", "Ch 2")
        coordinator.acquire("pl-2", ConnectionSource.FULLSCREEN_PLAYBACK, "ch3", "Ch 3")

        assertEquals(2, coordinator.activeCount("pl-1"))
        assertEquals(1, coordinator.activeCount("pl-2"))

        coordinator.releaseAllForPlaylist("pl-1")
        assertEquals(0, coordinator.activeCount("pl-1"))
        assertEquals(1, coordinator.activeCount("pl-2"))
    }
}
