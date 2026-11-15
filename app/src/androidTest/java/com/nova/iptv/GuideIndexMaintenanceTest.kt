package com.nova.iptv

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nova.iptv.data.local.DatabaseMaintenance
import com.nova.iptv.data.local.NovaDatabase
import com.nova.iptv.data.local.StorageDiagnostics
import com.nova.iptv.data.local.entity.ProgramEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Reproduces the guide search index bloat (every refresh replaces every programme) and checks the
 * maintenance step merges it back without losing search results.
 */
@RunWith(AndroidJUnit4::class)
class GuideIndexMaintenanceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    // Its own file: the instrumentation context is the app under test, so nova.db is off limits.
    private val name = "guide-index-maintenance-test.db"
    private lateinit var database: NovaDatabase

    @Before
    fun openDatabase() {
        context.deleteDatabase(name)
        database = Room.databaseBuilder(context, NovaDatabase::class.java, name).build()
    }

    @After
    fun closeDatabase() {
        database.close()
        context.deleteDatabase(name)
    }

    @Test
    fun repeatedRefreshesBloatTheIndexAndMaintenanceMergesIt() = runBlocking {
        repeat(REFRESHES) { refresh -> database.programs().upsertAll(guide(syncToken = "sync$refresh")) }
        val bloated = programIndexBytes()

        val optimized = DatabaseMaintenance(database).afterGuideIngest()
        val merged = programIndexBytes()

        // The main file only shrinks after a WAL checkpoint, so the index size is what is asserted.
        assertEquals(listOf(DatabaseMaintenance.PROGRAM_FTS), optimized)
        assertTrue("index should shrink a lot: $bloated -> $merged", merged * 3 < bloated)
        assertEquals(PROGRAMS, database.programs().count())
        val hits = database.programs().searchTitles("Evening*", fromMs = 0, toMs = Long.MAX_VALUE, limit = 5_000)
        assertEquals(PROGRAMS / 10, hits.size)
    }

    private suspend fun programIndexBytes(): Long =
        StorageDiagnostics(context, database).read().tables.single { it.name == "program_fts" }.bytes ?: 0L

    private fun guide(syncToken: String) = (0 until PROGRAMS).map { i ->
        ProgramEntity(
            id = "xmltv:src:ch${i % 50}:$i",
            channelId = "ch${i % 50}",
            title = if (i % 10 == 0) "Evening News $i" else "Programme number $i",
            description = "A long enough description for programme $i so the index has real content",
            category = "",
            startMs = i * 1_800_000L,
            endMs = (i + 1) * 1_800_000L,
            catchup = false,
            sourceId = "src",
            syncToken = syncToken,
        )
    }

    private companion object {
        const val PROGRAMS = 2_000
        const val REFRESHES = 10
    }
}
