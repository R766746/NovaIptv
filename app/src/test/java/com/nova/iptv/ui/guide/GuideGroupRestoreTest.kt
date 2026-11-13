package com.nova.iptv.ui.guide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GuideGroupRestoreTest {

    private val liveGroups = listOf("v:7", "Tamil | Entertainment", "Sports")

    @Test
    fun `a live group is restored, with or without Home's id prefix`() {
        assertEquals("Sports", GuideGroupRestore.resolve("Sports", liveGroups))
        assertEquals("Tamil | Entertainment", GuideGroupRestore.resolve("g:Tamil | Entertainment", liveGroups))
        assertEquals("v:7", GuideGroupRestore.resolve("v:7", liveGroups))
    }

    @Test
    fun `a movie or series group from Home is not restored into the Guide`() {
        assertNull(GuideGroupRestore.resolve("g:English | FHD 2026", liveGroups))
        assertNull(GuideGroupRestore.resolve("continue", liveGroups))
    }

    @Test
    fun `nothing is restored before the guide's groups have loaded`() {
        assertNull(GuideGroupRestore.resolve("Sports", emptyList()))
        assertNull(GuideGroupRestore.resolve("", liveGroups))
    }
}
