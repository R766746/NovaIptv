package com.nova.iptv.util

import com.nova.iptv.core.util.GroupOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupOrderTest {
    private data class G(val id: String, val label: String)

    @Test
    fun applyPutsSavedUserFoldersFirstAndKeepsPinned() {
        val items = listOf(
            G("all", "All"),
            G("watchlist", "Watchlist"),
            G("genre:Hindi", "Hindi"),
            G("genre:Tamil", "Tamil"),
            G("genre:Action", "Action"),
        )
        val ordered = GroupOrder.apply(items, listOf("genre:Tamil", "genre:Action")) { it.id }
        assertEquals(listOf("all", "watchlist", "genre:Tamil", "genre:Action", "genre:Hindi"), ordered.map { it.id })
    }

    @Test
    fun newFoldersAppendAfterSavedOrder() {
        val items = listOf(G("all", "All"), G("genre:New", "New"), G("genre:Tamil", "Tamil"))
        val ordered = GroupOrder.apply(items, listOf("genre:Tamil")) { it.id }
        assertEquals("genre:New", ordered.last().id)
    }

    @Test
    fun moveSwapsOnlyUserFolders() {
        val items = listOf(
            G("all", "All"),
            G("genre:Tamil", "Tamil"),
            G("genre:Hindi", "Hindi"),
        )
        val up = GroupOrder.move(items, "genre:Hindi", -1) { it.id }
        assertEquals(listOf("all", "genre:Hindi", "genre:Tamil"), up.map { it.id })
        val pinned = GroupOrder.move(items, "all", 1) { it.id }
        assertEquals(items, pinned)
    }

    @Test
    fun roundTripEncoding() {
        val raw = GroupOrder.put("", GroupOrder.KIND_MOVIES, "p1", listOf("genre:Tamil", "all", "genre:Hindi"))
        val names = GroupOrder.names(raw, GroupOrder.KIND_MOVIES, "p1")
        assertEquals(listOf("genre:Tamil", "genre:Hindi"), names)
        assertTrue(GroupOrder.names(raw, GroupOrder.KIND_LIVE, "p1").isEmpty())
    }
}
