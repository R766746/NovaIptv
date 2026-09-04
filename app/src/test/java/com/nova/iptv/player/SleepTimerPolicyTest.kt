package com.nova.iptv.player

import com.nova.iptv.ui.player.SleepTimerPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SleepTimerPolicyTest {
    @Test
    fun minuteDeadlineUsesElapsedWallClockTarget() {
        assertEquals(1_900_000L, SleepTimerPolicy.deadlineForMinutes(1_000_000L, 15))
        assertEquals(6_400_000L, SleepTimerPolicy.deadlineForMinutes(1_000_000L, 90))
    }

    @Test
    fun invalidAndOverflowingDurationsAreRejected() {
        assertNull(SleepTimerPolicy.deadlineForMinutes(1_000L, 0))
        assertNull(SleepTimerPolicy.deadlineForMinutes(Long.MAX_VALUE - 10L, 15))
    }

    @Test
    fun programmeDeadlineMustStillBeInTheFuture() {
        assertEquals(20_000L, SleepTimerPolicy.deadlineForProgram(10_000L, 20_000L))
        assertNull(SleepTimerPolicy.deadlineForProgram(20_000L, 20_000L))
        assertNull(SleepTimerPolicy.deadlineForProgram(20_000L, null))
    }
}
