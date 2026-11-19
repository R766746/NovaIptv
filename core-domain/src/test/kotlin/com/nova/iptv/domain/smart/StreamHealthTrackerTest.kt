package com.nova.iptv.domain.smart

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamHealthTrackerTest {

    private var now = 1_000_000_000L
    private val tracker = StreamHealthTracker(clock = { now })

    @Test
    fun unknownStreamsAreNeutral() {
        assertEquals(StreamHealth.UNKNOWN, tracker.health("ch-1"))
    }

    @Test
    fun successAndFailureMoveTheScore() {
        tracker.recordSuccess("good")
        tracker.recordFailure("bad")
        assertTrue(tracker.health("good").score > 0)
        assertTrue(tracker.health("bad").score < 0)
        assertTrue(tracker.health("bad").recentlyFailing)
        assertFalse(tracker.health("good").recentlyFailing)
    }

    @Test
    fun aRecoveryClearsTheFailingFlagAndOldFailuresFade() {
        tracker.recordFailure("ch")
        now += 60_000
        tracker.recordSuccess("ch")
        assertFalse(tracker.health("ch").recentlyFailing)

        tracker.recordFailure("old")
        now += tracker.failingWindowMs + 1
        assertFalse("failing flag expires", tracker.health("old").recentlyFailing)
        val faded = tracker.health("old").score
        now += 4 * 60 * 60_000L
        assertTrue("score fades towards 0", tracker.health("old").score > faded)
    }

    @Test
    fun boundedAndBlankIdsIgnored() {
        val small = StreamHealthTracker(clock = { now }, maxStreams = 3)
        listOf("a", "b", "c", "d").forEach(small::recordFailure)
        assertEquals("oldest dropped", StreamHealth.UNKNOWN, small.health("a"))
        assertTrue(small.health("d").recentlyFailing)
        small.recordFailure("")
        assertEquals(StreamHealth.UNKNOWN, small.health(""))
    }

    @Test
    fun rankingPrefersHealthyBackupsOverRecentlyFailingOnes() {
        // rank: lower is better (e.g. 0 = other provider + guide id, 2 = same provider).
        data class C(val id: String, val rank: Int)
        val bestRankButBroken = C("other-provider", 0)
        val healthy = C("same-provider-healthy", 2)
        val unknown = C("same-provider-unknown", 2)
        tracker.recordFailure(bestRankButBroken.id)
        tracker.recordSuccess(healthy.id)

        val ordered = HealthAwareRanking.order(
            listOf(bestRankButBroken, unknown, healthy),
            rank = C::rank,
            health = { tracker.health(it.id) },
        )
        assertEquals(listOf(healthy, unknown, bestRankButBroken), ordered)
    }

    @Test
    fun withoutHealthDataTheCallersRankIsKept() {
        val ordered = HealthAwareRanking.order(listOf("c" to 3, "a" to 0, "b" to 1), rank = { it.second }, health = { StreamHealth.UNKNOWN })
        assertEquals(listOf("a", "b", "c"), ordered.map { it.first })
    }
}
