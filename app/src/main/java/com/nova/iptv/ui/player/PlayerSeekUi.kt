package com.nova.iptv.ui.player

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.nova.iptv.nav.dpadClickable
import com.nova.iptv.nav.scaleOnFocus
import com.nova.iptv.ui.theme.LocalNovaPalette

@Composable
internal fun PlayerSeekBar(
    played: Float,
    buffered: Float,
    scrubbing: Boolean,
    enabled: Boolean,
    onSeekKey: (Boolean, Boolean) -> Boolean,
    onScrubFraction: (Float) -> Unit,
    onCommitScrub: () -> Unit,
    onCancelScrub: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalNovaPalette.current
    var focused by remember { mutableStateOf(false) }
    val active = focused || scrubbing
    val playedSafe = played.coerceIn(0f, 1f)
    val bufferedSafe = buffered.coerceIn(0f, 1f)
    Box(
        modifier
            .fillMaxWidth()
            .height(28.dp)
            .onFocusChanged { focused = it.isFocused }
            .focusable(enabled)
            .onPreviewKeyEvent { ev ->
                if (!enabled) return@onPreviewKeyEvent false
                val code = ev.nativeKeyEvent.keyCode
                val down = ev.type == KeyEventType.KeyDown
                val up = ev.type == KeyEventType.KeyUp
                when (code) {
                    KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (down || up) onSeekKey(down, code == KeyEvent.KEYCODE_DPAD_RIGHT) else false
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                        if (up && scrubbing) {
                            onCommitScrub()
                            true
                        } else {
                            false
                        }
                    }
                    else -> false
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        onScrubFraction((offset.x / size.width.toFloat()).coerceIn(0f, 1f))
                    },
                    onHorizontalDrag = { change, _ ->
                        onScrubFraction((change.position.x / size.width.toFloat()).coerceIn(0f, 1f))
                    },
                    onDragEnd = { onCommitScrub() },
                    onDragCancel = { onCancelScrub() },
                )
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(if (active) 8.dp else 4.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color.White.copy(alpha = 0.2f)),
        ) {
            Box(Modifier.fillMaxWidth(bufferedSafe).fillMaxHeight().background(Color.White.copy(alpha = 0.38f)))
            Box(Modifier.fillMaxWidth(playedSafe).fillMaxHeight().background(colors.accent))
        }
        if (enabled && active) {
            Box(Modifier.fillMaxWidth(playedSafe), contentAlignment = Alignment.CenterEnd) {
                Box(
                    Modifier
                        .offset(x = 7.dp)
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(Color.White),
                )
            }
        }
    }
}

@Composable
internal fun PlayerControlIcon(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = false,
    seekHoldForward: Boolean? = null,
    onSeekHold: ((Boolean, Boolean) -> Boolean)? = null,
) {
    val colors = LocalNovaPalette.current
    var focused by remember { mutableStateOf(false) }
    val diameter = if (primary) 58.dp else 46.dp
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier
                .size(diameter)
                .onFocusChanged { focused = it.isFocused }
                .scaleOnFocus(if (primary) 1.08f else 1.12f)
                .clip(RoundedCornerShape(diameter / 2))
                .background(
                    when {
                        !enabled -> Color.White.copy(alpha = 0.05f)
                        focused -> colors.accent
                        primary -> Color.White.copy(alpha = 0.18f)
                        else -> Color.Black.copy(alpha = 0.28f)
                    },
                )
                .border(
                    1.dp,
                    if (focused) Color.White.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.16f),
                    RoundedCornerShape(diameter / 2),
                )
                .onPreviewKeyEvent { ev ->
                    val hold = seekHoldForward
                    val handler = onSeekHold
                    if (!enabled || hold == null || handler == null) return@onPreviewKeyEvent false
                    val code = ev.nativeKeyEvent.keyCode
                    val isOk = code == KeyEvent.KEYCODE_DPAD_CENTER ||
                        code == KeyEvent.KEYCODE_ENTER ||
                        code == KeyEvent.KEYCODE_NUMPAD_ENTER
                    if (!isOk) return@onPreviewKeyEvent false
                    val down = ev.type == KeyEventType.KeyDown
                    val up = ev.type == KeyEventType.KeyUp
                    if (!down && !up) return@onPreviewKeyEvent false
                    if (down && ev.nativeKeyEvent.repeatCount > 0) return@onPreviewKeyEvent true
                    handler(down, hold)
                }
                .dpadClickable(enabled = enabled) { if (enabled) onClick() },
            contentAlignment = Alignment.Center,
        ) {
            androidx.tv.material3.Icon(
                icon,
                contentDescription = label,
                tint = if (enabled) Color.White else Color.White.copy(alpha = 0.28f),
                modifier = Modifier.size(if (primary) 32.dp else 25.dp),
            )
        }
        Text(
            label,
            color = if (focused) Color.White else Color.White.copy(alpha = if (enabled) 0.68f else 0.3f),
            fontSize = 10.sp,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}
