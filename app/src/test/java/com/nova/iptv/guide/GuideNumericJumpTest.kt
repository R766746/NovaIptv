package com.nova.iptv.guide

import android.view.KeyEvent
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.GuideRow
import com.nova.iptv.nav.digitFromKey
import com.nova.iptv.ui.guide.appendDigitBuffer
import com.nova.iptv.ui.guide.findGuideRowIndexByNumber
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GuideNumericJumpTest {

    private fun makeRow(id: String, number: Int): GuideRow = GuideRow(
        channel = Channel(
            id = id,
            playlistId = "p1",
            number = number,
            name = "Channel $number",
            groupName = "All",
            streamUrl = "http://test/$id",
        ),
        programs = emptyList(),
        now = null,
    )

    @Test
    fun findGuideRowIndexByNumberReturnsCorrectIndex() {
        val rows = listOf(
            makeRow("ch1", 1),
            makeRow("ch2", 4),
            makeRow("ch3", 10),
            makeRow("ch4", 105),
        )

        assertEquals(0, findGuideRowIndexByNumber(rows, 1))
        assertEquals(1, findGuideRowIndexByNumber(rows, 4))
        assertEquals(2, findGuideRowIndexByNumber(rows, 10))
        assertEquals(3, findGuideRowIndexByNumber(rows, 105))
        assertEquals(-1, findGuideRowIndexByNumber(rows, 999))
    }

    @Test
    fun findGuideRowIndexByNumberReturnsFirstMatchOnDuplicates() {
        val rows = listOf(
            makeRow("ch1", 5),
            makeRow("ch2", 5),
        )

        assertEquals(0, findGuideRowIndexByNumber(rows, 5))
    }

    @Test
    fun appendDigitBufferLimitsToMaxDigits() {
        assertEquals("1", appendDigitBuffer("", 1))
        assertEquals("12", appendDigitBuffer("1", 2))
        assertEquals("123", appendDigitBuffer("12", 3))
        assertEquals("1234", appendDigitBuffer("123", 4))
        assertEquals("1234", appendDigitBuffer("1234", 5))
    }

    @Test
    fun digitFromKeyMapsStandardAndNumpadKeys() {
        assertEquals(0, digitFromKey(KeyEvent.KEYCODE_0))
        assertEquals(1, digitFromKey(KeyEvent.KEYCODE_1))
        assertEquals(5, digitFromKey(KeyEvent.KEYCODE_5))
        assertEquals(9, digitFromKey(KeyEvent.KEYCODE_9))

        assertEquals(0, digitFromKey(KeyEvent.KEYCODE_NUMPAD_0))
        assertEquals(3, digitFromKey(KeyEvent.KEYCODE_NUMPAD_3))
        assertEquals(7, digitFromKey(KeyEvent.KEYCODE_NUMPAD_7))

        assertNull(digitFromKey(KeyEvent.KEYCODE_DPAD_CENTER))
        assertNull(digitFromKey(KeyEvent.KEYCODE_A))
        assertNull(digitFromKey(KeyEvent.KEYCODE_ENTER))
    }
}
