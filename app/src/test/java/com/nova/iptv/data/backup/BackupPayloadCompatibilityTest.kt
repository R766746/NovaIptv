package com.nova.iptv.data.backup

import com.squareup.moshi.Moshi
import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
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
    fun versionFiveRoundTripKeepsHiddenLockedAndRemoteState() {
        val source = BackupPayload(
            channelStates = listOf(
                BackupChannelState("channel", "playlist", hidden = true, locked = true),
            ),
            settings = mapOf("remoteRedAction" to "GUIDE"),
        )

        val restored = requireNotNull(adapter.fromJson(adapter.toJson(source)))
        assertEquals(5, restored.version)
        assertEquals(source.channelStates, restored.channelStates)
        assertEquals("GUIDE", restored.settings["remoteRedAction"])
    }

    @Test
    fun versionFourBackupWithoutRemoteAssignmentsStillLoads() {
        val payload = adapter.fromJson(
            """{"version":4,"playlists":[],"favorites":[],"watchlist":[],"channelOverrides":[],"channelStates":[],"settings":{"theme":"DARK"}}""",
        )

        requireNotNull(payload)
        assertEquals(4, payload.version)
        assertEquals("DARK", payload.settings["theme"])
    }

    @Test
    fun boundedReaderRejectsOversizedBackup() {
        val error = assertThrows(IllegalArgumentException::class.java) {
            ByteArrayInputStream("12345".toByteArray()).readUtf8Limited(4)
        }
        assertEquals("backup_too_large", error.message)
    }

    @Test
    fun boundedReaderAcceptsPayloadAtLimit() {
        assertEquals(
            "12345",
            ByteArrayInputStream("12345".toByteArray()).readUtf8Limited(5),
        )
    }

    @Test
    fun futureBackupVersionIsRejectedBeforeRestore() {
        val error = assertThrows(IllegalArgumentException::class.java) {
            BackupVersionPolicy.requireSupported(BackupManager.CURRENT_BACKUP_VERSION + 1)
        }
        assertEquals("unsupported_backup_version", error.message)
    }

    @Test
    fun exactRestoreEnablesMissingAndDisablesExtraFlags() {
        val changes = BackupReconcilePolicy.exact(
            current = setOf("keep", "remove"),
            desired = setOf("keep", "add"),
        )

        assertEquals(setOf("add"), changes.enable)
        assertEquals(setOf("remove"), changes.disable)
    }
}
