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
}
