package com.nova.iptv.player

import com.nova.iptv.data.player.PlayerManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DummySubtitleFilterTest {

    @Test
    fun dummySubtitleWithAssetUriIsDetected() {
        assertTrue(PlayerManager.isDummySubtitle(id = "asset:///dummy.srt", label = "None", language = "und"))
        assertTrue(PlayerManager.isDummySubtitle(id = "file:///android_asset/dummy.srt", label = "Sub", language = "en"))
    }

    @Test
    fun dummySubtitleWithNoneAndUndIsDetectedWithoutId() {
        assertTrue(PlayerManager.isDummySubtitle(id = null, label = "None", language = "und"))
    }

    @Test
    fun genuineSubtitleTracksAreNotClassifiedAsDummy() {
        assertFalse(PlayerManager.isDummySubtitle(id = "sub_1", label = "English", language = "en"))
        assertFalse(PlayerManager.isDummySubtitle(id = "sub_2", label = "Español", language = "es"))
        assertFalse(PlayerManager.isDummySubtitle(id = null, label = "Director's Commentary", language = "und"))
        assertFalse(PlayerManager.isDummySubtitle(id = null, label = "None", language = "en"))
        assertFalse(PlayerManager.isDummySubtitle(id = null, label = "English", language = "und"))
    }
}
