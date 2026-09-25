package com.nova.iptv.nav

import org.junit.Assert.assertEquals
import org.junit.Test

class BackDecisionTest {

    @Test
    fun `add playlist as first screen goes home instead of asking to exit`() {
        // Fresh install: Splash is popped when Add Playlist opens, so there is no previous entry.
        assertEquals(
            BackDecision.GO_HOME,
            backDecision(Routes.AddPlaylist, hasPreviousBackStackEntry = false),
        )
        // The registered route carries the optional mode argument.
        assertEquals(
            BackDecision.GO_HOME,
            backDecision("addPlaylist?mode=mobile", hasPreviousBackStackEntry = false),
        )
    }

    @Test
    fun `add playlist opened from another screen pops back`() {
        assertEquals(
            BackDecision.GO_HOME,
            backDecision(Routes.AddPlaylist, hasPreviousBackStackEntry = true),
        )
    }

    @Test
    fun `home still asks before exiting`() {
        assertEquals(BackDecision.EXIT_APP, backDecision(Routes.Home, hasPreviousBackStackEntry = false))
        assertEquals(BackDecision.EXIT_APP, backDecision(Routes.HomeFavorites, hasPreviousBackStackEntry = false))
        assertEquals(BackDecision.EXIT_APP, backDecision(Routes.Splash, hasPreviousBackStackEntry = true))
    }

    @Test
    fun `player pops back and never exits from the back handler`() {
        assertEquals(BackDecision.POP_BACK_STACK, backDecision("player/xyz", hasPreviousBackStackEntry = false))
    }

    @Test
    fun `other screens pop when they can and exit when they cannot`() {
        assertEquals(BackDecision.POP_BACK_STACK, backDecision(Routes.Settings, hasPreviousBackStackEntry = true))
        assertEquals(BackDecision.EXIT_APP, backDecision(Routes.Settings, hasPreviousBackStackEntry = false))
    }

    @Test
    fun `unknown route falls back to exit confirmation`() {
        assertEquals(BackDecision.EXIT_APP, backDecision(null, hasPreviousBackStackEntry = false))
    }
}
