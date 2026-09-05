package com.nova.iptv.core.util

import android.view.KeyEvent
import com.nova.iptv.domain.model.AppSettings
import com.nova.iptv.domain.model.RemoteButtonAction

/** Maps Android TV hardware keys without coupling their actions to the UI. */
object RemoteButtonPolicy {
    fun actionFor(keyCode: Int, settings: AppSettings): RemoteButtonAction? = when (keyCode) {
        KeyEvent.KEYCODE_GUIDE -> RemoteButtonAction.GUIDE
        KeyEvent.KEYCODE_LAST_CHANNEL -> RemoteButtonAction.LAST_CHANNEL
        KeyEvent.KEYCODE_CAPTIONS -> RemoteButtonAction.CAPTIONS
        KeyEvent.KEYCODE_MEDIA_RECORD -> RemoteButtonAction.RECORD
        KeyEvent.KEYCODE_TV_ZOOM_MODE -> RemoteButtonAction.ASPECT
        KeyEvent.KEYCODE_PROG_RED -> settings.remoteRedAction
        KeyEvent.KEYCODE_PROG_GREEN -> settings.remoteGreenAction
        KeyEvent.KEYCODE_PROG_YELLOW -> settings.remoteYellowAction
        KeyEvent.KEYCODE_PROG_BLUE -> settings.remoteBlueAction
        else -> null
    }?.takeUnless { it == RemoteButtonAction.NONE }
}
