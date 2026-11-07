package com.nova.iptv.ui.components

import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import com.nova.iptv.core.util.isTvDevice

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TvTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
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
    val context = LocalContext.current
    val isTv = remember(context) { isTvDevice(context) }
    var isEditing by remember(isTv) { mutableStateOf(!isTv) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
    val focusManager = LocalFocusManager.current
    var isRefocusing by remember { mutableStateOf(false) }

    LaunchedEffect(isEditing, isTv) {
        if (isTv) {
            if (isEditing) {
                isRefocusing = true
                focusRequester.requestFocus()
                isRefocusing = false
                kotlinx.coroutines.delay(50)
                keyboard?.show()
            } else {
                keyboard?.hide()
            }
        }
    }

    val defaultKeyboardActions = remember(keyboardActions, keyboard, isTv, focusManager) {
        KeyboardActions(
            onDone = {
                if (isTv) isEditing = false
                keyboard?.hide()
                focusManager.clearFocus()
                keyboardActions.onDone?.invoke(this)
            },
            onSearch = {
                if (isTv) isEditing = false
                keyboard?.hide()
                keyboardActions.onSearch?.invoke(this)
            },
            onGo = {
                if (isTv) isEditing = false
                keyboard?.hide()
                keyboardActions.onGo?.invoke(this)
            },
            onNext = {
                if (isTv) isEditing = false
                focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Down)
                keyboardActions.onNext?.invoke(this)
            },
            onPrevious = {
                if (isTv) isEditing = false
                focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Up)
                keyboardActions.onPrevious?.invoke(this)
            },
            onSend = {
                if (isTv) isEditing = false
                keyboard?.hide()
                keyboardActions.onSend?.invoke(this)
            },
        )
    }

    BackHandler(enabled = isTv && isEditing) {
        isEditing = false
        keyboard?.hide()
    }

    BasicTextField(
        value = value,
        onValueChange = { if (!isTv || isEditing) onValueChange(it) },
        modifier = modifier
            .pointerInput(isTv) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type == PointerEventType.Press) {
                            if (isTv && !isEditing) {
                                isEditing = true
                            }
                            keyboard?.show()
                        }
                    }
                }
            }
            .focusRequester(focusRequester)
            .onFocusChanged {
                if (isTv && !it.isFocused && !isRefocusing) {
                    isEditing = false
                }
            }
            .onPreviewKeyEvent { event ->
                if (!isTv) {
                    return@onPreviewKeyEvent false
                }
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
        readOnly = readOnly || (isTv && !isEditing),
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
