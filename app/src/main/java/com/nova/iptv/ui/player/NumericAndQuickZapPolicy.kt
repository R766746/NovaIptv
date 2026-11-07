package com.nova.iptv.ui.player

import android.view.KeyEvent

internal object NumericChannelJumpPolicy {
    const val AUTO_COMMIT_DELAY_MS = 1_500L

    fun isCommitKey(keyCode: Int): Boolean =
        keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
            keyCode == KeyEvent.KEYCODE_ENTER ||
            keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER

    fun formatPreviewLabel(digits: String, channelName: String?): String {
        val cleanName = channelName?.trim().orEmpty()
        return if (cleanName.isNotEmpty()) {
            "Ch $digits — $cleanName"
        } else {
            "# $digits"
        }
    }
}

internal object QuickZapEpgMath {
    fun programProgressFraction(nowMs: Long, startMs: Long?, endMs: Long?): Float? {
        if (startMs == null || endMs == null || endMs <= startMs) return null
        val span = (endMs - startMs).toFloat()
        return ((nowMs - startMs).toFloat() / span).coerceIn(0f, 1f)
    }

    fun stepGroupIndex(currentIndex: Int, delta: Int, groupCount: Int): Int {
        if (groupCount <= 0) return 0
        val base = currentIndex.coerceAtLeast(0)
        return (base + delta).mod(groupCount)
    }
}

internal enum class PlayerBackAction {
    CANCEL_ZAP_DIGITS,
    CANCEL_SCRUB,
    DISMISS_QUICK_CONTEXT,
    CLOSE_ARCHIVE,
    DISMISS_QUICK_LIST,
    DISMISS_QUICK_ZAP,
    SHEET_TO_PICTURE,
    SHEET_TO_TOOLS,
    CLOSE_SHEET,
    HIDE_OVERLAY,
}

internal object PlayerBackPolicy {
    fun resolveInternalBack(state: PlayerUiState, subMenu: String?): PlayerBackAction? = when {
        state.zapDigits.isNotBlank() -> PlayerBackAction.CANCEL_ZAP_DIGITS
        state.scrubbing || state.seekHolding -> PlayerBackAction.CANCEL_SCRUB
        state.quickList.contextChannel != null -> PlayerBackAction.DISMISS_QUICK_CONTEXT
        state.quickList.mode == QuickListMode.ARCHIVE -> PlayerBackAction.CLOSE_ARCHIVE
        state.quickList.visible -> PlayerBackAction.DISMISS_QUICK_LIST
        state.quickZapVisible -> PlayerBackAction.DISMISS_QUICK_ZAP
        state.sheet && subMenu in setOf("audio", "video", "sub") -> PlayerBackAction.SHEET_TO_PICTURE
        state.sheet && subMenu == "sleep" -> PlayerBackAction.SHEET_TO_TOOLS
        state.sheet -> PlayerBackAction.CLOSE_SHEET
        state.overlay -> PlayerBackAction.HIDE_OVERLAY
        else -> null
    }
}
