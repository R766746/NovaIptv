package com.nova.iptv.recordings

import com.nova.iptv.data.recordings.RecurringRecordingPolicy
import com.nova.iptv.domain.model.RecordingRecurrence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class RecurringRecordingPolicyTest {
    private val newYork = ZoneId.of("America/New_York")

    @Test
    fun `daily recurrence preserves local time through daylight saving change`() {
        val anchor = ZonedDateTime.of(2026, 3, 7, 10, 0, 0, 0, newYork)
        val expected = ZonedDateTime.of(2026, 3, 8, 10, 0, 0, 0, newYork)

        assertEquals(
            expected.toInstant().toEpochMilli(),
            RecurringRecordingPolicy.nextStart(
                anchor.toInstant().toEpochMilli(),
                RecordingRecurrence.DAILY,
                anchor.toInstant().toEpochMilli(),
                newYork,
            ),
        )
    }

    @Test
    fun `weekly recurrence advances seven local calendar days`() {
        val anchor = ZonedDateTime.of(2026, 10, 31, 21, 30, 0, 0, newYork)
        val expected = ZonedDateTime.of(2026, 11, 7, 21, 30, 0, 0, newYork)

        assertEquals(
            expected.toInstant().toEpochMilli(),
            RecurringRecordingPolicy.nextStart(
                anchor.toInstant().toEpochMilli(),
                RecordingRecurrence.WEEKLY,
                anchor.toInstant().toEpochMilli(),
                newYork,
            ),
        )
    }

    @Test
    fun `next recurrence skips every elapsed slot`() {
        val anchor = ZonedDateTime.of(2026, 1, 1, 8, 0, 0, 0, newYork)
        val after = ZonedDateTime.of(2026, 1, 4, 12, 0, 0, 0, newYork)
        val expected = ZonedDateTime.of(2026, 1, 5, 8, 0, 0, 0, newYork)

        assertEquals(
            expected.toInstant().toEpochMilli(),
            RecurringRecordingPolicy.nextStart(
                anchor.toInstant().toEpochMilli(),
                RecordingRecurrence.DAILY,
                after.toInstant().toEpochMilli(),
                newYork,
            ),
        )
    }

    @Test
    fun `recurring program id round trips and rejects manual ids`() {
        val id = RecurringRecordingPolicy.programId("rule-123", 456L)

        assertEquals("recurring:rule-123:456", id)
        assertEquals("rule-123" to 456L, RecurringRecordingPolicy.parseProgramId(id))
        assertNull(RecurringRecordingPolicy.parseProgramId("manual:channel:1:2"))
    }
}
