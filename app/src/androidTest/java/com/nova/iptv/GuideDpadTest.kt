package com.nova.iptv

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.nova.iptv.domain.model.AppSettings
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.GuideRow
import com.nova.iptv.domain.model.Program
import com.nova.iptv.ui.guide.GuideScreen
import com.nova.iptv.ui.guide.GuideUiState
import com.nova.iptv.ui.theme.NovaTheme
import org.junit.Rule
import org.junit.Test

class GuideDpadTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun guideStartsFocusedAndShowsProgrammeMetadataAndEmptyRows() {
        val now = System.currentTimeMillis()
        val news = channel("news", 1, "World News")
        val sports = channel("sports", 2, "Sports Network")
        val programme = Program(
            id = "programme",
            channelId = news.id,
            title = "Evening News",
            description = "The day's headlines.",
            category = "News",
            categories = listOf("News", "Current affairs"),
            subTitle = "Top stories",
            episode = "S01E02",
            rating = "TV-14",
            startMs = now - 15 * 60_000L,
            endMs = now + 15 * 60_000L,
        )

        rule.setContent {
            var state by androidx.compose.runtime.remember {
                mutableStateOf(
                    GuideUiState(
                        now = now,
                        windowStart = now - 30 * 60_000L,
                        hours = 4,
                        rows = listOf(
                            GuideRow(news, listOf(programme), programme),
                            GuideRow(sports, emptyList(), null),
                        ),
                        focusedChannel = news,
                        settings = AppSettings(firstRunDone = true, preview = false),
                        loading = false,
                    ),
                )
            }
            val playerManager = androidx.compose.runtime.remember { FakePlayerManager() }
            TvViewport {
                NovaTheme(state.settings) {
                    GuideScreen(
                        state = state,
                        playerManager = playerManager,
                        onSelect = { selectedChannel, selectedProgramme ->
                            state = state.copy(selectedChannel = selectedChannel, selected = selectedProgramme)
                        },
                        onDismiss = { state = state.copy(selectedChannel = null, selected = null) },
                        onFocusChannel = {},
                        onFocusProgram = { _, _ -> },
                        onWatchLive = {},
                        onCatchup = { _, _ -> },
                        onRecord = {},
                        onRecordSeries = {},
                        onRemind = { _, _ -> },
                        onFavorite = {},
                        onShift = {},
                        onShiftDay = {},
                        onNow = {},
                        onGroup = {},
                        onRefresh = {},
                        onSearchEpg = { _, callback -> callback(emptyList()) },
                        onAssignEpg = { _, _ -> },
                        onSearchPrograms = { _, callback -> callback(emptyList()) },
                        onProgramResult = {},
                        onBack = {},
                    )
                }
            }
        }

        rule.waitForIdle()
        rule.awaitFocused("All Channels")
        rule.onNodeWithText("No programme information").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Evening News").performScrollTo().performClick()
        rule.onNodeWithText("S01E02", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Current affairs", substring = true).assertIsDisplayed()
    }

    @Test
    fun returningFromWatchLiveRestoresTheSameProgrammeCell() {
        val now = System.currentTimeMillis()
        val news = channel("news", 1, "World News")
        val programme = Program(
            id = "return-programme",
            channelId = news.id,
            title = "Return Focus News",
            startMs = now - 15 * 60_000L,
            endMs = now + 15 * 60_000L,
        )
        var showGuide by mutableStateOf(true)
        var state by mutableStateOf(
            GuideUiState(
                now = now,
                windowStart = now - 30 * 60_000L,
                hours = 4,
                rows = listOf(GuideRow(news, listOf(programme), programme)),
                focusedChannel = news,
                settings = AppSettings(firstRunDone = true, preview = false),
                loading = false,
            ),
        )

        rule.setContent {
            val playerManager = androidx.compose.runtime.remember { FakePlayerManager() }
            TvViewport {
                NovaTheme(state.settings) {
                    if (showGuide) {
                        GuideScreen(
                            state = state,
                            playerManager = playerManager,
                            onSelect = { selectedChannel, selectedProgramme ->
                                state = state.copy(
                                    selectedChannel = selectedChannel,
                                    selected = selectedProgramme,
                                    focusedChannel = selectedChannel,
                                    focusedProgramId = selectedProgramme?.id,
                                )
                            },
                            onDismiss = { state = state.copy(selectedChannel = null, selected = null) },
                            onFocusChannel = { channel ->
                                state = state.copy(focusedChannel = channel, focusedProgramId = null)
                            },
                            onFocusProgram = { channel, focusedProgramme ->
                                state = state.copy(
                                    focusedChannel = channel,
                                    focusedProgramId = focusedProgramme.id,
                                )
                            },
                            onWatchLive = {
                                state = state.copy(selectedChannel = null, selected = null)
                                showGuide = false
                            },
                            onCatchup = { _, _ -> },
                            onRecord = {},
                            onRecordSeries = {},
                            onRemind = { _, _ -> },
                            onFavorite = {},
                            onShift = {},
                            onShiftDay = {},
                            onNow = {},
                            onGroup = {},
                            onRefresh = {},
                            onSearchEpg = { _, callback -> callback(emptyList()) },
                            onAssignEpg = { _, _ -> },
                            onSearchPrograms = { _, callback -> callback(emptyList()) },
                            onProgramResult = {},
                            onBack = {},
                        )
                    }
                }
            }
        }

        rule.onNodeWithText("Return Focus News").performClick()
        rule.onNodeWithText("Watch live").performClick()
        rule.runOnIdle { showGuide = true }
        rule.waitForIdle()

        rule.awaitFocused("Return Focus News")
    }

    private fun channel(id: String, number: Int, name: String) = Channel(
        id = id,
        playlistId = "playlist",
        number = number,
        name = name,
        groupName = "TV",
        streamUrl = "https://example.test/$id",
    )

    /**
     * GuideScreen requests its initial / return focus one frame after composition
     * (`withFrameNanos { }` then `requestFocus()`), and on a slow CI emulator window focus can land
     * after `waitForIdle()`. Wait for it (bounded), then assert, so a real failure still reports the
     * node's semantics. Flaked once on run 36328370951 with no guide code change.
     */
    private fun ComposeContentTestRule.awaitFocused(text: String, timeoutMs: Long = 5_000) {
        runCatching {
            waitUntil(timeoutMs) { onAllNodes(hasText(text) and isFocused()).fetchSemanticsNodes().isNotEmpty() }
        }
        onNodeWithText(text).assertIsFocused()
    }
}
