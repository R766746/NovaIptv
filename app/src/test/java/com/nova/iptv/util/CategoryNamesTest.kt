package com.nova.iptv.util

import com.nova.iptv.core.util.CategoryNames
import org.junit.Assert.assertEquals
import org.junit.Test

class CategoryNamesTest {

    @Test
    fun testCategoryNamesNormalization() {
        assertEquals("Sports", CategoryNames.normalized("SPORTS"))
        assertEquals("Movies", CategoryNames.normalized("movies"))
        assertEquals("Documentary Films", CategoryNames.normalized("DOCUMENTARY FILMS"))
        assertEquals("Kids Zone", CategoryNames.normalized("kids zone"))
        assertEquals("BeIN Sports", CategoryNames.normalized("BeIN Sports"))
        assertEquals("eSports Arena", CategoryNames.normalized("eSports Arena"))
        assertEquals("SkyShowtime", CategoryNames.normalized("SkyShowtime"))
        assertEquals("BBC News", CategoryNames.normalized("BBC NEWS"))
        assertEquals("HD Movies", CategoryNames.normalized("HD MOVIES"))
        assertEquals("4K Ultra", CategoryNames.normalized("4k ultra"))
        assertEquals("News 24/7", CategoryNames.normalized("NEWS 24/7"))
        assertEquals("Live TV", CategoryNames.normalized("LIVE TV"))
        assertEquals("Movies and More", CategoryNames.normalized("MOVIES AND MORE"))
        assertEquals("The Best of Sport", CategoryNames.normalized("THE BEST OF SPORT"))
        assertEquals("Sports Extra", CategoryNames.normalized("  SPORTS   EXTRA "))
        assertEquals("Live-TV", CategoryNames.normalized("LIVE-TV"))
        assertEquals("Sports:", CategoryNames.normalized("SPORTS:"))
        assertEquals("", CategoryNames.normalized("   "))
    }

    @Test
    fun testDisplay() {
        assertEquals("SPORTS", CategoryNames.display("SPORTS", false))
        assertEquals("Sports", CategoryNames.display("SPORTS", true))
    }
}
