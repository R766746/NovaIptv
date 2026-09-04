package com.nova.iptv

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkManager
import com.nova.iptv.data.recordings.ReminderWorker
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReminderWorkerScheduleTest {
    @Test
    fun reminderCanBeScheduledWithoutCrashingTheApp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val programId = "instrumented-reminder-${System.currentTimeMillis()}"
        val workName = "nova-program-reminder:$programId"
        val workManager = WorkManager.getInstance(context)

        try {
            val result = ReminderWorker.schedule(
                context = context,
                programStartMs = System.currentTimeMillis() + TimeUnit.HOURS.toMillis(1),
                title = "Test programme",
                channel = "Test channel",
                channelId = "test-channel",
                programId = programId,
            )

            assertTrue(result.isSuccess)
            val work = workManager.getWorkInfosForUniqueWork(workName).get(10, TimeUnit.SECONDS)
            assertEquals(1, work.size)
        } finally {
            workManager.cancelUniqueWork(workName).result.get(10, TimeUnit.SECONDS)
        }
    }
}
