package com.nova.iptv.recordings

import com.nova.iptv.data.recordings.RecordingFailureClassifier
import com.nova.iptv.data.recordings.RecordingHttpException
import com.nova.iptv.data.recordings.RecordingOutputException
import com.nova.iptv.data.recordings.RecordingRetryPolicy
import com.nova.iptv.data.recordings.RecordingStorageFullException
import com.nova.iptv.domain.model.Recording
import com.nova.iptv.domain.model.RecordingFailureReason
import com.nova.iptv.domain.model.RecordingStatus
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecordingFailureRecoveryTest {

    @Test
    fun failedRecordingCanRetryWhileWindowIsOpen() {
        assertNull(RecordingRetryPolicy.validationError(recording(), nowMs = 2_000L))
    }

    @Test
    fun retryRejectsExpiredAndNonFailedRecordings() {
        assertEquals("expired", RecordingRetryPolicy.validationError(recording(endMs = 2_000L), 2_000L))
        assertEquals(
            "not_failed",
            RecordingRetryPolicy.validationError(recording(status = RecordingStatus.COMPLETED), 2_000L),
        )
    }

    @Test
    fun retryRejectsEncryptedStreams() {
        assertEquals(
            "unsupported",
            RecordingRetryPolicy.validationError(
                recording(failureReason = RecordingFailureReason.ENCRYPTED_STREAM),
                2_000L,
            ),
        )
    }

    @Test
    fun retryRejectsCompletedOutputThatWentMissing() {
        assertEquals(
            "output_missing",
            RecordingRetryPolicy.validationError(
                recording(failureReason = RecordingFailureReason.OUTPUT_MISSING),
                2_000L,
            ),
        )
    }

    @Test
    fun classifierProducesOnlyStableSafeCodes() {
        assertEquals(
            RecordingFailureReason.ENCRYPTED_STREAM,
            RecordingFailureClassifier.classify(IllegalStateException("encrypted")),
        )
        assertEquals(
            RecordingFailureReason.OUTPUT_UNAVAILABLE,
            RecordingFailureClassifier.classify(IllegalStateException("cannot open recording output")),
        )
        assertEquals(
            RecordingFailureReason.STREAM_HTTP,
            RecordingFailureClassifier.classify(IllegalStateException("stream HTTP 503")),
        )
        assertEquals(
            RecordingFailureReason.STREAM_EMPTY,
            RecordingFailureClassifier.classify(IllegalStateException("empty HLS playlist")),
        )
        assertEquals(
            RecordingFailureReason.STREAM_INTERRUPTED,
            RecordingFailureClassifier.classify(IOException("https://user:secret@example.invalid/live")),
        )
    }

    @Test
    fun classifierSeparatesStorageCapacityAndPermissionFailures() {
        assertEquals(
            RecordingFailureReason.STORAGE_FULL,
            RecordingFailureClassifier.classify(RecordingStorageFullException()),
        )
        assertEquals(
            RecordingFailureReason.STORAGE_FULL,
            RecordingFailureClassifier.classify(IOException("ENOSPC: no space left on device")),
        )
        assertEquals(
            RecordingFailureReason.STORAGE_PERMISSION,
            RecordingFailureClassifier.classify(SecurityException("permission denied")),
        )
        assertEquals(
            RecordingFailureReason.STORAGE_PERMISSION,
            RecordingFailureClassifier.classify(IOException("read-only file system")),
        )
        assertEquals(
            RecordingFailureReason.STORAGE_FULL,
            RecordingFailureClassifier.classify(IllegalStateException("write failed", IOException("ENOSPC"))),
        )
        assertEquals(
            RecordingFailureReason.STREAM_HTTP,
            RecordingFailureClassifier.classify(RecordingHttpException(503)),
        )
        assertEquals(
            RecordingFailureReason.OUTPUT_UNAVAILABLE,
            RecordingFailureClassifier.classify(RecordingOutputException(IOException("I/O error"))),
        )
    }

    private fun recording(
        status: RecordingStatus = RecordingStatus.FAILED,
        endMs: Long = 10_000L,
        failureReason: RecordingFailureReason = RecordingFailureReason.STREAM_INTERRUPTED,
    ) = Recording(
        id = "recording-1",
        title = "News",
        channelId = "channel-1",
        programId = "program-1",
        startMs = 1_000L,
        endMs = endMs,
        status = status,
        failureReason = failureReason,
    )
}
