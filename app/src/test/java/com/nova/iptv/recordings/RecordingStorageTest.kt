package com.nova.iptv.recordings

import com.nova.iptv.data.recordings.RecordingStorage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingStorageTest {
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
}
