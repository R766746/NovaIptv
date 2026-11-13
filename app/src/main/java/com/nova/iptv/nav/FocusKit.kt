package com.nova.iptv.nav

import android.os.SystemClock
import android.view.KeyEvent
import android.view.SoundEffectConstants
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalView
import com.nova.iptv.ui.theme.FocusAnimMs
import com.nova.iptv.ui.theme.FocusGlow
import com.nova.iptv.ui.theme.FocusRing
import com.nova.iptv.ui.theme.LocalAnimMs
import com.nova.iptv.ui.theme.LocalNovaPalette
import com.nova.iptv.ui.theme.NovaFocusEasing
import com.nova.iptv.ui.theme.NovaFocusScale
import com.nova.iptv.core.perf.LowRam
import kotlin.math.abs

/**
 * TV focus helpers. Official TvLazy* types from androidx.tv.foundation were
 * folded into Compose Foundation; we keep the names the product spec asked for.
 */
@Composable
fun rememberFocusRestorer(): FocusRequester = remember { FocusRequester() }

/**
 * Pure scroll math for TV rails — same formula as Android's TV list guide
 * (`parentFraction` / `childFraction` pivot), so focused items sit off the
 * trailing edge instead of Compose's default "minimum scroll to fully visible".
 *
 * Defaults: leading edge near 28% of the viewport. Pinned by [NovaTvScrollTest].
 */
object NovaTvScroll {
    const val DEFAULT_PARENT_FRACTION = 0.28f
    const val DEFAULT_CHILD_FRACTION = 0f

    /** @deprecated Use [DEFAULT_PARENT_FRACTION]. Kept so older notes still resolve. */
    const val DEFAULT_PIVOT_FRACTION = DEFAULT_PARENT_FRACTION

    fun pivotDistance(
        offset: Float,
        size: Float,
        containerSize: Float,
        parentFraction: Float = DEFAULT_PARENT_FRACTION,
        childFraction: Float = DEFAULT_CHILD_FRACTION,
    ): Float {
        if (containerSize <= 0f) return 0f
        val sizeOfItem = abs(size)
        val childSmallerThanParent = sizeOfItem <= containerSize
        val initialTargetForLeadingEdge =
            parentFraction * containerSize - childFraction * sizeOfItem
        val targetForLeadingEdge =
            if (childSmallerThanParent && containerSize - initialTargetForLeadingEdge < sizeOfItem) {
                // Near the end of the list: pack the trailing edge to the container edge.
                containerSize - sizeOfItem
            } else {
                initialTargetForLeadingEdge
            }
        return offset - targetForLeadingEdge
    }
}

/**
 * Smooth-snap [BringIntoViewSpec] for every [TvLazyRow]/[TvLazyColumn]/[TvLazyVerticalGrid].
 * Low-RAM / animations-off devices request a snap animation; foundation 1.8 may ignore the
 * animation spec, but the pivot distance still applies on every focus move.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun rememberNovaTvBringIntoViewSpec(
    parentFraction: Float = NovaTvScroll.DEFAULT_PARENT_FRACTION,
    childFraction: Float = NovaTvScroll.DEFAULT_CHILD_FRACTION,
): BringIntoViewSpec {
    val animate = !LowRam.isLowRam && LocalAnimMs.current > 0
    return remember(animate, parentFraction, childFraction) {
        object : BringIntoViewSpec {
            override val scrollAnimationSpec: AnimationSpec<Float> =
                if (animate) {
                    tween(durationMillis = FocusAnimMs, easing = NovaFocusEasing)
                } else {
                    snap()
                }

            override fun calculateScrollDistance(
                offset: Float,
                size: Float,
                containerSize: Float,
            ): Float = NovaTvScroll.pivotDistance(
                offset = offset,
                size = size,
                containerSize = containerSize,
                parentFraction = parentFraction,
                childFraction = childFraction,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProvideTvBringIntoView(content: @Composable () -> Unit) {
    val spec = rememberNovaTvBringIntoViewSpec()
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec, content = content)
}

fun Modifier.tvFocusable(
    requester: FocusRequester? = null,
): Modifier = composed {
    var m = this.focusable()
    if (requester != null) m = m.focusRequester(requester)
    m
}

fun Modifier.scaleOnFocus(
    focusedScale: Float = NovaFocusScale,
    extraY: Dp = 0.dp,
): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    val animate = !LowRam.isLowRam && LocalAnimMs.current > 0
    val fraction by animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = if (animate) tween(FocusAnimMs, easing = NovaFocusEasing) else snap(),
        label = "focusScale",
    )
    val lift = extraY.value
    onFocusChanged { focused = it.isFocused }
        .graphicsLayer {
            // Deferred read: the animation drives only the layout/draw phase.
            // Reading the animated value during composition would recompose
            // this scope on every frame of every focus change.
            val s = 1f + (focusedScale - 1f) * fraction
            scaleX = s
            scaleY = s
            if (lift != 0f) translationY = -lift * fraction * density
        }
}

/**
 * Canonical card focus: [NovaFocusScale] plus the accent glow border.
 * Prefer this over ad-hoc `.scaleOnFocus(1.0xf).glowBorderOnFocus(...)` chains
 * when the control is a standard tile/button. Dense grids and seek buttons
 * may still call [scaleOnFocus] with a bespoke factor.
 */
