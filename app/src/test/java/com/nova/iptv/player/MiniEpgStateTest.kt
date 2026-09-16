package com.nova.iptv.player

import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.Program
import com.nova.iptv.ui.player.QuickChannelItem
import com.nova.iptv.ui.player.QuickGroup
import com.nova.iptv.ui.player.QuickListState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MiniEpgStateTest {

    @Test
    fun defaultQuickListStateIsHiddenAndEmpty() {
        val state = QuickListState()
        assertFalse(state.visible)
        assertTrue(state.groups.isEmpty())
        assertEquals(0, state.selectedGroupIndex)
        assertTrue(state.channels.isEmpty())
        assertNull(state.focusedChannelId)
        assertNull(state.contextChannel)
        assertFalse(state.isLoading)
    }

    @Test
    fun groupCyclingWrapsAroundCorrectly() {
        val groups = listOf(
            QuickGroup("all", "All Channels", 100),
            QuickGroup("favorites", "Favorites", 12),
            QuickGroup("recent", "Recent", 5),
            QuickGroup("g:News", "News", 20),
        )

        val state = QuickListState(
            visible = true,
            groups = groups,
            selectedGroupIndex = 0,
        )

        // Forward cycling
        val nextIndex1 = (state.selectedGroupIndex + 1).mod(groups.size)
        assertEquals(1, nextIndex1)
        assertEquals("favorites", groups[nextIndex1].id)

        // Backward cycling from 0 wraps to last item
        val prevIndex = (state.selectedGroupIndex - 1).mod(groups.size)
        assertEquals(3, prevIndex)
        assertEquals("g:News", groups[prevIndex].id)

        // Forward cycling from last item wraps to 0
        val wrapIndex = (3 + 1).mod(groups.size)
        assertEquals(0, wrapIndex)
        assertEquals("all", groups[wrapIndex].id)
    }

    @Test
    fun quickChannelItemCalculatesProgressAccurately() {
        val channel = Channel(
            id = "ch1",
            playlistId = "p1",
            number = 101,
            name = "Test Channel",
            groupName = "General",
            streamUrl = "http://example.com/stream.m3u8",
        )

        val nowMs = 1_000_000L
        val program = Program(
            id = "prog1",
            channelId = "ch1",
            title = "Current Live Show",
            startMs = nowMs - 15 * 60 * 1000L, // started 15 min ago
            endMs = nowMs + 15 * 60 * 1000L,   // ends in 15 min (30 min total)
        )

        val nextProgram = Program(
            id = "prog2",
            channelId = "ch1",
            title = "Upcoming Show",
            startMs = nowMs + 15 * 60 * 1000L,
            endMs = nowMs + 45 * 60 * 1000L,
        )

        val item = QuickChannelItem(
            channel = channel,
            now = program,
            next = nextProgram,
        )

        assertEquals("Test Channel", item.channel.name)
        assertEquals("Current Live Show", item.now?.title)
        assertEquals("Upcoming Show", item.next?.title)

        // 15 min elapsed out of 30 min duration = 0.5f progress
        val progress = item.now?.progress(nowMs) ?: 0f
        assertEquals(0.5f, progress, 0.001f)
    }

    @Test
    fun quickChannelItemHandlesMissingEpgGracefully() {
        val channel = Channel(
            id = "ch2",
            playlistId = "p1",
            number = 102,
            name = "No EPG Channel",
            groupName = "Sports",
            streamUrl = "http://example.com/live.ts",
        )

        val item = QuickChannelItem(
            channel = channel,
            now = null,
            next = null,
        )

        assertNull(item.now)
        assertNull(item.next)
        assertEquals("No EPG Channel", item.channel.name)
    }
}
