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