fun Modifier.cardFocus(
    radius: Dp = 0.dp,
    focusedScale: Float = NovaFocusScale,
): Modifier = scaleOnFocus(focusedScale).glowBorderOnFocus(radius = radius)

/**
 * Draws a round-rect stroke fully INSIDE this scope's bounds (inset by half the
 * stroke width). A centred stroke straddles the node edge, so any parent clip
 * (LazyColumn bounds, pane clips) cuts off the outer half of the focus glow.
 */
private fun DrawScope.drawInsetRoundRectStroke(
    color: Color,
    strokeWidth: Float,
    cornerRadius: CornerRadius,
) {
    val inset = strokeWidth / 2f
    drawRoundRect(
        color,
        topLeft = Offset(inset, inset),
        size = Size(size.width - 2 * inset, size.height - 2 * inset),
        cornerRadius = CornerRadius(maxOf(0f, cornerRadius.x - inset)),
        style = Stroke(strokeWidth),
    )
}

fun Modifier.glowBorderOnFocus(
    accent: Color? = null,
    radius: Dp = 0.dp,
    width: Dp = FocusRing,
    glow: Dp = FocusGlow,
): Modifier = composed {
    val palette = LocalNovaPalette.current
    val color = accent ?: palette.accent
    var focused by remember { mutableStateOf(false) }
    val animate = !LowRam.isLowRam && LocalAnimMs.current > 0
    val fraction by animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = if (animate) tween(FocusAnimMs, easing = NovaFocusEasing) else snap(),
        label = "focusBorder",
    )
    onFocusChanged { focused = it.isFocused }
        .drawWithContent {
            drawContent()
            if (fraction > 0.005f) {
                val corner = CornerRadius(radius.toPx(), radius.toPx())
                if (!LowRam.isLowRam && glow > 0.dp) {
                    drawInsetRoundRectStroke(color.copy(alpha = 0.22f * fraction), glow.toPx(), corner)
                }
                drawInsetRoundRectStroke(color.copy(alpha = fraction), width.toPx(), corner)
            }
        }
}

/**
 * Combined focus effect: scale + accent border + animated background tint in a
 * single modifier with a single animation. Replaces the
 * `.scaleOnFocus().glowBorderOnFocus().background(if (focused) …)` chains that
 * used three nodes, two animators, and an instant background "pop" next to a
 * slow scale. Everything here invalidates only the draw/layout phases.
 */
fun Modifier.focusHighlight(
    focusedScale: Float = 1.02f,
    cornerRadius: Dp = 0.dp,
    tint: Color? = null,
    unfocusedTint: Color = Color.Transparent,
    showBorder: Boolean = true,
): Modifier = composed {
    val palette = LocalNovaPalette.current
    var focused by remember { mutableStateOf(false) }
    val animate = !LowRam.isLowRam && LocalAnimMs.current > 0
    val fraction by animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = if (animate) tween(FocusAnimMs, easing = NovaFocusEasing) else snap(),
        label = "focusHighlight",
    )
    onFocusChanged { focused = it.isFocused }
        .graphicsLayer {
            val s = 1f + (focusedScale - 1f) * fraction
            scaleX = s
            scaleY = s
        }
        .drawWithContent {
            val corner = CornerRadius(cornerRadius.toPx(), cornerRadius.toPx())
            if (tint != null) {
                val c = lerp(unfocusedTint, tint, fraction)
                if (c.alpha > 0.01f) drawRoundRect(c, cornerRadius = corner)
            }
            drawContent()
            if (showBorder && fraction > 0.005f) {
                if (!LowRam.isLowRam) {
                    drawInsetRoundRectStroke(palette.accent.copy(alpha = 0.18f * fraction), 6.dp.toPx(), corner)
                }
                drawInsetRoundRectStroke(palette.accent.copy(alpha = fraction), FocusRing.toPx(), corner)
            }
        }
}

