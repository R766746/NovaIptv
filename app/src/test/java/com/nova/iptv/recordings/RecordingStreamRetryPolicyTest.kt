package com.nova.iptv.recordings

import com.nova.iptv.data.recordings.RecordingHttpException
import com.nova.iptv.data.recordings.RecordingOutputException
import com.nova.iptv.data.recordings.RecordingStateException
import com.nova.iptv.data.recordings.RecordingStorageFullException
import com.nova.iptv.data.recordings.RecordingStreamRetryPolicy
import java.io.IOException
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecordingStreamRetryPolicyTest {

    @Test
    fun transientFailuresUseBoundedExponentialBackoff() {
        val expected = listOf(1_000L, 2_000L, 4_000L, 8_000L, 15_000L, 30_000L)
        expected.forEachIndexed { index, delay ->
            assertEquals(
                delay,
                RecordingStreamRetryPolicy.delayBeforeRetry(
                    IOException("connection reset"),
                    consecutiveFailures = index + 1,
                    beforeDeadline = true,
                    stopRequested = false,
                ),
            )
        }
        assertNull(
            RecordingStreamRetryPolicy.delayBeforeRetry(
                IOException("connection reset"),
                consecutiveFailures = expected.size + 1,
                beforeDeadline = true,
                stopRequested = false,
            ),
        )
    }

    @Test
    fun retryableHttpStatusesIncludeTimeoutRateLimitAndServerErrors() {
        listOf(408, 425, 429, 500, 503).forEach { code ->
            assertEquals(
                1_000L,
                RecordingStreamRetryPolicy.delayBeforeRetry(
                    RecordingHttpException(code),
                    consecutiveFailures = 1,
                    beforeDeadline = true,
                    stopRequested = false,
                ),
            )
        }
        assertEquals(
            1_000L,
            RecordingStreamRetryPolicy.delayBeforeRetry(
                IllegalStateException("empty HLS progress window"),
                consecutiveFailures = 1,
                beforeDeadline = true,
                stopRequested = false,
            ),
        )
    }

    @Test
    fun permanentHttpStatusesDoNotRetry() {
        listOf(400, 401, 403, 404).forEach { code ->
            assertNull(
                RecordingStreamRetryPolicy.delayBeforeRetry(
                    RecordingHttpException(code),
                    consecutiveFailures = 1,
                    beforeDeadline = true,
                    stopRequested = false,
                ),
            )
        }
        assertEquals(
            1_000L,
            RecordingStreamRetryPolicy.delayBeforeRetry(
                RecordingHttpException(404),
                consecutiveFailures = 1,
                beforeDeadline = true,
                stopRequested = false,
                allowExpiredHlsSegment = true,
            ),
        )
    }

    @Test
    fun localOutputAndLifecycleFailuresNeverRetry() {
        listOf(
            RecordingOutputException(IOException("I/O error")),
            RecordingStorageFullException(),
            RecordingStateException(),
            CancellationException("cancelled"),
        ).forEach { error ->
            assertNull(
                RecordingStreamRetryPolicy.delayBeforeRetry(
                    error,
                    consecutiveFailures = 1,
                    beforeDeadline = true,
                    stopRequested = false,
                ),
            )
        }
    }

    @Test
    fun retryStopsAtDeadlineOrExplicitStop() {
        val error = IOException("connection reset")
        assertNull(RecordingStreamRetryPolicy.delayBeforeRetry(error, 1, beforeDeadline = false, stopRequested = false))
        assertNull(RecordingStreamRetryPolicy.delayBeforeRetry(error, 1, beforeDeadline = true, stopRequested = true))
    }
}
