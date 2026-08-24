package com.nova.iptv.data.recordings

/**
 * Pure recording helpers. Keep Android I/O out of here so unit tests can cover
 * the Batch 5 rules without Robolectric.
 */
object RecordingStorage {
    fun isEncryptedHls(playlist: String): Boolean =
        playlist.contains("#EXT-X-KEY", ignoreCase = true)

    fun overlaps(existingStart: Long, existingEnd: Long, start: Long, end: Long): Boolean =
        existingStart < end && start < existingEnd

    /**
     * Best-effort volume path for a SAF tree document id
     * (`primary:Movies` or `XXXX-XXXX:folder`).
     */
    fun volumePathForTreeDocumentId(docId: String): String? {
        val volume = docId.substringBefore(':').trim()
        if (volume.isBlank()) return null
        if (volume.equals("primary", ignoreCase = true)) return PRIMARY
        return "/storage/$volume"
    }

    const val PRIMARY = "primary"
}
