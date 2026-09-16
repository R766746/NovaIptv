package com.nova.iptv.core.util

import android.view.KeyEvent
import com.nova.iptv.domain.model.AppSettings
import com.nova.iptv.domain.model.RemoteButtonAction

object RemoteButtonPolicy {
    enum class PressType { SHORT, LONG }

    /**
     * Resolves contextual actions for navigation keys (D-pad, OK, Menu)
     * when the player controls are idle/hidden.
     */
    fun resolveContextualAction(
        keyCode: Int,
        pressType: PressType,
        isLive: Boolean,
        settings: AppSettings,
    ): RemoteButtonAction? = when (keyCode) {
        KeyEvent.KEYCODE_DPAD_CENTER,
        KeyEvent.KEYCODE_ENTER,
        KeyEvent.KEYCODE_NUMPAD_ENTER -> {
            if (pressType == PressType.LONG) settings.remoteOkLongAction
            else settings.remoteOkShortAction
        }
        KeyEvent.KEYCODE_DPAD_UP -> settings.remoteUpAction
        KeyEvent.KEYCODE_DPAD_DOWN -> settings.remoteDownAction
        KeyEvent.KEYCODE_DPAD_LEFT -> {
            if (isLive) settings.remoteLeftLiveAction else settings.remoteLeftVodAction
        }
        KeyEvent.KEYCODE_DPAD_RIGHT -> {
            if (isLive) settings.remoteRightLiveAction else settings.remoteRightVodAction
        }
        KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_INFO -> settings.remoteMenuAction
        else -> null
    }?.takeUnless { it == RemoteButtonAction.NONE }

    fun actionFor(keyCode: Int, settings: AppSettings): RemoteButtonAction? = when (keyCode) {
        KeyEvent.KEYCODE_GUIDE -> RemoteButtonAction.GUIDE
        KeyEvent.KEYCODE_LAST_CHANNEL -> RemoteButtonAction.LAST_CHANNEL
        KeyEvent.KEYCODE_CAPTIONS -> RemoteButtonAction.CAPTIONS
        KeyEvent.KEYCODE_MEDIA_RECORD -> RemoteButtonAction.RECORD
        KeyEvent.KEYCODE_TV_ZOOM_MODE -> RemoteButtonAction.ASPECT
        KeyEvent.KEYCODE_CHANNEL_UP -> RemoteButtonAction.CHANNEL_UP
        KeyEvent.KEYCODE_CHANNEL_DOWN -> RemoteButtonAction.CHANNEL_DOWN
        KeyEvent.KEYCODE_PROG_RED -> settings.remoteRedAction
        KeyEvent.KEYCODE_PROG_GREEN -> settings.remoteGreenAction
        KeyEvent.KEYCODE_PROG_YELLOW -> settings.remoteYellowAction
        KeyEvent.KEYCODE_PROG_BLUE -> settings.remoteBlueAction
        else -> null
    }?.takeUnless { it == RemoteButtonAction.NONE }
}
