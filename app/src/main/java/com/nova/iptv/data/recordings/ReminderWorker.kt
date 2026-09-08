package com.nova.iptv.data.recordings

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.nova.iptv.MainActivity
import com.nova.iptv.R
import com.nova.iptv.data.local.NovaDatabase
import com.nova.iptv.data.local.entity.ProgramReminderEntity
import com.nova.iptv.domain.model.ProgramReminder
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class ReminderLaunch(
    val channelId: String,
    val programId: String,
    val playNow: Boolean,
)

@Singleton
class ReminderRepository @Inject constructor(
    private val db: NovaDatabase,
    private val notifier: ReminderNotifier,
    @ApplicationContext private val context: Context,
) {
    private val alarmManager by lazy { context.getSystemService(AlarmManager::class.java) }
    private val workManager by lazy { WorkManager.getInstance(context) }

    fun observe(): Flow<List<ProgramReminder>> =
        db.reminders().observeAll().map { rows -> rows.map(ProgramReminderEntity::toModel) }

    fun notificationsEnabled(): Boolean = notifier.notificationsEnabled()

    fun notificationSettingsIntent(): Intent = notifier.notificationSettingsIntent()

    suspend fun schedule(
        programStartMs: Long,
        title: String,
        channelName: String,
        channelId: String,
        programId: String,
    ): Result<ProgramReminder> = runCatching {
        require(programStartMs > System.currentTimeMillis()) { "Program has already started" }
        val id = programId.ifBlank { "$channelId:$programStartMs" }
        val reminder = ProgramReminder(
            id = id,
            channelId = channelId,
            programId = programId,
            title = title,
            channelName = channelName,
            startMs = programStartMs,
            notifyAtMs = (programStartMs - REMINDER_LEAD_MS).coerceAtLeast(System.currentTimeMillis()),
        )
        db.reminders().upsert(ProgramReminderEntity.from(reminder))
        scheduleTrigger(reminder)
        reminder
    }

    suspend fun cancel(id: String) {
        db.reminders().delete(id)
        cancelTrigger(id)
    }

    suspend fun fire(id: String) {
        val reminder = db.reminders().byId(id)?.toModel() ?: return
        if (notifier.show(reminder)) {
            db.reminders().delete(id)
        } else {
            // Keep the row so it remains visible in the reminder list and can be
            // delivered by reconcile() after notification access is restored.
            Timber.w("Reminder notification was blocked; retaining reminder %s", id)
        }
    }

    suspend fun reconcile() {
        val now = System.currentTimeMillis()
        db.reminders().all().forEach { entity ->
            val reminder = entity.toModel()
            when {
                reminder.startMs <= now -> cancel(reminder.id)
                reminder.notifyAtMs <= now -> fire(reminder.id)
                else -> scheduleTrigger(reminder)
            }
        }
    }

    private fun scheduleTrigger(reminder: ProgramReminder) {
        if (scheduleExact(reminder)) {
            workManager.cancelUniqueWork(workName(reminder.id))
        } else {
            cancelExact(reminder.id)
            val delay = (reminder.notifyAtMs - System.currentTimeMillis()).coerceAtLeast(0L)
            val request = OneTimeWorkRequestBuilder<ReminderWorker>()
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .setInputData(workDataOf(KEY_REMINDER_ID to reminder.id))
                .build()
            workManager.enqueueUniqueWork(workName(reminder.id), ExistingWorkPolicy.REPLACE, request)
        }
    }

    private fun scheduleExact(reminder: ProgramReminder): Boolean {
        if (Build.VERSION.SDK_INT >= 31 && !alarmManager.canScheduleExactAlarms()) return false
        return runCatching {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                reminder.notifyAtMs,
                alarmIntent(reminder.id, create = true) ?: error("Unable to create reminder alarm"),
            )
            true
        }.getOrElse {
            Timber.w(it, "Exact reminder alarm unavailable; using WorkManager")
            false
        }
    }

    private fun cancelTrigger(id: String) {
        workManager.cancelUniqueWork(workName(id))
        cancelExact(id)
    }

    private fun cancelExact(id: String) {
        alarmIntent(id, create = false)?.let { pending ->
            alarmManager.cancel(pending)
            pending.cancel()
        }
    }

    private fun alarmIntent(id: String, create: Boolean): PendingIntent? {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT or
            if (create) PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_NO_CREATE
        return PendingIntent.getBroadcast(context, 0, ReminderReceiver.intent(context, id), flags)
    }

    private fun workName(id: String) = "nova-program-reminder:$id"

    companion object {
        internal const val KEY_REMINDER_ID = "reminderId"
        private const val REMINDER_LEAD_MS = 2 * 60_000L
    }
}

