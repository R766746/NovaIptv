package com.nova.iptv.recordings

import com.nova.iptv.data.recordings.RecordingOrphanAction
import com.nova.iptv.data.recordings.RecordingOrphanPolicy
import org.junit.Assert.assertEquals
import org.junit.Test

class RecordingOrphanPolicyTest {
    @Test
    fun `process-owned recording is never reconciled`() {
        assertEquals(
            RecordingOrphanAction.KEEP_ACTIVE,
            RecordingOrphanPolicy.action(
                sessionActive = true,
                lastProgressAtMs = 0L,
                nowMs = 100_000L,
            ),
        )
    }

    @Test
    fun `fresh unowned heartbeat waits for service startup race`() {
        assertEquals(
            RecordingOrphanAction.WAIT_FOR_STALE,
            RecordingOrphanPolicy.action(
                sessionActive = false,
                lastProgressAtMs = 90_000L,
                nowMs = 100_000L,
            ),
        )
        assertEquals(20_000L, RecordingOrphanPolicy.retryAfterMs(90_000L, 100_000L))
    }

    @Test
    fun `stale or legacy unowned recording is finalized`() {
        assertEquals(
            RecordingOrphanAction.FINALIZE,
            RecordingOrphanPolicy.action(
                sessionActive = false,
                lastProgressAtMs = 60_000L,
                nowMs = 100_000L,
            ),
        )
        assertEquals(
            RecordingOrphanAction.FINALIZE,
            RecordingOrphanPolicy.action(
                sessionActive = false,
                lastProgressAtMs = 0L,
                nowMs = 100_000L,
            ),
        )
    }
}
