package com.nova.iptv.data.local

import com.nova.iptv.domain.model.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
                ),
            ),
        )
        assertTrue(
            ParentalSettingsPolicy.requiresPin(
                AppSettings(
                    parentalEnabled = false,
                    parentalPinHash = "hash",
                ),
            ),
        )
    }

    @Test
    fun transformBufferComposesUpdatesWithoutClobberingConcurrentSetPin() {
        val buffer = SettingsTransformBuffer()
        buffer.enqueue { it.copy(parentalEnabled = true) }
        buffer.enqueue { it.copy(clock24h = true) }

        val composed = buffer.drain()
        assertTrue(composed != null)
        assertNull(buffer.drain())

        // Simulate setPin having completed in DataStore before the queued UI transforms flush.
        val storeStateAfterSetPin = AppSettings(
            parentalPinHash = "pbkdf2-hash",
            parentalPinSalt = "salt-123",
            parentalEnabled = true,
        )
        val result = composed!!.invoke(storeStateAfterSetPin)
        assertEquals("pbkdf2-hash", result.parentalPinHash)
        assertEquals("salt-123", result.parentalPinSalt)
        assertTrue(result.parentalEnabled)
        assertTrue(result.clock24h)
    }
}
