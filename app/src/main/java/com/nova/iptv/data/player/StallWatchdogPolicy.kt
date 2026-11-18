package com.nova.iptv.data.player

object StallWatchdogPolicy {
    fun shouldRun(hasMain: Boolean, hasPreview: Boolean): Boolean = hasMain || hasPreview
}
