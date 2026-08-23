package com.nova.iptv.player

import com.nova.iptv.data.player.ExternalPlayerPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalPlayerPolicyTest {
    @Test
    fun vodOnlyHandsOffMoviesAndSeries() {
        assertTrue(ExternalPlayerPolicy.shouldHandOff("MOVIE", vodOnly = true))
        assertTrue(ExternalPlayerPolicy.shouldHandOff("SERIES", vodOnly = true))
        assertFalse(ExternalPlayerPolicy.shouldHandOff("LIVE", vodOnly = true))
        assertFalse(ExternalPlayerPolicy.shouldHandOff("CATCHUP", vodOnly = true))
        assertFalse(ExternalPlayerPolicy.shouldHandOff("RECORDING", vodOnly = true))
    }

    @Test
    fun offNeverHandsOff() {
        assertFalse(ExternalPlayerPolicy.shouldHandOff("MOVIE", vodOnly = false))
        assertFalse(ExternalPlayerPolicy.shouldHandOff("LIVE", vodOnly = false))
    }
}
