package com.nova.iptv.util

import android.view.KeyEvent
import com.nova.iptv.core.util.RemoteButtonPolicy
import com.nova.iptv.domain.model.AppSettings
import com.nova.iptv.domain.model.RemoteButtonAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RemoteButtonPolicyTest {
    @Test
    fun dedicatedRemoteKeysAlwaysUseTheirNativeActions() {
        val settings = AppSettings(
            remoteGreenAction = RemoteButtonAction.NONE,
            remoteBlueAction = RemoteButtonAction.NONE,
        )

        assertEquals(RemoteButtonAction.GUIDE, RemoteButtonPolicy.actionFor(KeyEvent.KEYCODE_GUIDE, settings))
        assertEquals(
            RemoteButtonAction.LAST_CHANNEL,
            RemoteButtonPolicy.actionFor(KeyEvent.KEYCODE_LAST_CHANNEL, settings),
        )
        assertEquals(RemoteButtonAction.CAPTIONS, RemoteButtonPolicy.actionFor(KeyEvent.KEYCODE_CAPTIONS, settings))
        assertEquals(RemoteButtonAction.RECORD, RemoteButtonPolicy.actionFor(KeyEvent.KEYCODE_MEDIA_RECORD, settings))
        assertEquals(RemoteButtonAction.ASPECT, RemoteButtonPolicy.actionFor(KeyEvent.KEYCODE_TV_ZOOM_MODE, settings))
    }

    @Test
    fun coloredKeysUseUserAssignments() {
        val settings = AppSettings(
            remoteRedAction = RemoteButtonAction.GUIDE,
            remoteGreenAction = RemoteButtonAction.ASPECT,
            remoteYellowAction = RemoteButtonAction.OPTIONS,
            remoteBlueAction = RemoteButtonAction.PICTURE_IN_PICTURE,
        )

        assertEquals(RemoteButtonAction.GUIDE, RemoteButtonPolicy.actionFor(KeyEvent.KEYCODE_PROG_RED, settings))
        assertEquals(RemoteButtonAction.ASPECT, RemoteButtonPolicy.actionFor(KeyEvent.KEYCODE_PROG_GREEN, settings))
        assertEquals(RemoteButtonAction.OPTIONS, RemoteButtonPolicy.actionFor(KeyEvent.KEYCODE_PROG_YELLOW, settings))
        assertEquals(
            RemoteButtonAction.PICTURE_IN_PICTURE,
            RemoteButtonPolicy.actionFor(KeyEvent.KEYCODE_PROG_BLUE, settings),
        )
    }

    @Test
    fun noActionAndUnknownKeysAreIgnored() {
        val settings = AppSettings(remoteRedAction = RemoteButtonAction.NONE)

        assertNull(RemoteButtonPolicy.actionFor(KeyEvent.KEYCODE_PROG_RED, settings))
        assertNull(RemoteButtonPolicy.actionFor(KeyEvent.KEYCODE_UNKNOWN, settings))
    }
}
