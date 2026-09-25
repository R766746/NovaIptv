package com.nova.iptv.ui.mobile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.nova.iptv.core.perf.LowRam

/**
 * Touch haptics for the phone UI only. TV surfaces must not call this — a
 * Fire Stick has no useful vibrator path, and D-pad navigation must stay silent.
 *
 * On low-RAM devices the calls are no-ops so a budget device is not spending
 * binder traffic on every tab change.
 */
class MobileHaptics internal constructor(
    private val haptics: HapticFeedback,
    private val enabled: Boolean,
) {
    fun tick() {
        if (!enabled) return
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun confirm() {
        if (!enabled) return
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun reject() {
        if (!enabled) return
        // LongPress is the strongest standard type available without custom effects.
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }
}

@Composable
fun rememberMobileHaptics(): MobileHaptics {
    val haptics = LocalHapticFeedback.current
    val enabled = !LowRam.isLowRam
    return remember(haptics, enabled) { MobileHaptics(haptics, enabled) }
}
