package com.nova.iptv.core.perf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerBudgetTest {
    @Test
    fun fullscreenIsRefusedWhileMultiViewOwnsDecoders() {
        val budget = PlayerBudget()

        assertEquals(4, budget.acquireMultiView(4))
        assertFalse(budget.acquireFullscreen())
        assertEquals(PlayerBudget.Mode.MULTIVIEW, budget.mode)
        assertEquals(4, budget.activeDecoders)
    }

    @Test
    fun multiViewIsRefusedWhileFullscreenOwnsDecoder() {
        val budget = PlayerBudget()

        assertTrue(budget.acquireFullscreen())
        assertEquals(0, budget.acquireMultiView(4))
        assertEquals(PlayerBudget.Mode.FULLSCREEN, budget.mode)
        assertEquals(1, budget.activeDecoders)
    }
}