fun Modifier.drawFocusRing(
    radius: Dp = 8.dp,
): Modifier = composed {
    val palette = LocalNovaPalette.current
    var focused by remember { mutableStateOf(false) }
    onFocusChanged { focused = it.isFocused }
        .drawWithContent {
            drawContent()
            if (focused) {
                val corner = CornerRadius(radius.toPx(), radius.toPx())
                drawInsetRoundRectStroke(palette.accent.copy(alpha = 0.28f), FocusGlow.toPx(), corner)
                drawInsetRoundRectStroke(palette.accent, FocusRing.toPx(), corner)
            }
        }
}

/**
 * D-pad OK / center / enter click + optional long-press (MENU or long CENTER).
 * Never uses the mobile ripple indication.
 */
fun Modifier.dpadClickable(
    enabled: Boolean = true,
    longPressMs: Long = 450L,
    onLongPress: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val focusTarget = remember { FocusRequester() }
    val hostView = LocalView.current
    var downAt by remember { mutableLongStateOf(0L) }
    var longFired by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    fun clickWithSound() {
        if (hostView.isSoundEffectsEnabled) hostView.playSoundEffect(SoundEffectConstants.CLICK)
        onClick()
    }
    focusRequester(focusTarget)
        .onFocusChanged { state ->
            if (state.isFocused && !focused && hostView.isSoundEffectsEnabled) {
                hostView.playSoundEffect(SoundEffectConstants.NAVIGATION_DOWN)
            }
            if (!state.isFocused) {
                downAt = 0L
                longFired = false
            }
            focused = state.isFocused
        }
        .onPreviewKeyEvent { event ->
            if (!enabled) return@onPreviewKeyEvent false
            val code = event.nativeKeyEvent.keyCode
            val isOk = code == KeyEvent.KEYCODE_DPAD_CENTER ||
                code == KeyEvent.KEYCODE_ENTER ||
                code == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                code == KeyEvent.KEYCODE_BUTTON_A
            val isMenu = code == KeyEvent.KEYCODE_MENU || code == KeyEvent.KEYCODE_INFO
            when {
                isMenu && event.type == KeyEventType.KeyDown -> onLongPress != null
                isMenu && event.type == KeyEventType.KeyUp -> {
                    onLongPress?.invoke()
                    onLongPress != null
                }
                isOk && event.type == KeyEventType.KeyDown -> {
                    val now = event.nativeKeyEvent.eventTime.takeIf { it > 0L } ?: SystemClock.uptimeMillis()
                    if (downAt == 0L) {
                        downAt = now
                        longFired = false
                    } else if (onLongPress != null && !longFired &&
                        now - downAt >= longPressMs
                    ) {
                        longFired = true
                        onLongPress()
                    }
                    true
                }
                isOk && event.type == KeyEventType.KeyUp -> {
                    val receivedDown = downAt > 0L
                    val wasLong = longFired
                    val now = event.nativeKeyEvent.eventTime.takeIf { it > 0L } ?: SystemClock.uptimeMillis()
                    val held = if (receivedDown) now - downAt else 0L
                    downAt = 0L
                    longFired = false
                    if (receivedDown && !wasLong) {
                        if (onLongPress != null && held >= longPressMs) onLongPress()
                        else clickWithSound()
                    }
                    true
                }
                else -> false
            }
        }
        .combinedClickable(
            enabled = enabled,
            interactionSource = interaction,
            indication = null,
            onLongClick = onLongPress,
            onClick = {
                runCatching { focusTarget.requestFocus() }
                clickWithSound()
            },
        )
}

@Composable
fun TvLazyColumn(
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    dpadRepeatMs: Long = 48L,
    content: LazyListScope.() -> Unit,
) {
    var lastAcceptedRepeatAt by remember { mutableLongStateOf(0L) }
    ProvideTvBringIntoView {
        LazyColumn(
            modifier = modifier.limitDpadRepeatRate(
                lastAcceptedAt = { lastAcceptedRepeatAt },
                onAccepted = { lastAcceptedRepeatAt = it },
                minIntervalMs = dpadRepeatMs,
            ),
            state = state,
            contentPadding = contentPadding,
            verticalArrangement = verticalArrangement,
            horizontalAlignment = horizontalAlignment,
            content = content,
        )
    }
}

