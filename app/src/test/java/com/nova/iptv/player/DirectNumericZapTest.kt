package com.nova.iptv.player

import com.nova.iptv.data.local.entity.ChannelOverrideEntity
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.ui.guide.appendDigitBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DirectNumericZapTest {

    @Test
    fun digitBufferAccumulatesDigitsUpToMax() {
        var buffer = ""
        buffer = appendDigitBuffer(buffer, 1)
        assertEquals("1", buffer)
        buffer = appendDigitBuffer(buffer, 0)
        assertEquals("10", buffer)
        buffer = appendDigitBuffer(buffer, 5)
        assertEquals("105", buffer)
        buffer = appendDigitBuffer(buffer, 9)
        assertEquals("1059", buffer)
        // Exceeding 4 digits clamps to 4
        buffer = appendDigitBuffer(buffer, 8)
        assertEquals("1059", buffer)
    }

    @Test
    fun candidateChannelResolutionMatchesProviderAndCustomNumbers() {
        val channels = listOf(
            Channel(
                id = "ch-1",
                playlistId = "p1",
                number = 10,
                name = "BBC One",
                groupName = "UK",
                streamUrl = "https://example.com/1",
            ),
            Channel(
                id = "ch-2",
                playlistId = "p1",
                number = 20,
                name = "Sky Sports Main Event",
                groupName = "Sports",
                streamUrl = "https://example.com/2",
            ),
        )

        // Match BBC One by number 10
        val match1 = channels.firstOrNull { it.number == 10 }
        assertEquals("BBC One", match1?.name)

        // Apply custom number override: move Sky Sports to number 1
        val override = ChannelOverrideEntity(channelId = "ch-2", playlistId = "p1", customNumber = 1)
        val resolvedChannels = channels.map { if (it.id == override.channelId) override.applyTo(it) else it }

        // Matching number 1 finds Sky Sports with custom number
        val matchCustom = resolvedChannels.firstOrNull { it.number == 1 }
        assertEquals("Sky Sports Main Event", matchCustom?.name)
        assertEquals(1, matchCustom?.number)

        // Matching unknown number returns null
        val matchMissing = resolvedChannels.firstOrNull { it.number == 999 }
        assertNull(matchMissing)
    }
}
