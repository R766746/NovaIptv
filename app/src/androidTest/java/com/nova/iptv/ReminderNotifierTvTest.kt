package com.nova.iptv

import android.app.NotificationManager
import androidx.core.app.NotificationCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nova.iptv.data.recordings.ReminderNotifier
import com.nova.iptv.domain.model.ProgramReminder
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReminderNotifierTvTest {
    @Test
    fun postedReminderIsAvailableOnTvAndMayShowOverApps() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val manager = context.getSystemService(NotificationManager::class.java)
        val reminder = ProgramReminder(
            id = "tv-notification-test",
            channelId = "channel-1",
            programId = "program-1",
            title = "Test programme",
            channelName = "Test channel",
            startMs = System.currentTimeMillis() + 120_000L,
            notifyAtMs = System.currentTimeMillis(),
        )
        val notificationId = reminder.id.hashCode()

        try {
            assertTrue(ReminderNotifier(context).show(reminder))
            val posted = manager.activeNotifications.firstOrNull { it.id == notificationId }
            assertNotNull(posted)
            val tv = NotificationCompat.TvExtender(posted!!.notification)
            assertTrue(tv.isAvailableOnTv)
            assertFalse(tv.isSuppressShowOverApps)
            assertNotNull(tv.contentIntent)
        } finally {
            manager.cancel(notificationId)
        }
    }
}
