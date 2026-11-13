package com.nova.iptv.player

import com.nova.iptv.data.player.SideloadTarget
import com.nova.iptv.data.player.SubtitleSessionGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleSessionGuardTest {

    @Test
    fun `a token is current until playback changes`() {
        val guard = SubtitleSessionGuard()
        val movieA = guard.begin("movie-a")
        assertTrue(guard.isCurrent(movieA))
        guard.begin("movie-b")
        assertFalse("search/download for movie A must not reach movie B", guard.isCurrent(movieA))
    }

    @Test
    fun `replaying the same item still invalidates the earlier playback`() {
        val guard = SubtitleSessionGuard()
        val first = guard.begin("movie-a")
        val second = guard.begin("movie-a")
        assertFalse(guard.isCurrent(first))
        assertTrue(guard.isCurrent(second))
    }

    @Test
    fun `next episode invalidates the previous episode's work`() {
        val guard = SubtitleSessionGuard()
        val episode1 = guard.begin("s01e01")
        guard.begin("s01e02")
        assertFalse(guard.isCurrent(episode1))
    }

    @Test
    fun `nothing is current before the first playback`() {
        val guard = SubtitleSessionGuard()
        assertFalse(guard.isCurrent(guard.current()))
    }

    @Test
    fun `attach target must match the playing media item`() {
        assertTrue(SideloadTarget.matches("movie-a", "movie-a"))
        assertFalse(SideloadTarget.matches("movie-b", "movie-a"))
        assertFalse(SideloadTarget.matches(null, "movie-a"))
        assertFalse(SideloadTarget.matches("", ""))
    }
}
