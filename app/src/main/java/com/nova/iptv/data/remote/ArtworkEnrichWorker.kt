package com.nova.iptv.data.remote

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nova.iptv.R
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

/**
 * Quiet background pass that fills a small batch of missing posters when the
 * TV is on the network. Scheduled after startup so it does not compete with
 * playlist / EPG import, then continues every few hours.
 */
@HiltWorker
class ArtworkEnrichWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val enrichment: ArtworkEnrichment,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        if (enrichment.isRunning) return Result.success()
        setForeground(notification("Finding missing posters"))
        enrichment.fillBatch(BATCH)
        return Result.success()
    }

    private fun notification(text: String): ForegroundInfo {
        ensureChannel(applicationContext)
        val n = NotificationCompat.Builder(applicationContext, CHANNEL)
            .setContentTitle(applicationContext.getString(R.string.app_name))
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_menu_gallery)
            .setOngoing(true)
            .setSilent(true)
            .build()
        return if (android.os.Build.VERSION.SDK_INT >= 34) {
            ForegroundInfo(73, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(73, n)
        }
    }

    companion object {
        private const val UNIQUE = "nova-artwork-enrich"
        private const val UNIQUE_NOW = "nova-artwork-enrich-now"
        private const val CHANNEL = "nova_updates"
        private const val BATCH = 30

        fun schedule(context: Context) {
            ensureChannel(context)
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val wm = WorkManager.getInstance(context)
            wm.enqueueUniquePeriodicWork(
                UNIQUE,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<ArtworkEnrichWorker>(4, TimeUnit.HOURS)
                    .setConstraints(constraints)
                    .setInitialDelay(15, TimeUnit.MINUTES)
                    .build(),
            )
            wm.enqueueUniqueWork(
                UNIQUE_NOW,
                ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<ArtworkEnrichWorker>()
                    .setConstraints(constraints)
                    .setInitialDelay(2, TimeUnit.MINUTES)
                    .build(),
            )
        }

        private fun ensureChannel(context: Context) {
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                mgr.createNotificationChannel(
                    NotificationChannel(CHANNEL, "Updates", NotificationManager.IMPORTANCE_LOW),
                )
            }
        }
    }
}
