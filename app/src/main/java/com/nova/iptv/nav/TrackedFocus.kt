package com.nova.iptv.nav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo

/**
 * A [FocusRequester] that knows whether its element is composed right now.
 *
 * A `focusProperties { down = target }` destination that is not composed (a card in a lazy row
 * scrolled away, the Ask Vesper bar after Home scrolled down, a side-menu item off screen) makes
 * Compose throw "FocusRequester is not initialized" on the D-pad press, which closed the app.
 * Use [orDefault] in `focusProperties` instead: while the target is not composed the move falls
 * back to the normal nearest-item search.
 */
@Stable
class TrackedFocus {
    val requester = FocusRequester()

    /** Number of composed elements carrying [trackedFocusRequester] for this target. */
    internal var attachedCount = 0
        private set

    val isAttached: Boolean get() = attachedCount > 0

    /** The target while it is composed, otherwise [FocusRequester.Default] (normal focus search). */
    val orDefault: FocusRequester get() = if (isAttached) requester else FocusRequester.Default

    /** Requests focus only when the target is composed; never throws. */
    fun requestFocus(): Boolean = isAttached && runCatching { requester.requestFocus() }.isSuccess

    internal fun onAttach() { attachedCount++ }

    internal fun onDetach() { if (attachedCount > 0) attachedCount-- }
}

@Composable
fun rememberTrackedFocus(): TrackedFocus = remember { TrackedFocus() }

/** [focusRequester] for a [TrackedFocus], recording when the element is composed. */
fun Modifier.trackedFocusRequester(target: TrackedFocus): Modifier =
    this.focusRequester(target.requester).then(TrackedFocusElement(target))

private class TrackedFocusElement(private val target: TrackedFocus) : ModifierNodeElement<TrackedFocusNode>() {
    override fun create() = TrackedFocusNode(target)

    override fun update(node: TrackedFocusNode) {
        if (node.target === target) return
        if (node.isAttached) {
            node.target.onDetach()
            target.onAttach()
        }
        node.target = target
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "trackedFocusRequester"
    }

    override fun equals(other: Any?) = other is TrackedFocusElement && other.target === target

    override fun hashCode() = System.identityHashCode(target)
}

private class TrackedFocusNode(var target: TrackedFocus) : Modifier.Node() {
    override fun onAttach() = target.onAttach()

    override fun onDetach() = target.onDetach()
}
