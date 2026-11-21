package com.nova.iptv.nav

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusJumpGuardTest {
    @Test
    fun recognisesComposeMissingFocusTarget() {
        val compose = IllegalStateException(
            "\n   FocusRequester is not initialized. Here are some possible fixes:\n\n   1. Remember the FocusRequester",
        )
        assertTrue(FocusJumpGuard.isMissingFocusTarget(compose))
    }

    @Test
    fun leavesOtherFailuresAlone() {
        assertFalse(FocusJumpGuard.isMissingFocusTarget(IllegalStateException("Some other state error")))
        assertFalse(FocusJumpGuard.isMissingFocusTarget(IllegalArgumentException("FocusRequester is not initialized")))
        assertFalse(FocusJumpGuard.isMissingFocusTarget(IllegalStateException()))
    }
}
