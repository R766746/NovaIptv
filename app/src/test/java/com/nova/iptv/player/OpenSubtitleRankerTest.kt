package com.nova.iptv.player

import com.nova.iptv.data.player.OnlineSubtitleHit
import com.nova.iptv.data.player.OpenSubtitleRanker
import com.nova.iptv.data.remote.OsAttributes
import com.nova.iptv.data.remote.OsFile
import com.nova.iptv.data.remote.OsSubtitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenSubtitleRankerTest {
    @Test
    fun prefersHigherDownloadCount() {
        val hits = listOf(
            OnlineSubtitleHit(1, "en", "a", 10),
            OnlineSubtitleHit(2, "en", "b", 90),
            OnlineSubtitleHit(3, "en", "c", 40),
        )
        assertEquals(2, OpenSubtitleRanker.pickBest(hits)?.fileId)
    }

    @Test
    fun dropsMachineTranslatedAndMissingFiles() {
        val raw = listOf(
            OsSubtitle(attributes = OsAttributes(language = "en", downloadCount = 9, machineTranslated = true, files = listOf(OsFile(1, "a.srt")))),
            OsSubtitle(attributes = OsAttributes(language = "en", downloadCount = 3, files = emptyList())),
            OsSubtitle(attributes = OsAttributes(language = "en", downloadCount = 12, release = "Official.en.srt", files = listOf(OsFile(7, "Official.en.srt")))),
        )
        val hits = OpenSubtitleRanker.toHits(raw, "en")
        assertEquals(1, hits.size)
        assertEquals(7, hits.first().fileId)
        assertTrue(hits.first().label.contains("Official"))
    }
}
