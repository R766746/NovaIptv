package com.nova.iptv

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nova.iptv.data.local.NovaDatabase
import com.nova.iptv.data.local.StorageDiagnostics
import com.nova.iptv.data.local.entity.EpisodeEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Runs the real reader against a file-backed database with the app's schema. */
@RunWith(AndroidJUnit4::class)
class StorageDiagnosticsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    // Its own file: the instrumentation context is the app under test, so nova.db is off limits.
    private val name = "storage-diagnostics-test.db"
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
    fun reportsRowsPagesAndTables() = runBlocking {
        database.episodes().upsertAll(
            (1..3).map { i ->
                EpisodeEntity(
                    id = "e$i",
                    seriesId = "series",
                    season = 1,
                    episode = i,
                    title = "Episode $i",
                    durationMin = 0,
                    description = "",
                    streamUrl = "",
                    progress = 0f,
                )
            },
        )

        val report = StorageDiagnostics(context, database).read()

        assertTrue(report.fileBytes > 0)
        assertTrue(report.pageSize > 0)
        assertTrue(report.pageCount > 0)
        assertTrue(report.freePages in 0..report.pageCount)
        assertTrue(report.journalMode.isNotBlank())
        assertEquals(3L, report.tables.single { it.name == "episodes" }.rows)
        val names = report.tables.map { it.name }
        assertTrue("search indexes are listed under their own name", "vod_fts" in names)
        assertTrue("hidden fts tables are folded into their owner", names.none { it.endsWith("_segments") })
    }
}
