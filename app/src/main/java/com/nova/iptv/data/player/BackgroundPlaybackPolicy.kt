package com.nova.iptv.data.player

/**
 * Pure, unit-testable policy governing playback lifecycle transitions across Android Activity
 * lifecycle events (backgrounding, foregrounding, configuration changes, PiP, and Chromecast casting).
 *
 * Enforces that playback only automatically resumes upon foregrounding if it was actively playing
 * when backgrounded (i.e. not explicitly paused by the user, not in PiP, and not casting).
 */
class BackgroundPlaybackPolicy(
    initialPausedByBackground: Boolean = false,
) {
    /** True if playback was automatically paused due to the Activity moving to background. */
    var pausedByBackground: Boolean = initialPausedByBackground
        internal set

    /**
     * Resets the background-pause state to false.
     * Must be called on new playback, stopMain, releaseMain, demoteToPreview, or explicit user pause/play.
     */
    fun reset() {
        pausedByBackground = false
    }

    data class StopDecision(
        val shouldPause: Boolean,
        val pausedByBackground: Boolean,
    )

    /**
     * Evaluates actions on Activity stop.
     *
     * @param keepPlaying True if entering PiP or changing configurations (e.g. rotation).
     * @param playWhenReady Whether the main player was actively playing or intending to play.
     * @param isCasting Whether playback is currently handed off to a Cast receiver.
     */
    fun onActivityStop(
        keepPlaying: Boolean,
        playWhenReady: Boolean,
        isCasting: Boolean = false,
    ): StopDecision {
        if (keepPlaying) {
            return StopDecision(shouldPause = false, pausedByBackground = pausedByBackground)
        }
        val wasActivelyPlaying = playWhenReady && !isCasting
        pausedByBackground = wasActivelyPlaying
        return StopDecision(shouldPause = true, pausedByBackground = wasActivelyPlaying)
    }

    data class StartDecision(
        val shouldResume: Boolean,
    )

    /**
     * Evaluates actions on Activity start/resume.
     *
     * @param hasPlayer Whether the main player instance currently exists.
     * @param inPip Whether the Activity is in Picture-in-Picture mode.
     * @param isCasting Whether playback is currently handed off to a Cast receiver.
     */
    fun onActivityStart(
        hasPlayer: Boolean,
        inPip: Boolean = false,
        isCasting: Boolean = false,
    ): StartDecision {
        if (pausedByBackground && hasPlayer && !inPip && !isCasting) {
            pausedByBackground = false
            return StartDecision(shouldResume = true)
        }
        return StartDecision(shouldResume = false)
    }
}
