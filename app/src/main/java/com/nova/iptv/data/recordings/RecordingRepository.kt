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
import com.nova.iptv.core.util.newId
import com.nova.iptv.data.local.NovaDatabase
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.data.local.entity.RecordingEntity
import com.nova.iptv.data.local.entity.RecordingRuleEntity
import com.nova.iptv.domain.model.Program
import com.nova.iptv.domain.model.Recording
import com.nova.iptv.domain.model.RecordingRecurrence
import com.nova.iptv.domain.model.RecordingRule
import com.nova.iptv.domain.model.RecordingStatus
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RecordingRepository @Inject constructor(
    private val db: NovaDatabase,
    private val settings: SettingsRepository,
    @ApplicationContext private val context: Context,
) {
    private val scheduleMutex = Mutex()
    private val workManager by lazy { WorkManager.getInstance(context) }
    private val alarmManager by lazy { context.getSystemService(AlarmManager::class.java) }

    fun observe(): Flow<List<Recording>> = db.recordings().observeAll().map { it.map { e -> e.toModel() } }

    fun observeRules(): Flow<List<RecordingRule>> =
        db.recordingRules().observeAll().map { rows -> rows.map(RecordingRuleEntity::toModel) }

    suspend fun get(id: String): Recording? = db.recordings().byId(id)?.toModel()

    suspend fun activeFor(channelId: String, programId: String): Recording? =
        db.recordings().activeForProgram(channelId, programId)?.toModel()

    suspend fun schedule(program: Program, channelId: String, title: String): Result<Recording> = scheduleMutex.withLock {
        val pad = settings.settings.value.recPaddingMin * 60_000L
        val start = program.startMs - pad
        val end = program.endMs + pad
        scheduleLocked(channelId, program.id, title, start, end)
    }

    suspend fun scheduleManual(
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

    suspend fun scheduleRecurring(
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

    /**
     * Rolls a recurring rule forward and schedules its next occurrence. Called as
     * soon as an occurrence starts so the next alarm survives process death.
     */
    suspend fun advanceRecurringFor(programId: String) = scheduleMutex.withLock {
        advanceRecurringLocked(programId, System.currentTimeMillis())
    }

    suspend fun reconcileRecurringRules() = scheduleMutex.withLock {
        val nowMs = System.currentTimeMillis()
        db.recordingRules().enabled().forEach { entity ->
            materializeRuleLocked(entity.toModel(), nowMs)
        }
    }

    private suspend fun scheduleLocked(
        channelId: String,
        programId: String,
        title: String,
        start: Long,
        end: Long,
    ): Result<Recording> {
        activeFor(channelId, programId)?.let { return Result.success(it) }
        val busy = db.recordings().byStatus(RecordingStatus.RECORDING.name) +
            db.recordings().byStatus(RecordingStatus.SCHEDULED.name)
        if (busy.any { RecordingStorage.overlaps(it.startMs, it.endMs, start, end) }) {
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
        )
        db.recordings().upsert(RecordingEntity.from(rec))
        scheduleTrigger(rec)
        return Result.success(rec)
    }

    fun hasExactAlarmAccess(): Boolean =
        Build.VERSION.SDK_INT < 31 || alarmManager.canScheduleExactAlarms()

    fun exactAlarmPermissionIntent(): Intent? = if (Build.VERSION.SDK_INT >= 31 && !hasExactAlarmAccess()) {
        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    } else {
        null
    }

    suspend fun update(rec: Recording) = db.recordings().upsert(RecordingEntity.from(rec))

    suspend fun updateProgress(id: String, status: RecordingStatus, fileUri: String, bytes: Long) {
        db.recordings().updateProgress(id, status.name, fileUri, bytes)
    }

    suspend fun stop(id: String) {
        val recording = get(id) ?: return
        cancelScheduledTrigger(id)
        if (recording.status == RecordingStatus.RECORDING) {
            // Service catch/finally marks COMPLETED after the writer flushes.
            runCatching { context.startService(RecordingService.stopIntent(context, id)) }
                .onFailure { Timber.w(it, "failed to finalize active recording %s", id) }
        } else if (recording.status == RecordingStatus.SCHEDULED) {
            db.recordings().delete(id)
        }
    }

    /** Repair recording rows after process death without disturbing valid future schedules. */
    suspend fun reconcileOrphans() {
        val stale = db.recordings().byStatus(RecordingStatus.RECORDING.name)
        stale.forEach { rec ->
            cancelScheduledTrigger(rec.id)
            val keep = rec.bytes > 0L && fileExists(rec.fileUri)
            updateProgress(
                rec.id,
                if (keep) RecordingStatus.COMPLETED else RecordingStatus.FAILED,
                rec.fileUri,
                rec.bytes,
            )
        }

        val nowMs = System.currentTimeMillis()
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
                ScheduledRecovery.FAIL -> db.recordings().markFailedIfActive(entity.id)
            }
        }
        reconcileRecurringRules()
    }

    suspend fun markFailedIfActive(id: String) {
        db.recordings().markFailedIfActive(id)
        reconcileRecurringRules()
    }

    suspend fun delete(id: String) {
        val recording = get(id)
        if (recording?.status == RecordingStatus.RECORDING) {
            runCatching { context.startService(RecordingService.cancelIntent(context, id)) }
                .onFailure { Timber.w(it, "failed to stop active recording %s", id) }
        }
        recording?.fileUri?.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching {
                val uri = Uri.parse(raw)
                if (uri.scheme == "file") {
                    uri.path?.let { java.io.File(it).delete() }
                } else {
                    DocumentFile.fromSingleUri(context, uri)?.delete()
                        ?: (context.contentResolver.delete(uri, null, null) > 0)
                }
            }
        }
        db.recordings().delete(id)
        cancelScheduledTrigger(id)
        if (recording?.status == RecordingStatus.SCHEDULED) {
            scheduleMutex.withLock {
                advanceRecurringLocked(recording.programId, System.currentTimeMillis())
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
        return free > (need * 3 / 2)
    }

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

    private fun fileExists(raw: String): Boolean {
        if (raw.isBlank()) return false
        return runCatching {
            val uri = Uri.parse(raw)
            if (uri.scheme == "file") {
                val file = java.io.File(uri.path ?: return@runCatching false)
                file.exists() && file.length() > 0L
            } else {
                val doc = DocumentFile.fromSingleUri(context, uri)
                doc?.exists() == true && doc.length() > 0L
            }
        }.getOrDefault(false)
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
            repo.markFailedIfActive(id)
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
