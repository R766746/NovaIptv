package com.nova.iptv.data.playlist

import org.junit.Assert.assertEquals
import org.junit.Test

class CatalogRefreshPolicyTest {
    @Test
    fun `both successful VOD endpoints authorize replacement`() {
        assertEquals(true, CatalogRefreshPolicy.shouldReplaceVod(true, true))
    }

    @Test
    fun `either failed VOD endpoint preserves the complete previous catalog`() {
        assertEquals(false, CatalogRefreshPolicy.shouldReplaceVod(false, true))
        assertEquals(false, CatalogRefreshPolicy.shouldReplaceVod(true, false))
        assertEquals(false, CatalogRefreshPolicy.shouldReplaceVod(false, false))
    }

    @Test
    fun `successful empty response removes every previous series`() {
        assertEquals(
            listOf("one", "two"),
            CatalogRefreshPolicy.removedSeriesIds(
                previousSeriesIds = listOf("one", "two"),
                incomingSeriesIds = emptyList(),
                responseSucceeded = true,
            ),
        )
    }

    @Test
    fun `failed response preserves last known good series`() {
        assertEquals(
            emptyList<String>(),
            CatalogRefreshPolicy.removedSeriesIds(
                previousSeriesIds = listOf("one", "two"),
                incomingSeriesIds = emptyList(),
                responseSucceeded = false,
            ),
        )
    }

    @Test
    fun `successful response removes only missing series`() {
        assertEquals(
            listOf("two"),
            CatalogRefreshPolicy.removedSeriesIds(
                previousSeriesIds = listOf("one", "two", "one"),
                incomingSeriesIds = listOf("one", "three"),
                responseSucceeded = true,
            ),
        )
    }

    // Stored: Action a(1) b(2), Drama c(5) d(6).
    private val stored = mapOf("a" to 1L, "b" to 2L, "c" to 5L, "d" to 6L)

    private fun inPlace(previous: Map<String, Long>, vararg rows: String) =
        CatalogRefreshPolicy.canUpdateInPlace(
            previous,
            rows.map { row -> row.substringBefore('/') to row.substringAfter('/') },
        )

    @Test
    fun `unchanged order updates in place`() {
        assertEquals(true, inPlace(stored, "a/Action", "b/Action", "c/Drama", "d/Drama"))
    }

    @Test
    fun `a new row at the end of a middle category updates in place`() {
        assertEquals(true, inPlace(stored, "a/Action", "b/Action", "new/Action", "c/Drama", "d/Drama"))
    }

    @Test
    fun `a new category at the end updates in place`() {
        assertEquals(true, inPlace(stored, "a/Action", "b/Action", "c/Drama", "d/Drama", "n/Comedy"))
    }

    @Test
    fun `removed rows update in place`() {
        assertEquals(true, inPlace(stored, "a/Action", "d/Drama"))
        assertEquals(true, inPlace(stored))
    }

    @Test
    fun `a row moving to another category updates in place`() {
        // b (pk 2) first in Drama reads 2, 5, 6: exact.
        assertEquals(true, inPlace(stored, "a/Action", "b/Drama", "c/Drama", "d/Drama"))
    }

    @Test
    fun `first import is all new rows and updates in place`() {
        assertEquals(true, inPlace(emptyMap(), "x/Action", "y/Drama", "z/Action"))
    }

    @Test
    fun `one row out of order is tolerated`() {
        // The provider returned a and b swapped; b keeps its old place.
        assertEquals(true, inPlace(stored, "b/Action", "a/Action", "c/Drama", "d/Drama"))
    }

    @Test
    fun `more out-of-order rows than the tolerance force a rewrite`() {
        assertEquals(false, inPlace(stored, "b/Action", "a/Action", "d/Drama", "c/Drama"))
    }

    @Test
    fun `the tolerance is one percent of a large catalog`() {
        val large = (1L..1_000L).associateBy { "r$it" }
        val inOrder = (1..1_000).map { "r$it/All" }.toMutableList()
        // Ten adjacent swaps leave ten rows out of order: allowed. Eleven: rewrite.
        val tenSwaps = inOrder.toMutableList().apply { for (i in 0 until 10) swap(i * 50) }
        val elevenSwaps = tenSwaps.toMutableList().apply { swap(900) }
        assertEquals(true, inPlace(large, *tenSwaps.toTypedArray()))
        assertEquals(false, inPlace(large, *elevenSwaps.toTypedArray()))
    }

    @Test
    fun `reordered categories force a rewrite`() {
        assertEquals(false, inPlace(stored, "c/Drama", "d/Drama", "a/Action", "b/Action"))
    }

    private fun MutableList<String>.swap(i: Int) {
        val t = this[i]
        this[i] = this[i + 1]
        this[i + 1] = t
    }
}
