package com.nova.iptv

import androidx.compose.runtime.Composable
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
 * Dialogs open their own window and are not affected; test those without this wrapper.
 */
@OptIn(ExperimentalTestApi::class)
@Composable
fun TvViewport(content: @Composable () -> Unit) {
    DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(TV_VIEWPORT)) {
        content()
    }
}
