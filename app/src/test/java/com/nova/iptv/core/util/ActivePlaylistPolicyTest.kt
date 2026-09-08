package com.nova.iptv.core.util

import org.junit.Assert.assertEquals
import org.junit.Test

class ActivePlaylistPolicyTest {
    @Test
    fun `keeps preferred playlist when it still exists`() {
        assertEquals("second", ActivePlaylistPolicy.resolve("second", listOf("first", "second")))
    }

    @Test
    fun `falls back to first available playlist when preferred was deleted`() {
        assertEquals("first", ActivePlaylistPolicy.resolve("deleted", listOf("first", "second")))
    }

    @Test
    fun `selects first playlist when no preference was saved`() {
        assertEquals("first", ActivePlaylistPolicy.resolve("", listOf("first", "second")))
    }

    @Test
    fun `returns empty when no playlists remain`() {
        assertEquals("", ActivePlaylistPolicy.resolve("deleted", emptyList()))
    }
}
