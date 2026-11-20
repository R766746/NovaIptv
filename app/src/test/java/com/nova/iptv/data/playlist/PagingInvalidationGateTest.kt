package com.nova.iptv.data.playlist

import androidx.paging.PagingSource
import androidx.paging.PagingState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PagingInvalidationGateTest {
    private class TableSource : PagingSource<Int, String>() {
        override fun getRefreshKey(state: PagingState<Int, String>): Int? = null
        override suspend fun load(params: PagingSource.LoadParams<Int>): PagingSource.LoadResult<Int, String> =
            PagingSource.LoadResult.Page(emptyList(), null, null)
    }

    @Test
    fun aChangeWhileTheGridIsHiddenReachesItWhenItIsBack() {
        val gate = PagingInvalidationGate()
        val table = TableSource()
        val grid = gate.wrap(table)

        gate.setOpen(false)
        table.invalidate() // a title page saved details, or poster repair wrote a row
        assertFalse("the grid keeps its cached rows while it is hidden", grid.invalid)

        gate.setOpen(true)
        assertTrue(grid.invalid)
    }

    @Test
    fun anOpenGateLetsChangesThroughAtOnce() {
        val gate = PagingInvalidationGate()
        val table = TableSource()
        val grid = gate.wrap(table)
        table.invalidate()
        assertTrue(grid.invalid)
    }

    @Test
    fun invalidatingTheGridReleasesTheTableSource() {
        val table = TableSource()
        val grid = PagingInvalidationGate().wrap(table)
        grid.invalidate() // e.g. the provider login changed
        assertTrue(table.invalid)
    }
}
