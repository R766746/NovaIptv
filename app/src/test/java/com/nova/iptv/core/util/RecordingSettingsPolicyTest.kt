package com.nova.iptv.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The recording settings are enforced in three places (service, scheduler, screen), so the clamping and
 * the two derived answers — "may another capture start?" and "how big is that, really?" — are pinned
 * here rather than trusted to each caller.
 */
class RecordingSettingsPolicyTest {

    @Test
    fun anUnusableConcurrentLimitFallsBackToTheShippedDefault() {
        assertEquals(1, RecordingSettingsPolicy.concurrent(1))
        assertEquals(3, RecordingSettingsPolicy.concurrent(3))
        assertEquals(2, RecordingSettingsPolicy.concurrent(2))
        listOf(0, -1, 4, 99).forEach { bad ->
            assertEquals("$bad is not a choice", 2, RecordingSettingsPolicy.concurrent(bad))
        }
    }

    @Test
    fun anUnusablePaddingFallsBackToTheShippedDefault() {
        assertEquals(0, RecordingSettingsPolicy.paddingMinutes(0))
        assertEquals(10, RecordingSettingsPolicy.paddingMinutes(10))
        listOf(-5, 2, 7, 60).forEach { bad ->
            assertEquals("$bad is not a choice", 3, RecordingSettingsPolicy.paddingMinutes(bad))
        }
    }

    @Test
    fun anotherCaptureStartsOnlyWhileThereIsRoom() {
        assertTrue(RecordingSettingsPolicy.canStartAnother(active = 0, limit = 1))
        assertFalse(RecordingSettingsPolicy.canStartAnother(active = 1, limit = 1))

        assertTrue(RecordingSettingsPolicy.canStartAnother(active = 2, limit = 3))
        assertFalse(RecordingSettingsPolicy.canStartAnother(active = 3, limit = 3))

        // A stored value outside the choices cannot accidentally permit a third capture.
        assertFalse(RecordingSettingsPolicy.canStartAnother(active = 2, limit = 99))
    }

    @Test
    fun cyclingWrapsThroughTheChoices() {
        assertEquals(2, RecordingSettingsPolicy.nextChoice(1, RecordingSettingsPolicy.CONCURRENT_CHOICES))
        assertEquals(3, RecordingSettingsPolicy.nextChoice(2, RecordingSettingsPolicy.CONCURRENT_CHOICES))
        assertEquals(1, RecordingSettingsPolicy.nextChoice(3, RecordingSettingsPolicy.CONCURRENT_CHOICES))

        assertEquals(1, RecordingSettingsPolicy.nextChoice(0, RecordingSettingsPolicy.PADDING_CHOICES_MIN))
        assertEquals(0, RecordingSettingsPolicy.nextChoice(10, RecordingSettingsPolicy.PADDING_CHOICES_MIN))
        // A value that is not a choice restarts the cycle at the first choice of that list.
        assertEquals(0, RecordingSettingsPolicy.nextChoice(7, RecordingSettingsPolicy.PADDING_CHOICES_MIN))
        assertEquals(1, RecordingSettingsPolicy.nextChoice(7, RecordingSettingsPolicy.CONCURRENT_CHOICES))
    }

    @Test
    fun bytesReadAsMegabytesThenGigabytes() {
        assertEquals("0.0 MB", RecordingSettingsPolicy.formatBytes(0L))
        assertEquals("0.5 MB", RecordingSettingsPolicy.formatBytes(500_000L))
        assertEquals("999.0 MB", RecordingSettingsPolicy.formatBytes(999_000_000L))
        assertEquals("1.00 GB", RecordingSettingsPolicy.formatBytes(1_000_000_000L))
        assertEquals("1.50 GB", RecordingSettingsPolicy.formatBytes(1_500_000_000L))
        assertEquals("0.0 MB", RecordingSettingsPolicy.formatBytes(-42L))
    }
}
