package com.nova.iptv.domain.contract

import com.nova.iptv.domain.model.Program
import com.nova.iptv.domain.model.Recording
import com.nova.iptv.domain.model.RecordingRecurrence
import com.nova.iptv.domain.model.RecordingRule
import com.nova.iptv.domain.model.SeriesRecordingRule
import kotlinx.coroutines.flow.Flow

/**
 * Pure domain contract for scheduling and observing recordings and recording rules.
 * Implementation in :app coordinates WorkManager, AlarmManager, Room, foreground service,
 * and media storage.
 */
interface RecordingScheduler {
    fun observe(): Flow<List<Recording>>
    fun observeRules(): Flow<List<RecordingRule>>
    fun observeSeriesRules(): Flow<List<SeriesRecordingRule>>

    suspend fun get(id: String): Recording?
    suspend fun activeFor(channelId: String, programId: String): Recording?

    suspend fun schedule(program: Program, channelId: String, title: String): Result<Recording>
    suspend fun scheduleManual(channelId: String, title: String, requestedStartMs: Long, endMs: Long): Result<Recording>
    suspend fun scheduleRecurring(channelId: String, channelName: String, title: String, requestedStartMs: Long, endMs: Long, recurrence: RecordingRecurrence): Result<RecordingRule>
    suspend fun scheduleSeries(program: Program, channelId: String, channelName: String): Result<SeriesRecordingRule>

    suspend fun stop(id: String)
    suspend fun delete(id: String)

    fun hasExactAlarmAccess(): Boolean
}
