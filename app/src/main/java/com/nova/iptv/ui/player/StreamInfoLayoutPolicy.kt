package com.nova.iptv.ui.player

object StreamInfoLayoutPolicy {
    const val DEFAULT_END_PADDING_DP = 24
    const val SHEET_OPEN_END_PADDING_DP = 324

    fun endPaddingDp(sheetVisible: Boolean): Int =
        if (sheetVisible) SHEET_OPEN_END_PADDING_DP else DEFAULT_END_PADDING_DP
}
