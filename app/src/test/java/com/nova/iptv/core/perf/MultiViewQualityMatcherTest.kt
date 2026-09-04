package com.nova.iptv.core.perf

import com.nova.iptv.domain.model.Channel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MultiViewQualityMatcherTest {
    @Test
    fun fourKSelectionPrefersMatchingHdSibling() {
        val selected = channel("1", "US | Sports One 4K", epgId = "sports.one")
        val candidates = listOf(
            selected,
            channel("2", "US: Sports One FHD", epgId = "sports.one"),
            channel("3", "US - Sports One HD", epgId = "sports.one"),
            channel("4", "US | Other Sports HD"),
        )

        assertEquals("3", MultiViewQualityMatcher.bestAlternative(selected, candidates)?.id)
    }

    @Test
    fun ordinaryChannelIsNotSilentlyReplaced() {
        val selected = channel("1", "News HD")
        assertNull(MultiViewQualityMatcher.bestAlternative(selected, listOf(selected, channel("2", "News SD"))))
    }

    @Test
    fun similarButDifferentChannelIsRejected() {
        val selected = channel("1", "Movie Action 4K")
        assertNull(
            MultiViewQualityMatcher.bestAlternative(
                selected,
                listOf(selected, channel("2", "Movie Comedy HD")),
            ),
        )
    }

    @Test
    fun searchUsesLongestStableNameToken() {
        assertEquals("sports", MultiViewQualityMatcher.searchToken("US | Sports One 4K HEVC"))
    }

    @Test
    fun providerFrameRateSuffixesDoNotPreventMatching() {
        val selected = channel("1", "Sports One UHD50 HEVC")
        val alternative = channel("2", "Sports One HD50 H265")
        assertEquals("2", MultiViewQualityMatcher.bestAlternative(selected, listOf(selected, alternative))?.id)
    }

    private fun channel(id: String, name: String, epgId: String = "") = Channel(
        id = id,
        playlistId = "playlist",
        number = id.toInt(),
        name = name,
        groupName = "group",
        streamUrl = "https://example.test/$id.ts",
        epgId = epgId,
    )
}
