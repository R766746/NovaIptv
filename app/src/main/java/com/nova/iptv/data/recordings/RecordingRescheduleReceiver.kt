package com.nova.iptv.data.recordings

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.delay
import timber.log.Timber

/** Restores exact recording alarms after reboot, app update, or alarm-access changes. */
class RecordingRescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
            -> RecordingReconcileWorker.enqueue(context)
        }
    }
}

@HiltWorker
class RecordingReconcileWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val recordings: RecordingRepository,
    private val reminders: ReminderRepository,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        var retryAfterMs = recordings.reconcileOrphans()
        while (retryAfterMs != null) {
            delay(retryAfterMs)
            retryAfterMs = recordings.reconcileOrphans()
        }
        reminders.reconcile()
        Result.success()
    } catch (error: Exception) {
        Timber.e(error, "Unable to restore scheduled recording and reminder triggers")
        if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
    }

    companion object {
        private const val WORK_NAME = "recording-trigger-reconcile"
        private const val MAX_ATTEMPTS = 3

        fun enqueue(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                WORK_NAME,
                ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<RecordingReconcileWorker>().build(),
            )
        }
    }
}
