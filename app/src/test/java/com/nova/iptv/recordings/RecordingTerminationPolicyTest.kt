package com.nova.iptv.recordings

import com.nova.iptv.data.recordings.RecordingEndAction
import com.nova.iptv.data.recordings.RecordingEndRequest
import com.nova.iptv.data.recordings.RecordingTerminationPolicy
import org.junit.Assert.assertEquals
import org.junit.Test

class RecordingTerminationPolicyTest {
    @Test
    fun cancelAlwaysDiscardsOutput() {
        assertEquals(
            RecordingEndAction.DISCARD,
            RecordingTerminationPolicy.action(RecordingEndRequest.CANCEL, streamFailed = false),
        )
        assertEquals(
            RecordingEndAction.DISCARD,
            RecordingTerminationPolicy.action(RecordingEndRequest.CANCEL, streamFailed = true),
        )
    }

    @Test
    fun stopCompletesAfterCleanOrInterruptedRead() {
        assertEquals(
            RecordingEndAction.COMPLETE,
            RecordingTerminationPolicy.action(RecordingEndRequest.STOP, streamFailed = false),
        )
        assertEquals(
            RecordingEndAction.COMPLETE,
            RecordingTerminationPolicy.action(RecordingEndRequest.STOP, streamFailed = true),
        )
    }

    @Test
    fun naturalStreamFailureFailsButDeadlineCompletionCompletes() {
        assertEquals(
            RecordingEndAction.FAIL,
            RecordingTerminationPolicy.action(RecordingEndRequest.NONE, streamFailed = true),
        )
        assertEquals(
            RecordingEndAction.COMPLETE,
            RecordingTerminationPolicy.action(RecordingEndRequest.NONE, streamFailed = false),
        )
    }
}
