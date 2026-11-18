package com.nova.iptv.data.remote

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Regression tests for BUG-08: Unified synchronization and memory-barrier safety
 * across concurrent threads calling [ArtworkRateLimiter.refused], [ArtworkRateLimiter.isBlocked],
 * and [ArtworkRateLimiter.call].
 */
class ArtworkRateLimiterTest {

    @Test
    fun concurrentThreadsObserveRefusedAndBlockedStateImmediately() {
        val threadCount = 4
        val executor = Executors.newFixedThreadPool(threadCount)
        val readyLatch = CountDownLatch(threadCount)
        val startLatch = CountDownLatch(1)
        val blockedCalls = AtomicInteger(0)
        val allowedCalls = AtomicInteger(0)

        val clock = AtomicLong(100_000L)
        val limiter = ArtworkRateLimiter(
            now = { clock.get() },
            sleep = { ms -> clock.addAndGet(ms) },
        )

        try {
            val futures = (0 until threadCount).map { threadIdx ->
                executor.submit {
                    readyLatch.countDown()
                    startLatch.await()
                    for (i in 0 until 100) {
                        if (threadIdx == 0 && i % 10 == 0) {
                            limiter.refused(ArtworkSource.TMDB, retryAfterMs = 5_000L)
                            assertTrue(limiter.isBlocked(ArtworkSource.TMDB))
                        } else if (threadIdx == 0 && i % 10 == 5) {
                            clock.addAndGet(6_000L)
                        }

                        runBlocking {
                            val res = limiter.call(ArtworkSource.TMDB) {
                                assertFalse(
                                    "block() must never execute when limiter is blocked",
                                    limiter.isBlocked(ArtworkSource.TMDB),
                                )
                                "ok"
                            }
                            if (res == "ok") {
                                allowedCalls.incrementAndGet()
                            } else {
                                blockedCalls.incrementAndGet()
                            }
                        }
                    }
                }
            }

            assertTrue(readyLatch.await(5, TimeUnit.SECONDS))
            startLatch.countDown()
            futures.forEach { it.get(10, TimeUnit.SECONDS) }

            assertTrue("Expected some blocked calls observed by threads", blockedCalls.get() > 0)
            assertTrue("Expected some allowed calls observed by threads", allowedCalls.get() > 0)
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun isBlockedAndCallImmediatelyReflectRefusedWithoutLocks() = runBlocking {
        var clock = 50_000L
        val limiter = ArtworkRateLimiter(
            now = { clock },
            sleep = { clock += it },
        )

        assertFalse(limiter.isBlocked(ArtworkSource.WIKIPEDIA))
        limiter.refused(ArtworkSource.WIKIPEDIA, retryAfterMs = 10_000L)

        // Memory barrier must guarantee isBlocked is true
        assertTrue(limiter.isBlocked(ArtworkSource.WIKIPEDIA))

        // call() must return null and not invoke block
        val called = AtomicBoolean(false)
        val result = limiter.call(ArtworkSource.WIKIPEDIA) {
            called.set(true)
            "value"
        }
        assertNull(result)
        assertFalse("Block must not execute when blockedUntil is active", called.get())

        // Advancing clock past retryAfter unblocks immediately
        clock += 10_001L
        assertFalse(limiter.isBlocked(ArtworkSource.WIKIPEDIA))
        val unblockedResult = limiter.call(ArtworkSource.WIKIPEDIA) { "recovered" }
        assertEquals("recovered", unblockedResult)
    }
}
