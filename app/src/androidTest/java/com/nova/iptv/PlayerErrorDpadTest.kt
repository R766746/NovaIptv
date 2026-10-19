package com.nova.iptv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import com.nova.iptv.domain.model.AppSettings
import com.nova.iptv.nav.PlayTarget
import com.nova.iptv.ui.player.PlayerScreen
import com.nova.iptv.ui.player.PlayerUiState
import com.nova.iptv.ui.theme.NovaTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PlayerErrorDpadTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    @OptIn(ExperimentalTestApi::class)
    fun errorPanelGainsFocusAndNavigatesWithDpad() {
        var retryClicked = false
        val state = PlayerUiState(
            target = PlayTarget.vod(id = "movie-1", title = "Test Movie"),
            error = "Stream disconnected",
            overlay = false,
            sheet = false,
        )

        rule.setContent {
            val playerManager = androidx.compose.runtime.remember { FakePlayerManager() }
            TvViewport {
                NovaTheme(AppSettings()) {
                    PlayerScreen(
                        state = state,
                        pictureInPictureMode = false,
                        pictureInPictureSupported = false,
                        playerManager = playerManager,
                        playerView = {},
                        onKey = { _, _, _ -> false },
                        onBack = {},
                        onFavorite = {},
                        onGuide = {},
                        onMulti = {},
                        onLastChannel = {},
                        onReplaceMultiViewSlot = {},
                        onDismissMultiViewReplacement = {},
                        onRecord = {},
                        onStopRecording = {},
                        onRetry = { retryClicked = true },
                        onExternal = {},
                        onCloseSheet = {},
                        onTogglePlayback = {},
                        onSeekBack = {},
                        onSeekForward = {},
                        onSeekKey = { _, _ -> false },
                        onScrubFraction = {},
                        onCommitScrub = {},
                        onCancelScrub = {},
                        onPrevious = {},
                        onNext = {},
                        onHideOverlay = {},
                        onCycleAspect = {},
                        onEnterPictureInPicture = {},
                        onSetSleepTimer = {},
                        onSleepAtProgramEnd = {},
                        onCancelSleepTimer = {},
                        onStartOver = {},
                        onPlayNextNow = {},
                        onCancelAutoNext = {},
                    )
                }
            }
        }

        rule.waitForIdle()
        rule.awaitFocused("Retry")
        rule.onNodeWithText("Retry").assertIsFocused()

        // Move Right: Retry -> Open external player
        rule.onNodeWithText("Retry").performKeyInput { pressKey(Key.DirectionRight) }
        rule.waitForIdle()
        rule.onNodeWithText("Open external player").assertIsFocused()

        // Move Right: Open external player -> Open Guide
        rule.onNodeWithText("Open external player").performKeyInput { pressKey(Key.DirectionRight) }
        rule.waitForIdle()
        rule.onNodeWithText("Open Guide").assertIsFocused()

        // Move Left: Open Guide -> Open external player
        rule.onNodeWithText("Open Guide").performKeyInput { pressKey(Key.DirectionLeft) }
        rule.waitForIdle()
        rule.onNodeWithText("Open external player").assertIsFocused()

        // Move Left: Open external player -> Retry
        rule.onNodeWithText("Open external player").performKeyInput { pressKey(Key.DirectionLeft) }
        rule.waitForIdle()
        rule.onNodeWithText("Retry").assertIsFocused()

        // Press OK / DirectionCenter on Retry to trigger onRetry
        rule.onNodeWithText("Retry").performKeyInput { pressKey(Key.DirectionCenter) }
        rule.waitForIdle()
        assertTrue("Expected onRetry to be triggered by D-pad Center", retryClicked)
    }

    private fun ComposeContentTestRule.awaitFocused(text: String, timeoutMs: Long = 5_000) {
        runCatching {
            waitUntil(timeoutMs) { onAllNodes(hasText(text) and isFocused()).fetchSemanticsNodes().isNotEmpty() }
        }
        onNodeWithText(text).assertIsFocused()
    }
}
