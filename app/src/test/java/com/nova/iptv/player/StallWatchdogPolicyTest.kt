package com.nova.iptv.player

import com.nova.iptv.data.player.StallWatchdogPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StallWatchdogPolicyTest {

    @Test
    fun watchdogRunsWhenMainPlayerActive() {
        assertTrue(StallWatchdogPolicy.shouldRun(hasMain = true, hasPreview = false))
    }

    @Test
    fun watchdogRunsWhenPreviewPlayerActive() {
        assertTrue(StallWatchdogPolicy.shouldRun(hasMain = false, hasPreview = true))
    }

    @Test
    fun watchdogRunsWhenBothPlayersActive() {
        assertTrue(StallWatchdogPolicy.shouldRun(hasMain = true, hasPreview = true))
    }

    @Test
    fun watchdogStopsWhenBothPlayersIdle() {
        assertFalse(StallWatchdogPolicy.shouldRun(hasMain = false, hasPreview = false))
    }
}
