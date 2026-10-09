package com.nova.iptv.data.recordings

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import androidx.hilt.work.HiltWorker
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import androidx.documentfile.provider.DocumentFile
import android.net.Uri
import com.nova.iptv.core.util.RecordingSettingsPolicy
import com.nova.iptv.core.util.newId
import com.nova.iptv.data.local.NovaDatabase
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.data.local.entity.RecordingEntity
import com.nova.iptv.data.local.entity.RecordingRuleEntity
import com.nova.iptv.data.local.entity.SeriesRecordingRuleEntity
import com.nova.iptv.domain.contract.RecordingScheduler
import com.nova.iptv.domain.model.Program
import com.nova.iptv.domain.model.Recording
import com.nova.iptv.domain.model.RecordingFailureReason
import com.nova.iptv.domain.model.RecordingRecurrence
import com.nova.iptv.domain.model.RecordingRule
import com.nova.iptv.domain.model.RecordingStatus
import com.nova.iptv.domain.model.SeriesRecordingRule
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.time.Instant
import java.time.ZoneId
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

private const val SERIES_PROGRAM_SCAN_LIMIT = 500

private data class RecordingOutputCheck(
    val state: RecordingOutputState,
    val actualBytes: Long?,
)

private data class RecordingFinish(
    val status: RecordingStatus,
    val reason: RecordingFailureReason,
    val fileUri: String,
    val bytes: Long,
)

