package com.nova.iptv

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.tv.material3.Text
import com.nova.iptv.domain.model.AppSettings
import com.nova.iptv.nav.dpadClickable
import com.nova.iptv.ui.theme.NovaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class DpadClickableTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    @OptIn(ExperimentalTestApi::class)
    fun dpadClickableSingleFocusNodeContract() {
        var item1Clicks = 0
        var item1LongClicks = 0
        var item2Clicks = 0
        val focusRequester1 = FocusRequester()

        rule.setContent {
            TvViewport {
                NovaTheme(AppSettings()) {
                    Column(Modifier.fillMaxSize()) {
                        Text(
                            text = "Item 1",
                            modifier = Modifier
                                .focusRequester(focusRequester1)
                                .dpadClickable(
                                    longPressMs = 250L,
                                    onLongPress = { item1LongClicks++ },
                                    onClick = { item1Clicks++ },
                                ),
                        )
                        Text(
                            text = "Item 2",
                            modifier = Modifier
                                .dpadClickable(
                                    longPressMs = 250L,
                                    onClick = { item2Clicks++ },
                                ),
                        )
                    }
                }
            }
        }

        rule.waitForIdle()
        rule.runOnIdle { focusRequester1.requestFocus() }
        rule.waitForIdle()
        rule.onNodeWithText("Item 1").assertIsFocused()

        // 1) Single D-pad KEYCODE_DPAD_CENTER invokes onClick exactly once (not twice!)
        rule.onNodeWithText("Item 1").performKeyInput {
            pressKey(Key.DirectionCenter)
        }
        rule.waitForIdle()
        assertEquals(1, item1Clicks)
        assertEquals(0, item1LongClicks)

        // 2) Held D-pad KEYCODE_DPAD_CENTER (>= longPressMs) invokes onLongPress once and does NOT invoke onClick on KeyUp
        item1Clicks = 0
        item1LongClicks = 0
        rule.onNodeWithText("Item 1").performKeyInput {
            keyDown(Key.DirectionCenter)
            advanceEventTime(350L)
            keyUp(Key.DirectionCenter)
        }
        rule.waitForIdle()
        assertEquals(1, item1LongClicks)
        assertEquals(0, item1Clicks)

        // 3) KEYCODE_MENU invokes onLongPress once
        item1Clicks = 0
        item1LongClicks = 0
        rule.onNodeWithText("Item 1").performKeyInput {
            pressKey(Key.Menu)
        }
        rule.waitForIdle()
        assertEquals(1, item1LongClicks)
        assertEquals(0, item1Clicks)

        // 4) performTouchInput { click() } promotes focus to the clicked item and invokes onClick once
        item2Clicks = 0
        rule.onNodeWithText("Item 2").performTouchInput {
            click()
        }
        rule.waitForIdle()
        rule.onNodeWithText("Item 2").assertIsFocused()
        assertEquals(1, item2Clicks)

        // 5) D-pad KEYCODE_DPAD_DOWN moves directly from item 1 to item 2 in ONE key press
        rule.runOnIdle { focusRequester1.requestFocus() }
        rule.waitForIdle()
        rule.onNodeWithText("Item 1").assertIsFocused()

        rule.onNodeWithText("Item 1").performKeyInput {
            pressKey(Key.DirectionDown)
        }
        rule.waitForIdle()
        rule.onNodeWithText("Item 2").assertIsFocused()
    }
}
