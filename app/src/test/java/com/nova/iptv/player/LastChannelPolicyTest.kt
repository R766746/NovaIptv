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

    @Test
    fun backupFailoverReplacesCurrentWithoutAdvancingHistorySoRecallTargetsPriorChannel() {
        var history = LastChannelHistory()
        // 1. Tune A
        history = LastChannelPolicy.advance(history, targetId = "channel_A")
        assertEquals(LastChannelHistory(currentId = "channel_A", previousId = ""), history)

        // 2. Tune B
        history = LastChannelPolicy.advance(history, targetId = "channel_B")
        assertEquals(LastChannelHistory(currentId = "channel_B", previousId = "channel_A"), history)

        // 3. Auto-failover to B-backup
        history = LastChannelPolicy.replaceCurrent(history, targetId = "channel_B_backup")
        assertEquals(LastChannelHistory(currentId = "channel_B_backup", previousId = "channel_A"), history)

        // 4. Trigger Recall while on B-backup: must target channel_A, not failed channel_B
        val recallTarget = LastChannelPolicy.previousFor("channel_B_backup", history)
        assertEquals("channel_A", recallTarget)

        // 5. Subsequent tuning to another channel advances normally from backup
        val nextChannel = LastChannelPolicy.advance(history, targetId = "channel_C")
        assertEquals(LastChannelHistory(currentId = "channel_C", previousId = "channel_B_backup"), nextChannel)
    }

    @Test
    fun replaceCurrentWithSameOrBlankChannelIsNoOp() {
        val history = LastChannelHistory(currentId = "channel_B", previousId = "channel_A")
        assertEquals(history, LastChannelPolicy.replaceCurrent(history, "channel_B"))
        assertEquals(history, LastChannelPolicy.replaceCurrent(history, ""))
    }
}
