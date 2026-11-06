package com.nova.iptv.data.playlist

import com.nova.iptv.core.util.cancellableRunCatching
import com.nova.iptv.domain.model.Channel
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class XtreamEpgFallbackAndCancelTest {

    @Test
    fun cancellableRunCatchingRethrowsCancellationWithoutRunningFallback() {
        var fallbackInvoked = false
        assertThrows(CancellationException::class.java) {
            cancellableRunCatching<String> {
                throw CancellationException("sync cancelled")
            }.getOrElse {
                fallbackInvoked = true
                "m3u_plus_fallback"
            }
        }
        assertFalse("Cancellation must never trigger fallback download", fallbackInvoked)
    }

    @Test
    fun cancellableRunCatchingCapturesRegularExceptions() {
        var fallbackInvoked = false
        val value = cancellableRunCatching<String> {
            throw IOException("HTTP 502")
        }.getOrElse {
            fallbackInvoked = true
            "m3u_plus_fallback"
        }
        assertTrue(fallbackInvoked)
        assertEquals("m3u_plus_fallback", value)
    }

    @Test
    fun prioritizeChannelsCaps5000ChannelsTo100WithFavoritesFirst() {
        val channels = (1..5_000).map { idx ->
            Channel(
                id = "pl1:live:$idx",
                playlistId = "pl1",
                number = idx,
                name = "Channel $idx",
                groupName = "General",
                streamUrl = "http://portal/live/$idx.ts",
                xtreamStreamId = if (idx == 2) "" else idx.toString(),
                favorite = idx == 4_999,
            )
        }
        val persistedFavorites = setOf("pl1:live:3500", "pl1:live:4200")

        val selected = XtreamEpgFallbackPolicy.prioritizeChannels(
            channels = channels,
            favoriteIds = persistedFavorites,
        )

        assertEquals(XtreamEpgFallbackPolicy.MAX_FALLBACK_CHANNELS, selected.size)
        assertEquals(
            setOf("pl1:live:3500", "pl1:live:4200", "pl1:live:4999"),
            selected.take(3).map { it.id }.toSet(),
        )
        assertFalse("Channels without xtreamStreamId must be skipped", selected.any { it.id == "pl1:live:2" })
    }
}
