package com.nova.iptv.recordings

import com.nova.iptv.data.recordings.RecordingRetentionPolicy
import com.nova.iptv.domain.model.Recording
import com.nova.iptv.domain.model.RecordingFailureReason
import com.nova.iptv.domain.model.RecordingStatus
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingRetentionPolicyTest {

    @Test
    fun completedOutputDeletesOnlyWhenUserEnabledTheRule() {
        val completed = recording(RecordingStatus.COMPLETED)

        assertFalse(RecordingRetentionPolicy.shouldDeleteAfterPlayback(completed, enabled = false))
        assertTrue(RecordingRetentionPolicy.shouldDeleteAfterPlayback(completed, enabled = true))
    }

    @Test
    fun partialFailedOutputIsNeverAutomaticallyDeleted() {
        val partial = recording(
            status = RecordingStatus.FAILED,
            failureReason = RecordingFailureReason.STORAGE_FULL,
        )

        assertFalse(RecordingRetentionPolicy.shouldDeleteAfterPlayback(partial, enabled = true))
    }

    @Test
    fun failedMissingAndActiveRowsAreNeverAutomaticallyDeleted() {
        assertFalse(
            RecordingRetentionPolicy.shouldDeleteAfterPlayback(
                recording(
                    status = RecordingStatus.FAILED,
                    fileUri = "content://recordings/missing",
                    bytes = 10_000L,
                    failureReason = RecordingFailureReason.OUTPUT_MISSING,
                ),
                enabled = true,
            ),
        )
        assertFalse(RecordingRetentionPolicy.shouldDeleteAfterPlayback(recording(RecordingStatus.RECORDING), true))
        assertFalse(RecordingRetentionPolicy.shouldDeleteAfterPlayback(recording(RecordingStatus.SCHEDULED), true))
        assertFalse(RecordingRetentionPolicy.shouldDeleteAfterPlayback(null, true))
    }

    @Test
    fun incompleteCompletedMetadataIsProtected() {
        assertFalse(
            RecordingRetentionPolicy.shouldDeleteAfterPlayback(
                recording(RecordingStatus.COMPLETED, fileUri = "", bytes = 10_000L),
                enabled = true,
            ),
        )
        assertFalse(
            RecordingRetentionPolicy.shouldDeleteAfterPlayback(
                recording(RecordingStatus.COMPLETED, bytes = 0L),
                enabled = true,
            ),
        )
    }

    private fun recording(
        status: RecordingStatus,
        fileUri: String = "content://recordings/news.ts",
        bytes: Long = 10_000L,
        failureReason: RecordingFailureReason = RecordingFailureReason.NONE,
    ) = Recording(
        id = "recording-1",
        title = "News",
        channelId = "channel-1",
        programId = "program-1",
        startMs = 1_000L,
        endMs = 2_000L,
        status = status,
        fileUri = fileUri,
        bytes = bytes,
        failureReason = failureReason,
    )
}
