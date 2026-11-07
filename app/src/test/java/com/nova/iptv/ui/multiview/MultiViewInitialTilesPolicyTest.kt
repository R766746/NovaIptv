package com.nova.iptv.ui.multiview

import com.nova.iptv.domain.model.Channel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MultiViewInitialTilesPolicyTest {

    private fun channel(index: Int) = Channel(
        id = "ch-$index",
        playlistId = "p1",
        number = index,
        name = "Channel $index",
        groupName = "Sports",
        streamUrl = "http://provider/live/$index.ts",
    )

    @Test
    fun `falls back to first four unlocked channels immediately when favorites are empty`() {
        val regular = (1..10).map(::channel)
        val tiles = MultiViewInitialTilesPolicy.selectInitialTiles(
            restored = listOf(null, null, null, null),
            favorites = emptyList(),
            fallbackChannels = regular,
        )
        assertEquals(listOf("ch-1", "ch-2", "ch-3", "ch-4"), tiles.map { it?.id })
    }

    @Test
    fun `prefers favorites over general catalog when favorites exist`() {
        val favs = listOf(channel(7), channel(9))
        val regular = (1..10).map(::channel)
        val tiles = MultiViewInitialTilesPolicy.selectInitialTiles(
            restored = emptyList(),
            favorites = favs,
            fallbackChannels = regular,
        )
        assertEquals("ch-7", tiles[0]?.id)
        assertEquals("ch-9", tiles[1]?.id)
        assertNull(tiles[2])
        assertNull(tiles[3])
    }

    @Test
    fun `prefers saved multiview tiles when at least one restored channel is valid`() {
        val restored = listOf(channel(5), null, channel(8), null)
        val tiles = MultiViewInitialTilesPolicy.selectInitialTiles(
            restored = restored,
            favorites = listOf(channel(1)),
            fallbackChannels = listOf(channel(2)),
        )
        assertEquals(listOf("ch-5", null, "ch-8", null), tiles.map { it?.id })
    }
}
