package com.nova.iptv.recordings

import com.nova.iptv.data.recordings.RecordingStorage
import com.nova.iptv.data.recordings.RecordingOutputState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingStorageTest {
    @Test
    fun `vendor endlist does not end a scheduled live HLS recording`() {
        assertTrue(
            RecordingStorage.shouldContinueLiveHls(
                beforeDeadline = true,
                stopRequested = false,
                vendorEndList = true,
            ),
        )
        assertFalse(
            RecordingStorage.shouldContinueLiveHls(
                beforeDeadline = false,
                stopRequested = false,
                vendorEndList = true,
            ),
        )
        assertFalse(
            RecordingStorage.shouldContinueLiveHls(
                beforeDeadline = true,
                stopRequested = true,
                vendorEndList = true,
            ),
        )
    }

    @Test
    fun encryptedHlsIsDetected() {
        assertTrue(RecordingStorage.isEncryptedHls("#EXTM3U\n#EXT-X-KEY:METHOD=AES-128,URI=\"key.php\"\n"))
        assertFalse(RecordingStorage.isEncryptedHls("#EXTM3U\n#EXTINF:4,\nseg.ts\n"))
    }

    @Test
    fun overlapMatchesOneAtATime() {
        assertTrue(RecordingStorage.overlaps(0, 100, 50, 150))
        assertFalse(RecordingStorage.overlaps(0, 100, 100, 200))
        assertFalse(RecordingStorage.overlaps(0, 100, 200, 300))
    }

    @Test
    fun treeDocumentIdMapsToVolume() {
        assertEquals(RecordingStorage.PRIMARY, RecordingStorage.volumePathForTreeDocumentId("primary:Movies"))
        assertEquals("/storage/ABCD-1234", RecordingStorage.volumePathForTreeDocumentId("ABCD-1234:TV/Rec"))
    }

    @Test
    fun outputMustExistBeReadableAndContainBytes() {
        assertEquals(
            RecordingOutputState.MISSING,
            RecordingStorage.outputState(false, false, null, recordedBytes = 100L),
        )
        assertEquals(
            RecordingOutputState.INACCESSIBLE,
            RecordingStorage.outputState(true, false, 100L, recordedBytes = 100L),
        )
        assertEquals(
            RecordingOutputState.EMPTY,
            RecordingStorage.outputState(true, true, 0L, recordedBytes = 100L),
        )
        assertEquals(
            RecordingOutputState.AVAILABLE,
            RecordingStorage.outputState(true, true, 100L, recordedBytes = 0L),
        )
    }

    @Test
    fun unknownProviderSizeCanUsePersistedByteCount() {
        assertEquals(
            RecordingOutputState.AVAILABLE,
            RecordingStorage.outputState(true, true, null, recordedBytes = 100L),
        )
        assertEquals(
            RecordingOutputState.EMPTY,
            RecordingStorage.outputState(true, true, null, recordedBytes = 0L),
        )
    }

    @Test
    fun runtimeReserveStopsKnownLowStorageButAllowsUnknownProviders() {
        assertTrue(RecordingStorage.isCriticallyLow(RecordingStorage.MIN_RUNTIME_FREE_BYTES))
        assertTrue(RecordingStorage.isCriticallyLow(1L))
        assertFalse(RecordingStorage.isCriticallyLow(RecordingStorage.MIN_RUNTIME_FREE_BYTES + 1L))
        assertFalse(RecordingStorage.isCriticallyLow(null))
    }
}
