package com.nova.iptv.nav

import androidx.compose.ui.focus.FocusRequester
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackedFocusTest {
    @Test
    fun notComposedFallsBackToNormalFocusSearch() {
        val target = TrackedFocus()
        assertFalse(target.isAttached)
        assertSame(FocusRequester.Default, target.orDefault)
        assertFalse(target.requestFocus())
    }

    @Test
    fun composedTargetIsUsedUntilEveryCopyLeaves() {
        val target = TrackedFocus()
        target.onAttach()
        target.onAttach()
        assertSame(target.requester, target.orDefault)
        target.onDetach()
        assertTrue(target.isAttached)
        target.onDetach()
        assertSame(FocusRequester.Default, target.orDefault)
        target.onDetach()
        assertFalse(target.isAttached)
    }
}
