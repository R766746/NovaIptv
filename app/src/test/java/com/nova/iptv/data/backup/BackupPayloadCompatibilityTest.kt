package com.nova.iptv.data.backup

import com.squareup.moshi.Moshi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupPayloadCompatibilityTest {
    private val adapter = Moshi.Builder().build().adapter(BackupPayload::class.java)

    @Test
    fun versionThreeBackupWithoutChannelStatesStillLoads() {
        val payload = adapter.fromJson(
            """{"version":3,"playlists":[],"favorites":[],"watchlist":[],"channelOverrides":[],"settings":{}}""",
        )

        requireNotNull(payload)
        assertTrue(payload.channelStates.isEmpty())
    }

    @Test
    fun versionFourRoundTripKeepsHiddenAndLockedState() {
        val source = BackupPayload(
            channelStates = listOf(
                BackupChannelState("channel", "playlist", hidden = true, locked = true),
            ),
        )

        val restored = requireNotNull(adapter.fromJson(adapter.toJson(source)))
        assertEquals(4, restored.version)
        assertEquals(source.channelStates, restored.channelStates)
    }
}
