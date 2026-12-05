package com.nova.iptv.playlist

import com.nova.iptv.domain.model.ImportProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportProgressTest {
    @Test
    fun savingMessageShowsEachKindCount() {
        val progress = ImportProgress(
            stage = ImportProgress.Stage.SAVING,
            liveDone = 120,
            liveTotal = 800,
            moviesDone = 40,
            moviesTotal = 2100,
            seriesDone = 12,
            seriesTotal = 450,
        )
        assertTrue(progress.hasKindCounts)
        assertEquals("Live channels 120/800  ·  Movies 40/2100  ·  Series 12/450", progress.countsLine())
        assertTrue(progress.userMessage().contains("Live channels 120/800"))
        assertTrue(progress.userMessage().contains("Movies 40/2100"))
        assertTrue(progress.userMessage().contains("Series 12/450"))
    }

    @Test
    fun doneMessageDropsTotals() {
        val progress = ImportProgress(
            stage = ImportProgress.Stage.DONE,
            liveDone = 800,
            liveTotal = 800,
            moviesDone = 2100,
            moviesTotal = 2100,
            seriesDone = 450,
            seriesTotal = 450,
        )
        assertEquals(
            "Update complete  ·  Live channels 800  ·  Movies 2100  ·  Series 450",
            progress.userMessage(),
        )
    }
}
