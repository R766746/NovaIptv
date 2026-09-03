package com.nova.iptv.data.recordings

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Environment
import android.os.StatFs
import androidx.hilt.work.HiltWorker
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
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
import com.nova.iptv.domain.model.Program
import com.nova.iptv.domain.model.Recording
import com.nova.iptv.domain.model.RecordingStatus
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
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

    fun observe(): Flow<List<Recording>> = db.recordings().observeAll().map { it.map { e -> e.toModel() } }

    fun observe(id: String): Flow<Recording?> = db.recordings().observeById(id).map { it?.toModel() }

    suspend fun get(id: String): Recording? = db.recordings().byId(id)?.toModel()

    suspend fun activeFor(channelId: String, programId: String): Recording? =
        db.recordings().activeForProgram(channelId, programId)?.toModel()

    suspend fun schedule(program: Program, channelId: String, title: String): Result<Recording> = scheduleMutex.withLock {
        activeFor(channelId, program.id)?.let { return@withLock Result.success(it) }
        val pad = settings.settings.value.recPaddingMin * 60_000L
        val start = program.startMs - pad
        val end = program.endMs + pad
        val busy = db.recordings().byStatus(RecordingStatus.RECORDING.name) +
            db.recordings().byStatus(RecordingStatus.SCHEDULED.name)
        if (busy.any { RecordingStorage.overlaps(it.startMs, it.endMs, start, end) }) {
            return@withLock Result.failure(IllegalStateException("busy"))
        }
        val durationSec = ((end - start) / 1000L).coerceAtLeast(60)
        val estimated = durationSec * 2_000_000L / 8 // ~2 Mbps
        if (!hasSpace(estimated)) return@withLock Result.failure(IllegalStateException("no_space"))
        val rec = Recording(
            id = newId(),
            title = title,
            channelId = channelId,
            programId = program.id,
            startMs = start,
            endMs = end,
            status = RecordingStatus.SCHEDULED,
        )
        db.recordings().upsert(RecordingEntity.from(rec))
        enqueue(rec)
        Result.success(rec)
    }

    suspend fun update(rec: Recording) = db.recordings().upsert(RecordingEntity.from(rec))

    suspend fun updateProgress(id: String, status: RecordingStatus, fileUri: String, bytes: Long) {
        db.recordings().updateProgress(id, status.name, fileUri, bytes)
    }

    suspend fun stop(id: String) {
        val recording = get(id) ?: return
        workManager.cancelAllWorkByTag("rec-$id")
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
            workManager.cancelAllWorkByTag(workName(rec.id))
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
            val hasActiveWork = workManager
                .getWorkInfosForUniqueWorkFlow(workName(entity.id))
                .first()
                .any { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.BLOCKED }
            when (RecordingRecoveryPolicy.scheduledAction(entity.endMs, nowMs, hasActiveWork)) {
                ScheduledRecovery.KEEP -> Unit
                ScheduledRecovery.REENQUEUE -> enqueue(entity.toModel())
                ScheduledRecovery.FAIL -> db.recordings().markFailedIfActive(entity.id)
            }
        }
    }

    suspend fun markFailedIfActive(id: String) {
        db.recordings().markFailedIfActive(id)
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
        workManager.cancelAllWorkByTag("rec-$id")
    }

    private fun enqueue(rec: Recording) {
        val delay = (rec.startMs - System.currentTimeMillis()).coerceAtLeast(0)
        val req = OneTimeWorkRequestBuilder<RecordingWorker>()
            .setInputData(workDataOf("id" to rec.id))
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(androidx.work.NetworkType.CONNECTED).build())
            .addTag(workName(rec.id))
            .build()
        workManager.enqueueUniqueWork(workName(rec.id), ExistingWorkPolicy.REPLACE, req)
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
        return try {
            setForeground(recordingForegroundInfo(rec.title))
            ContextCompat.startForegroundService(
                applicationContext,
                RecordingService.startIntent(applicationContext, id),
            )
            val timeoutAt = rec.endMs + COMPLETION_GRACE_MS
            val terminal = withTimeoutOrNull(
                (timeoutAt - System.currentTimeMillis()).coerceAtLeast(1L),
            ) {
                repo.observe(id).first { current ->
                    current == null || current.status == RecordingStatus.COMPLETED || current.status == RecordingStatus.FAILED
                }
            }
            when (terminal?.status) {
                null -> {
                    when (repo.get(id)?.status) {
                        null, RecordingStatus.COMPLETED -> Result.success()
                        RecordingStatus.FAILED -> Result.failure()
                        RecordingStatus.SCHEDULED, RecordingStatus.RECORDING -> {
                            applicationContext.startService(RecordingService.stopIntent(applicationContext, id))
                            repo.markFailedIfActive(id)
                            Result.failure()
                        }
                    }
                }
                RecordingStatus.COMPLETED -> Result.success()
                RecordingStatus.FAILED -> Result.failure()
                RecordingStatus.SCHEDULED, RecordingStatus.RECORDING -> Result.failure()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Timber.e(error, "scheduled recording failed to start id=%s", id)
            repo.markFailedIfActive(id)
            Result.failure()
        }
    }

    private fun recordingForegroundInfo(title: String): ForegroundInfo {
        val channel = "nova_rec"
        if (Build.VERSION.SDK_INT >= 26) {
            applicationContext.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(channel, "Recordings", NotificationManager.IMPORTANCE_LOW),
            )
        }
        val notification = NotificationCompat.Builder(applicationContext, channel)
            .setContentTitle(applicationContext.getString(com.nova.iptv.R.string.app_name))
            .setContentText(title)
            .setSmallIcon(android.R.drawable.ic_menu_save)
            .setOngoing(true)
            .build()
        return if (Build.VERSION.SDK_INT >= 29) {
            ForegroundInfo(
                WORKER_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            ForegroundInfo(WORKER_NOTIFICATION_ID, notification)
        }
    }

    companion object {
        private const val WORKER_NOTIFICATION_ID = 100
        private const val COMPLETION_GRACE_MS = 120_000L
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
