package com.nova.iptv.nav

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Pins the TV rail pivot math (Android TV BringIntoViewSpec formula). A wrong
 * sign or fraction either leaves focused items stuck on the trailing edge or
 * overshoots so hard that hold-Down feels drunk.
 */
class NovaTvScrollTest {

    @Test
    fun pivotsChildTowardTheLeadingThird() {
        // 200-wide child in a 1000-wide viewport at offset 800.
        // targetLeading = 0.28 * 1000 - 0 = 280 → delta = 800 - 280 = 520.
        val delta = NovaTvScroll.pivotDistance(
            offset = 800f,
            size = 200f,
            containerSize = 1000f,
            parentFraction = 0.28f,
            childFraction = 0f,
        )
        assertEquals(520f, delta, 0.01f)
    }

    @Test
    fun zeroWhenAlreadyOnPivot() {
        val delta = NovaTvScroll.pivotDistance(
            offset = 280f,
            size = 200f,
            containerSize = 1000f,
            parentFraction = 0.28f,
        )
        assertEquals(0f, delta, 0.01f)
    }

    @Test
    fun oversizedChildPacksLeadingEdgeTowardStart() {
        // Child wider than the viewport: initial target is parentFraction * container,
        // and the "fits" clamp does not apply, so leading edge aims at 0.28 * 800 = 224.
        // offset 40 → delta = 40 - 224 = -184.
        val delta = NovaTvScroll.pivotDistance(
            offset = 40f,
            size = 1200f,
            containerSize = 800f,
        )
        assertEquals(40f - 0.28f * 800f, delta, 0.01f)
    }

    @Test
    fun emptyContainerIsANoOp() {
        assertEquals(
            0f,
            NovaTvScroll.pivotDistance(offset = 10f, size = 20f, containerSize = 0f),
            0.01f,
        )
    }

    @Test
    fun nearEndPacksTrailingEdgeToContainerEdge() {
        // Child nearly fills the viewport: initial target 280 would clip the trailing edge,
        // so the formula packs trailing to containerSize (targetLeading = 100).
        val delta = NovaTvScroll.pivotDistance(
            offset = 50f,
            size = 900f,
            containerSize = 1000f,
            parentFraction = 0.28f,
        )
        assertEquals(50f - 100f, delta, 0.01f)
    }

    @Test
    fun childFractionShiftsTheAlignmentPoint() {
        // parent 0.5 / child 0.5 → center the child in the viewport.
        // targetLeading = 0.5 * 1000 - 0.5 * 200 = 400 → delta = 100 - 400 = -300.
        val delta = NovaTvScroll.pivotDistance(
            offset = 100f,
            size = 200f,
            containerSize = 1000f,
            parentFraction = 0.5f,
            childFraction = 0.5f,
        )
        assertEquals(-300f, delta, 0.01f)
    }
}
