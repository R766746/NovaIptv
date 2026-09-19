package com.nova.iptv.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TvTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    textStyle: TextStyle = TextStyle.Default,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    onTextLayout: (TextLayoutResult) -> Unit = {},
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    cursorBrush: Brush = SolidColor(Color.Black),
    decorationBox: @Composable (innerTextField: @Composable () -> Unit) -> Unit =
        @Composable { innerTextField -> innerTextField() }
) {
    var isEditing by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    var isRefocusing by remember { mutableStateOf(false) }

    LaunchedEffect(isEditing) {
        if (isEditing) {
            isRefocusing = true
            focusManager.clearFocus(force = true)
            focusRequester.requestFocus()
            isRefocusing = false
            kotlinx.coroutines.delay(50)
            keyboard?.show()
        } else {
            keyboard?.hide()
        }
    }

    val defaultKeyboardActions = remember(keyboardActions, keyboard) {
        KeyboardActions(
            onDone = {
                isEditing = false
                keyboard?.hide()
                keyboardActions.onDone?.invoke(this)
            },
            onSearch = {
                isEditing = false
                keyboard?.hide()
                keyboardActions.onSearch?.invoke(this)
            },
            onGo = {
                isEditing = false
                keyboard?.hide()
                keyboardActions.onGo?.invoke(this)
            },
            onNext = {
                isEditing = false
                keyboard?.hide()
                focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Down)
                keyboardActions.onNext?.invoke(this)
            },
            onPrevious = {
                isEditing = false
                keyboard?.hide()
                focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Up)
                keyboardActions.onPrevious?.invoke(this)
            },
            onSend = {
                isEditing = false
                keyboard?.hide()
                keyboardActions.onSend?.invoke(this)
            },
        )
    }

    BasicTextField(
        value = value,
        onValueChange = { if (isEditing) onValueChange(it) },
        modifier = modifier
            .focusRequester(focusRequester)
            .onFocusChanged {
                if (!it.isFocused && !isRefocusing) {
                    isEditing = false
                }
            }
            .onPreviewKeyEvent { event ->
                val code = event.nativeKeyEvent.keyCode
                val isCenter = code == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
                        code == android.view.KeyEvent.KEYCODE_ENTER ||
                        code == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER
                val isBack = code == android.view.KeyEvent.KEYCODE_BACK ||
                        code == android.view.KeyEvent.KEYCODE_ESCAPE
                
                when {
                    isCenter && !isEditing -> {
                        if (event.type == KeyEventType.KeyUp) {
                            isEditing = true
                        }
                        true
                    }
                    isCenter && isEditing && singleLine -> {
                        if (event.type == KeyEventType.KeyUp) {
                            isEditing = false
                            keyboard?.hide()
                        }
                        true
                    }
                    isBack && isEditing -> {
                        if (event.type == KeyEventType.KeyUp) {
                            isEditing = false
                            keyboard?.hide()
                        }
                        true
                    }
                    code == android.view.KeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (event.type == KeyEventType.KeyDown) {
                            if (isEditing) {
                                isEditing = false
                                keyboard?.hide()
                            }
                            focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Down)
                        }
                        true
                    }
                    code == android.view.KeyEvent.KEYCODE_DPAD_UP -> {
                        if (event.type == KeyEventType.KeyDown) {
                            if (isEditing) {
                                isEditing = false
                                keyboard?.hide()
                            }
                            focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Up)
                        }
                        true
                    }
                    code == android.view.KeyEvent.KEYCODE_DPAD_RIGHT && !isEditing -> {
                        if (event.type == KeyEventType.KeyDown) {
                            focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Right)
                        }
                        true
                    }
                    code == android.view.KeyEvent.KEYCODE_DPAD_LEFT && !isEditing -> {
                        if (event.type == KeyEventType.KeyDown) {
                            focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Left)
                        }
                        true
                    }
                    else -> false
                }
            },
        enabled = enabled,
        readOnly = !isEditing,
        textStyle = textStyle,
        keyboardOptions = keyboardOptions,
        keyboardActions = defaultKeyboardActions,
        singleLine = singleLine,
        maxLines = maxLines,
        minLines = minLines,
        visualTransformation = visualTransformation,
        onTextLayout = onTextLayout,
        interactionSource = interactionSource,
        cursorBrush = cursorBrush,
        decorationBox = decorationBox,
    )
}
