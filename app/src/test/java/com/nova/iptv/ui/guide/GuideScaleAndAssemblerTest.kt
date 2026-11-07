package com.nova.iptv.ui.guide

import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.Program
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class GuideScaleAndAssemblerTest {

    private fun mockChannel(index: Int) = Channel(
        id = "ch-$index",
        playlistId = "p1",
        number = index,
        name = "Channel $index",
        groupName = "General",
        streamUrl = "http://provider/live/$index.ts",
    )

    @Test
    fun `GuideViewportPolicy skips windowing for small groups and bounds 15k channels to under 250 ids`() {
        val small = (1..250).map(::mockChannel)
        assertNull(GuideViewportPolicy.windowedChannelIdsOrNull(small, bucket = 0))

        val huge = (0 until 15_000).map(::mockChannel)
        val bucketAt5000 = GuideViewportPolicy.bucketForIndex(5_000)
        val slice = GuideViewportPolicy.windowedChannelIdsOrNull(huge, bucketAt5000)!!
        assertTrue("Expected bounded slice <= 250, got ${slice.size}", slice.size <= 250)
        assertTrue(slice.contains("ch-5000"))
        assertTrue(slice.contains("ch-5020"))
    }

    @Test
    fun `GuideRowAssembler returns identical list instance on 15s ticks when no program boundary crosses`() {
        val channels = (0 until 15_000).map(::mockChannel)
        val t0 = 1_000_000L
        val byChannel = mapOf(
            "ch-0" to listOf(
                Program(id = "p0-a", channelId = "ch-0", title = "Morning Show", startMs = t0, endMs = t0 + 1_800_000L),
                Program(id = "p0-b", channelId = "ch-0", title = "Midday News", startMs = t0 + 1_800_000L, endMs = t0 + 3_600_000L),
            ),
        )

        val initial = GuideRowAssembler.assemble(
            previous = null,
            channels = channels,
            byChannel = byChannel,
            nowMs = t0 + 15_000L,
        )
        assertEquals(15_000, initial.rows.size)
        assertEquals("p0-a", initial.rows[0].now?.id)

        // 15 seconds later, no program crossed startMs/endMs -> zero list reallocation.
        val nextTick = GuideRowAssembler.assemble(
            previous = initial,
            channels = channels,
            byChannel = byChannel,
            nowMs = t0 + 30_000L,
        )
        assertSame(initial, nextTick)
        assertSame(initial.rows, nextTick.rows)

        // Crossing the 30-minute mark updates row 0 while preserving unchanged GuideRow instances.
        val boundaryTick = GuideRowAssembler.assemble(
            previous = nextTick,
            channels = channels,
            byChannel = byChannel,
            nowMs = t0 + 1_800_000L,
        )
        assertNotSame(nextTick.rows, boundaryTick.rows)
        assertEquals("p0-b", boundaryTick.rows[0].now?.id)
        assertSame(initial.rows[1], boundaryTick.rows[1])
        assertSame(initial.rows[14_999], boundaryTick.rows[14_999])
    }
}
