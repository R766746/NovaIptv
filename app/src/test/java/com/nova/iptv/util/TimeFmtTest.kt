package com.nova.iptv.util

import com.nova.iptv.core.util.TimeFmt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

class TimeFmtTest {

    @Test
    fun nonPositiveTimestampsReturnEmptyString() {
        assertEquals("", TimeFmt.clock(0L, false))
        assertEquals("", TimeFmt.clock(-1L, true))
        assertEquals("", TimeFmt.clockWithDate(0L, false))
        assertEquals("", TimeFmt.clockWithDate(-100L, true))
        assertEquals("", TimeFmt.day(0L))
        assertEquals("", TimeFmt.day(-12345L))
        assertEquals("", TimeFmt.dayLabel(0L, "Today", "Yesterday"))
        assertEquals("", TimeFmt.dayLabel(-999L, "Today", "Yesterday"))
        assertEquals("", TimeFmt.dateTime(0L, false))
        assertEquals("", TimeFmt.dateTime(-1L, true))
    }

    @Test
    fun clock12hAnd24hFormatting() {
        val zone = ZoneId.systemDefault()
        val localToday1430 = LocalDate.now(zone).atTime(14, 30).atZone(zone)
        val ms = localToday1430.toInstant().toEpochMilli()

        val clock24 = TimeFmt.clock(ms, true)
        val clock12 = TimeFmt.clock(ms, false)

        assertEquals("14:30", clock24)
        assertTrue(clock12.contains("2:30"))
        assertTrue(clock12.lowercase(Locale.ROOT).contains("pm"))
        assertFalse(clock24.lowercase(Locale.ROOT).contains("pm"))
    }

    @Test
    fun dayLabelTodayYesterdayAndOther() {
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val yesterday = LocalDate.now(zone).minusDays(1).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        val twoDaysAgo = LocalDate.now(zone).minusDays(2).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()

        assertEquals("Today", TimeFmt.dayLabel(now, "Today", "Yesterday"))
        assertEquals("Yesterday", TimeFmt.dayLabel(yesterday, "Today", "Yesterday"))
        val older = TimeFmt.dayLabel(twoDaysAgo, "Today", "Yesterday")
        assertFalse(older == "Today" || older == "Yesterday")
        assertTrue(older.isNotBlank())
    }

    @Test
    fun xtreamStartUtcOutput() {
        val result = TimeFmt.xtreamStart(1700000000000L)
        assertEquals("2023-11-14:22-13", result)
    }

    @Test
    fun xmltvUtcAndOffset() {
        val utc = TimeFmt.xmltvToEpoch("20240101120000 +0000")
        val plus1 = TimeFmt.xmltvToEpoch("20240101120000 +0100")
        assertEquals(3_600_000L, utc - plus1)
        assertTrue(utc > 0)
    }

    @Test
    fun durationFormat() {
        assertEquals("1:01", TimeFmt.duration(61_000))
        assertEquals("1:00:00", TimeFmt.duration(3_600_000))
    }
}
