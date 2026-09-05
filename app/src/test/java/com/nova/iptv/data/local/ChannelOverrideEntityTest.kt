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

    @Test
    fun groupChangeKeepsExistingNameAndNormalizesProviderGroup() {
        val original = ChannelOverrideEntity(
            channelId = "channel",
            playlistId = "playlist",
            displayName = "My News",
        )

        val moved = original.withCustomGroup("Provider Group", " Local News ", nowMs = 123L)
        assertEquals("My News", moved.displayName)
        assertEquals("Local News", moved.customGroupName)
        assertEquals(123L, moved.updatedAtMs)

        val restored = moved.withCustomGroup("Provider Group", "Provider Group", nowMs = 456L)
        assertEquals("My News", restored.displayName)
        assertEquals("", restored.customGroupName)
        assertEquals(456L, restored.updatedAtMs)
    }

    @Test
    fun overrideValuesAreCappedForSafeStorageAndDisplay() {
        val original = ChannelOverrideEntity(channelId = "channel", playlistId = "playlist")
        val value = "x".repeat(200)

        assertEquals(120, original.withDisplayName("Provider", value).displayName.length)
        assertEquals(120, original.withCustomGroup("Provider", value).customGroupName.length)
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