@Composable
fun TvLazyRow(
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    verticalAlignment: Alignment.Vertical = Alignment.CenterVertically,
    content: LazyListScope.() -> Unit,
) {
    var lastAcceptedRepeatAt by remember { mutableLongStateOf(0L) }
    ProvideTvBringIntoView {
        LazyRow(
            modifier = modifier.limitDpadRepeatRate(
                lastAcceptedAt = { lastAcceptedRepeatAt },
                onAccepted = { lastAcceptedRepeatAt = it },
            ),
            state = state,
            contentPadding = contentPadding,
            horizontalArrangement = horizontalArrangement,
            verticalAlignment = verticalAlignment,
            content = content,
        )
    }
}

@Composable
fun TvLazyVerticalGrid(
    columns: GridCells,
    modifier: Modifier = Modifier,
    state: LazyGridState = rememberLazyGridState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(12.dp),
    horizontalArrangement: Arrangement.Horizontal = Arrangement.spacedBy(12.dp),
    dpadRepeatMs: Long = 48L,
    content: LazyGridScope.() -> Unit,
) {
    var lastAcceptedRepeatAt by remember { mutableLongStateOf(0L) }
    ProvideTvBringIntoView {
        LazyVerticalGrid(
            columns = columns,
            modifier = modifier.limitDpadRepeatRate(
                lastAcceptedAt = { lastAcceptedRepeatAt },
                onAccepted = { lastAcceptedRepeatAt = it },
                minIntervalMs = dpadRepeatMs,
            ),
            state = state,
            contentPadding = contentPadding,
            verticalArrangement = verticalArrangement,
            horizontalArrangement = horizontalArrangement,
            content = content,
        )
    }
}

/** Keep held-key focus traversal below the layout rate of low-powered TV devices. */
private fun Modifier.limitDpadRepeatRate(
    lastAcceptedAt: () -> Long,
    onAccepted: (Long) -> Unit,
    minIntervalMs: Long = 48L,
): Modifier = onPreviewKeyEvent { event ->
    val native = event.nativeKeyEvent
    val isDirection = native.keyCode == KeyEvent.KEYCODE_DPAD_UP ||
        native.keyCode == KeyEvent.KEYCODE_DPAD_DOWN ||
        native.keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
        native.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
    // Fire TV (and some Bluetooth remotes) deliver a held D-pad as a stream of
    // KeyDown with repeatCount=0. Throttle those the same as platform repeats
    // or hold-Down outruns composition and ANRs.
    if (event.type != KeyEventType.KeyDown || !isDirection) {
        false
    } else {
        val eventTime = native.eventTime
        val last = lastAcceptedAt()
        if (last != 0L && eventTime - last < minIntervalMs) {
            true
        } else {
            onAccepted(eventTime)
            false
        }
    }
}

fun Modifier.leftTo(target: FocusRequester): Modifier =
    focusProperties { left = target }

fun Modifier.rightTo(target: FocusRequester): Modifier =
    focusProperties { right = target }

fun isDpadLeft(event: androidx.compose.ui.input.key.KeyEvent): Boolean =
    event.type == KeyEventType.KeyDown && event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_LEFT

fun isDpadRight(event: androidx.compose.ui.input.key.KeyEvent): Boolean =
    event.type == KeyEventType.KeyDown && event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT

fun isChannelUp(event: androidx.compose.ui.input.key.KeyEvent): Boolean =
    event.type == KeyEventType.KeyDown && event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_CHANNEL_UP

fun isChannelDown(event: androidx.compose.ui.input.key.KeyEvent): Boolean =
    event.type == KeyEventType.KeyDown && event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_CHANNEL_DOWN

fun digitFromKey(code: Int): Int? = when (code) {
    KeyEvent.KEYCODE_0, KeyEvent.KEYCODE_NUMPAD_0 -> 0
    KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_NUMPAD_1 -> 1
    KeyEvent.KEYCODE_2, KeyEvent.KEYCODE_NUMPAD_2 -> 2
    KeyEvent.KEYCODE_3, KeyEvent.KEYCODE_NUMPAD_3 -> 3
    KeyEvent.KEYCODE_4, KeyEvent.KEYCODE_NUMPAD_4 -> 4
    KeyEvent.KEYCODE_5, KeyEvent.KEYCODE_NUMPAD_5 -> 5
    KeyEvent.KEYCODE_6, KeyEvent.KEYCODE_NUMPAD_6 -> 6
    KeyEvent.KEYCODE_7, KeyEvent.KEYCODE_NUMPAD_7 -> 7
    KeyEvent.KEYCODE_8, KeyEvent.KEYCODE_NUMPAD_8 -> 8
    KeyEvent.KEYCODE_9, KeyEvent.KEYCODE_NUMPAD_9 -> 9
    else -> null
}
