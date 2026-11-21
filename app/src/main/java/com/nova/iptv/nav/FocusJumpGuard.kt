package com.nova.iptv.nav

/**
 * Recognises Compose's "FocusRequester is not initialized" failure: a D-pad move or focus
 * request pointed at a [androidx.compose.ui.focus.FocusRequester] whose element is not composed
 * right now (a lazy item scrolled away, a pane still loading). The key press is dropped instead
 * of closing the app.
 */
object FocusJumpGuard {
    fun isMissingFocusTarget(error: Throwable): Boolean =
        error is IllegalStateException &&
            error.message?.contains("FocusRequester is not initialized") == true
}
