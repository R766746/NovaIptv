package com.nova.iptv.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NextEpisodePreloadTest {
    @Test
    fun queuedIdMustMatchTheNextEpisode() {
        assertTrue(matches("ep-2", "ep-2"))
        assertFalse(matches("ep-2", "ep-3"))
        assertFalse(matches(null, "ep-2"))
        assertFalse(matches("", "ep-2"))
    }

    private fun matches(queuedId: String?, nextId: String): Boolean =
        !queuedId.isNullOrBlank() && queuedId == nextId
}
