package com.nova.iptv.data.playlist

import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.PlaylistType
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistRefreshPolicyTest {
    private val now = TimeUnit.DAYS.toMillis(10)

    @Test
    fun `disabled sources never become due`() {
        assertFalse(PlaylistRefreshPolicy.isDue(playlist(autoUpdate = false, lastUpdate = 0L), now))
        assertFalse(PlaylistRefreshPolicy.isDue(playlist(lastUpdate = 0L).copy(enabled = false), now))
    }

    @Test
    fun `source without a successful update is due`() {
        assertTrue(PlaylistRefreshPolicy.isDue(playlist(lastUpdate = 0L), now))
    }

    @Test
    fun `source refreshes only after its own interval`() {
        val twelveHours = TimeUnit.HOURS.toMillis(12)
        val source = playlist(lastUpdate = now - twelveHours + 1, intervalHours = 12)

        assertFalse(PlaylistRefreshPolicy.isDue(source, now))
        assertTrue(PlaylistRefreshPolicy.isDue(source, now + 1))
    }

    @Test
    fun `invalid interval is safely clamped to one hour`() {
        val source = playlist(lastUpdate = now - TimeUnit.HOURS.toMillis(1), intervalHours = 0)

        assertTrue(PlaylistRefreshPolicy.isDue(source, now))
    }

    @Test
    fun `local and remote coordinators select only their source types`() {
        val remote = playlist(lastUpdate = 0L)
        val local = remote.copy(type = PlaylistType.FILE)

        assertTrue(PlaylistRefreshPolicy.matchesScope(remote, PlaylistRefreshScope.REMOTE))
        assertFalse(PlaylistRefreshPolicy.matchesScope(remote, PlaylistRefreshScope.LOCAL))
        assertTrue(PlaylistRefreshPolicy.matchesScope(local, PlaylistRefreshScope.LOCAL))
        assertFalse(PlaylistRefreshPolicy.matchesScope(local, PlaylistRefreshScope.REMOTE))
    }

    @Test
    fun `failures retry twice and then stop`() {
        assertTrue(PlaylistRefreshPolicy.shouldRetry(failureCount = 1, runAttemptCount = 0))
        assertTrue(PlaylistRefreshPolicy.shouldRetry(failureCount = 1, runAttemptCount = 1))
        assertFalse(PlaylistRefreshPolicy.shouldRetry(failureCount = 1, runAttemptCount = 2))
        assertFalse(PlaylistRefreshPolicy.shouldRetry(failureCount = 0, runAttemptCount = 0))
    }

    @Test
    fun `startup retry forces only sources without a newer successful update`() {
        val requestedAt = now

        assertTrue(
            PlaylistRefreshPolicy.isForcedForAttempt(
                force = true,
                runAttemptCount = 0,
                lastUpdate = requestedAt + 1,
                forceRequestedAt = requestedAt,
            ),
        )
        assertTrue(
            PlaylistRefreshPolicy.isForcedForAttempt(
                force = true,
                runAttemptCount = 1,
                lastUpdate = requestedAt - 1,
                forceRequestedAt = requestedAt,
            ),
        )
        assertFalse(
            PlaylistRefreshPolicy.isForcedForAttempt(
                force = true,
                runAttemptCount = 1,
                lastUpdate = requestedAt + 1,
                forceRequestedAt = requestedAt,
            ),
        )
    }

    @Test
    fun `refresh preserves user-managed source settings`() {
        val existing = playlist(lastUpdate = now, intervalHours = 48).copy(
            referrer = "https://referrer.test",
            enabled = false,
            sortOrder = 3,
        )
        val imported = playlist(lastUpdate = 0L, intervalHours = 12).copy(
            name = "Updated provider name",
            url = "https://new.test/list",
        )

        val preserved = PlaylistImportSettingsPolicy.preserve(imported, existing)

        assertFalse(preserved.enabled)
        assertTrue(preserved.autoUpdate)
        assertEquals(48, preserved.updateIntervalHours)
        assertEquals(3, preserved.sortOrder)
        assertEquals("https://referrer.test", preserved.referrer)
        assertEquals("Updated provider name", preserved.name)
        assertEquals("https://new.test/list", preserved.url)
    }

    @Test
    fun `resync keeps a custom user agent and guide url for xtream sources`() {
        val existing = playlist(lastUpdate = now).copy(
            type = PlaylistType.XTREAM,
            url = "https://portal.test:8080",
            userAgent = "CustomPlayer/1.0",
            epgUrl = "https://guide.test/xmltv.xml",
        )
        // Exactly what importXtream() writes back: the provider portal root and its own guide URL.
        val imported = existing.copy(
            userAgent = Playlist.DEFAULT_UA,
            epgUrl = XtreamUrls.xmltvStored("https://portal.test:8080"),
        )

        val preserved = PlaylistImportSettingsPolicy.preserve(imported, existing)

        assertEquals("CustomPlayer/1.0", preserved.userAgent)
        assertEquals("https://guide.test/xmltv.xml", preserved.epgUrl)
    }

    @Test
    fun `resync follows the provider when nothing was customised`() {
        val existing = playlist(lastUpdate = now).copy(
            type = PlaylistType.XTREAM,
            url = "https://portal.test:8080",
        )
        val providerGuide = XtreamUrls.xmltvStored("https://portal.test:8080")
        val imported = existing.copy(epgUrl = providerGuide)

        val preserved = PlaylistImportSettingsPolicy.preserve(imported, existing)

        assertEquals(Playlist.DEFAULT_UA, preserved.userAgent)
        assertEquals(providerGuide, preserved.epgUrl)
    }

    @Test
    fun `a user agent discovered in an m3u header still applies`() {
        val existing = playlist(lastUpdate = now).copy(
            userAgent = "CustomPlayer/1.0",
            epgUrl = "https://guide.test/xmltv.xml",
        )
        val imported = existing.copy(userAgent = "ProviderPlayer/2.0")

        val preserved = PlaylistImportSettingsPolicy.preserve(imported, existing)

        assertEquals("ProviderPlayer/2.0", preserved.userAgent)
        assertEquals("https://guide.test/xmltv.xml", preserved.epgUrl)
    }

    private fun playlist(
        autoUpdate: Boolean = true,
        lastUpdate: Long,
        intervalHours: Int = 12,
    ) = Playlist(
        id = "source",
        name = "Source",
        type = PlaylistType.M3U,
        autoUpdate = autoUpdate,
        lastUpdate = lastUpdate,
        updateIntervalHours = intervalHours,
    )
}
