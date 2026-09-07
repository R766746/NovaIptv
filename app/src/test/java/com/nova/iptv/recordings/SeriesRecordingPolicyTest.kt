package com.nova.iptv.recordings

import com.nova.iptv.data.recordings.SeriesRecordingPolicy
import com.nova.iptv.domain.model.Program
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeriesRecordingPolicyTest {
    @Test
    fun `match key ignores case punctuation and spacing`() {
        assertEquals("law order svu", SeriesRecordingPolicy.matchKey("  LAW & Order: SVU  "))
        assertTrue(
            SeriesRecordingPolicy.matches(
                SeriesRecordingPolicy.matchKey("Law & Order: SVU"),
                "law and order svu".replace("and", "&"),
            ),
        )
    }

    @Test
    fun `episode suffix variants map to the same series`() {
        val expected = SeriesRecordingPolicy.matchKey("Mystery Road")

        assertTrue(SeriesRecordingPolicy.matches(expected, "Mystery Road S02E03"))
        assertTrue(SeriesRecordingPolicy.matches(expected, "Mystery Road - Season 2 Episode 4: Return"))
        assertTrue(SeriesRecordingPolicy.matches(expected, "Mystery Road 2x05"))
        assertTrue(SeriesRecordingPolicy.matches(expected, "Mystery Road Ep. 6"))
    }

    @Test
    fun `similar shows and regional editions remain distinct`() {
        val officeUs = SeriesRecordingPolicy.matchKey("The Office (US)")

        assertFalse(SeriesRecordingPolicy.matches(officeUs, "The Office (UK)"))
        assertFalse(SeriesRecordingPolicy.matches(SeriesRecordingPolicy.matchKey("FBI"), "FBI International"))
    }

    @Test
    fun `recording title includes available episode metadata once`() {
        val program = Program(
            id = "p1",
            channelId = "c1",
            title = "Mystery Road S02E03",
            startMs = 1_000L,
            endMs = 2_000L,
            episode = "S02E03",
            subTitle = "The Road Home",
        )

        assertEquals(
            "Mystery Road - S02E03 - The Road Home",
            SeriesRecordingPolicy.recordingTitle(program),
        )
    }

    @Test
    fun `rule key scopes the match to one channel`() {
        assertFalse(
            SeriesRecordingPolicy.ruleKey("channel-a", "Evening News") ==
                SeriesRecordingPolicy.ruleKey("channel-b", "Evening News"),
        )
    }

    @Test
    fun `next match skips handled recorded and unrelated programmes`() {
        val programmes = listOf(
            programme("handled", "Mystery Road", 100L),
            programme("unrelated", "Mystery Road Origins", 200L),
            programme("recorded", "Mystery Road S02E02", 300L),
            programme("next", "Mystery Road S02E03", 400L),
        )

        assertEquals(
            "next",
            SeriesRecordingPolicy.nextMatch(
                programs = programmes,
                expectedKey = SeriesRecordingPolicy.matchKey("Mystery Road"),
                afterStartMs = 100L,
                recordedProgramIds = setOf("recorded"),
            )?.id,
        )
    }

    private fun programme(id: String, title: String, startMs: Long) = Program(
        id = id,
        channelId = "channel",
        title = title,
        startMs = startMs,
        endMs = startMs + 50L,
    )
}
