package com.nova.iptv.data.recordings

/**
 * Pure recording helpers. Keep Android I/O out of here so unit tests can cover
 * the Batch 5 rules without Robolectric.
 */
object RecordingStorage {
    const val MIN_RUNTIME_FREE_BYTES = 128L * 1024L * 1024L

    fun isEncryptedHls(playlist: String): Boolean =
        playlist.contains("#EXT-X-KEY", ignoreCase = true)

    fun overlaps(existingStart: Long, existingEnd: Long, start: Long, end: Long): Boolean =
        existingStart < end && start < existingEnd

    /** Live IPTV recording is bounded by its schedule, never by a vendor ENDLIST snapshot. */
    internal fun shouldContinueLiveHls(
        beforeDeadline: Boolean,
        stopRequested: Boolean,
        @Suppress("UNUSED_PARAMETER") vendorEndList: Boolean,
    ): Boolean =
        beforeDeadline && !stopRequested

    internal fun isCriticallyLow(freeBytes: Long?): Boolean =
        freeBytes != null && freeBytes <= MIN_RUNTIME_FREE_BYTES

    internal fun outputState(
        exists: Boolean,
        readable: Boolean,
        actualBytes: Long?,
        recordedBytes: Long,
    ): RecordingOutputState = when {
        !exists -> RecordingOutputState.MISSING
        !readable -> RecordingOutputState.INACCESSIBLE
        actualBytes == 0L -> RecordingOutputState.EMPTY
        actualBytes != null && actualBytes > 0L -> RecordingOutputState.AVAILABLE
        recordedBytes > 0L -> RecordingOutputState.AVAILABLE
        else -> RecordingOutputState.EMPTY
    }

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

internal enum class RecordingOutputState { AVAILABLE, MISSING, EMPTY, INACCESSIBLE }

internal enum class RecordingEndRequest { NONE, STOP, CANCEL }

internal enum class RecordingEndAction { COMPLETE, FAIL, DISCARD }

internal object RecordingTerminationPolicy {
    /** Cancel always wins; Stop keeps valid bytes even when the stream read throws. */
    fun action(request: RecordingEndRequest, streamFailed: Boolean): RecordingEndAction = when (request) {
        RecordingEndRequest.CANCEL -> RecordingEndAction.DISCARD
        RecordingEndRequest.STOP -> RecordingEndAction.COMPLETE
        RecordingEndRequest.NONE -> if (streamFailed) RecordingEndAction.FAIL else RecordingEndAction.COMPLETE
    }
}
