package com.nova.iptv.playlist

import com.nova.iptv.data.local.entity.ChannelEntity
import com.nova.iptv.data.local.entity.ChannelOverrideEntity
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.ChannelEditorItem
import com.nova.iptv.domain.model.VirtualGroup
import com.nova.iptv.domain.model.VirtualGroupChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChannelNumberAndVirtualGroupTest {

    @Test
    fun channelOverrideAppliesCustomNumber() {
        val original = Channel(
            id = "ch-101",
            playlistId = "p1",
            number = 101,
            name = "Sky News",
            groupName = "News",
            streamUrl = "https://example.com/stream.m3u8",
        )

        val override = ChannelOverrideEntity(
            channelId = "ch-101",
            playlistId = "p1",
            customNumber = 1,
        )

        val resolved = override.applyTo(original)
        assertEquals(1, resolved.number)
        assertEquals("Sky News", resolved.name)
        assertEquals("News", resolved.groupName)
    }

    @Test
    fun channelOverrideNullPreservesOriginalNumber() {
        val original = Channel(
            id = "ch-102",
            playlistId = "p1",
            number = 42,
            name = "BBC One",
            groupName = "General",
            streamUrl = "https://example.com/bbc.m3u8",
        )

        val override = ChannelOverrideEntity(
            channelId = "ch-102",
            playlistId = "p1",
            displayName = "BBC 1 HD",
            customNumber = null,
        )

        val resolved = override.applyTo(original)
        assertEquals(42, resolved.number)
        assertEquals("BBC 1 HD", resolved.name)
    }

    @Test
    fun channelOverrideWithCustomNumberHelper() {
        val initial = ChannelOverrideEntity(
            channelId = "ch-103",
            playlistId = "p1",
            displayName = "Custom",
        )

        val updated = initial.withCustomNumber(providerNumber = 100, value = 99)
        assertEquals(99, updated.customNumber)
        assertEquals("Custom", updated.displayName)

        // When custom number equals provider number, it resets to null
        val cleared = updated.withCustomNumber(providerNumber = 100, value = 100)
        assertNull(cleared.customNumber)

        val explicitNull = updated.withCustomNumber(providerNumber = 100, value = null)
        assertNull(explicitNull.customNumber)
    }

    @Test
    fun channelEditorItemTracksProviderNumberAndOverrideFlag() {
        val channel = Channel(
            id = "ch-104",
            playlistId = "p1",
            number = 5,
            name = "CNN",
            groupName = "News",
            streamUrl = "https://example.com/cnn.m3u8",
        )

        val itemOverridden = ChannelEditorItem(
            channel = channel,
            providerName = "CNN News",
            providerGroupName = "News",
            providerNumber = 200,
            nameOverridden = true,
            groupOverridden = false,
            numberOverridden = true,
        )
        assertTrue(itemOverridden.numberOverridden)
        assertEquals(5, itemOverridden.channel.number)
        assertEquals(200, itemOverridden.providerNumber)

        val itemDefault = ChannelEditorItem(
            channel = channel.copy(number = 200),
            providerName = "CNN News",
            providerGroupName = "News",
            providerNumber = 200,
            nameOverridden = false,
            groupOverridden = false,
            numberOverridden = false,
        )
        assertFalse(itemDefault.numberOverridden)
        assertEquals(itemDefault.providerNumber, itemDefault.channel.number)
    }

    @Test
    fun virtualGroupAndVirtualGroupChannelModels() {
        val group = VirtualGroup(
            id = "vg:sports",
            name = "Favorite Sports",
            sortOrder = 1,
            channelCount = 5,
            createdAtMs = 123456789L,
        )
        assertEquals("vg:sports", group.id)
        assertEquals("Favorite Sports", group.name)
        assertEquals(5, group.channelCount)

        val item = VirtualGroupChannel(
            groupId = "vg:sports",
            channelId = "ch-espn",
            playlistId = "p1",
            position = 1,
            addedAtMs = 123456789L,
        )
        assertEquals("vg:sports", item.groupId)
        assertEquals("ch-espn", item.channelId)
        assertEquals(1, item.position)
    }

    @Test
    fun virtualGroupPrefixDistinguishesVirtualFromCatalogGroups() {
        val virtualId = "vg-sports"
        val quickGroupId = "v:$virtualId"
        val catalogGroupId = "g:News"

        assertTrue(quickGroupId.startsWith("v:"))
        assertFalse(quickGroupId.startsWith("g:"))
        assertEquals("vg-sports", quickGroupId.removePrefix("v:"))

        assertTrue(catalogGroupId.startsWith("g:"))
        assertFalse(catalogGroupId.startsWith("v:"))
        assertEquals("News", catalogGroupId.removePrefix("g:"))
    }

    @Test
    fun guideGroupsCombineVirtualAndCatalogGroupsWithPriority() {
        val catalogGroups = listOf("Entertainment", "News", "Sports")
        val virtualGroups = listOf(
            VirtualGroup("vg1", "My Sports", 0, 5, 100L),
            VirtualGroup("vg2", "Late Night", 1, 3, 200L),
        )

        val combinedGroups = buildList {
            virtualGroups.forEach { add("v:${it.id}") }
            addAll(catalogGroups)
        }

        // Virtual groups are placed before catalog groups
        assertEquals(listOf("v:vg1", "v:vg2", "Entertainment", "News", "Sports"), combinedGroups)

        // Resolving display names for guide chips
        val displayNames = combinedGroups.map { group ->
            if (group.startsWith("v:")) {
                val vgId = group.removePrefix("v:")
                virtualGroups.find { it.id == vgId }?.name ?: group
            } else {
                group
            }
        }
        assertEquals(listOf("My Sports", "Late Night", "Entertainment", "News", "Sports"), displayNames)
    }
}
