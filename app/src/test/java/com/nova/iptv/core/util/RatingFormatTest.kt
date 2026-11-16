package com.nova.iptv.core.util

import org.junit.Assert.assertEquals
import org.junit.Test

class RatingFormatTest {
    @Test
    fun `missing zero and non numeric ratings show nothing`() {
        listOf(null, "", " ", "0", "0.0", "0.04", "N/A", "-1").forEach {
            assertEquals("for '$it'", "", RatingFormat.label(it))
        }
    }

    @Test
    fun `ratings round to one decimal and drop a trailing zero`() {
        assertEquals("6.8", RatingFormat.label("6.841"))
        assertEquals("5.6", RatingFormat.label("5.64"))
        assertEquals("7", RatingFormat.label("7"))
        assertEquals("7", RatingFormat.label("6.96"))
        assertEquals("10", RatingFormat.label("10"))
        assertEquals("3.5", RatingFormat.label(" 3,5 "))
    }
}
