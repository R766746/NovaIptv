package com.nova.iptv.player

import com.nova.iptv.data.player.ExternalPlayerPolicy
import com.nova.iptv.domain.model.AppSettings
import org.junit.Assert.assertEquals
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

    @Test
    fun settingNonBlankPackageAutoEnablesVodOnly() {
        val initial = AppSettings(externalPlayerPackage = "", externalPlayerVodOnly = false)
        val updated = ExternalPlayerPolicy.onPackageChanged(initial, "org.videolan.vlc")

        assertEquals("org.videolan.vlc", updated.externalPlayerPackage)
        assertTrue(updated.externalPlayerVodOnly)
    }

    @Test
    fun clearingPackageAutoDisablesVodOnly() {
        val initial = AppSettings(externalPlayerPackage = "org.videolan.vlc", externalPlayerVodOnly = true)
        val updated = ExternalPlayerPolicy.onPackageChanged(initial, "   ")

        assertEquals("", updated.externalPlayerPackage)
        assertFalse(updated.externalPlayerVodOnly)
    }

    @Test
    fun manualToggleWorksWhenPackageIsConfigured() {
        val configured = AppSettings(externalPlayerPackage = "org.videolan.vlc", externalPlayerVodOnly = true)

        val toggledOff = ExternalPlayerPolicy.onToggleVodOnly(configured, false)
        assertFalse(toggledOff.externalPlayerVodOnly)
        assertEquals("org.videolan.vlc", toggledOff.externalPlayerPackage)

        val toggledOn = ExternalPlayerPolicy.onToggleVodOnly(toggledOff, true)
        assertTrue(toggledOn.externalPlayerVodOnly)
    }
}
