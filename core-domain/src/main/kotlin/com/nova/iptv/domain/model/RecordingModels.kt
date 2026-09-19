package com.nova.iptv.domain.model

enum class RecordingStatus { SCHEDULED, RECORDING, COMPLETED, FAILED }

/** Stable, credential-safe recording failure codes persisted in Room. */
enum class RecordingFailureReason {
    NONE,
    MISSED,
    START_BLOCKED,
    CHANNEL_UNAVAILABLE,
    OUTPUT_UNAVAILABLE,
    OUTPUT_MISSING,
    STORAGE_FULL,
    STORAGE_PERMISSION,
    ENCRYPTED_STREAM,
    STREAM_HTTP,
    STREAM_EMPTY,
    STREAM_INTERRUPTED,
    CONFLICT,
    UNKNOWN,
}

enum class RecordingRecurrence { DAILY, WEEKLY }

data class Recording(
    val id: String,
    val title: String,
    val channelId: String,
    val programId: String,
    val startMs: Long,
    val endMs: Long,
    val status: RecordingStatus,
    val fileUri: String = "",
    val bytes: Long = 0L,
    val ruleId: String = "",
    val failureReason: RecordingFailureReason = RecordingFailureReason.NONE,
    val retryCount: Int = 0,
    val failedAtMs: Long = 0L,
)

data class RecordingRule(
    val id: String,
    val channelId: String,
    val channelName: String,
    val title: String,
    val anchorStartMs: Long,
    val durationMinutes: Int,
    val recurrence: RecordingRecurrence,
    val nextStartMs: Long,
    val enabled: Boolean = true,
    val createdAtMs: Long,
)

data class SeriesRecordingRule(
    val id: String,
    val channelId: String,
    val channelName: String,
    val seriesTitle: String,
    val matchKey: String,
    val nextStartMs: Long = 0L,
    val lastHandledStartMs: Long = 0L,
    val enabled: Boolean = true,
    val createdAtMs: Long,
)
