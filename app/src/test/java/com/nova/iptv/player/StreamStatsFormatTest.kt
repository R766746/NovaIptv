package com.nova.iptv.player

import com.nova.iptv.data.player.StreamStats
import com.nova.iptv.data.player.StreamStatsFormat
import com.nova.iptv.data.player.TrackLanguages
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamStatsFormatTest {
    @Test
    fun `video line lists what is known`() {
        val s = StreamStats(width = 1920, height = 1080, frameRate = 50f, videoMime = "video/avc", videoBitrate = 6_200_000)
        assertEquals("1920×1080 · 50 fps · H.264 · 6.2 Mbps", StreamStatsFormat.video(s))
    }

    @Test
    fun `fractional frame rates keep two decimals and unknowns are left out`() {
        val s = StreamStats(width = 3840, height = 2160, frameRate = 23.976f, videoCodecs = "hvc1.2.4.L153")
        assertEquals("3840×2160 · 23.98 fps · HEVC", StreamStatsFormat.video(s))
        assertEquals("", StreamStatsFormat.video(StreamStats()))
    }

    @Test
    fun `audio line names codec channels and language`() {
        val s = StreamStats(audioMime = "audio/mp4a-latm", audioChannels = 6, audioLanguage = "eng")
        assertEquals("AAC · 5.1 · English", StreamStatsFormat.audio(s, Locale.ENGLISH))
        assertEquals("E-AC-3 · Stereo", StreamStatsFormat.audio(StreamStats(audioMime = "audio/eac3", audioChannels = 2, audioLanguage = "und"), Locale.ENGLISH))
        assertEquals("Hindi", StreamStatsFormat.language("hi", Locale.ENGLISH))
        assertEquals("XQZ", StreamStatsFormat.language("xqz", Locale.ENGLISH))
    }

    @Test
    fun `bitrate and buffer formatting`() {
        assertEquals("640 kbps", StreamStatsFormat.bitrate(640_000))
        assertEquals(null, StreamStatsFormat.bitrate(-1))
        assertEquals("2.5 s", StreamStatsFormat.buffer(2_500))
    }

    @Test
    fun `language choices start with the default and label in the given locale`() {
        assertEquals("", TrackLanguages.choices.first())
        assertTrue("hi" in TrackLanguages.codes && "ta" in TrackLanguages.codes)
        assertEquals("Hindi", TrackLanguages.label("hi", Locale.ENGLISH))
        assertEquals("", TrackLanguages.label(""))
    }
}
