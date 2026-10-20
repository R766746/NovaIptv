package com.nova.iptv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import com.nova.iptv.domain.model.AppSettings
import com.nova.iptv.nav.PlayTarget
import com.nova.iptv.ui.player.PlayerScreen
import com.nova.iptv.ui.player.PlayerUiState
import com.nova.iptv.ui.theme.NovaTheme
import org.junit.Rule
import org.junit.Test

class PlayerSheetFocusTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    @OptIn(ExperimentalTestApi::class)
    fun sheetFocusSurvivesNestedMenuRoundTrip() {
        val state = PlayerUiState(
            target = PlayTarget.vod(id = "movie-1", title = "Test Movie"),
            overlay = true,
            sheet = true,
            isLive = false,
            seekable = true,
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
                        onRetry = {},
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

        // 1. assert "Picture & Sound" is focused (sheet opens on tab 0)
        rule.awaitFocused("Picture & Sound")

        // 2. DirectionDown -> assert "Audio" focused; DirectionCenter to drill in
        rule.onNode(hasText("Picture & Sound") and isFocused()).performKeyInput { pressKey(Key.DirectionDown) }
        rule.waitForIdle()
        rule.awaitFocused("Audio")

        rule.onNode(hasText("Audio") and isFocused()).performKeyInput { pressKey(Key.DirectionCenter) }
        rule.waitForIdle()

        // 3. assert "AUDIO" (nested header) is focused
        rule.awaitFocused("AUDIO")

        // 4. DirectionCenter on the header (back) -> assert "Picture & Sound" is focused again
        rule.onNode(hasText("AUDIO") and isFocused()).performKeyInput { pressKey(Key.DirectionCenter) }
        rule.waitForIdle()
        rule.awaitFocused("Picture & Sound")

        // 5. DirectionRight -> "Tools" focused; DirectionLeft -> "Picture & Sound"; DirectionDown -> "Audio" focused.
        rule.onNode(hasText("Picture & Sound") and isFocused()).performKeyInput { pressKey(Key.DirectionRight) }
        rule.waitForIdle()
        rule.awaitFocused("Tools")

        rule.onNode(hasText("Tools") and isFocused()).performKeyInput { pressKey(Key.DirectionLeft) }
        rule.waitForIdle()
        rule.awaitFocused("Picture & Sound")

        rule.onNode(hasText("Picture & Sound") and isFocused()).performKeyInput { pressKey(Key.DirectionDown) }
        rule.waitForIdle()
        rule.awaitFocused("Audio")
    }

    private fun ComposeContentTestRule.awaitFocused(text: String, timeoutMs: Long = 5_000): SemanticsNodeInteraction {
        waitUntil(timeoutMs) { onAllNodes(hasText(text) and isFocused()).fetchSemanticsNodes().isNotEmpty() }
        return onNode(hasText(text) and isFocused()).assertIsFocused()
    }
}
