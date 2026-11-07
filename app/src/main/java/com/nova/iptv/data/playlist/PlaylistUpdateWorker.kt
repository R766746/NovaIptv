package com.nova.iptv.data.playlist

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import androidx.core.app.NotificationCompat
import com.nova.iptv.R
import com.nova.iptv.core.util.trySetForeground
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.CancellationException
import timber.log.Timber
import java.util.concurrent.TimeUnit

@HiltWorker
class PlaylistUpdateWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val repo: PlaylistRepository,
    private val importer: PlaylistImporter,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val now = System.currentTimeMillis()
        val force = inputData.getBoolean(INPUT_FORCE, false)
        val forceRequestedAt = inputData.getLong(INPUT_FORCE_REQUESTED_AT, 0L)
        val scope = inputData.getString(INPUT_SCOPE)
            ?.let { value -> runCatching { PlaylistRefreshScope.valueOf(value) }.getOrNull() }
            ?: PlaylistRefreshScope.REMOTE
        val due = repo.playlists().first().filter { playlist ->
            val forcedForThisAttempt = PlaylistRefreshPolicy.isForcedForAttempt(
                force = force,
                runAttemptCount = runAttemptCount,
                lastUpdate = playlist.lastUpdate,
                forceRequestedAt = forceRequestedAt,
            )
            playlist.enabled &&
                PlaylistRefreshPolicy.matchesScope(playlist, scope) &&
                playlist.autoUpdate &&
                (forcedForThisAttempt || PlaylistRefreshPolicy.isDue(playlist, now))
        }
        if (due.isEmpty()) return Result.success()

        trySetForeground(notification("Updating playlists"))
        var failures = 0
        due.forEach { playlist ->
            // Single-flight with Settings' manual resync: if the user already started this source
            // from the app, let that run own the catalogue rather than importing it twice at once.
            val refresh = importer.startRefresh(playlist) ?: return@forEach
            val result = try {
                refresh.await()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                kotlin.Result.failure(error)
            }
            result.onFailure { error ->
                failures += 1
                Timber.e(error, "playlist refresh failed %s", playlist.id)
            }
        }

        return if (PlaylistRefreshPolicy.shouldRetry(failures, runAttemptCount)) {
            Result.retry()
        } else {
            if (failures > 0) {
                Timber.w("playlist refresh stopped after %d attempt(s); %d source(s) failed", runAttemptCount + 1, failures)
            }
            Result.success()
        }
    }

    private fun notification(text: String): ForegroundInfo {
        val id = 42
        val n = NotificationCompat.Builder(applicationContext, CHANNEL)
            .setContentTitle(applicationContext.getString(R.string.app_name))
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setOngoing(true)
            .build()
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            ForegroundInfo(id, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(id, n)
        }
    }

    companion object {
        private const val UNIQUE = "nova-playlist-update"
        private const val UNIQUE_LOCAL = "nova-playlist-update-local"
        private const val UNIQUE_STARTUP = "nova-playlist-update-startup"
        private const val UNIQUE_STARTUP_LOCAL = "nova-playlist-update-startup-local"
        private const val CHANNEL = "nova_updates"
        private const val INPUT_FORCE = "force"
        private const val INPUT_FORCE_REQUESTED_AT = "force_requested_at"
        private const val INPUT_SCOPE = "scope"

        fun schedule(context: Context, alsoNow: Boolean) {
            ensureChannel(context)
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val remote = PeriodicWorkRequestBuilder<PlaylistUpdateWorker>(
                PlaylistRefreshPolicy.COORDINATOR_INTERVAL_HOURS,
                TimeUnit.HOURS,
            )
                .setConstraints(constraints)
                .setInputData(workDataOf(INPUT_SCOPE to PlaylistRefreshScope.REMOTE.name))
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE,
                ExistingPeriodicWorkPolicy.UPDATE,
                remote,
            )
            val local = PeriodicWorkRequestBuilder<PlaylistUpdateWorker>(
                PlaylistRefreshPolicy.COORDINATOR_INTERVAL_HOURS,
                TimeUnit.HOURS,
            )
                .setInputData(workDataOf(INPUT_SCOPE to PlaylistRefreshScope.LOCAL.name))
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_LOCAL,
                ExistingPeriodicWorkPolicy.UPDATE,
                local,
            )
            if (alsoNow) {
                val requestedAt = System.currentTimeMillis()
                val remoteStartup = OneTimeWorkRequestBuilder<PlaylistUpdateWorker>()
                    .setConstraints(constraints)
                    .setInputData(
                        workDataOf(
                            INPUT_FORCE to true,
                            INPUT_FORCE_REQUESTED_AT to requestedAt,
                            INPUT_SCOPE to PlaylistRefreshScope.REMOTE.name,
                        ),
                    )
                    .build()
                WorkManager.getInstance(context).enqueueUniqueWork(
                    UNIQUE_STARTUP,
                    ExistingWorkPolicy.KEEP,
                    remoteStartup,
                )
                val localStartup = OneTimeWorkRequestBuilder<PlaylistUpdateWorker>()
                    .setInputData(
                        workDataOf(
                            INPUT_FORCE to true,
                            INPUT_FORCE_REQUESTED_AT to requestedAt,
                            INPUT_SCOPE to PlaylistRefreshScope.LOCAL.name,
                        ),
                    )
                    .build()
                WorkManager.getInstance(context).enqueueUniqueWork(
                    UNIQUE_STARTUP_LOCAL,
                    ExistingWorkPolicy.KEEP,
                    localStartup,
                )
            }
        }

        private fun ensureChannel(context: Context) {
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
                mgr.createNotificationChannel(
                    android.app.NotificationChannel(CHANNEL, "Updates", android.app.NotificationManager.IMPORTANCE_LOW),
                )
            }
        }
    }
}
