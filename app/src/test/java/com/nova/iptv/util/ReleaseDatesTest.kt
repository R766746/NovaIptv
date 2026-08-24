package com.nova.iptv.util

import com.nova.iptv.core.util.ReleaseDates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ReleaseDatesTest {
    @Test
    fun parsesIsoAndDayFirst() {
        val iso = ReleaseDates.parse("2024-08-15")
        val dayFirst = ReleaseDates.parse("15-08-2024")
        assertTrue(iso > 0L)
        assertEquals(iso, dayFirst)
        assertEquals(2024, yearOf(iso))
    }

    @Test
    fun yearOnlyIsNotAFullDate() {
        assertEquals(0L, ReleaseDates.parse("2024"))
        assertEquals(2024, ReleaseDates.yearOf("2024"))
        assertEquals(2024, ReleaseDates.yearOf("2024-08-15"))
    }

    @Test
    fun labelMarksFutureDates() {
        val future = System.currentTimeMillis() + 40L * 24 * 60 * 60 * 1000
        val text = ReleaseDates.label(future, 2026, System.currentTimeMillis())
        assertTrue(text.startsWith("Upcoming"))
        assertEquals("2021", ReleaseDates.label(0L, 2021, System.currentTimeMillis()))
        assertEquals("", ReleaseDates.label(0L, 0, System.currentTimeMillis()))
    }

    private fun yearOf(ms: Long): Int =
        Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = ms }.get(Calendar.YEAR)
}
