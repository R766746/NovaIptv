package com.nova.iptv.data.local

import com.nova.iptv.data.local.entity.ChannelOverrideEntity
import com.nova.iptv.domain.model.Channel
import org.junit.Assert.assertEquals
import org.junit.Test

class ChannelOverrideEntityTest {
    @Test
    fun nonBlankOverridesReplaceOnlyUserFacingMetadata() {
        val channel = channel()
        val resolved = ChannelOverrideEntity(
            channelId = channel.id,
            playlistId = channel.playlistId,
            displayName = "My News",
            customGroupName = "My Group",
        ).applyTo(channel)

        assertEquals("My News", resolved.name)
        assertEquals("My Group", resolved.groupName)
        assertEquals(channel.streamUrl, resolved.streamUrl)
        assertEquals(channel.epgId, resolved.epgId)
    }

    @Test
    fun blankOverridesRestoreProviderMetadata() {
        val channel = channel()
        val resolved = ChannelOverrideEntity(
            channelId = channel.id,
            playlistId = channel.playlistId,
        ).applyTo(channel)

        assertEquals(channel, resolved)
    }

    private fun channel() = Channel(
        id = "channel",
        playlistId = "playlist",
        number = 12,
        name = "Provider News",
        groupName = "Provider Group",
        streamUrl = "https://example.test/live.m3u8",
        epgId = "news.example",
    )
}
