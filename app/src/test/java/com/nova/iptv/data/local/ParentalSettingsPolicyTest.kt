package com.nova.iptv.data.local

import com.nova.iptv.domain.model.AppSettings
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ParentalSettingsPolicyTest {
    @Test
    fun noPinAllowsFirstTimeSetup() {
        assertFalse(ParentalSettingsPolicy.requiresPin(AppSettings()))
    }

    @Test
    fun configuredPinAlwaysProtectsParentalConfiguration() {
        assertTrue(
            ParentalSettingsPolicy.requiresPin(
                AppSettings(
                    parentalEnabled = true,
                    parentalPinHash = "hash",
                    lockSettings = false,
                ),
            ),
        )
        assertTrue(
            ParentalSettingsPolicy.requiresPin(
                AppSettings(
                    parentalEnabled = false,
                    parentalPinHash = "hash",
                    lockSettings = false,
                ),
            ),
        )
    }
}
