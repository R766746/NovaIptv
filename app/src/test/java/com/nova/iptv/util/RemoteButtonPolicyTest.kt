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
    fun contextualActionsRespectPressTypeAndLiveContext() {
        val settings = AppSettings(
            remoteOkShortAction = RemoteButtonAction.SHOW_CONTROLS,
            remoteOkLongAction = RemoteButtonAction.QUICK_CHANNEL_LIST,
            remoteUpAction = RemoteButtonAction.CHANNEL_UP,
            remoteDownAction = RemoteButtonAction.CHANNEL_DOWN,
            remoteLeftLiveAction = RemoteButtonAction.LAST_CHANNEL,
            remoteRightLiveAction = RemoteButtonAction.QUICK_CHANNEL_LIST,
            remoteLeftVodAction = RemoteButtonAction.SEEK_BACKWARD,
            remoteRightVodAction = RemoteButtonAction.SEEK_FORWARD,
            remoteMenuAction = RemoteButtonAction.OPTIONS,
        )

        // OK Short vs Long
        assertEquals(
            RemoteButtonAction.SHOW_CONTROLS,
            RemoteButtonPolicy.resolveContextualAction(
                KeyEvent.KEYCODE_DPAD_CENTER,
                RemoteButtonPolicy.PressType.SHORT,
                isLive = true,
                settings,
            ),
        )
        assertEquals(
            RemoteButtonAction.QUICK_CHANNEL_LIST,
            RemoteButtonPolicy.resolveContextualAction(
                KeyEvent.KEYCODE_DPAD_CENTER,
                RemoteButtonPolicy.PressType.LONG,
                isLive = true,
                settings,
            ),
        )
        assertEquals(
            RemoteButtonAction.QUICK_CHANNEL_LIST,
            RemoteButtonPolicy.resolveContextualAction(
                KeyEvent.KEYCODE_ENTER,
                RemoteButtonPolicy.PressType.LONG,
                isLive = false,
                settings,
            ),
        )

        // Up & Down
        assertEquals(
            RemoteButtonAction.CHANNEL_UP,
            RemoteButtonPolicy.resolveContextualAction(
                KeyEvent.KEYCODE_DPAD_UP,
                RemoteButtonPolicy.PressType.SHORT,
                isLive = true,
                settings,
            ),
        )
        assertEquals(
            RemoteButtonAction.CHANNEL_DOWN,
            RemoteButtonPolicy.resolveContextualAction(
                KeyEvent.KEYCODE_DPAD_DOWN,
                RemoteButtonPolicy.PressType.SHORT,
                isLive = true,
                settings,
            ),
        )

        // Left / Right (Live vs VOD)
        assertEquals(
            RemoteButtonAction.LAST_CHANNEL,
            RemoteButtonPolicy.resolveContextualAction(
                KeyEvent.KEYCODE_DPAD_LEFT,
                RemoteButtonPolicy.PressType.SHORT,
                isLive = true,
                settings,
            ),
        )
        assertEquals(
            RemoteButtonAction.SEEK_BACKWARD,
            RemoteButtonPolicy.resolveContextualAction(
                KeyEvent.KEYCODE_DPAD_LEFT,
                RemoteButtonPolicy.PressType.SHORT,
                isLive = false,
                settings,
            ),
        )
        assertEquals(
            RemoteButtonAction.QUICK_CHANNEL_LIST,
            RemoteButtonPolicy.resolveContextualAction(
                KeyEvent.KEYCODE_DPAD_RIGHT,
                RemoteButtonPolicy.PressType.SHORT,
                isLive = true,
                settings,
            ),
        )
        assertEquals(
            RemoteButtonAction.SEEK_FORWARD,
            RemoteButtonPolicy.resolveContextualAction(
                KeyEvent.KEYCODE_DPAD_RIGHT,
                RemoteButtonPolicy.PressType.SHORT,
                isLive = false,
                settings,
            ),
        )

        // Menu / Info
        assertEquals(
            RemoteButtonAction.OPTIONS,
            RemoteButtonPolicy.resolveContextualAction(
                KeyEvent.KEYCODE_MENU,
                RemoteButtonPolicy.PressType.SHORT,
                isLive = true,
                settings,
            ),
        )
        assertEquals(
            RemoteButtonAction.OPTIONS,
            RemoteButtonPolicy.resolveContextualAction(
                KeyEvent.KEYCODE_INFO,
                RemoteButtonPolicy.PressType.SHORT,
                isLive = false,
                settings,
            ),
        )
    }

    @Test
    fun noActionAndUnknownKeysAreIgnored() {
        val settings = AppSettings(
            remoteRedAction = RemoteButtonAction.NONE,
            remoteOkShortAction = RemoteButtonAction.NONE,
        )

        assertNull(RemoteButtonPolicy.actionFor(KeyEvent.KEYCODE_PROG_RED, settings))
        assertNull(RemoteButtonPolicy.actionFor(KeyEvent.KEYCODE_UNKNOWN, settings))
        assertNull(
            RemoteButtonPolicy.resolveContextualAction(
                KeyEvent.KEYCODE_DPAD_CENTER,
                RemoteButtonPolicy.PressType.SHORT,
                isLive = true,
                settings,
            ),
        )
    }
}
