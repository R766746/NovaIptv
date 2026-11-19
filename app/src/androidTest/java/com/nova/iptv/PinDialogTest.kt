package com.nova.iptv

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.nova.iptv.domain.model.AppSettings
import com.nova.iptv.ui.components.PinDialog
import com.nova.iptv.ui.mobile.parental.MobilePinDialog
import com.nova.iptv.ui.theme.NovaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class PinDialogTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun tvPinDialogClearsEnteredDigitsOnConsecutiveFailuresWithAttempts() {
        var error by mutableStateOf(false)
        var attempts by mutableIntStateOf(0)
        val submitted = mutableListOf<String>()

        rule.setContent {
            TvViewport {
                NovaTheme(AppSettings()) {
                    PinDialog(
                        title = "Enter PIN",
                        onSubmit = { pin ->
                            submitted.add(pin)
                            attempts++
                            error = true
                        },
                        onDismiss = {},
                        error = error,
                        attempts = attempts,
                    )
                }
            }
        }

        // Initially 0 digits entered
        rule.onNodeWithContentDescription("0 of 4 digits entered").assertIsDisplayed()

        // 1st attempt: type "1234"
        rule.onNodeWithText("1").performClick()
        rule.onNodeWithText("2").performClick()
        rule.onNodeWithText("3").performClick()
        rule.onNodeWithText("4").performClick()

        // First submission recorded
        assertEquals(listOf("1234"), submitted)
        // Error shown
        rule.onNodeWithText("Incorrect PIN").assertIsDisplayed()
        // Entered digits cleared
        rule.onNodeWithContentDescription("0 of 4 digits entered").assertIsDisplayed()

        // 2nd attempt: type "5678" while error is already true
        rule.onNodeWithText("5").performClick()
        rule.onNodeWithContentDescription("1 of 4 digits entered").assertIsDisplayed()
        rule.onNodeWithText("6").performClick()
        rule.onNodeWithText("7").performClick()
        rule.onNodeWithText("8").performClick()

        // Second submission recorded
        assertEquals(listOf("1234", "5678"), submitted)
        // Error still shown
        rule.onNodeWithText("Incorrect PIN").assertIsDisplayed()
        // Entered digits cleared again after 2nd consecutive failure
        rule.onNodeWithContentDescription("0 of 4 digits entered").assertIsDisplayed()

        // Immediate re-entry allowed (3rd attempt starts clean)
        rule.onNodeWithText("9").performClick()
        rule.onNodeWithContentDescription("1 of 4 digits entered").assertIsDisplayed()
    }

    @Test
    fun tvPinDialogClearsEnteredDigitsOnConsecutiveFailuresWithoutAttempts() {
        var error by mutableStateOf(false)
        val submitted = mutableListOf<String>()

        rule.setContent {
            TvViewport {
                NovaTheme(AppSettings()) {
                    PinDialog(
                        title = "Enter PIN",
                        onSubmit = { pin ->
                            submitted.add(pin)
                            error = true
                        },
                        onDismiss = {},
                        error = error,
                    )
                }
            }
        }

        rule.onNodeWithContentDescription("0 of 4 digits entered").assertIsDisplayed()

        // 1st attempt
        rule.onNodeWithText("1").performClick()
        rule.onNodeWithText("2").performClick()
        rule.onNodeWithText("3").performClick()
        rule.onNodeWithText("4").performClick()

        assertEquals(listOf("1234"), submitted)
        rule.onNodeWithText("Incorrect PIN").assertIsDisplayed()
        rule.onNodeWithContentDescription("0 of 4 digits entered").assertIsDisplayed()

        // 2nd attempt (error already true)
        rule.onNodeWithText("5").performClick()
        rule.onNodeWithContentDescription("1 of 4 digits entered").assertIsDisplayed()
        rule.onNodeWithText("6").performClick()
        rule.onNodeWithText("7").performClick()
        rule.onNodeWithText("8").performClick()

        assertEquals(listOf("1234", "5678"), submitted)
        rule.onNodeWithText("Incorrect PIN").assertIsDisplayed()
        rule.onNodeWithContentDescription("0 of 4 digits entered").assertIsDisplayed()

        // 3rd attempt: immediate re-entry works
        rule.onNodeWithText("9").performClick()
        rule.onNodeWithContentDescription("1 of 4 digits entered").assertIsDisplayed()
    }

    @Test
    fun mobilePinDialogClearsEnteredDigitsOnConsecutiveFailures() {
        var error by mutableStateOf(false)
        var attempts by mutableIntStateOf(0)
        val submitted = mutableListOf<String>()

        rule.setContent {
            MaterialTheme {
                MobilePinDialog(
                    title = "Enter PIN",
                    onSubmit = { pin ->
                        submitted.add(pin)
                        attempts++
                        error = true
                    },
                    onDismiss = {},
                    error = error,
                    attempts = attempts,
                )
            }
        }

        // 1st attempt: type "1234"
        rule.onNode(hasSetTextAction()).performTextInput("1234")
        rule.onNodeWithText("Save").performClick()

        assertEquals(listOf("1234"), submitted)
        rule.onNodeWithText("Incorrect PIN").assertIsDisplayed()
        assertEquals("", rule.onNode(hasSetTextAction()).fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text ?: "")

        // 2nd attempt: type "5678" while error already true
        rule.onNode(hasSetTextAction()).performTextInput("5678")
        rule.onNodeWithText("Save").performClick()

        assertEquals(listOf("1234", "5678"), submitted)
        rule.onNodeWithText("Incorrect PIN").assertIsDisplayed()
        // Cleared again after 2nd consecutive failure and allow immediate re-entry
        assertEquals("", rule.onNode(hasSetTextAction()).fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text ?: "")

        // 3rd attempt: immediate re-entry
        rule.onNode(hasSetTextAction()).performTextInput("9999")
        assertEquals("••••", rule.onNode(hasSetTextAction()).fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text ?: "")
    }
}