@Singleton
class RecordingRepository @Inject constructor(
    private val db: NovaDatabase,
    private val settings: SettingsRepository,
    private val sessionRegistry: RecordingSessionRegistry,
    @ApplicationContext private val context: Context,
) : RecordingScheduler {
    private val scheduleMutex = Mutex()
    private val controlMutex = Mutex()
    private val workManager by lazy { WorkManager.getInstance(context) }
    private val alarmManager by lazy { context.getSystemService(AlarmManager::class.java) }

    override fun observe(): Flow<List<Recording>> = db.recordings().observeAll().map { it.map { e -> e.toModel() } }

    override fun observeRules(): Flow<List<RecordingRule>> =
        db.recordingRules().observeAll().map { rows -> rows.map(RecordingRuleEntity::toModel) }

    override fun observeSeriesRules(): Flow<List<SeriesRecordingRule>> =
        db.seriesRecordingRules().observeAll().map { rows -> rows.map(SeriesRecordingRuleEntity::toModel) }

    override suspend fun get(id: String): Recording? = db.recordings().byId(id)?.toModel()

    override suspend fun activeFor(channelId: String, programId: String): Recording? =
        db.recordings().activeForProgram(channelId, programId)?.toModel()

    override suspend fun schedule(program: Program, channelId: String, title: String): Result<Recording> = scheduleMutex.withLock {
        val pad = settings.settings.value.recPaddingMin * 60_000L
        val start = program.startMs - pad
        val end = program.endMs + pad
        scheduleLocked(channelId, program.id, title, start, end)
    }

    override suspend fun scheduleManual(
        channelId: String,
        title: String,
        requestedStartMs: Long,
        endMs: Long,
    ): Result<Recording> = scheduleMutex.withLock {
        val nowMs = System.currentTimeMillis()
        ManualRecordingPolicy.validationError(channelId, title, requestedStartMs, endMs, nowMs)?.let { reason ->
            return@withLock Result.failure(IllegalArgumentException(reason))
        }
        val startMs = requestedStartMs.coerceAtLeast(nowMs)
        scheduleLocked(
            channelId = channelId,
            programId = ManualRecordingPolicy.programId(channelId, requestedStartMs, endMs),
            title = title,
            start = startMs,
            end = endMs,
        )
    }

    override suspend fun scheduleRecurring(
        channelId: String,
        channelName: String,
        title: String,
        requestedStartMs: Long,
        endMs: Long,
        recurrence: RecordingRecurrence,
    ): Result<RecordingRule> = scheduleMutex.withLock {
        val nowMs = System.currentTimeMillis()
        ManualRecordingPolicy.validationError(channelId, title, requestedStartMs, endMs, nowMs)?.let { reason ->
            return@withLock Result.failure(IllegalArgumentException(reason))
        }
        val startMs = requestedStartMs.coerceAtLeast(nowMs)
        val durationMinutes = TimeUnit.MILLISECONDS.toMinutes(endMs - requestedStartMs).toInt()
        val rule = RecordingRule(
            id = newId(),
            channelId = channelId,
            channelName = channelName,
            title = title,
            anchorStartMs = requestedStartMs,
            durationMinutes = durationMinutes,
            recurrence = recurrence,
            nextStartMs = requestedStartMs,
            createdAtMs = nowMs,
        )
        db.recordingRules().upsert(RecordingRuleEntity.from(rule))
        val occurrence = scheduleLocked(
            channelId = channelId,
            programId = RecurringRecordingPolicy.programId(rule.id, requestedStartMs),
            title = title,
            start = startMs,
            end = requestedStartMs + TimeUnit.MINUTES.toMillis(durationMinutes.toLong()),
        )
        if (occurrence.isFailure) {
            db.recordingRules().delete(rule.id)
            return@withLock Result.failure(occurrence.exceptionOrNull() ?: IllegalStateException("rec_failed"))
        }
        Result.success(rule)
    }

    override suspend fun scheduleSeries(
        program: Program,
        channelId: String,
        channelName: String,
    ): Result<SeriesRecordingRule> = scheduleMutex.withLock {
        val nowMs = System.currentTimeMillis()
        val matchKey = SeriesRecordingPolicy.matchKey(program.title)
        if (channelId.isBlank() || channelName.isBlank() || matchKey.isBlank() || program.endMs <= nowMs) {
            return@withLock Result.failure(IllegalArgumentException("invalid_series"))
        }
        db.seriesRecordingRules().byMatch(channelId, matchKey)?.let { existing ->
            if (!existing.enabled) db.seriesRecordingRules().setEnabled(existing.id, true)
            materializeSeriesRuleLocked(existing.toModel().copy(enabled = true), nowMs)
            return@withLock Result.success(existing.toModel().copy(enabled = true))
        }
        val rule = SeriesRecordingRule(
            id = newId(),
            channelId = channelId,
            channelName = channelName,
            seriesTitle = SeriesRecordingPolicy.displayTitle(program.title),
            matchKey = matchKey,
            nextStartMs = program.startMs,
            lastHandledStartMs = 0L,
            createdAtMs = nowMs,
        )
        db.seriesRecordingRules().upsert(SeriesRecordingRuleEntity.from(rule))
        val occurrence = scheduleSeriesProgramLocked(rule, program, nowMs)
        if (occurrence.isFailure) {
            db.seriesRecordingRules().delete(rule.id)
            return@withLock Result.failure(occurrence.exceptionOrNull() ?: IllegalStateException("rec_failed"))
        }
        Result.success(rule)
    }

    suspend fun setRuleEnabled(id: String, enabled: Boolean) = scheduleMutex.withLock {
        val rule = db.recordingRules().byId(id)?.toModel() ?: return@withLock
        db.recordingRules().setEnabled(id, enabled)
        if (enabled) {
            materializeRuleLocked(rule.copy(enabled = true), System.currentTimeMillis())
        } else {
            cancelFutureOccurrencesLocked(id)
        }
    }

    suspend fun deleteRule(id: String) = scheduleMutex.withLock {
        cancelFutureOccurrencesLocked(id)
        db.recordingRules().delete(id)
    }

    suspend fun setSeriesRuleEnabled(id: String, enabled: Boolean) = scheduleMutex.withLock {
        val rule = db.seriesRecordingRules().byId(id)?.toModel() ?: return@withLock
        db.seriesRecordingRules().setEnabled(id, enabled)
        if (enabled) {
            materializeSeriesRuleLocked(rule.copy(enabled = true), System.currentTimeMillis())
        } else {
            cancelSeriesOccurrencesLocked(id)
        }
    }

    suspend fun deleteSeriesRule(id: String) = scheduleMutex.withLock {
        cancelSeriesOccurrencesLocked(id)
        db.seriesRecordingRules().delete(id)
    }

    /**
     * Rolls a recurring rule forward and schedules its next occurrence. Called as
     * soon as an occurrence starts so the next alarm survives process death.
     */
    suspend fun advanceRecurringFor(programId: String) = scheduleMutex.withLock {
        advanceRecurringLocked(programId, System.currentTimeMillis())
    }

    suspend fun advanceSeriesFor(recording: Recording) = scheduleMutex.withLock {
        advanceSeriesLocked(recording, System.currentTimeMillis())
    }

    suspend fun reconcileRecurringRules() = scheduleMutex.withLock {
        val nowMs = System.currentTimeMillis()
        db.recordingRules().enabled().forEach { entity ->
            materializeRuleLocked(entity.toModel(), nowMs)
        }
    }

    suspend fun reconcileSeriesRules() = scheduleMutex.withLock {
        val nowMs = System.currentTimeMillis()
        db.seriesRecordingRules().enabled().forEach { entity ->
            materializeSeriesRuleLocked(entity.toModel(), nowMs)
        }
    }

    private suspend fun scheduleLocked(
        channelId: String,
        programId: String,
        title: String,
        start: Long,
        end: Long,
        ruleId: String = "",
    ): Result<Recording> {
        activeFor(channelId, programId)?.let { return Result.success(it) }
        val busy = db.recordings().byStatus(RecordingStatus.RECORDING.name) +
            db.recordings().byStatus(RecordingStatus.SCHEDULED.name)
        if (RecordingCapacityPolicy.wouldExceed(
                busy.map { it.startMs to it.endMs },
                start,
                end,
                capacity = RecordingSettingsPolicy.concurrent(settings.settings.value.recConcurrentLimit),
            )
        ) {
            return Result.failure(IllegalStateException("busy"))
        }
        val durationSec = ((end - start) / 1000L).coerceAtLeast(60)
        val estimated = durationSec * 2_000_000L / 8 // ~2 Mbps
        if (!hasSpace(estimated)) return Result.failure(IllegalStateException("no_space"))
        val rec = Recording(
            id = newId(),
            title = title,
            channelId = channelId,
            programId = programId,
            startMs = start,
            endMs = end,
            status = RecordingStatus.SCHEDULED,
            ruleId = ruleId,
        )
        db.recordings().upsert(RecordingEntity.from(rec))
        scheduleTrigger(rec)
        return Result.success(rec)
    }

    override fun hasExactAlarmAccess(): Boolean =
        Build.VERSION.SDK_INT < 31 || alarmManager.canScheduleExactAlarms()

    fun exactAlarmPermissionIntent(): Intent? = if (Build.VERSION.SDK_INT >= 31 && !hasExactAlarmAccess()) {
        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    } else {
        null
    }

    suspend fun updateProgress(id: String, status: RecordingStatus, fileUri: String, bytes: Long): Boolean =
        db.recordings().updateProgressIfActive(
            id = id,
            status = status.name,
            uri = fileUri,
            bytes = bytes,
            progressAtMs = System.currentTimeMillis(),
        ) > 0

    /** Complete only an active row and only when its closed output is playable. */
    suspend fun completeIfActive(id: String, fileUri: String, reportedBytes: Long): Boolean {
        val output = inspectOutput(fileUri, reportedBytes)
        val finalBytes = maxOf(reportedBytes, output.actualBytes ?: 0L)
        val finish = when (output.state) {
            RecordingOutputState.AVAILABLE -> RecordingFinish(
                RecordingStatus.COMPLETED,
                RecordingFailureReason.NONE,
                fileUri,
                finalBytes,
            )
            RecordingOutputState.EMPTY -> {
                deleteRecordingOutput(fileUri)
                RecordingFinish(
                    RecordingStatus.FAILED,
                    RecordingFailureReason.STREAM_EMPTY,
                    "",
                    0L,
                )
            }
            RecordingOutputState.MISSING,
            RecordingOutputState.INACCESSIBLE -> RecordingFinish(
                RecordingStatus.FAILED,
                RecordingFailureReason.OUTPUT_MISSING,
                fileUri,
                finalBytes,
            )
        }
        val updated = db.recordings().finishIfActive(
            id = id,
            status = finish.status.name,
            uri = finish.fileUri,
            bytes = finish.bytes,
            failureReason = finish.reason.name,
            failedAtMs = if (finish.status == RecordingStatus.FAILED) System.currentTimeMillis() else 0L,
        ) > 0
        if (!updated && db.recordings().byId(id) == null) deleteRecordingOutput(fileUri)
        if (updated) {
            reconcileRecurringRules()
            reconcileSeriesRules()
        }
        return updated && finish.status == RecordingStatus.COMPLETED
    }

    suspend fun failIfActive(
        id: String,
        reason: RecordingFailureReason,
        fileUri: String,
        bytes: Long,
    ): Boolean {
        val updated = db.recordings().finishIfActive(
            id = id,
            status = RecordingStatus.FAILED.name,
            uri = fileUri,
            bytes = bytes,
            failureReason = reason.name,
            failedAtMs = System.currentTimeMillis(),
        ) > 0
        if (!updated && db.recordings().byId(id) == null) deleteRecordingOutput(fileUri)
        if (updated) {
            reconcileRecurringRules()
            reconcileSeriesRules()
        }
        return updated
    }

    /** Checks the output immediately before playback and quarantines a broken row. */
    suspend fun playableOutput(id: String): Recording? {
        val recording = get(id)?.takeIf {
            it.status == RecordingStatus.COMPLETED ||
                (it.status == RecordingStatus.FAILED && it.fileUri.isNotBlank() && it.bytes > 0L)
        } ?: return null
        val output = inspectOutput(recording.fileUri, recording.bytes)
        if (output.state == RecordingOutputState.AVAILABLE) {
            return recording.copy(bytes = maxOf(recording.bytes, output.actualBytes ?: 0L))
        }
        if (recording.status == RecordingStatus.COMPLETED) {
            db.recordings().markOutputMissingIfCompleted(id, System.currentTimeMillis())
        }
        return null
    }

    /** Lets removable/SAF storage be reconnected without losing the recording entry. */
    suspend fun recheckOutput(id: String): Boolean {
        val recording = get(id)?.takeIf {
            it.status == RecordingStatus.FAILED &&
                it.failureReason == RecordingFailureReason.OUTPUT_MISSING &&
                it.fileUri.isNotBlank()
        } ?: return false
        val output = inspectOutput(recording.fileUri, recording.bytes)
        if (output.state != RecordingOutputState.AVAILABLE) return false
        val bytes = maxOf(recording.bytes, output.actualBytes ?: 0L)
        return db.recordings().restoreCompletedIfOutputReturns(id, bytes) > 0
    }

    suspend fun retry(id: String): Result<Recording> = scheduleMutex.withLock {
        val recording = get(id) ?: return@withLock Result.failure(IllegalArgumentException("missing"))
        val nowMs = System.currentTimeMillis()
        RecordingRetryPolicy.validationError(recording, nowMs)?.let { reason ->
            return@withLock Result.failure(IllegalStateException(reason))
        }
        val busy = db.recordings().byStatus(RecordingStatus.RECORDING.name) +
            db.recordings().byStatus(RecordingStatus.SCHEDULED.name)
        if (RecordingCapacityPolicy.wouldExceed(
                busy.map { it.startMs to it.endMs },
                nowMs,
                recording.endMs,
                capacity = RecordingSettingsPolicy.concurrent(settings.settings.value.recConcurrentLimit),
            )
        ) {
            return@withLock Result.failure(IllegalStateException("busy"))
        }
        val remainingSec = ((recording.endMs - nowMs) / 1000L).coerceAtLeast(60L)
        if (!hasSpace(remainingSec * 2_000_000L / 8L)) {
            return@withLock Result.failure(IllegalStateException("no_space"))
        }

        deleteRecordingOutput(recording.fileUri)
        val retried = recording.copy(
            status = RecordingStatus.SCHEDULED,
            fileUri = "",
            bytes = 0L,
            failureReason = RecordingFailureReason.NONE,
            retryCount = recording.retryCount + 1,
            failedAtMs = 0L,
        )
        db.recordings().upsert(RecordingEntity.from(retried))
        cancelScheduledTrigger(retried.id)
        try {
            // Retry is a foreground user action, so start immediately instead of
            // routing it back through an alarm/worker that Android may defer.
            ContextCompat.startForegroundService(
                context,
                RecordingService.startIntent(context, retried.id),
            )
            Result.success(retried)
        } catch (error: Exception) {
            Timber.e(error, "recording retry failed to start id=%s", retried.id)
            db.recordings().markFailedIfActive(
                retried.id,
                RecordingFailureReason.START_BLOCKED.name,
                System.currentTimeMillis(),
            )
            Result.failure(IllegalStateException("start_blocked"))
        }
    }

    override suspend fun stop(id: String) = controlMutex.withLock {
        val recording = get(id) ?: return@withLock
        cancelScheduledTrigger(id)
        if (recording.status == RecordingStatus.RECORDING) {
            // Service catch/finally marks COMPLETED after the writer flushes.
            runCatching { context.startService(RecordingService.stopIntent(context, id)) }
                .onFailure { Timber.w(it, "failed to finalize active recording %s", id) }
        } else if (recording.status == RecordingStatus.SCHEDULED) {
            db.recordings().delete(id)
        }
    }

    /**
     * Finalizes only recording rows with neither a live writer nor a recent
     * persisted heartbeat. Returns the delay until a fresh unowned row becomes
     * safe to reconsider after process death.
     */
    suspend fun reconcileOrphans(): Long? {
        val nowMs = System.currentTimeMillis()
        var retryAfterMs: Long? = null
        val stale = db.recordings().byStatus(RecordingStatus.RECORDING.name)
        stale.forEach { rec ->
            when (
                RecordingOrphanPolicy.action(
                    sessionActive = sessionRegistry.isActive(rec.id),
                    lastProgressAtMs = rec.lastProgressAtMs,
                    nowMs = nowMs,
                )
            ) {
                RecordingOrphanAction.KEEP_ACTIVE -> Unit
                RecordingOrphanAction.WAIT_FOR_STALE -> {
                    val candidate = RecordingOrphanPolicy.retryAfterMs(rec.lastProgressAtMs, nowMs)
                    retryAfterMs = retryAfterMs?.coerceAtMost(candidate) ?: candidate
                }
                RecordingOrphanAction.FINALIZE -> {
                    cancelScheduledTrigger(rec.id)
                    failIfActive(
                        id = rec.id,
                        reason = RecordingFailureReason.STREAM_INTERRUPTED,
                        fileUri = rec.fileUri,
                        bytes = rec.bytes,
                    )
                }
            }
        }

        db.recordings().byStatus(RecordingStatus.SCHEDULED.name).forEach { entity ->
            val hasActiveTrigger = if (hasExactAlarmAccess()) {
                hasExactAlarm(entity.id)
            } else {
                workManager
                    .getWorkInfosForUniqueWorkFlow(workName(entity.id))
                    .first()
                    .any { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.BLOCKED }
            }
            when (RecordingRecoveryPolicy.scheduledAction(entity.endMs, nowMs, hasActiveTrigger)) {
                ScheduledRecovery.KEEP -> Unit
                ScheduledRecovery.REENQUEUE -> scheduleTrigger(entity.toModel())
                ScheduledRecovery.FAIL -> db.recordings().markFailedIfActive(
                    entity.id,
                    RecordingFailureReason.MISSED.name,
                    nowMs,
                )
            }
        }
        reconcileRecurringRules()
        reconcileSeriesRules()
        return retryAfterMs
    }

    suspend fun markFailedIfActive(
        id: String,
        reason: RecordingFailureReason = RecordingFailureReason.UNKNOWN,
    ): Boolean {
        val updated = db.recordings().markFailedIfActive(id, reason.name, System.currentTimeMillis()) > 0
        if (updated) {
            reconcileRecurringRules()
            reconcileSeriesRules()
        }
        return updated
    }

    override suspend fun delete(id: String) = controlMutex.withLock {
        val recording = get(id)
        cancelScheduledTrigger(id)
        db.recordings().delete(id)
        if (recording?.status == RecordingStatus.RECORDING) {
            runCatching { context.startService(RecordingService.cancelIntent(context, id)) }
                .onFailure { Timber.w(it, "failed to stop active recording %s", id) }
        }
        recording?.fileUri?.let(::deleteRecordingOutput)
        if (recording?.status == RecordingStatus.SCHEDULED) {
            scheduleMutex.withLock {
                advanceRecurringLocked(recording.programId, System.currentTimeMillis())
                advanceSeriesLocked(recording, System.currentTimeMillis())
            }
        }
    }

    /**
     * Removes every recording, its output file, and stops anything still running. Deliberately *not* a
     * loop over [delete]: that path advances recurring and series rules, which would immediately
     * schedule the next occurrence and make "delete all" look like it had failed.
     */
    suspend fun deleteAll() = controlMutex.withLock {
        val nowMs = System.currentTimeMillis()
        val rows = db.recordings().observeAll().first()
        rows.forEach { entity ->
            cancelScheduledTrigger(entity.id)
            if (entity.status == RecordingStatus.RECORDING.name) {
                runCatching { context.startService(RecordingService.cancelIntent(context, entity.id)) }
                    .onFailure { Timber.w(it, "failed to stop active recording %s", entity.id) }
            }
            entity.fileUri.takeIf { it.isNotBlank() }?.let(::deleteRecordingOutput)
            db.recordings().delete(entity.id)
        }
        // Clearing storage must not strand a recurrence: advance each deleted upcoming occurrence the
        // same way deleting that one recording does, so a series keeps recording next week.
        val scheduled = rows.filter { it.status == RecordingStatus.SCHEDULED.name }
        if (scheduled.isNotEmpty()) {
            scheduleMutex.withLock {
                scheduled.forEach { entity ->
                    advanceRecurringLocked(entity.programId, nowMs)
                    advanceSeriesLocked(entity.toModel(), nowMs)
                }
            }
        }
    }

    private suspend fun advanceRecurringLocked(programId: String, nowMs: Long) {
        val parsed = RecurringRecordingPolicy.parseProgramId(programId) ?: return
        val (ruleId, occurrenceStartMs) = parsed
        val rule = db.recordingRules().byId(ruleId)?.toModel()?.takeIf { it.enabled } ?: return
        val nextStartMs = RecurringRecordingPolicy.nextStart(
            anchorStartMs = rule.anchorStartMs,
            recurrence = rule.recurrence,
            afterExclusiveMs = maxOf(nowMs, occurrenceStartMs),
        )
        db.recordingRules().setNextStart(rule.id, nextStartMs)
        materializeRuleLocked(
            rule = rule.copy(nextStartMs = nextStartMs),
            nowMs = nowMs,
            ignoreProgramId = programId,
        )
    }

    private suspend fun materializeRuleLocked(
        rule: RecordingRule,
        nowMs: Long,
        ignoreProgramId: String? = null,
    ) {
        if (!rule.enabled) return
        val prefix = RecurringRecordingPolicy.programPrefix(rule.id)
        val active = db.recordings().activeForProgramPrefix(prefix)
            .filterNot { it.programId == ignoreProgramId }
        if (active.isNotEmpty()) {
            val latest = active.maxOf { it.startMs }
            if (latest != rule.nextStartMs) db.recordingRules().setNextStart(rule.id, latest)
            return
        }
        val durationMs = TimeUnit.MINUTES.toMillis(rule.durationMinutes.toLong())
        var occurrenceStartMs = rule.nextStartMs
        if (occurrenceStartMs + durationMs <= nowMs) {
            occurrenceStartMs = RecurringRecordingPolicy.nextStart(
                anchorStartMs = rule.anchorStartMs,
                recurrence = rule.recurrence,
                afterExclusiveMs = nowMs,
            )
            db.recordingRules().setNextStart(rule.id, occurrenceStartMs)
        }
        val actualStartMs = occurrenceStartMs.coerceAtLeast(nowMs)
        val result = scheduleLocked(
            channelId = rule.channelId,
            programId = RecurringRecordingPolicy.programId(rule.id, occurrenceStartMs),
            title = rule.title,
            start = actualStartMs,
            end = occurrenceStartMs + durationMs,
        )
        result.exceptionOrNull()?.let { error ->
            Timber.w(error, "Unable to materialize recurring recording rule=%s", rule.id)
        }
    }

    private suspend fun cancelFutureOccurrencesLocked(ruleId: String) {
        db.recordings()
            .activeForProgramPrefix(RecurringRecordingPolicy.programPrefix(ruleId))
            .filter { it.status == RecordingStatus.SCHEDULED.name }
            .forEach { recording ->
                cancelScheduledTrigger(recording.id)
                db.recordings().delete(recording.id)
            }
    }

    private suspend fun advanceSeriesLocked(recording: Recording, nowMs: Long) {
        val ruleId = recording.ruleId.takeIf(String::isNotBlank) ?: return
        val rule = db.seriesRecordingRules().byId(ruleId)?.toModel()?.takeIf { it.enabled } ?: return
        val handledStartMs = maxOf(rule.lastHandledStartMs, recording.startMs)
        db.seriesRecordingRules().advance(rule.id, handledStartMs, 0L)
        materializeSeriesRuleLocked(
            rule = rule.copy(lastHandledStartMs = handledStartMs, nextStartMs = 0L),
            nowMs = nowMs,
            ignoreRecordingId = recording.id,
        )
    }

    private suspend fun materializeSeriesRuleLocked(
        rule: SeriesRecordingRule,
        nowMs: Long,
        ignoreRecordingId: String? = null,
    ) {
        if (!rule.enabled) return
        val active = db.recordings().activeForRule(rule.id)
            .filterNot { it.id == ignoreRecordingId }
        if (active.isNotEmpty()) {
            val latest = active.maxOf { it.startMs }
            if (latest != rule.nextStartMs) db.seriesRecordingRules().setNextStart(rule.id, latest)
            return
        }
        val recordedProgramIds = db.recordings().programIdsForChannel(rule.channelId).toHashSet()
        val candidates = db.programs()
            .futureForChannel(rule.channelId, nowMs, SERIES_PROGRAM_SCAN_LIMIT)
            .map { it.toModel() }
        val next = SeriesRecordingPolicy.nextMatch(
            programs = candidates,
            expectedKey = rule.matchKey,
            afterStartMs = rule.lastHandledStartMs,
            recordedProgramIds = recordedProgramIds,
        )
        if (next == null) {
            if (rule.nextStartMs != 0L) db.seriesRecordingRules().setNextStart(rule.id, 0L)
            return
        }
        if (next.startMs != rule.nextStartMs) db.seriesRecordingRules().setNextStart(rule.id, next.startMs)
        scheduleSeriesProgramLocked(rule.copy(nextStartMs = next.startMs), next, nowMs)
            .exceptionOrNull()
            ?.let { error -> Timber.w(error, "Unable to materialize series recording rule=%s", rule.id) }
    }

    private suspend fun scheduleSeriesProgramLocked(
        rule: SeriesRecordingRule,
        program: Program,
        nowMs: Long,
    ): Result<Recording> = scheduleLocked(
        channelId = rule.channelId,
        programId = program.id,
        title = SeriesRecordingPolicy.recordingTitle(program),
        start = program.startMs.coerceAtLeast(nowMs),
        end = program.endMs,
        ruleId = rule.id,
    )

    private suspend fun cancelSeriesOccurrencesLocked(ruleId: String) {
        db.recordings()
            .activeForRule(ruleId)
            .filter { it.status == RecordingStatus.SCHEDULED.name }
            .forEach { recording ->
                cancelScheduledTrigger(recording.id)
                db.recordings().delete(recording.id)
            }
    }

    private fun scheduleTrigger(rec: Recording) {
        if (scheduleExact(rec)) {
            workManager.cancelUniqueWork(workName(rec.id))
        } else {
            cancelExactAlarm(rec.id)
            enqueueFallback(rec)
        }
    }

    private fun scheduleExact(rec: Recording): Boolean {
        if (!hasExactAlarmAccess()) return false
        return runCatching {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                rec.startMs.coerceAtLeast(System.currentTimeMillis()),
                recordingAlarm(rec.id, create = true) ?: error("Unable to create recording alarm"),
            )
            true
        }.getOrElse { error ->
            Timber.w(error, "Exact recording alarm unavailable; using fallback id=%s", rec.id)
            false
        }
    }

    private fun enqueueFallback(rec: Recording) {
        val delay = (rec.startMs - System.currentTimeMillis()).coerceAtLeast(0)
        val req = OneTimeWorkRequestBuilder<RecordingWorker>()
            .setInputData(workDataOf("id" to rec.id))
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(androidx.work.NetworkType.CONNECTED).build())
            .addTag(workName(rec.id))
            .build()
        workManager.enqueueUniqueWork(workName(rec.id), ExistingWorkPolicy.REPLACE, req)
    }

    fun cancelScheduledTrigger(id: String) {
        workManager.cancelAllWorkByTag(workName(id))
        cancelExactAlarm(id)
    }

    private fun cancelExactAlarm(id: String) {
        recordingAlarm(id, create = false)?.let { pendingIntent ->
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    private fun hasExactAlarm(id: String): Boolean = recordingAlarm(id, create = false) != null

    private fun recordingAlarm(id: String, create: Boolean): PendingIntent? {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT or
            if (create) PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_NO_CREATE
        return PendingIntent.getForegroundService(
            context,
            // The recording ID in Intent.data is part of PendingIntent identity,
            // so recordings remain distinct without a collision-prone hash.
            0,
            RecordingService.startIntent(context, id),
            flags,
        )
    }

    private fun workName(id: String): String = "rec-$id"

    private fun hasSpace(need: Long): Boolean {
        val free = freeBytes() ?: return true
        return free > maxOf(need * 3 / 2, RecordingStorage.MIN_RUNTIME_FREE_BYTES)
    }

    internal fun availableRecordingBytes(): Long? = freeBytes()

    private fun freeBytes(): Long? {
        val tree = settings.settings.value.recTreeUri
        if (tree.isNotBlank()) {
            safFreeBytes(tree)?.let { return it }
        }
        return runCatching {
            val path = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
            StatFs(path.absolutePath).availableBytes
        }.getOrNull()
    }

    private fun safFreeBytes(treeUri: String): Long? {
        val docId = runCatching {
            android.provider.DocumentsContract.getTreeDocumentId(Uri.parse(treeUri))
        }.getOrNull().orEmpty()
        val mapped = RecordingStorage.volumePathForTreeDocumentId(docId) ?: return null
        val path = if (mapped == RecordingStorage.PRIMARY) {
            Environment.getExternalStorageDirectory().absolutePath
        } else {
            mapped
        }
        return runCatching { StatFs(path).availableBytes }.getOrNull()
    }

    private suspend fun inspectOutput(raw: String, recordedBytes: Long): RecordingOutputCheck =
        withContext(kotlinx.coroutines.Dispatchers.IO) {
            if (raw.isBlank()) {
                return@withContext RecordingOutputCheck(RecordingOutputState.MISSING, null)
            }
            val uri = runCatching { Uri.parse(raw) }.getOrNull()
                ?: return@withContext RecordingOutputCheck(RecordingOutputState.MISSING, null)
            if (uri.scheme == "file") {
                val file = uri.path?.let { path -> java.io.File(path) }
                    ?: return@withContext RecordingOutputCheck(RecordingOutputState.MISSING, null)
                val exists = file.exists() && file.isFile
                val bytes = file.length().takeIf { exists }
                return@withContext RecordingOutputCheck(
                    RecordingStorage.outputState(exists, exists && file.canRead(), bytes, recordedBytes),
                    bytes,
                )
            }

            val document = runCatching { DocumentFile.fromSingleUri(context, uri) }.getOrNull()
            val documentExists = runCatching { document?.exists() == true }.getOrDefault(false)
            val documentBytes = runCatching { document?.length()?.takeIf { it >= 0L } }.getOrNull()
            val descriptor = runCatching { context.contentResolver.openFileDescriptor(uri, "r") }.getOrNull()
            val descriptorBytes = descriptor?.use { it.statSize.takeIf { size -> size >= 0L } }
            val measuredBytes = listOfNotNull(documentBytes, descriptorBytes)
            // Several SAF providers report 0/unknown length for a readable stream.
            // In that case the byte count persisted by our writer is authoritative.
            val actualBytes = measuredBytes.filter { it > 0L }.maxOrNull()
                ?: 0L.takeIf { measuredBytes.isNotEmpty() && recordedBytes <= 0L }
            val readable = descriptor != null
            val exists = documentExists || readable
            RecordingOutputCheck(
                RecordingStorage.outputState(exists, readable, actualBytes, recordedBytes),
                actualBytes,
            )
        }

    private fun deleteRecordingOutput(raw: String) {
        if (raw.isBlank()) return
        runCatching {
            val uri = Uri.parse(raw)
            if (uri.scheme == "file") {
                uri.path?.let { java.io.File(it).delete() }
            } else {
                DocumentFile.fromSingleUri(context, uri)?.delete()
                    ?: (context.contentResolver.delete(uri, null, null) > 0)
            }
        }.onFailure { Timber.w(it, "Unable to delete recording output") }
    }
}

/**
 * Recording is network/file I/O and does not consume a video decoder, so two
 * writers are safe on the target TV class. A small hard cap protects storage,
 * bandwidth, and provider accounts from an unbounded number of connections.
 *
 * [MAX_CONCURRENT] is the built-in default; the Recordings setting
 * (`AppSettings.recConcurrentLimit`, clamped by `RecordingSettingsPolicy`) is
 * passed in explicitly by the two call sites in this file and by the service.
 */
internal object RecordingCapacityPolicy {
    const val MAX_CONCURRENT = 2

    fun wouldExceed(
        existing: List<Pair<Long, Long>>,
        newStartMs: Long,
        newEndMs: Long,
        capacity: Int = MAX_CONCURRENT,
    ): Boolean {
        if (capacity < 1 || newEndMs <= newStartMs) return true
        val events = ArrayList<Pair<Long, Int>>(existing.size * 2 + 2)
        events += newStartMs to 1
        events += newEndMs to -1
        existing.forEach { (startMs, endMs) ->
            val clippedStart = maxOf(startMs, newStartMs)
            val clippedEnd = minOf(endMs, newEndMs)
            if (clippedEnd > clippedStart) {
                events += clippedStart to 1
                events += clippedEnd to -1
            }
        }
        var active = 0
        events.sortedWith(compareBy<Pair<Long, Int>>({ it.first }, { it.second })).forEach { (_, delta) ->
            active += delta
            if (active > capacity) return true
        }
        return false
    }
}

@HiltWorker
class RecordingWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val repo: RecordingRepository,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getString("id") ?: return Result.failure()
        val rec = repo.get(id) ?: return Result.failure()
        if (rec.status == RecordingStatus.COMPLETED) return Result.success()
        if (rec.status == RecordingStatus.FAILED) return Result.failure()
        if (rec.status == RecordingStatus.RECORDING) return Result.success()
        return try {
            ContextCompat.startForegroundService(
                applicationContext,
                RecordingService.startIntent(applicationContext, id),
            )
            Result.success()
        } catch (error: Exception) {
            Timber.e(error, "scheduled recording failed to start id=%s", id)
            repo.markFailedIfActive(id, RecordingFailureReason.START_BLOCKED)
            Result.failure()
        }
    }
}

