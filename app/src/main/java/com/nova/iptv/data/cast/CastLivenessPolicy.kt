package com.nova.iptv.data.cast

/**
 * Whether the TV is still actually playing, judged from the one signal the phone owns: everything the
 * receiver plays comes through [CastStreamGateway], so *activity stopping* means playback stopped.
 * Activity is deliberately both signals the relay sees: a request arriving (an HLS receiver asks for
 * every segment by name) and bytes it accepts (a progressive stream is a single request that then runs
 * for hours — counting requests alone declared those healthy casts dead after the grace window).
 *
 * This exists because the Cast SDK cannot answer the question on a Google TV. When the receiver is
 * backgrounded, the TV freezes it without sending `PLAYER_STATE_IDLE` and without severing the socket,
 * and the SDK hides its own status-ping timeouts from the app. Segment requests, by contrast, are local
 * ground truth: if nothing is being fetched, nothing is being played.
 *
 * The two verdicts are deliberately different. A session that never pulled anything is a failed
 * handoff (the "load accepted, nothing happens" case, and the one that used to send a few seconds of
 * audio to a backgrounded TV). A session that pulled and then went quiet is a receiver that stopped —
 * cancelled, backgrounded, or paused.
 *
 * Pure on purpose: the timing rules are the fiddliest part of the teardown fix and are pinned by tests.
 */
internal object CastLivenessPolicy {

    /** How long the receiver has to start fetching after a load is accepted. */
    const val START_GRACE_MS = 20_000L

    /**
     * How long a *confirmed* stream may go without a single request before it is treated as stopped.
     * Generous because a paused receiver stops fetching too, and pausing is a legitimate action.
     */
    const val IDLE_TIMEOUT_MS = 120_000L

    /** A session this quiet is already dead; loading into it is what produced ghost-TV audio. */
    const val STALE_SESSION_MS = 45_000L

    enum class Verdict { ALIVE, NEVER_STARTED, WENT_SILENT }

    /**
     * @param startedMs when the load was accepted
     * @param lastActivityMs last time the receiver fetched anything (>= [startedMs])
     * @param confirmed true once at least one request arrived for this load
     */
    fun verdict(startedMs: Long, lastActivityMs: Long, confirmed: Boolean, nowMs: Long): Verdict {
        val silenceMs = nowMs - lastActivityMs
        val limit = if (confirmed) IDLE_TIMEOUT_MS else START_GRACE_MS
        if (silenceMs <= limit) return Verdict.ALIVE
        return if (confirmed) Verdict.WENT_SILENT else Verdict.NEVER_STARTED
    }

    /** True when the existing session has been quiet long enough that a new load must not trust it. */
    fun sessionStale(idleMs: Long): Boolean = idleMs > STALE_SESSION_MS

    /**
     * Snapshot of the relay taken **before** a load is sent. [serveGeneration] is the value
     * *before* [CastStreamGateway.share] bumps it — any activity stamped with a higher generation
     * belongs to this load. A progressive cast leaves [CastStreamGateway.lastActivityAtMs] set for
     * hours and can keep writing on a draining socket after the next share; the generation is what
     * keeps that leftover from looking like a confirmed handoff (which would silence NEVER_STARTED).
     */
    data class LoadBaseline(
        val requestCount: Long,
        val lastActivityAtMs: Long,
        val serveGeneration: Long,
    )

    /**
     * True when the relay has observed work for a serve generation newer than the pre-load floor.
     * Prefer this over comparing timestamps alone: a draining progressive stream can still advance
     * [lastActivityAtMs] after the next [share] without belonging to it.
     */
    fun isFreshActivity(activityGeneration: Long, baselineGeneration: Long): Boolean =
        activityGeneration > baselineGeneration
}
