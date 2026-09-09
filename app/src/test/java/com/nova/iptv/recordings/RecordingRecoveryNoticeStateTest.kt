package com.nova.iptv.recordings

import com.nova.iptv.data.recordings.RecordingRecoveryNoticeState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingRecoveryNoticeStateTest {

    @Test
    fun `repeated interruption emits only one warning`() {
        val state = RecordingRecoveryNoticeState()

        assertTrue(state.begin())
        assertFalse(state.begin())
    }

    @Test
    fun `recovery is emitted only after an interruption`() {
        val state = RecordingRecoveryNoticeState()

        assertFalse(state.finishAfterProgress())
        assertTrue(state.begin())
        assertTrue(state.finishAfterProgress())
        assertFalse(state.finishAfterProgress())
    }

    @Test
    fun `clearing an interrupted session suppresses a recovery notice`() {
        val state = RecordingRecoveryNoticeState()

        assertTrue(state.begin())
        state.clear()

        assertFalse(state.finishAfterProgress())
        assertTrue(state.begin())
    }
}