internal enum class ScheduledRecovery { KEEP, REENQUEUE, FAIL }

internal object RecordingRecoveryPolicy {
    fun scheduledAction(endMs: Long, nowMs: Long, hasActiveWork: Boolean): ScheduledRecovery = when {
        endMs <= nowMs -> ScheduledRecovery.FAIL
        hasActiveWork -> ScheduledRecovery.KEEP
        else -> ScheduledRecovery.REENQUEUE
    }
}

internal object RecordingRetryPolicy {
    fun validationError(recording: Recording, nowMs: Long): String? = when {
        recording.status != RecordingStatus.FAILED -> "not_failed"
        recording.endMs <= nowMs -> "expired"
        recording.failureReason == RecordingFailureReason.ENCRYPTED_STREAM -> "unsupported"
        recording.failureReason == RecordingFailureReason.OUTPUT_MISSING -> "output_missing"
        else -> null
    }
}

internal object RecordingStreamRetryPolicy {
    private val delaysMs = longArrayOf(1_000L, 2_000L, 4_000L, 8_000L, 15_000L, 30_000L)

    const val MAX_CONSECUTIVE_FAILURES = 6

    fun delayBeforeRetry(
        error: Throwable,
        consecutiveFailures: Int,
        beforeDeadline: Boolean,
        stopRequested: Boolean,
        allowExpiredHlsSegment: Boolean = false,
    ): Long? {
        if (!beforeDeadline || stopRequested || consecutiveFailures !in 1..MAX_CONSECUTIVE_FAILURES) return null
        val causes = generateSequence(error as Throwable?) { it.cause }.toList()
        if (
            causes.any {
                it is RecordingOutputException ||
                    it is RecordingStorageFullException ||
                    it is RecordingStateException ||
                    it is kotlinx.coroutines.CancellationException
            }
        ) {
            return null
        }
        val http = causes.filterIsInstance<RecordingHttpException>().firstOrNull()
        if (
            http != null &&
            http.code !in setOf(408, 425, 429) &&
            !(allowExpiredHlsSegment && http.code in setOf(404, 410)) &&
            http.code < 500
        ) {
            return null
        }
        val reason = RecordingFailureClassifier.classify(error)
        if (
            reason != RecordingFailureReason.STREAM_INTERRUPTED &&
            reason != RecordingFailureReason.STREAM_HTTP &&
            reason != RecordingFailureReason.STREAM_EMPTY
        ) {
            return null
        }
        return delaysMs[consecutiveFailures - 1]
    }
}

