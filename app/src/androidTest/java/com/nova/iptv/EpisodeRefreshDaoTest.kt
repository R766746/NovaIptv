package com.nova.iptv

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nova.iptv.data.local.NovaDatabase
import com.nova.iptv.data.local.entity.EpisodeEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EpisodeRefreshDaoTest {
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
    fun exactReplacementRemovesMissingEpisodesAndPreservesProgress() = runBlocking {
        database.episodes().upsertAll(
            listOf(
                episode("kept", "series", progress = 0.65f),
                episode("removed", "series", progress = 0.25f),
            ),
        )

        database.episodes().replaceSeriesEpisodes(
            "series",
            listOf(episode("kept", "series", title = "Updated", progress = 0f)),
        )

        val rows = database.episodes().bySeries("series")
        assertEquals(listOf("kept"), rows.map { it.id })
        assertEquals("Updated", rows.single().title)
        assertEquals(0.65f, rows.single().progress)
    }

    @Test
    fun successfulEmptyReplacementClearsStaleEpisodes() = runBlocking {
        database.episodes().upsertAll(listOf(episode("old", "series")))

        database.episodes().replaceSeriesEpisodes("series", emptyList())

        assertEquals(emptyList<EpisodeEntity>(), database.episodes().bySeries("series"))
    }

    @Test
    fun removedSeriesCleanupDoesNotTouchRetainedSeries() = runBlocking {
        database.episodes().upsertAll(
            listOf(
                episode("one-ep", "one"),
                episode("two-ep", "two"),
            ),
        )

        database.episodes().deleteForSeriesIds(listOf("two"))

        assertEquals(listOf("one-ep"), database.episodes().bySeries("one").map { it.id })
        assertEquals(emptyList<EpisodeEntity>(), database.episodes().bySeries("two"))
    }

    private fun episode(
        id: String,
        seriesId: String,
        title: String = id,
        progress: Float = 0f,
    ) = EpisodeEntity(
        id = id,
        seriesId = seriesId,
        season = 1,
        episode = 1,
        title = title,
        durationMin = 45,
        description = "",
        streamUrl = "https://example.test/$id.m3u8",
        progress = progress,
    )
}
