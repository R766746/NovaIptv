package com.nova.iptv.recordings

import com.nova.iptv.data.recordings.ManualRecordingPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.concurrent.TimeUnit

class ManualRecordingPolicyTest {
    @Test
    fun `default start uses the next five minute boundary`() {
        val now = TimeUnit.MINUTES.toMillis(12) + 34_567L

        assertEquals(TimeUnit.MINUTES.toMillis(15), ManualRecordingPolicy.defaultStart(now))
    }

    @Test
    fun `start selection is clamped to future and thirty day horizon`() {
        val now = 1_000_000L

        assertEquals(
            ManualRecordingPolicy.defaultStart(now),
            ManualRecordingPolicy.clampStart(now - 1L, now),
        )
        assertEquals(
            now + TimeUnit.DAYS.toMillis(30),
            ManualRecordingPolicy.clampStart(now + TimeUnit.DAYS.toMillis(40), now),
        )
    }

    @Test
    fun `manual window accepts valid future recording`() {
        val now = 10_000_000L
        val start = now + TimeUnit.MINUTES.toMillis(10)
        val end = start + TimeUnit.MINUTES.toMillis(60)

        assertNull(ManualRecordingPolicy.validationError("channel", "News", start, end, now))
    }

    @Test
    fun `manual window rejects past short and distant recordings`() {
        val now = 10_000_000L

        assertEquals(
            "past",
            ManualRecordingPolicy.validationError(
                "channel",
                "News",
                now - TimeUnit.MINUTES.toMillis(2),
                now + TimeUnit.MINUTES.toMillis(30),
                now,
            ),
        )
        assertEquals(
            "invalid_duration",
            ManualRecordingPolicy.validationError(
                "channel",
                "News",
                now + TimeUnit.MINUTES.toMillis(5),
                now + TimeUnit.MINUTES.toMillis(10),
                now,
            ),
        )
        assertEquals(
            "too_far",
            ManualRecordingPolicy.validationError(
                "channel",
                "News",
                now + TimeUnit.DAYS.toMillis(31),
                now + TimeUnit.DAYS.toMillis(31) + TimeUnit.HOURS.toMillis(1),
                now,
            ),
        )
    }

    @Test
    fun `manual program id is stable for the same slot`() {
        assertEquals(
            "manual:channel-1:100:200",
            ManualRecordingPolicy.programId("channel-1", 100L, 200L),
        )
    }
}
