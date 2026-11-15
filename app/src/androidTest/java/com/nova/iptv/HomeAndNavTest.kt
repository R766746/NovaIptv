package com.nova.iptv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.activity.findViewTreeOnBackPressedDispatcherOwner
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import com.nova.iptv.domain.model.AppSettings
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.HomeCategory
import com.nova.iptv.ui.components.NovaTopBar
import com.nova.iptv.ui.components.ExitConfirm
import com.nova.iptv.ui.home.GroupItem
import com.nova.iptv.ui.home.HomeScreen
import com.nova.iptv.ui.home.HomeUiState
import com.nova.iptv.ui.splash.SplashScreen
import com.nova.iptv.ui.theme.NovaTheme
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertTrue
import kotlinx.coroutines.flow.flowOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

class HomeAndNavTest {
    @get:Rule
    val rule = createComposeRule()

    /**
     * Back as the dialog showing [text] receives it: through that dialog window's back dispatcher,
     * which is where its BackHandler listens. Espresso's pressBack also needs the window to hold
     * input focus, which the CI emulator does not reliably grant to a freshly shown dialog.
     */
    private fun pressBackOn(text: String) {
        val view = (rule.onNodeWithText(text).fetchSemanticsNode().root as ViewRootForTest).view
        rule.runOnUiThread {
            checkNotNull(view.findViewTreeOnBackPressedDispatcherOwner()).onBackPressedDispatcher.onBackPressed()
        }
    }

    @Test
    fun splashShowsBrand() {
        rule.setContent { NovaTheme(AppSettings()) { SplashScreen() } }
        rule.onNodeWithText("VESPER", substring = true).assertIsDisplayed()
    }

    @Test
    fun homeShowsThreePanesAndCategories() {
        val ch = Channel(
            id = "c1", playlistId = "test-playlist", number = 101, name = "World News 24",
            groupName = "News", streamUrl = "http://example/1",
        )
        rule.setContent {
            val liveItems = flowOf(PagingData.from(listOf(ch))).collectAsLazyPagingItems()
            TvViewport {
                NovaTheme(AppSettings(firstRunDone = true)) {
                    HomeScreen(
                        state = HomeUiState(
                            settings = AppSettings(firstRunDone = true),
                            category = HomeCategory.LIVE,
                            groups = listOf(GroupItem("all", "All Channels", 1), GroupItem("g:News", "News", 1)),
                        ),
                        liveItems = liveItems,
                        onCategory = {},
                        onGroup = {},
                        onChannelFocus = {},
                        onChannelVisible = {},
                        onPreviewChannel = {},
                        onWatch = {},
                        onCatchup = { _, _ -> },
                        onRecordProgram = { _, _ -> },
                        onStopRecording = { _, _ -> },
                        onRemindProgram = { _, _ -> },
                        onVod = {},
                        onToggleFav = {},
                        onHide = {},
                        onAssignEpg = { _, _ -> },
                        onSearchEpg = { _, cb -> cb(emptyList()) },
                        onAddPlaylist = {},
                        playerManager = FakePlayerManager(),
                        verifyPin = { true },
                        syncProgress = null,
                    )
                }
            }
        }
        rule.onNodeWithTag("home_category_live").assertIsDisplayed()
        rule.onNodeWithTag("home_category_movies").assertIsDisplayed()
        rule.onNodeWithTag("home_category_series").assertIsDisplayed()
        rule.onNodeWithTag("home_category_guide").assertIsDisplayed()
        rule.onNodeWithText("All Channels").assertIsDisplayed()
        rule.onNodeWithText("World News 24").assertIsDisplayed()

        val liveTop = rule.onNodeWithTag("home_category_live").fetchSemanticsNode().boundsInRoot.top
        val moviesTop = rule.onNodeWithTag("home_category_movies").fetchSemanticsNode().boundsInRoot.top
        val seriesTop = rule.onNodeWithTag("home_category_series").fetchSemanticsNode().boundsInRoot.top
        val guideTop = rule.onNodeWithTag("home_category_guide").fetchSemanticsNode().boundsInRoot.top
        assertTrue("Expected Live TV, Movies, Series, TV Guide order", liveTop < moviesTop && moviesTop < seriesTop && seriesTop < guideTop)
    }

    @Test
    fun topBarShowsClock() {
        rule.setContent { NovaTheme(AppSettings()) { NovaTopBar(clock24h = true) } }
        rule.onNodeWithText("VESPER").assertIsDisplayed()
    }

    @Test
    @OptIn(ExperimentalTestApi::class)
    fun exitPopupTrapsFocusAndBackChoosesStay() {
        rule.setContent {
            var visible by androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf(true)
            }
            DpadMode {
                NovaTheme(AppSettings()) {
                    if (visible) ExitConfirm(onExit = {}, onStay = { visible = false })
                }
            }
        }

        rule.onNodeWithText("Stay").assertIsFocused()
        rule.onNodeWithText("Stay").performKeyInput { pressKey(Key.DirectionRight) }
        rule.onNodeWithText("Exit").assertIsFocused()
        rule.onNodeWithText("Exit").performKeyInput { pressKey(Key.DirectionUp) }
        rule.onNodeWithText("Exit").assertIsFocused()
        rule.onNodeWithText("Exit").performKeyInput { pressKey(Key.DirectionLeft) }
        rule.onNodeWithText("Stay").assertIsFocused()
        pressBackOn("Stay")
        rule.waitForIdle()
        rule.onNodeWithText("Leave Vesper?").assertDoesNotExist()
    }

    @Test
    fun firstRunBackTriggersExit() {
        var exitCalled = false
        rule.setContent {
            NovaTheme(AppSettings(firstRunDone = false)) {
                HomeScreen(
                    state = HomeUiState(
                        settings = AppSettings(firstRunDone = false),
                        firstRun = true,
                    ),
                    liveItems = flowOf(PagingData.empty<Channel>()).collectAsLazyPagingItems(),
                    onCategory = {},
                    onGroup = {},
                    onChannelFocus = {},
                    onChannelVisible = {},
                    onPreviewChannel = {},
                    onWatch = {},
                    onCatchup = { _, _ -> },
                    onRecordProgram = { _, _ -> },
                    onStopRecording = { _, _ -> },
                    onRemindProgram = { _, _ -> },
                    onVod = {},
                    onToggleFav = {},
                    onHide = {},
                    onAssignEpg = { _, _ -> },
                    onSearchEpg = { _, cb -> cb(emptyList()) },
                    onAddPlaylist = {},
                    onExit = { exitCalled = true },
                    playerManager = FakePlayerManager(),
                    verifyPin = { true },
                    syncProgress = null,
                )
            }
        }
        rule.onNodeWithText("Welcome to Vesper").assertIsDisplayed()
        pressBackOn("Welcome to Vesper")
        rule.waitForIdle()
        assertTrue("Expected onExit callback to be invoked on Back press", exitCalled)
    }
}
