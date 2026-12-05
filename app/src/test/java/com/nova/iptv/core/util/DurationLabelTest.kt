package com.nova.iptv.core.util

import org.junit.Assert.assertEquals
import org.junit.Test

class DurationLabelTest {
    @Test
    fun `never measured is empty`() {
        assertEquals("", DurationLabel.format(0L))
        assertEquals("", DurationLabel.format(-5L))
    }

    @Test
    fun `under a second stays in milliseconds`() {
        assertEquals("850 ms", DurationLabel.format(850L))
    }

    @Test
    fun `seconds show one decimal only when needed`() {
        assertEquals("12.4 s", DurationLabel.format(12_430L))
        assertEquals("3 s", DurationLabel.format(3_020L))
    }

    @Test
    fun `minutes and hours`() {
        assertEquals("7 min 4 s", DurationLabel.format(424_000L))
        assertEquals("7 h 7 min", DurationLabel.format(25_635_560L))
    }
}
