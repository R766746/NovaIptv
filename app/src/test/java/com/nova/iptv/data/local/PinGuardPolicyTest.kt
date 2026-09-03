package com.nova.iptv.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinGuardPolicyTest {
    @Test
    fun fifthFailureStartsPersistentThirtySecondBlock() {
        var state = PinGuardState()
        repeat(5) {
            state = PinGuardPolicy.evaluate(state, nowEpochMs = 1_000L, validPin = false).next
        }

        assertEquals(0, state.failedAttempts)
        assertEquals(31_000L, state.blockedUntilEpochMs)
    }

    @Test
    fun correctPinIsRejectedWhileBlocked() {
        val result = PinGuardPolicy.evaluate(
            PinGuardState(blockedUntilEpochMs = 31_000L),
            nowEpochMs = 20_000L,
            validPin = true,
        )

        assertFalse(result.accepted)
        assertEquals(31_000L, result.next.blockedUntilEpochMs)
    }

    @Test
    fun correctPinAfterBlockClearsGuard() {
        val result = PinGuardPolicy.evaluate(
            PinGuardState(failedAttempts = 3, blockedUntilEpochMs = 31_000L),
            nowEpochMs = 31_001L,
            validPin = true,
        )

        assertTrue(result.accepted)
        assertEquals(PinGuardState(), result.next)
    }
}
