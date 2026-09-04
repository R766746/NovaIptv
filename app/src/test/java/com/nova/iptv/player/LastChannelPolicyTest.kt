package com.nova.iptv.player

import com.nova.iptv.ui.player.LastChannelHistory
import com.nova.iptv.ui.player.LastChannelPolicy
import org.junit.Assert.assertEquals
import org.junit.Test

class LastChannelPolicyTest {
    @Test
    fun openingDifferentChannelMovesCurrentToPrevious() {
        val next = LastChannelPolicy.advance(
            LastChannelHistory(currentId = "news", previousId = "sports"),
            targetId = "movies",
        )

        assertEquals(LastChannelHistory(currentId = "movies", previousId = "news"), next)
        assertEquals("news", LastChannelPolicy.previousFor("movies", next))
    }

    @Test
    fun openingSameChannelKeepsEarlierPreviousChannel() {
        val history = LastChannelHistory(currentId = "news", previousId = "sports")

        assertEquals(history, LastChannelPolicy.advance(history, "news"))
        assertEquals("sports", LastChannelPolicy.previousFor("news", history))
    }

    @Test
    fun selectingPreviousChannelMakesHistoryToggle() {
        val history = LastChannelHistory(currentId = "news", previousId = "sports")
        val toggled = LastChannelPolicy.advance(history, targetId = "sports")

        assertEquals(LastChannelHistory(currentId = "sports", previousId = "news"), toggled)
        assertEquals("news", LastChannelPolicy.previousFor("sports", toggled))
    }
}
