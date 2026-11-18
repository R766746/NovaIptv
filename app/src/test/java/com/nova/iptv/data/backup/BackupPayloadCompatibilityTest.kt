package com.nova.iptv.data.backup

import com.nova.iptv.data.local.PendingPlaylistRestoreFlags
import com.nova.iptv.data.local.PendingRestoreFlagsCodec
import com.nova.iptv.domain.model.AppSettings
import com.nova.iptv.domain.model.PlaylistType
import com.nova.iptv.domain.model.ThemeName
import com.squareup.moshi.Moshi
import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun currentRoundTripKeepsHiddenLockedAndRemoteState() {
        val source = BackupPayload(
            channelStates = listOf(
                BackupChannelState("channel", "playlist", hidden = true, locked = true),
            ),
            settings = mapOf("remoteRedAction" to "GUIDE"),
        )

        val restored = requireNotNull(adapter.fromJson(adapter.toJson(source)))
        assertEquals(8, restored.version)
        assertEquals(source.channelStates, restored.channelStates)
        assertEquals("GUIDE", restored.settings["remoteRedAction"])
    }

    @Test
    fun versionSevenBackupWithoutCustomizationsLoadsWithDefaults() {
        val payload = adapter.fromJson(
            """{"version":7,"playlists":[],"favorites":[],"watchlist":[],"channelOverrides":[{"channelId":"c1","playlistId":"p1","displayName":"Name","customGroupName":"Group"}],"channelStates":[],"settings":{}}""",
        )

        requireNotNull(payload)
        assertEquals(7, payload.version)
        val override = payload.channelOverrides.single()
        assertEquals(null, override.customNumber)
        assertTrue(payload.channelPositions.isEmpty())
        assertTrue(payload.virtualGroups.isEmpty())
    }

    @Test
    fun versionEightRoundTripPreservesCustomNumbersPositionsAndVirtualGroups() {
        val source = BackupPayload(
            version = 8,
            channelOverrides = listOf(
                BackupChannelOverride(
                    channelId = "c1",
                    playlistId = "p1",
                    displayName = "Custom Name",
                    customGroupName = "Favorites",
                    customNumber = 42,
                ),
            ),
            channelPositions = listOf(
                BackupChannelPosition(
                    playlistId = "p1",
                    groupName = "Favorites",
                    channelId = "c1",
                    position = 1,
                ),
            ),
            virtualGroups = listOf(
                BackupVirtualGroup(
                    id = "vg1",
                    name = "My Sports",
                    sortOrder = 1,
                    channels = listOf(
                        BackupVirtualGroupChannel(
                            channelId = "c1",
                            playlistId = "p1",
                            position = 1,
                        ),
                    ),
                ),
            ),
        )

        val restored = requireNotNull(adapter.fromJson(adapter.toJson(source)))
        assertEquals(8, restored.version)
        assertEquals(42, restored.channelOverrides.single().customNumber)
        assertEquals(source.channelPositions, restored.channelPositions)
        assertEquals(source.virtualGroups, restored.virtualGroups)
    }

    @Test
    fun `version five playlist defaults to enabled automatic source`() {
        val payload = adapter.fromJson(
            """{"version":5,"playlists":[{"id":"p","name":"P","type":"M3U","url":"https://example.test/list","username":"","password":null,"epgUrl":"","userAgent":"ua"}],"favorites":[],"watchlist":[],"channelOverrides":[],"channelStates":[],"settings":{}}""",
        )

        val source = requireNotNull(payload).playlists.single()
        assertTrue(source.enabled)
        assertTrue(source.autoUpdate)
        assertEquals(12, source.updateIntervalHours)
        assertEquals(Int.MAX_VALUE, source.sortOrder)
    }

    @Test
    fun `version six backup defaults to no combined libraries`() {
        val payload = adapter.fromJson(
            """{"version":6,"playlists":[],"favorites":[],"watchlist":[],"channelOverrides":[],"channelStates":[],"settings":{}}""",
        )

        assertTrue(requireNotNull(payload).libraries.isEmpty())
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

    @Test
    fun additiveRestoreNeverDisablesExistingFlags() {
        val changes = BackupReconcilePolicy.additive(
            current = setOf("keep", "shouldNotRemove"),
            desired = setOf("keep", "add"),
        )

        assertEquals(setOf("add"), changes.enable)
        assertTrue(changes.disable.isEmpty())
    }

    @Test
    fun credentialPreCheckCoversXtreamOneStreamAndStalker() {
        assertTrue(
            BackupRestorePolicy.requiresCredentials(
                type = PlaylistType.XTREAM,
                inlinePassword = null,
                vaultPassword = "",
                vaultMac = "",
                username = "alice",
            ),
        )
        assertTrue(
            BackupRestorePolicy.requiresCredentials(
                type = PlaylistType.ONE_STREAM,
                inlinePassword = null,
                vaultPassword = "",
                vaultMac = "",
                username = "alice",
            ),
        )
        assertTrue(
            BackupRestorePolicy.requiresCredentials(
                type = PlaylistType.STALKER,
                inlinePassword = null,
                vaultPassword = "",
                vaultMac = "",
                username = "",
            ),
        )
        assertFalse(
            BackupRestorePolicy.requiresCredentials(
                type = PlaylistType.ONE_STREAM,
                inlinePassword = null,
                vaultPassword = "stored-secret",
                vaultMac = "",
                username = "alice",
            ),
        )
        assertFalse(
            BackupRestorePolicy.requiresCredentials(
                type = PlaylistType.STALKER,
                inlinePassword = null,
                vaultPassword = "",
                vaultMac = "00:1A:79:AA:BB:CC",
                username = "",
            ),
        )
        assertFalse(
            BackupRestorePolicy.requiresCredentials(
                type = PlaylistType.M3U,
                inlinePassword = null,
                vaultPassword = "",
                vaultMac = "",
                username = "",
            ),
        )
    }

    @Test
    fun pendingRestoreFlagsPartitionAndCodecRoundTripLosslessly() {
        val payload = BackupPayload(
            version = 8,
            playlists = listOf(
                BackupPlaylist("xt1", "Main Xtream", "XTREAM", "http://xt.test", "alice", null, "", ""),
                BackupPlaylist("stk1", "Portal", "STALKER", "http://stk.test", "", null, "", ""),
            ),
            favorites = listOf("xt1:live:101", "stk1:stk:7", "m3u1:abc"),
            watchlist = listOf("xt1:vod:500", "xt1:series:900"),
            channelStates = listOf(
                BackupChannelState("xt1:live:102", "xt1", hidden = true, locked = false),
                BackupChannelState("stk1:stk:8", "stk1", hidden = false, locked = true),
            ),
        )

        val partitioned = BackupRestorePolicy.buildPendingFlags(
            payload = payload,
            unsyncedPlaylistIds = setOf("xt1", "stk1"),
        )
        val encoded = PendingRestoreFlagsCodec.encode(partitioned)
        val decoded = PendingRestoreFlagsCodec.decode(encoded)

        assertEquals(
            PendingPlaylistRestoreFlags(
                favoriteChannelIds = setOf("xt1:live:101"),
                hiddenChannelIds = setOf("xt1:live:102"),
                lockedChannelIds = emptySet(),
                watchlistVodIds = setOf("xt1:vod:500", "xt1:series:900"),
            ),
            decoded["xt1"],
        )
        assertEquals(
            PendingPlaylistRestoreFlags(
                favoriteChannelIds = setOf("stk1:stk:7"),
                hiddenChannelIds = emptySet(),
                lockedChannelIds = setOf("stk1:stk:8"),
                watchlistVodIds = emptySet(),
            ),
            decoded["stk1"],
        )
    }

    @Test
    fun settingsExportIncludesSettingsSchemaVersionAndExcludesDeviceStateAndSecrets() {
        val s = AppSettings(
            theme = ThemeName.DARK,
            recTreeUri = "content://com.android.externalstorage.documents/tree/primary%3ARecordings",
            parentalPinHash = "secret_hash",
            parentalPinSalt = "secret_salt",
            tmdbKey = "tmdb_secret",
            omdbKey = "omdb_secret",
            openSubtitlesKey = "os_key",
            openSubtitlesUser = "os_user",
            openSubtitlesPassword = "os_password",
        )
        val map = BackupManager.buildSettingsMap(s)
        assertEquals("1", map["settingsSchemaVersion"])
        assertEquals("DARK", map["theme"])
        assertFalse("recTreeUri must not be exported", map.containsKey("recTreeUri"))
        assertFalse("parentalPinHash must not be exported", map.containsKey("parentalPinHash"))
        assertFalse("parentalPinSalt must not be exported", map.containsKey("parentalPinSalt"))
        assertFalse("tmdbKey must not be exported", map.containsKey("tmdbKey"))
        assertFalse("omdbKey must not be exported", map.containsKey("omdbKey"))
        assertFalse("openSubtitlesKey must not be exported", map.containsKey("openSubtitlesKey"))
        assertFalse("openSubtitlesUser must not be exported", map.containsKey("openSubtitlesUser"))
        assertFalse("openSubtitlesPassword must not be exported", map.containsKey("openSubtitlesPassword"))
    }

    @Test
    fun legacyBackupWithoutSettingsSchemaVersionRestoresGracefully() {
        val json = """{"version":8,"playlists":[],"favorites":[],"watchlist":[],"channelOverrides":[],"channelStates":[],"settings":{"theme":"CINEMA"}}"""
        val payload = adapter.fromJson(json)
        requireNotNull(payload)
        assertEquals(8, payload.version)
        assertEquals(1, payload.settingsSchemaVersion)
        assertEquals("CINEMA", payload.settings["theme"])
        assertEquals(1, BackupSettingsPolicy.resolveSchemaVersion(payload))
    }

    @Test
    fun backupPayloadRoundTripPreservesSettingsSchemaVersion() {
        val source = BackupPayload(
            version = 8,
            settingsSchemaVersion = 1,
            settings = mapOf("settingsSchemaVersion" to "1", "theme" to "CINEMA"),
        )
        val json = adapter.toJson(source)
        val restored = requireNotNull(adapter.fromJson(json))
        assertEquals(1, restored.settingsSchemaVersion)
        assertEquals("1", restored.settings["settingsSchemaVersion"])
        assertEquals(1, BackupSettingsPolicy.resolveSchemaVersion(restored))
    }
}
