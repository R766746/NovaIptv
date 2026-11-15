package com.nova.iptv.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

class BreakableReleaseNameTest {
    @Test
    fun `separators become break points and the visible text is unchanged`() {
        val name = "John.Wick.3.2019.720p.BluRay.x264-[YTS.LT]"
        val breakable = breakableReleaseName(name)
        assertEquals(name, breakable.replace("​", ""))
        assertEquals("John.​Wick.​3", breakableReleaseName("John.Wick.3"))
        assertEquals("a_​b-​[c]​", breakableReleaseName("a_b-[c]"))
    }
}
