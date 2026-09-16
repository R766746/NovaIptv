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
        val channel = Channel(id = "ch-2", playlistId = "p1", number = 20, name = "Sky Sports", groupName = "Sports", streamUrl = "url")
        val override = ChannelOverrideEntity(channelId = "ch-2", playlistId = "p1", customNumber = 1)
        val resolved = override.applyTo(channel)
        assertEquals(1, resolved.number)
    }
}
