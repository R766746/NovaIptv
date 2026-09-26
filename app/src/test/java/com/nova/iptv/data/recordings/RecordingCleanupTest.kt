package com.nova.iptv.data.recordings

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The scenario: the recording coroutine is cancelled (service onDestroy) while another coroutine
 * holds the provider coordinator's mutex, so release() has to wait.
 */
class RecordingCleanupTest {
    @Test
    fun withoutTheHelperACancelledFinallySkipsCleanup() = runBlocking {
        // Documents the original bug: this is the shape record() used to have.
        val mutex = Mutex()
        mutex.lock()
        var cleaned = false
        val started = CompletableDeferred<Unit>()
        val job = launch {
            try {
                started.complete(Unit)
                awaitCancellation()
            } finally {
                mutex.withLock { }
                cleaned = true
            }
        }
        started.await()
        job.cancelAndJoin()
        mutex.unlock()

        assertFalse("old pattern: cancellation skipped every line after release()", cleaned)
    }

    @Test
    fun leaseIsReleasedAndCleanupRunsWhenCancelledWhileMutexIsContended() = runBlocking {
        val mutex = Mutex()
        mutex.lock()
        var released = false
        var cleaned = false
        val started = CompletableDeferred<Unit>()
        val job = launch {
            try {
                started.complete(Unit)
                awaitCancellation()
            } finally {
                releaseThenCleanup(
                    release = { mutex.withLock { released = true } },
                    onReleaseFailure = { throw AssertionError("release must not fail", it) },
                ) { cleaned = true }
            }
        }
        started.await()
        job.cancel()
        delay(50) // the finally is now waiting for the mutex instead of aborting
        assertFalse(released)
        assertFalse(cleaned)

        mutex.unlock()
        job.join()

        assertTrue(released)
        assertTrue(cleaned)
    }

    @Test
    fun cleanupRunsAndFailureIsReportedWhenReleaseThrows() = runBlocking {
        val failures = mutableListOf<Throwable>()
        var cleaned = false

        releaseThenCleanup(
            release = { error("coordinator broke") },
            onReleaseFailure = { failures += it },
        ) { cleaned = true }

        assertTrue(cleaned)
        assertEquals(listOf("coordinator broke"), failures.map { it.message })
    }

    @Test
    fun nothingToReleaseStillCleansUp() = runBlocking {
        var cleaned = false
        releaseThenCleanup(release = { }, onReleaseFailure = { throw AssertionError(it) }) { cleaned = true }
        assertTrue(cleaned)
    }
}
