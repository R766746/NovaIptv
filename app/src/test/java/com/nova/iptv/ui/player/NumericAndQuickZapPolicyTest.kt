package com.nova.iptv.ui.player

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NumericAndQuickZapPolicyTest {

    @Test
    fun `NumericChannelJumpPolicy formats matched channel preview and commit keys`() {
        assertEquals(1_500L, NumericChannelJumpPolicy.AUTO_COMMIT_DELAY_MS)
        assertEquals("Ch 104 — BBC One HD", NumericChannelJumpPolicy.formatPreviewLabel("104", "BBC One HD"))
        assertEquals("# 104", NumericChannelJumpPolicy.formatPreviewLabel("104", null))
        assertEquals("# 99", NumericChannelJumpPolicy.formatPreviewLabel("99", "   "))

        assertTrue(NumericChannelJumpPolicy.isCommitKey(KeyEvent.KEYCODE_DPAD_CENTER))
        assertTrue(NumericChannelJumpPolicy.isCommitKey(KeyEvent.KEYCODE_ENTER))
        assertTrue(NumericChannelJumpPolicy.isCommitKey(KeyEvent.KEYCODE_NUMPAD_ENTER))
        assertFalse(NumericChannelJumpPolicy.isCommitKey(KeyEvent.KEYCODE_BACK))
    }

    @Test
    fun `QuickZapEpgMath computes clamped progress fraction and wraps group stepping`() {
        assertNull(QuickZapEpgMath.programProgressFraction(1_000L, null, 2_000L))
        assertNull(QuickZapEpgMath.programProgressFraction(1_000L, 2_000L, 2_000L))
        assertEquals(0.5f, QuickZapEpgMath.programProgressFraction(1_500L, 1_000L, 2_000L)!!, 0.001f)
        assertEquals(0f, QuickZapEpgMath.programProgressFraction(500L, 1_000L, 2_000L)!!, 0.001f)
        assertEquals(1f, QuickZapEpgMath.programProgressFraction(3_000L, 1_000L, 2_000L)!!, 0.001f)

        assertEquals(4, QuickZapEpgMath.stepGroupIndex(currentIndex = 0, delta = -1, groupCount = 5))
        assertEquals(0, QuickZapEpgMath.stepGroupIndex(currentIndex = 4, delta = 1, groupCount = 5))
        assertEquals(0, QuickZapEpgMath.stepGroupIndex(currentIndex = 0, delta = 1, groupCount = 0))
    }

    @Test
    fun `PlayerBackPolicy prioritizes pending zap digits over overlay and returns null when idle`() {
        val withDigitsAndOverlay = PlayerUiState(zapDigits = "12", overlay = true)
        assertEquals(
            PlayerBackAction.CANCEL_ZAP_DIGITS,
            PlayerBackPolicy.resolveInternalBack(withDigitsAndOverlay, subMenu = null),
        )

        val withQuickZap = PlayerUiState(overlay = false, quickZapVisible = true)
        assertEquals(
            PlayerBackAction.DISMISS_QUICK_ZAP,
            PlayerBackPolicy.resolveInternalBack(withQuickZap, subMenu = null),
        )

        val withAudioSheet = PlayerUiState(overlay = true, sheet = true)
        assertEquals(
            PlayerBackAction.SHEET_TO_PICTURE,
            PlayerBackPolicy.resolveInternalBack(withAudioSheet, subMenu = "audio"),
        )
        assertEquals(
            PlayerBackAction.CLOSE_SHEET,
            PlayerBackPolicy.resolveInternalBack(withAudioSheet, subMenu = null),
        )

        val cleanIdle = PlayerUiState(overlay = false)
        assertNull(PlayerBackPolicy.resolveInternalBack(cleanIdle, subMenu = null))
    }
}