/**
 * Destructive retention decisions live here so playback callbacks cannot
 * accidentally remove an active, failed, partial, or disconnected recording.
 */
internal object RecordingRetentionPolicy {
    fun shouldDeleteAfterPlayback(recording: Recording?, enabled: Boolean): Boolean =
        enabled &&
            recording?.status == RecordingStatus.COMPLETED &&
            recording.fileUri.isNotBlank() &&
            recording.bytes > 0L
}

internal object ManualRecordingPolicy {
    const val STEP_MINUTES = 5
    const val MIN_DURATION_MINUTES = 15
    const val MAX_DURATION_MINUTES = 12 * 60
    const val MAX_ADVANCE_DAYS = 30

    private const val MINUTE_MS = 60_000L
    private const val START_GRACE_MS = 60_000L

    fun defaultStart(nowMs: Long): Long {
        val stepMs = STEP_MINUTES * MINUTE_MS
        return ((nowMs / stepMs) + 1L) * stepMs
    }

    fun clampStart(candidateMs: Long, nowMs: Long): Long = candidateMs.coerceIn(
        defaultStart(nowMs),
        nowMs + TimeUnit.DAYS.toMillis(MAX_ADVANCE_DAYS.toLong()),
    )

    fun clampDurationMinutes(candidate: Int): Int =
        candidate.coerceIn(MIN_DURATION_MINUTES, MAX_DURATION_MINUTES)

