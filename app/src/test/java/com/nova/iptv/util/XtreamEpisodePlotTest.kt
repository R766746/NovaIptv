package com.nova.iptv.util

import com.nova.iptv.data.remote.XtreamEpisode
import com.nova.iptv.data.remote.XtreamLooseMap
import org.junit.Assert.assertEquals
import org.junit.Test

class XtreamEpisodePlotTest {
    @Test
    fun prefersTopLevelPlot() {
        val ep = XtreamEpisode(plot = "Episode plot", info = XtreamLooseMap(mapOf("plot" to "Nested")))
        assertEquals("Episode plot", ep.resolvedPlot())
    }

    @Test
    fun readsNestedInfoPlotWhenTopLevelBlank() {
        val ep = XtreamEpisode(
            plot = "",
            info = XtreamLooseMap(mapOf("plot" to "S1E1 starts in Chennai.")),
        )
        assertEquals("S1E1 starts in Chennai.", ep.resolvedPlot())
    }

    @Test
    fun emptyWhenProviderHasNothing() {
        assertEquals("", XtreamEpisode().resolvedPlot())
    }
}
