package com.nova.iptv.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

class StreamInfoLayoutPolicyTest {

    @Test
    fun defaultEndPaddingUsedWhenSheetIsClosed() {
        assertEquals(24, StreamInfoLayoutPolicy.endPaddingDp(sheetVisible = false))
    }

    @Test
    fun shiftedEndPaddingUsedWhenSheetIsOpen() {
        assertEquals(324, StreamInfoLayoutPolicy.endPaddingDp(sheetVisible = true))
    }
}
