package com.nova.iptv.data.cast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The teardown fix hangs on these rules: a load that never fetches anything is a failed handoff, and a
 * stream that goes quiet for long enough has stopped, whatever the Cast SDK claims. Getting either
 * wrong is either a ghost "Casting…" badge or a cast that dies while the TV is still happily playing.
 */
class CastLivenessPolicyTest {

    private val t0 = 1_000_000L

    @Test
    fun aFreshLoadIsAliveWhileTheReceiverBoots() {
        assertEquals(
            CastLivenessPolicy.Verdict.ALIVE,
            CastLivenessPolicy.verdict(t0, t0, confirmed = false, nowMs = t0 + 5_000L),
        )
        // Still inside the grace window: the receiver is allowed to take its time.
        assertEquals(
            CastLivenessPolicy.Verdict.ALIVE,
            CastLivenessPolicy.verdict(t0, t0, confirmed = false, nowMs = t0 + CastLivenessPolicy.START_GRACE_MS),
        )
    }

    @Test
    fun aLoadTheReceiverNeverFetchesIsAFailedHandoff() {
        assertEquals(
            CastLivenessPolicy.Verdict.NEVER_STARTED,
            CastLivenessPolicy.verdict(
                t0,
                t0,
                confirmed = false,
                nowMs = t0 + CastLivenessPolicy.START_GRACE_MS + 1L,
            ),
        )
    }

    @Test
    fun aConfirmedStreamMayGoQuietForAsLongAsTheIdleTimeout() {
        val started = t0
        val confirmed = true
        // The receiver fetched once, then paused (or the guide changed) — still inside the timeout.
        assertEquals(
            CastLivenessPolicy.Verdict.ALIVE,
            CastLivenessPolicy.verdict(started, t0 + 1_000L, confirmed, nowMs = t0 + 1_000L + CastLivenessPolicy.IDLE_TIMEOUT_MS),
        )
        assertEquals(
            CastLivenessPolicy.Verdict.WENT_SILENT,
            CastLivenessPolicy.verdict(
                started,
                t0 + 1_000L,
                confirmed,
                nowMs = t0 + 1_000L + CastLivenessPolicy.IDLE_TIMEOUT_MS + 1L,
            ),
        )
    }

    @Test
    fun activityKeepsASessionAliveIndefinitely() {
        // A playing stream keeps the relay busy without ever going quiet: segments for an HLS
        // receiver, an unbroken byte stream for a progressive one. The relay reports both as
        // activity, so silence never grows — tracking *requests* alone is what killed progressive
        // casts that were playing perfectly.
        var lastActivity = t0
        var now = t0
        repeat(30) {
            now += 6_000L
            lastActivity = now
            assertEquals(
                CastLivenessPolicy.Verdict.ALIVE,
                CastLivenessPolicy.verdict(t0, lastActivity, confirmed = true, nowMs = now),
            )
        }
    }

    @Test
    fun aNeverConfirmedSessionDiesFasterThanOneThatRanForHours() {
        // The failed-handoff path must not wait the full idle timeout, or the phone sits in "Casting…"
        // for two minutes after a load that never played.
        val neverStarted = CastLivenessPolicy.verdict(
            t0,
            t0,
            confirmed = false,
            nowMs = t0 + CastLivenessPolicy.START_GRACE_MS + 1L,
        )
        val ranThenStopped = CastLivenessPolicy.verdict(
            t0,
            t0 + 60_000L,
            confirmed = true,
            nowMs = t0 + 60_000L + CastLivenessPolicy.START_GRACE_MS + 1L,
        )
        assertEquals(CastLivenessPolicy.Verdict.NEVER_STARTED, neverStarted)
        assertEquals(CastLivenessPolicy.Verdict.ALIVE, ranThenStopped)
    }

    @Test
    fun aQuietSessionIsNotTrustedForANewLoad() {
        assertFalse(CastLivenessPolicy.sessionStale(0L))
        assertFalse(CastLivenessPolicy.sessionStale(CastLivenessPolicy.STALE_SESSION_MS))
        assertTrue(CastLivenessPolicy.sessionStale(CastLivenessPolicy.STALE_SESSION_MS + 1L))
        // Well past the threshold: this is the frozen-receiver case that produced ghost audio.
        assertTrue(CastLivenessPolicy.sessionStale(10 * 60_000L))
    }

    @Test
    fun leftoverProgressiveActivityDoesNotCountAsThisLoad() {
        // share() bumps serveGeneration after loadBaseline() is taken. Activity still tagged with
        // the previous generation is a draining progressive socket, not the new handoff.
        val baseline = CastLivenessPolicy.LoadBaseline(
            requestCount = 40L,
            lastActivityAtMs = t0 + 30_000L,
            serveGeneration = 3L,
        )
        assertFalse(CastLivenessPolicy.isFreshActivity(activityGeneration = 3L, baselineGeneration = baseline.serveGeneration))
        assertFalse(CastLivenessPolicy.isFreshActivity(activityGeneration = 0L, baselineGeneration = baseline.serveGeneration))
        assertTrue(CastLivenessPolicy.isFreshActivity(activityGeneration = 4L, baselineGeneration = baseline.serveGeneration))
    }

    @Test
    fun aNewLoadWithOnlyStaleActivityStillFailsTheHandoff() {
        // Watcher seeds lastActivityMs at load acceptance and never confirms on stale generation.
        // After START_GRACE the verdict must still be NEVER_STARTED — the bug that let a prior
        // progressive stamp silence this path.
        val started = t0
        val lastActivity = started // seeded from the load clock, not the leftover stamp
        assertEquals(
            CastLivenessPolicy.Verdict.NEVER_STARTED,
            CastLivenessPolicy.verdict(
                started,
                lastActivity,
                confirmed = false,
                nowMs = started + CastLivenessPolicy.START_GRACE_MS + 1L,
            ),
        )
    }
}
