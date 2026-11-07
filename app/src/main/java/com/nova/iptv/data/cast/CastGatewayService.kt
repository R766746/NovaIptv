package com.nova.iptv.data.cast

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.nova.iptv.R
import dagger.hilt.android.AndroidEntryPoint
import timber.log.Timber
import javax.inject.Inject

/**
 * Keeps the cast gateway alive while the phone screen is off — which is exactly when casting is used.
 *
 * The service is a plain holder for the notification and the "Stop casting" action; the socket itself
 * belongs to [CastStreamGateway]. `mediaPlayback` is used so long live TV / sports casts are not
 * terminated by Android 14+'s 6-hour `dataSync` foreground-service limit.
 */
@AndroidEntryPoint
class CastGatewayService : Service() {

    @Inject lateinit var streams: CastStreamGateway

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            streams.stop()
            stopSelf()
            return START_NOT_STICKY
        }
        val title = intent?.getStringExtra(EXTRA_TITLE).orEmpty()
        val notif = notification(title)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIFICATION_ID, notif)
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int) {
        Timber.w("CastGatewayService foreground timeout (startId=%d); stopping stream", startId)
        streams.stop()
        stopSelf(startId)
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        Timber.w("CastGatewayService foreground timeout (startId=%d, fgsType=%d); stopping stream", startId, fgsType)
        streams.stop()
        stopSelf(startId)
    }

    override fun onDestroy() {
        streams.stop()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun notification(title: String): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, getString(R.string.cast_notification_channel), NotificationManager.IMPORTANCE_LOW),
            )
        }
        val stop = PendingIntent.getService(
            this,
            0,
            Intent(this, CastGatewayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle(getString(R.string.cast_notification_title))
            .setContentText(title.ifBlank { getString(R.string.cast_notification_fallback) })
            .setOngoing(true)
            .addAction(0, getString(R.string.cast_stop), stop)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "cast-gateway"
        private const val NOTIFICATION_ID = 4021
        const val ACTION_STOP = "com.nova.iptv.cast.STOP"
        private const val EXTRA_TITLE = "title"

        fun start(context: Context, title: String) {
            runCatching {
                context.startForegroundService(
                    Intent(context, CastGatewayService::class.java).putExtra(EXTRA_TITLE, title),
                )
            }.onFailure { Timber.w(it, "Unable to start CastGatewayService") }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, CastGatewayService::class.java)) }
        }
    }
}