@Singleton
class ReminderNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun ensureChannel() {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Program reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Alerts for TV programmes starting soon"
                enableVibration(true)
                setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                        .build(),
                )
            },
        )
    }

    fun notificationsEnabled(): Boolean {
        ensureChannel()
        val runtimePermissionGranted = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!runtimePermissionGranted || !NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            return false
        }
        val channel = context.getSystemService(NotificationManager::class.java)
            .getNotificationChannel(CHANNEL_ID)
        return channel?.importance != NotificationManager.IMPORTANCE_NONE
    }

    fun notificationSettingsIntent(): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .putExtra(Settings.EXTRA_CHANNEL_ID, CHANNEL_ID)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun show(reminder: ProgramReminder): Boolean {
        if (!notificationsEnabled()) return false
        val manager = context.getSystemService(NotificationManager::class.java)
        val openGuide = reminderIntent(reminder, playNow = false)
        val watchNow = reminderIntent(reminder, playNow = true)
        val body = context.getString(R.string.reminder_body, reminder.title, reminder.channelName)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(context.getString(R.string.reminder_title))
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openGuide)
            .addAction(
                android.R.drawable.ic_media_play,
                context.getString(R.string.reminder_watch_now),
                watchNow,
            )
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
            .extend(
                NotificationCompat.TvExtender()
                    .setChannelId(CHANNEL_ID)
                    .setContentIntent(openGuide)
                    .setSuppressShowOverApps(false),
            )
            .build()
        return runCatching {
            manager.notify(reminder.id.hashCode(), notification)
            true
        }.getOrElse { error ->
            Timber.e(error, "Unable to post reminder notification")
            false
        }
    }

    private fun reminderIntent(reminder: ProgramReminder, playNow: Boolean): PendingIntent {
        val destination = if (playNow) "play" else "guide"
        val intent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_REMINDER
            data = Uri.parse("nova://reminder/${Uri.encode(reminder.id)}/$destination")
            putExtra(EXTRA_CHANNEL_ID, reminder.channelId)
            putExtra(EXTRA_PROGRAM_ID, reminder.programId)
            putExtra(EXTRA_PLAY_NOW, playNow)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            context,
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
        private const val CHANNEL_ID = "nova_remind_v2"
    }
}

@AndroidEntryPoint
class ReminderReceiver : BroadcastReceiver() {
    @Inject lateinit var reminders: ReminderRepository

    override fun onReceive(context: Context, intent: Intent?) {
        val id = intent?.getStringExtra(ReminderRepository.KEY_REMINDER_ID).orEmpty()
        if (id.isBlank()) return
        val pending = goAsync()
        val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        receiverScope.launch {
            try {
                reminders.fire(id)
            } finally {
                pending.finish()
                receiverScope.cancel()
            }
        }
    }

    companion object {
        fun intent(context: Context, id: String): Intent =
            Intent(context, ReminderReceiver::class.java)
                .setAction("com.nova.iptv.action.FIRE_REMINDER")
                .setData(Uri.parse("nova://reminder-alarm/${Uri.encode(id)}"))
                .putExtra(ReminderRepository.KEY_REMINDER_ID, id)
    }
}

@HiltWorker
class ReminderWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val reminders: ReminderRepository,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = runCatching {
        val id = inputData.getString(ReminderRepository.KEY_REMINDER_ID).orEmpty()
        require(id.isNotBlank())
        reminders.fire(id)
    }.fold(
        onSuccess = { Result.success() },
        onFailure = {
            Timber.e(it, "Unable to deliver program reminder")
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        },
    )
}
