package com.nova.iptv.domain.support

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SupportPromptPolicyTest {
    private val day = 24L * 60 * 60 * 1000
    private val start = 1_000_000_000_000L
    private val ready = SupportPromptRecord(firstSeenAtMs = start, playbackCount = 10)

    @Test
    fun waitsForBothDaysAndPlaybacks() {
        assertFalse(SupportPromptPolicy.shouldShow(ready, start + 13 * day))
        assertFalse(SupportPromptPolicy.shouldShow(ready.copy(playbackCount = 9), start + 30 * day))
        assertFalse(SupportPromptPolicy.shouldShow(SupportPromptRecord(playbackCount = 50), start + 30 * day))
        assertTrue(SupportPromptPolicy.shouldShow(ready, start + 14 * day))
    }

    @Test
    fun maybeLaterAsksOnceMoreAfterNinetyDays() {
        val shown = ready.copy(timesShown = 1, lastShownAtMs = start + 14 * day)
        assertFalse(SupportPromptPolicy.shouldShow(shown, start + 103 * day))
        assertTrue(SupportPromptPolicy.shouldShow(shown, start + 104 * day))
        val twice = shown.copy(timesShown = 2, lastShownAtMs = start + 104 * day)
        assertFalse(SupportPromptPolicy.shouldShow(twice, start + 1000 * day))
    }

    @Test
    fun optOutIsPermanent() {
        assertFalse(SupportPromptPolicy.shouldShow(ready.copy(optedOut = true), start + 1000 * day))
    }
}