    fun validationError(
        channelId: String,
        title: String,
        startMs: Long,
        endMs: Long,
        nowMs: Long,
    ): String? = when {
        channelId.isBlank() || title.isBlank() -> "invalid"
        startMs < nowMs - START_GRACE_MS -> "past"
        startMs > nowMs + TimeUnit.DAYS.toMillis(MAX_ADVANCE_DAYS.toLong()) -> "too_far"
        endMs <= startMs -> "invalid_duration"
        endMs - startMs < TimeUnit.MINUTES.toMillis(MIN_DURATION_MINUTES.toLong()) -> "invalid_duration"
        endMs - startMs > TimeUnit.MINUTES.toMillis(MAX_DURATION_MINUTES.toLong()) -> "invalid_duration"
        else -> null
    }

    fun programId(channelId: String, startMs: Long, endMs: Long): String =
        "manual:$channelId:$startMs:$endMs"
}

internal object RecurringRecordingPolicy {
    private const val PREFIX = "recurring:"

    fun programPrefix(ruleId: String): String = "$PREFIX$ruleId:"

    fun programId(ruleId: String, occurrenceStartMs: Long): String =
        "${programPrefix(ruleId)}$occurrenceStartMs"

    fun parseProgramId(programId: String): Pair<String, Long>? {
        if (!programId.startsWith(PREFIX)) return null
        val separator = programId.lastIndexOf(':')
        if (separator <= PREFIX.length) return null
        val ruleId = programId.substring(PREFIX.length, separator).takeIf(String::isNotBlank) ?: return null
        val occurrenceStartMs = programId.substring(separator + 1).toLongOrNull() ?: return null
        return ruleId to occurrenceStartMs
    }

