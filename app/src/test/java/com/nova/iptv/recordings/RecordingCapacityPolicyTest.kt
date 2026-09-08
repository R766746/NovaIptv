package com.nova.iptv.recordings

import com.nova.iptv.data.recordings.RecordingCapacityPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingCapacityPolicyTest {
    @Test
    fun `second overlapping recording is allowed`() {
        assertFalse(RecordingCapacityPolicy.wouldExceed(listOf(0L to 100L), 20L, 80L))
    }

    @Test
    fun `third overlapping recording is rejected`() {
        assertTrue(
            RecordingCapacityPolicy.wouldExceed(
                listOf(0L to 100L, 10L to 90L),
                20L,
                80L,
            ),
        )
    }

    @Test
    fun `back to back recordings do not overlap`() {
        assertFalse(RecordingCapacityPolicy.wouldExceed(listOf(0L to 100L), 100L, 200L))
    }

    @Test
    fun `new recording may span separate existing recordings`() {
        assertFalse(
            RecordingCapacityPolicy.wouldExceed(
                listOf(0L to 50L, 50L to 100L),
                0L,
                100L,
            ),
        )
    }
}
