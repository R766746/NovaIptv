package com.nova.iptv

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nova.iptv.data.local.NovaDatabase
import com.nova.iptv.data.local.entity.RecordingEntity
import com.nova.iptv.domain.model.RecordingFailureReason
import com.nova.iptv.domain.model.RecordingStatus
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecordingLifecycleDaoTest {
    private lateinit var database: NovaDatabase

    @Before
    fun openDatabase() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            NovaDatabase::class.java,
        ).build()
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun lateProgressCannotReviveCompletedRecording() = runBlocking {
        database.recordings().upsert(recording())
        assertEquals(1, database.recordings().updateProgressIfActive("rec", "RECORDING", FILE_URI, 100L, 2_000L))
        assertEquals(
            1,
            database.recordings().finishIfActive(
                "rec",
                "COMPLETED",
                FILE_URI,
                100L,
                RecordingFailureReason.NONE.name,
                0L,
            ),
        )

        assertEquals(0, database.recordings().updateProgressIfActive("rec", "RECORDING", FILE_URI, 200L, 3_000L))
        val row = database.recordings().byId("rec")!!
        assertEquals(RecordingStatus.COMPLETED.name, row.status)
        assertEquals(100L, row.bytes)
    }

    @Test
    fun completionCannotRecreateCancelledRow() = runBlocking {
        database.recordings().upsert(recording(status = RecordingStatus.RECORDING))
        database.recordings().delete("rec")

        assertEquals(
            0,
            database.recordings().finishIfActive(
                "rec",
                "COMPLETED",
                FILE_URI,
                100L,
                RecordingFailureReason.NONE.name,
                0L,
            ),
        )
        assertNull(database.recordings().byId("rec"))
    }

    @Test
    fun progressHeartbeatIsPersistedWhileRecordingRemainsActive() = runBlocking {
        database.recordings().upsert(recording(status = RecordingStatus.RECORDING))

        assertEquals(
            1,
            database.recordings().updateProgressIfActive("rec", "RECORDING", FILE_URI, 250L, 9_000L),
        )

        val row = database.recordings().byId("rec")!!
        assertEquals(RecordingStatus.RECORDING.name, row.status)
        assertEquals(250L, row.bytes)
        assertEquals(9_000L, row.lastProgressAtMs)
    }

    @Test
    fun missingCompletedOutputCanBeRestoredAfterStorageReturns() = runBlocking {
        database.recordings().upsert(recording(status = RecordingStatus.COMPLETED))
        assertEquals(1, database.recordings().markOutputMissingIfCompleted("rec", 5_000L))
        assertEquals(RecordingFailureReason.OUTPUT_MISSING.name, database.recordings().byId("rec")!!.failureReason)

        assertEquals(1, database.recordings().restoreCompletedIfOutputReturns("rec", 150L))
        val restored = database.recordings().byId("rec")!!
        assertEquals(RecordingStatus.COMPLETED.name, restored.status)
        assertEquals(RecordingFailureReason.NONE.name, restored.failureReason)
        assertEquals(150L, restored.bytes)
    }

    private fun recording(status: RecordingStatus = RecordingStatus.SCHEDULED) = RecordingEntity(
        id = "rec",
        title = "News",
        channelId = "channel",
        programId = "program",
        startMs = 1_000L,
        endMs = 10_000L,
        status = status.name,
        fileUri = FILE_URI,
        bytes = 0L,
    )

    companion object {
        private const val FILE_URI = "file:///recording.ts"
    }
}