    /** Returns the first matching local-wall-clock occurrence strictly after [afterExclusiveMs]. */
    fun nextStart(
        anchorStartMs: Long,
        recurrence: RecordingRecurrence,
        afterExclusiveMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Long {
        var candidate = Instant.ofEpochMilli(anchorStartMs).atZone(zoneId)
        val days = if (recurrence == RecordingRecurrence.DAILY) 1L else 7L
        while (candidate.toInstant().toEpochMilli() <= afterExclusiveMs) {
            candidate = candidate.plusDays(days)
        }
        return candidate.toInstant().toEpochMilli()
    }
}

internal object SeriesRecordingPolicy {
    private val episodeSuffix = Regex(
        pattern = """\s*(?:[-\u2013\u2014:]\s*)?(?:s(?:eason)?\s*\d{1,3}\s*e(?:pisode)?\s*\d{1,4}|\d{1,3}\s*x\s*\d{1,4}|ep(?:isode)?\.?\s*\d{1,4})(?:\s*[-\u2013\u2014:].*)?$""",
        option = RegexOption.IGNORE_CASE,
    )
    private val separators = Regex("[^\\p{L}\\p{N}]+")
    private val whitespace = Regex("\\s+")

    fun displayTitle(title: String): String {
        val normalized = Normalizer.normalize(title, Normalizer.Form.NFKC).trim()
        return normalized.replace(episodeSuffix, "").trim().ifBlank { normalized }
    }

    fun matchKey(title: String): String = displayTitle(title)
        .lowercase(Locale.ROOT)
        .replace(separators, " ")
        .replace(whitespace, " ")
        .trim()

    fun matches(expectedKey: String, candidateTitle: String): Boolean =
        expectedKey.isNotBlank() && matchKey(candidateTitle) == expectedKey

    fun ruleKey(channelId: String, title: String): String = "$channelId\u0000${matchKey(title)}"

    fun nextMatch(
        programs: List<Program>,
        expectedKey: String,
        afterStartMs: Long,
        recordedProgramIds: Set<String>,
    ): Program? = programs.asSequence()
        .filter { it.startMs > afterStartMs }
        .filter { matches(expectedKey, it.title) }
        .filterNot { it.id in recordedProgramIds }
        .minByOrNull(Program::startMs)

    fun recordingTitle(program: Program): String {
        val detail = listOf(program.episode, program.subTitle)
            .map(String::trim)
            .filter(String::isNotBlank)
            .distinct()
            .joinToString(" - ")
        return if (detail.isBlank()) program.title else "${displayTitle(program.title)} - $detail"
    }
}
