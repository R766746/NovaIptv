package com.nova.iptv.guide

import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.Program
import com.nova.iptv.ui.guide.catchupExpiresAt
import com.nova.iptv.ui.guide.guideNowFraction
import com.nova.iptv.ui.guide.guideReturnRowIndex
import com.nova.iptv.ui.guide.isCatchupAvailable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GuidePolicyTest {
    private val channel = Channel(
        id = "channel",
        playlistId = "playlist",
        number = 1,
        name = "Channel",
        groupName = "News",
        streamUrl = "https://example.test/live",
        catchup = true,
        catchupDays = 2,
    )

    @Test
    fun nowLineUsesTheVisibleWindowAndStaysOffscreenOutsideIt() {
        assertEquals(0.5f, guideNowFraction(2_000, 1_000, 3_000)!!, 0.0001f)
        assertNull(guideNowFraction(999, 1_000, 3_000))
        assertNull(guideNowFraction(3_001, 1_000, 3_000))
        assertNull(guideNowFraction(2_000, 3_000, 1_000))
    }

    @Test
    fun catchupExpiresFromProgrammeEndAndProviderRetention() {
        val day = 24L * 60 * 60 * 1_000
        val programme = Program(
            id = "programme",
            channelId = channel.id,
            title = "Show",
            startMs = day,
            endMs = 2 * day,
        )

        assertEquals(4 * day, catchupExpiresAt(channel, programme))
        assertTrue(isCatchupAvailable(channel, programme, 3 * day))
        assertFalse(isCatchupAvailable(channel, programme, 4 * day))
        assertFalse(isCatchupAvailable(channel, programme, day))
        assertNull(catchupExpiresAt(channel.copy(catchup = false), programme))
    }

    @Test
    fun catchupNotOfferedWhenCatchupDaysZeroOrNegative() {
        val day = 24L * 60 * 60 * 1_000
        val programme = Program(
            id = "programme",
            channelId = channel.id,
            title = "Show",
            startMs = day,
            endMs = 2 * day,
        )
        assertNull(catchupExpiresAt(channel.copy(catchupDays = 0), programme))
        assertNull(catchupExpiresAt(channel.copy(catchupDays = -1), programme))
        assertFalse(isCatchupAvailable(channel.copy(catchupDays = 0), programme, 3 * day))
        assertFalse(isCatchupAvailable(channel.copy(catchupDays = -1), programme, 3 * day))
    }

    @Test
    fun backFromFullscreenReturnsToThePlayedChannelRow() {
        val rows = listOf("a", "b", "c")
        assertEquals(1, guideReturnRowIndex(rows, "b"))
        // Channel no longer in this category, or nothing focused yet: the caller falls back to the chips.
        assertEquals(-1, guideReturnRowIndex(rows, "z"))
        assertEquals(-1, guideReturnRowIndex(rows, null))
    }
}
