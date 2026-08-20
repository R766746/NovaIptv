package com.nova.iptv.util

import com.nova.iptv.core.util.CatalogFolder
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogFolderTest {
    @Test
    fun tamil2026DoesNotIncludeCamFolder() {
        assertTrue(CatalogFolder.matches("Tamil 2026", "Tamil 2026"))
        assertFalse(CatalogFolder.matches("Tamil 2026 Cam", "Tamil 2026"))
        assertFalse(CatalogFolder.matches("Tamil 2026", "Tamil 2026 Cam"))
    }

    @Test
    fun blankFolderMeansAll() {
        assertTrue(CatalogFolder.matches("Tamil 2026 Cam", ""))
        assertTrue(CatalogFolder.matches("", ""))
    }

    @Test
    fun substringLikeWouldLeakButExactDoesNot() {
        val item = "Tamil 2026 Cam"
        val folder = "Tamil 2026"
        assertTrue(item.contains(folder))
        assertFalse(CatalogFolder.matches(item, folder))
    }
}
