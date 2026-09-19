package com.nova.iptv.epg

import com.nova.iptv.core.imports.XtreamEpgTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class XtreamEpgTimeTest {
    @Test
    fun epochSecondsBecomeMillis() {
        assertEquals(1_700_000_000_000L, XtreamEpgTime.parse("1700000000"))
    }

    @Test
    fun epochMillisStayMillis() {
        assertEquals(1_700_000_000_000L, XtreamEpgTime.parse("1700000000000"))
    }

    @Test
    fun epochSecondsInStartField() {
        assertEquals(1_700_000_000_000L, XtreamEpgTime.parse(null, "1700000000"))
    }

    @Test
    fun xmltvStringParsesWhenTimestampMissing() {
        val ms = XtreamEpgTime.parse(null, "20240101123000 +0000")
        assertTrue(ms > 0L)
    }

    @Test
    fun xmltvInTimestampField() {
        val ms = XtreamEpgTime.parse("20240101123000 +0000", null)
        assertTrue(ms > 0L)
    }

    @Test
    fun isoLikeStringFallsBackToDigits() {
        val ms = XtreamEpgTime.parse("", "2024-01-01 12:30:00")
        assertTrue(ms > 0L)
    }

    @Test
    fun blankIsZero() {
        assertEquals(0L, XtreamEpgTime.parse(null, null))
        assertEquals(0L, XtreamEpgTime.parse("", ""))
    }
}
