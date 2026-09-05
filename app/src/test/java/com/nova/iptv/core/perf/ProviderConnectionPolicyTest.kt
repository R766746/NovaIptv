package com.nova.iptv.core.perf

import org.junit.Assert.assertEquals
import org.junit.Test

class ProviderConnectionPolicyTest {
    @Test
    fun automaticModeAllowsEveryTileInTheRequestedLayout() {
        assertEquals(2, ProviderConnectionPolicy.layoutFor(requested = 2, enforcedLimit = null))
        assertEquals(4, ProviderConnectionPolicy.layoutFor(requested = 4, enforcedLimit = null))
        assertEquals(4, ProviderConnectionPolicy.activeTilesFor(layout = 4, enforcedLimit = null))
    }

    @Test
    fun manualLimitBelowFourKeepsTheGridAndPlayerCountConsistent() {
        val layout = ProviderConnectionPolicy.layoutFor(requested = 4, enforcedLimit = 2)

        assertEquals(2, layout)
        assertEquals(2, ProviderConnectionPolicy.activeTilesFor(layout, enforcedLimit = 2))
        assertEquals(2, ProviderConnectionPolicy.layoutFor(requested = 4, enforcedLimit = 3))
    }

    @Test
    fun manualLimitFourOrHigherAllowsFourView() {
        assertEquals(4, ProviderConnectionPolicy.layoutFor(requested = 4, enforcedLimit = 4))
        assertEquals(4, ProviderConnectionPolicy.layoutFor(requested = 4, enforcedLimit = 8))
    }

    @Test
    fun manualLimitOneUsesTwoViewButStartsOnlyOnePlayer() {
        val layout = ProviderConnectionPolicy.layoutFor(requested = 4, enforcedLimit = 1)

        assertEquals(2, layout)
        assertEquals(1, ProviderConnectionPolicy.activeTilesFor(layout, enforcedLimit = 1))
    }

    @Test
    fun unsupportedLayoutValuesNormalizeToTwoView() {
        assertEquals(2, ProviderConnectionPolicy.layoutFor(requested = 3, enforcedLimit = null))
        assertEquals(2, ProviderConnectionPolicy.activeTilesFor(layout = 3, enforcedLimit = null))
    }
}
