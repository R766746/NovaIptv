package com.nova.iptv

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nova.iptv.data.local.NovaDatabase
import com.nova.iptv.data.recordings.ReminderNotifier
import com.nova.iptv.data.recordings.ReminderRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class ReminderWorkerScheduleTest {
    @Test
    fun reminderIsPersistedBeforeItsTriggerIsScheduled() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, NovaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repository = ReminderRepository(database, ReminderNotifier(context), context)
        val programId = "instrumented-reminder-${System.currentTimeMillis()}"

        try {
            val result = repository.schedule(
                programStartMs = System.currentTimeMillis() + TimeUnit.HOURS.toMillis(1),
                title = "Test programme",
                channelName = "Test channel",
                channelId = "test-channel",
                programId = programId,
            )

            assertTrue(result.isSuccess)
            val stored = database.reminders().byId(programId)
            assertEquals("Test programme", stored?.title)
            assertEquals("Test channel", stored?.channelName)
        } finally {
            repository.cancel(programId)
            database.close()
        }
    }
}
