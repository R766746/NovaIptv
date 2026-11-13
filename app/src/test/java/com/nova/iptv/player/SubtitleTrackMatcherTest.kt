package com.nova.iptv.player

import com.nova.iptv.data.player.SubtitleTrackMatcher
import com.nova.iptv.data.player.TextTrackInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SubtitleTrackMatcherTest {

    private fun track(
        group: Int,
        id: String?,
        label: String? = "Release",
        language: String? = "en",
        supported: Boolean = true,
        selected: Boolean = false,
    ) = TextTrackInfo(group, 0, id, label, language, supported, selected)

    @Test
    fun `finds the side-loaded track by its id, also when Media3 prefixes it`() {
        val tracks = listOf(track(0, "embedded-en"), track(1, "1:vesper-sub-42"))
        assertEquals(1, SubtitleTrackMatcher.find(tracks, "vesper-sub-42", "Release", "en")?.groupIndex)
    }

    @Test
    fun `the id match wins over a track that only shares label and language`() {
        val tracks = listOf(track(0, "embedded-en", label = "Release"), track(1, "vesper-sub-42", label = "Release"))
        assertEquals(1, SubtitleTrackMatcher.find(tracks, "vesper-sub-42", "Release", "en")?.groupIndex)
    }

    @Test
    fun `falls back to label and language when the player reports no or another id`() {
        val noId = listOf(track(0, "embedded-en", label = "English"), track(2, null, label = "Release", language = "en-US"))
        assertEquals(2, SubtitleTrackMatcher.find(noId, "vesper-sub-42", "Release", "en")?.groupIndex)
        val renamed = listOf(track(3, "2:0", label = "Release", language = "en"))
        assertEquals(3, SubtitleTrackMatcher.find(renamed, "vesper-sub-42", "Release", "en")?.groupIndex)
    }

    @Test
    fun `different label or language is not the side-loaded track`() {
        val tracks = listOf(track(0, "embedded", label = "English"), track(1, "x", label = "Release", language = "fr"))
        assertNull(SubtitleTrackMatcher.find(tracks, "vesper-sub-42", "Release", "en"))
    }

    @Test
    fun `an older side-loaded track is not confirmed as the new one`() {
        val tracks = listOf(track(1, "1:vesper-sub-41"), track(2, "1:vesper-sub-420"))
        assertNull(SubtitleTrackMatcher.find(tracks, "vesper-sub-42", "Release", "en"))
    }

    @Test
    fun `reports support and selection as the player does`() {
        val unsupported = track(1, "vesper-sub-42", supported = false)
        assertEquals(false, SubtitleTrackMatcher.find(listOf(unsupported), "vesper-sub-42", "Release", "en")?.supported)
        val selected = track(1, "vesper-sub-42", selected = true)
        assertEquals(true, SubtitleTrackMatcher.find(listOf(selected), "vesper-sub-42", "Release", "en")?.selected)
    }
}
