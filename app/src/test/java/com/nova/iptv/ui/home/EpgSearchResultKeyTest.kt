package com.nova.iptv.ui.home

import org.junit.Assert.assertNotEquals
import org.junit.Test

class EpgSearchResultKeyTest {
    @Test
    fun duplicateXmltvRowsStillReceiveUniqueComposeKeys() {
        val duplicate = "news24.in" to "IN: News 24 SD"

        assertNotEquals(
            epgSearchResultKey(0, duplicate),
            epgSearchResultKey(1, duplicate),
        )
    }
}
