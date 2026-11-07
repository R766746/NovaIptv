package com.nova.iptv.core.perf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerBudgetTest {

    @Test
    fun `refuses fullscreen while multiview is active`() {
        val budget = PlayerBudget()
        val granted = budget.acquireMultiView(requested = 4)
        assertEquals(4, granted)
        assertEquals(PlayerBudget.Mode.MULTIVIEW, budget.mode)
        assertFalse(budget.acquireFullscreen())
        assertEquals(4, budget.activeDecoders)
    }

    @Test
    fun `refuses multiview while fullscreen is active`() {
        val budget = PlayerBudget()
        assertTrue(budget.acquireFullscreen())
        assertEquals(0, budget.acquireMultiView(requested = 4))
        assertEquals(PlayerBudget.Mode.FULLSCREEN, budget.mode)
        assertEquals(1, budget.activeDecoders)
    }

    @Test
    fun `preview from idle uses single decoder and releases cleanly to idle so multiview succeeds`() {
        val budget = PlayerBudget()
        assertTrue(budget.acquirePreview())
        assertEquals(PlayerBudget.Mode.PREVIEW, budget.mode)
        assertEquals(1, budget.activeDecoders)
        assertTrue(budget.mode.name.contains("PREVIEW"))

        // Duplicate acquirePreview is idempotent.
        assertTrue(budget.acquirePreview())
        assertEquals(1, budget.activeDecoders)

        // Multi-view is refused while preview is still live.
        assertEquals(0, budget.acquireMultiView(requested = 4))

        // Releasing preview returns to IDLE (0 decoders) instead of stranding FULLSCREEN.
        budget.releasePreview()
        assertEquals(PlayerBudget.Mode.IDLE, budget.mode)
        assertEquals(0, budget.activeDecoders)

        // Duplicate releasePreview is idempotent.
        budget.releasePreview()
        assertEquals(PlayerBudget.Mode.IDLE, budget.mode)
        assertEquals(0, budget.activeDecoders)

        // Multi-view now succeeds cleanly.
        assertEquals(4, budget.acquireMultiView(requested = 4))
        assertEquals(PlayerBudget.Mode.MULTIVIEW, budget.mode)
    }

    @Test
    fun `fullscreen plus preview tracks two decoders and releases independently`() {
        val budget = PlayerBudget()
        assertTrue(budget.acquireFullscreen())
        assertEquals(PlayerBudget.Mode.FULLSCREEN, budget.mode)
        assertEquals(1, budget.activeDecoders)

        assertTrue(budget.acquirePreview())
        assertEquals(PlayerBudget.Mode.FULLSCREEN_PLUS_PREVIEW, budget.mode)
        assertEquals(2, budget.activeDecoders)

        // Duplicate releasePreview leaves fullscreen intact at 1 decoder.
        budget.releasePreview()
        budget.releasePreview()
        assertEquals(PlayerBudget.Mode.FULLSCREEN, budget.mode)
        assertEquals(1, budget.activeDecoders)

        budget.releaseFullscreen()
        assertEquals(PlayerBudget.Mode.IDLE, budget.mode)
        assertEquals(0, budget.activeDecoders)
    }

    @Test
    fun `adoptPreviewFromFullscreen transfers single slot to preview and releases to idle`() {
        val budget = PlayerBudget()
        assertTrue(budget.acquireFullscreen())
        assertEquals(1, budget.activeDecoders)

        budget.adoptPreviewFromFullscreen()
        assertEquals(PlayerBudget.Mode.PREVIEW, budget.mode)
        assertEquals(1, budget.activeDecoders)

        budget.releasePreview()
        assertEquals(PlayerBudget.Mode.IDLE, budget.mode)
        assertEquals(0, budget.activeDecoders)
        assertEquals(2, budget.acquireMultiView(requested = 2))
    }

    @Test
    fun `fullscreen can be acquired after multiview releases`() {
        val budget = PlayerBudget()
        budget.acquireMultiView(requested = 2)
        budget.releaseMultiView()
        assertTrue(budget.acquireFullscreen())
        assertEquals(1, budget.activeDecoders)
    }

    @Test
    fun `dropMultiViewTo zero resets mode to idle`() {
        val budget = PlayerBudget()
        budget.acquireMultiView(requested = 3)
        budget.dropMultiViewTo(0)
        assertEquals(PlayerBudget.Mode.IDLE, budget.mode)
        assertEquals(0, budget.activeDecoders)
        assertTrue(budget.acquireFullscreen())
    }
}
