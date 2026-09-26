package com.nova.iptv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp

/**
 * A 1080p Android TV panel at xhdpi (Mi Box, Chromecast with Google TV): 1920x1080 px = 960x540 dp.
 */
val TV_VIEWPORT = DpSize(960.dp, 540.dp)

/**
 * Lays [content] out at [TV_VIEWPORT] whatever the test device is.
 *
 * CI runs instrumentation on a portrait Pixel 2 emulator (about 411x731 dp). The TV screens are
 * designed for a landscape 960 dp width, so on that emulator the third Home pane falls off-screen
 * and lazy toolbar items such as the Guide's "All Channels" chip are never composed. `ForcedSize`
 * scales density down when the forced size exceeds the window, so the TV layout renders whole.
 *
 * Dialogs open their own window and are not resized; wrap those tests in [DpadMode] only.
 * The content also runs in [DpadMode], as it would on a TV.
 */
@OptIn(ExperimentalTestApi::class)
@Composable
fun TvViewport(content: @Composable () -> Unit) {
    DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(TV_VIEWPORT)) {
        DpadMode(content)
    }
}

/**
 * Leaves touch mode before [content] is composed, the way a TV remote keeps the device.
 *
 * Instrumentation puts the device in touch mode, and in touch mode Compose's `clickable` refuses
 * focus. `dpadClickable` (FocusKit.kt) is `clickable` + `focusable`, and a caller's
 * `focusRequester` reaches the `clickable` target first, so every `requestFocus()` on a
 * FocusButton or Guide cell silently failed in CI while it works with a remote.
 * `View.requestFocusFromTouch()` leaves touch mode for the window and tells the window manager,
 * so dialogs opened afterwards (ExitConfirm) start out of touch mode too. The content is gated
 * behind the switch so each screen's own initial-focus request runs in D-pad mode.
 */
@Composable
fun DpadMode(content: @Composable () -> Unit) {
    val view = LocalView.current
    var ready by remember { mutableStateOf(!view.isInTouchMode) }
    LaunchedEffect(Unit) {
        if (!ready) {
            view.requestFocusFromTouch()
            ready = true
        }
    }
    if (ready) content()
}
