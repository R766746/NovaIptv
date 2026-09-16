package com.nova.iptv.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderAccountParserTest {
    @Test
    fun mapsCommonXtreamAccountFields() {
        val status = ProviderAccountParser.fromAuth(
            playlistId = "playlist-1",
            auth = XtreamAuth(
                userInfo = XtreamUserInfo(
                    status = "Active",
                    auth = 1,
                    expDate = "1800000000",
                    maxConnections = "4",
                    activeConnections = "2",
                    isTrial = "0",
                    allowedOutputFormats = listOf("m3u8", "ts", "m3u8", " "),
                ),
                serverInfo = XtreamServerInfo(timezone = "America/New_York"),
            ),
            latencyMs = 123L,
            checkedAtMs = 1_000L,
        )

        assertEquals("playlist-1", status.playlistId)
        assertEquals("Active", status.accountStatus)
        assertEquals(1_800_000_000_000L, status.expiresAtMs)
        assertEquals(4, status.maxConnections)
        assertEquals(2, status.activeConnections)
        assertFalse(status.trial!!)
        assertEquals(listOf("m3u8", "ts"), status.allowedFormats)
        assertEquals("America/New_York", status.serverTimezone)
        assertEquals(123L, status.latencyMs)
    }

    @Test
    fun missingAndInvalidLimitsRemainUnknown() {
        val status = ProviderAccountParser.fromAuth(
            playlistId = "playlist-2",
            auth = XtreamAuth(
                userInfo = XtreamUserInfo(
                    auth = 1,
                    maxConnections = "0",
                    activeConnections = "-1",
                    isTrial = "yes",
                ),
            ),
            latencyMs = 0L,
            checkedAtMs = 2_000L,
        )

        assertEquals("Active", status.accountStatus)
        assertNull(status.maxConnections)
        assertNull(status.activeConnections)
        assertTrue(status.trial!!)
        assertNull(ProviderAccountParser.positiveInt("not-a-number"))
    }

    @Test
    fun providerTextFieldsCannotEchoCredentialsOrUrls() {
        val status = ProviderAccountParser.fromAuth(
            playlistId = "playlist-3",
            auth = XtreamAuth(
                userInfo = XtreamUserInfo(
                    status = "password=s3cret at https://example.test/player_api.php",
                    auth = 0,
                    allowedOutputFormats = listOf("m3u8", "token=abc123", "https://secret"),
                ),
                serverInfo = XtreamServerInfo(
                    timezone = "https://example.test/?username=alice&password=s3cret",
                ),
            ),
            latencyMs = 1L,
            checkedAtMs = 3_000L,
        )

        assertEquals("Unknown", status.accountStatus)
        assertEquals(listOf("m3u8"), status.allowedFormats)
        assertEquals("", status.serverTimezone)
    }

    @Test
    fun parsesStalkerEpochAndFormattedExpiryDates() {
        val epochMs = ProviderAccountParser.parseStalkerExpiry("1800000000")
        assertEquals(1_800_000_000_000L, epochMs)

        val dateMs = ProviderAccountParser.parseStalkerExpiry("2026-10-31 12:00:00")
        assertNotNull(dateMs)

        assertNull(ProviderAccountParser.parseStalkerExpiry("0"))
        assertNull(ProviderAccountParser.parseStalkerExpiry("Never"))
        assertNull(ProviderAccountParser.parseStalkerExpiry(null))
    }

    @Test
    fun mapsStalkerProfileToAccountStatus() {
        val status = ProviderAccountParser.fromStalker(
            playlistId = "stalker-1",
            profile = com.nova.iptv.data.playlist.stalker.StalkerProfileJs(
                id = "99",
                login = "00:1A:79:00:11:22",
                status = "1",
                expireBillingDate = "1900000000",
            ),
            latencyMs = 45L,
            checkedAtMs = 1_000_000L,
        )

        assertEquals("stalker-1", status.playlistId)
        assertEquals("Active", status.accountStatus)
        assertEquals(1_900_000_000_000L, status.expiresAtMs)
        assertEquals(1, status.maxConnections)
        assertEquals(45L, status.latencyMs)
        assertFalse(status.isExpired)
    }

    @Test
    fun expiredStalkerAccountReturnsExpiredStatus() {
        val status = ProviderAccountParser.fromStalker(
            playlistId = "stalker-2",
            profile = com.nova.iptv.data.playlist.stalker.StalkerProfileJs(
                login = "00:1A:79:AA:BB:CC",
                status = "1",
                expireBillingDate = "1000",
            ),
            latencyMs = 50L,
            checkedAtMs = 1_000_000_000_000L,
        )

        assertEquals("Expired", status.accountStatus)
        assertTrue(status.isExpired)
    }
}
