package com.nova.iptv.player

import com.nova.iptv.data.player.BackgroundPlaybackPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests for BUG-22: Background / Foreground playback lifecycle transitions.
 *
 * Verifies that active playback pauses and auto-resumes when entering/leaving background,
 * while user-paused, PiP, config-change, casting, and reset states (stopMain/releaseMain/play)
 * do not spuriously auto-resume playback.
 */
class BackgroundPlaybackPolicyTest {

    @Test
    fun activePlaybackPausesOnBackgroundAndResumesOnForeground() {
        val policy = BackgroundPlaybackPolicy()

        // 1. Moving to background during active playback
        val stopDecision = policy.onActivityStop(
            keepPlaying = false,
            playWhenReady = true,
            isCasting = false,
        )
        assertTrue("Must signal pause on background", stopDecision.shouldPause)
        assertTrue("Must mark paused-by-background", stopDecision.pausedByBackground)
        assertTrue("Policy state must reflect paused-by-background", policy.pausedByBackground)

        // 2. Returning to foreground
        val startDecision = policy.onActivityStart(
            hasPlayer = true,
            inPip = false,
            isCasting = false,
        )
        assertTrue("Must resume active playback on foreground", startDecision.shouldResume)
        assertFalse("Flag must be cleared after resuming", policy.pausedByBackground)
    }

    @Test
    fun userPausedPlaybackRemainsPausedAcrossBackgroundForeground() {
        val policy = BackgroundPlaybackPolicy()

        // 1. Moving to background when user has explicitly paused (playWhenReady == false)
        val stopDecision = policy.onActivityStop(
            keepPlaying = false,
            playWhenReady = false,
            isCasting = false,
        )
        assertTrue("Must pause / cancel retry on background", stopDecision.shouldPause)
        assertFalse("Must not mark background-paused for user-paused playback", stopDecision.pausedByBackground)
        assertFalse("Policy state must not be paused-by-background", policy.pausedByBackground)

        // 2. Returning to foreground
        val startDecision = policy.onActivityStart(
            hasPlayer = true,
            inPip = false,
            isCasting = false,
        )
        assertFalse("Must remain paused on foreground", startDecision.shouldResume)
        assertFalse("Policy state must remain false", policy.pausedByBackground)
    }

    @Test
    fun pipOrConfigChangeDoesNotPauseAndDoesNotSetBackgroundFlag() {
        val policy = BackgroundPlaybackPolicy()

        // 1. Activity stop due to PiP entry or config change (keepPlaying == true)
        val stopDecision = policy.onActivityStop(
            keepPlaying = true,
            playWhenReady = true,
            isCasting = false,
        )
        assertFalse("Must not pause when keepPlaying is true", stopDecision.shouldPause)
        assertFalse("Must not set paused-by-background flag", stopDecision.pausedByBackground)
        assertFalse("Policy state must remain false", policy.pausedByBackground)

        // 2. Activity start while in PiP
        val startDecision = policy.onActivityStart(
            hasPlayer = true,
            inPip = true,
            isCasting = false,
        )
        assertFalse("Should not trigger resume while in PiP", startDecision.shouldResume)
    }

    @Test
    fun castingActiveWhenStoppedDoesNotMarkBackgroundPaused() {
        val policy = BackgroundPlaybackPolicy()

        // 1. Activity stop when casting is active
        val stopDecision = policy.onActivityStop(
            keepPlaying = false,
            playWhenReady = true,
            isCasting = true,
        )
        assertTrue("Must pause local playback on stop", stopDecision.shouldPause)
        assertFalse("Must not mark background-paused when casting", stopDecision.pausedByBackground)
        assertFalse("Policy state must remain false", policy.pausedByBackground)

        // 2. Foregrounding does not auto-resume local player
        val startDecision = policy.onActivityStart(
            hasPlayer = true,
            inPip = false,
            isCasting = false,
        )
        assertFalse("Must not auto-resume local playback", startDecision.shouldResume)
    }

    @Test
    fun castingActiveWhenStartingPreventsAutoResume() {
        val policy = BackgroundPlaybackPolicy()

        // 1. Backgrounded during normal playback
        policy.onActivityStop(keepPlaying = false, playWhenReady = true, isCasting = false)
        assertTrue(policy.pausedByBackground)

        // 2. Foregrounding while casting is active prevents local resume
        val startDecision = policy.onActivityStart(
            hasPlayer = true,
            inPip = false,
            isCasting = true,
        )
        assertFalse("Casting prevents local resume", startDecision.shouldResume)
    }

    @Test
    fun resetClearsFlagAndPreventsAutoResume() {
        val policy = BackgroundPlaybackPolicy()

        // 1. Backgrounded during normal playback
        policy.onActivityStop(keepPlaying = false, playWhenReady = true, isCasting = false)
        assertTrue(policy.pausedByBackground)

        // 2. State reset triggered by stopMain(), releaseMain(), returnLiveToPreview(), or user pause
        policy.reset()
        assertFalse("Flag must be cleared on reset", policy.pausedByBackground)

        // 3. Foregrounding does not resume
        val startDecision = policy.onActivityStart(
            hasPlayer = true,
            inPip = false,
            isCasting = false,
        )
        assertFalse("Must not auto-resume after state reset", startDecision.shouldResume)
    }

    @Test
    fun missingPlayerInstancePreventsAutoResume() {
        val policy = BackgroundPlaybackPolicy()

        // 1. Backgrounded during normal playback
        policy.onActivityStop(keepPlaying = false, playWhenReady = true, isCasting = false)
        assertTrue(policy.pausedByBackground)

        // 2. Foregrounding when main player was released (hasPlayer == false)
        val startDecision = policy.onActivityStart(
            hasPlayer = false,
            inPip = false,
            isCasting = false,
        )
        assertFalse("Cannot resume when player is null", startDecision.shouldResume)
    }
}
