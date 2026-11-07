package com.nova.iptv.ui.mobile.player

import com.nova.iptv.nav.PlayTarget
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MiniPlayerVisibilityPolicyTest {

    private val sampleLive = PlayTarget.live("ch-1", "ESPN HD")

    @Test
    fun `shows docked mini player across browsing tabs and detail screens`() {
        assertTrue(MiniPlayerVisibilityPolicy.shouldShow(sampleLive, "mobile/home"))
        assertTrue(MiniPlayerVisibilityPolicy.shouldShow(sampleLive, "mobile/live"))
        assertTrue(MiniPlayerVisibilityPolicy.shouldShow(sampleLive, "mobile/movies"))
        assertTrue(MiniPlayerVisibilityPolicy.shouldShow(sampleLive, "mobile/series"))
        assertTrue(MiniPlayerVisibilityPolicy.shouldShow(sampleLive, "mobile/settings"))
        assertTrue(MiniPlayerVisibilityPolicy.shouldShow(sampleLive, "mobile/guide"))
        assertTrue(MiniPlayerVisibilityPolicy.shouldShow(sampleLive, "mobile/detail/{kind}/{id}"))
    }

    @Test
    fun `hides docked mini player on fullscreen player splash onboarding or null target`() {
        assertFalse(MiniPlayerVisibilityPolicy.shouldShow(null, "mobile/home"))
        assertFalse(MiniPlayerVisibilityPolicy.shouldShow(sampleLive, null))
        assertFalse(MiniPlayerVisibilityPolicy.shouldShow(sampleLive, "mobile/player/{targetJson}"))
        assertFalse(MiniPlayerVisibilityPolicy.shouldShow(sampleLive, "mobile/splash"))
        assertFalse(MiniPlayerVisibilityPolicy.shouldShow(sampleLive, "mobile/add_playlist"))
    }
}
