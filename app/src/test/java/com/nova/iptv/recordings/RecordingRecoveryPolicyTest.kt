package com.nova.iptv.recordings

import com.nova.iptv.data.recordings.RecordingRecoveryPolicy
import com.nova.iptv.data.recordings.ScheduledRecovery
import org.junit.Assert.assertEquals
import org.junit.Test

class RecordingRecoveryPolicyTest {
    @Test
    fun validFutureScheduleWithActiveWorkIsKept() {
        assertEquals(
            ScheduledRecovery.KEEP,
            RecordingRecoveryPolicy.scheduledAction(endMs = 20_000L, nowMs = 10_000L, hasActiveWork = true),
        )
    }

    @Test
    fun validFutureScheduleWithoutActiveWorkIsReenqueued() {
        assertEquals(
            ScheduledRecovery.REENQUEUE,
            RecordingRecoveryPolicy.scheduledAction(endMs = 20_000L, nowMs = 10_000L, hasActiveWork = false),
        )
    }

    @Test
    fun expiredScheduleFailsEvenWhenOldWorkStillLooksActive() {
        assertEquals(
            ScheduledRecovery.FAIL,
            RecordingRecoveryPolicy.scheduledAction(endMs = 10_000L, nowMs = 10_000L, hasActiveWork = true),
        )
    }
}
