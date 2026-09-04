package com.nova.iptv.data.recordings

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.ExistingWorkPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import androidx.work.CoroutineWorker
import com.nova.iptv.R
import com.nova.iptv.MainActivity
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

data class ReminderLaunch(
    val channelId: String,
    val programId: String,
    val playNow: Boolean,
)

@HiltWorker
class ReminderWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val title = inputData.getString("title").orEmpty()
        val channel = inputData.getString("channel").orEmpty()
        val channelId = inputData.getString(KEY_CHANNEL_ID).orEmpty()
        val programId = inputData.getString(KEY_PROGRAM_ID).orEmpty()
        val channelManager = applicationContext.getSystemService(NotificationManager::class.java)
        channelManager.createNotificationChannel(
            NotificationChannel("nova_remind", "Reminders", NotificationManager.IMPORTANCE_DEFAULT),
        )
        val openGuide = reminderIntent(channelId, programId, playNow = false)
        val watchNow = reminderIntent(channelId, programId, playNow = true)
        val n = NotificationCompat.Builder(applicationContext, "nova_remind")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(applicationContext.getString(R.string.reminder_title))
            .setContentText(applicationContext.getString(R.string.reminder_body, title, channel))
            .setContentIntent(openGuide)
            .addAction(android.R.drawable.ic_media_play, applicationContext.getString(R.string.reminder_watch_now), watchNow)
            .setAutoCancel(true)
            .build()
        val mgr = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        mgr.notify(title.hashCode(), n)
        return Result.success()
    }

    private fun reminderIntent(channelId: String, programId: String, playNow: Boolean): PendingIntent {
        val destination = if (playNow) "play" else "guide"
        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            action = ACTION_REMINDER
            data = Uri.parse("nova://reminder/${Uri.encode(programId.ifBlank { channelId })}/$destination")
            putExtra(EXTRA_CHANNEL_ID, channelId)
            putExtra(EXTRA_PROGRAM_ID, programId)
            putExtra(EXTRA_PLAY_NOW, playNow)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            applicationContext,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val ACTION_REMINDER = "com.nova.iptv.action.PROGRAM_REMINDER"
        const val EXTRA_CHANNEL_ID = "reminder_channel_id"
        const val EXTRA_PROGRAM_ID = "reminder_program_id"
        const val EXTRA_PLAY_NOW = "reminder_play_now"
        private const val KEY_CHANNEL_ID = "channelId"
        private const val KEY_PROGRAM_ID = "programId"

        fun schedule(
            context: Context,
            programStartMs: Long,
            title: String,
            channel: String,
            channelId: String = "",
            programId: String = "",
        ): kotlin.Result<Unit> = runCatching {
            val whenMs = (programStartMs - 2 * 60_000L - System.currentTimeMillis()).coerceAtLeast(0)
            val req = OneTimeWorkRequestBuilder<ReminderWorker>()
                .setInitialDelay(whenMs, TimeUnit.MILLISECONDS)
                .setInputData(
                    workDataOf(
                        "title" to title,
                        "channel" to channel,
                        KEY_CHANNEL_ID to channelId,
                        KEY_PROGRAM_ID to programId,
                    ),
                )
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "nova-program-reminder:${programId.ifBlank { "$channelId:$programStartMs" }}",
                ExistingWorkPolicy.REPLACE,
                req,
            )
            Unit
        }
    }
}
