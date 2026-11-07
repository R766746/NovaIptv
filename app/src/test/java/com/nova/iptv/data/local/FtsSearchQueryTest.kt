package com.nova.iptv.data.local

import org.junit.Assert.assertEquals
import org.junit.Test

class FtsSearchQueryTest {
    @Test
    fun `words become safe prefix terms`() {
        assertEquals("news* sports*", FtsSearchQuery.prefix(" News & Sports "))
    }

    @Test
    fun `unicode letters numbers and combining marks are retained`() {
        assertEquals("தமிழ்* 4k* café*", FtsSearchQuery.prefix("தமிழ் 4K café"))
    }

    @Test
    fun `operators and punctuation cannot alter the match expression`() {
        assertEquals("or* news*", FtsSearchQuery.prefix("\" OR -news:*"))
        assertEquals("", FtsSearchQuery.prefix("--- :::"))
        assertEquals("m* a* s* h* 1972* pilot*", FtsSearchQuery.prefix("M*A*S*H: (1972) - \"Pilot\""))
        assertEquals("spider* man* csi* miami*", FtsSearchQuery.prefix("Spider-Man / CSI: Miami"))
    }

    @Test
    fun `query work is bounded to eight terms`() {
        assertEquals(
            "1* 2* 3* 4* 5* 6* 7* 8*",
            FtsSearchQuery.prefix("1 2 3 4 5 6 7 8 9 10"),
        )
    }
}
