package com.nova.iptv.data.player

/** When to hand a stream to VLC / MX instead of the in-app ExoPlayer. */
object ExternalPlayerPolicy {
    fun shouldHandOff(kind: String, vodOnly: Boolean): Boolean {
        if (!vodOnly) return false
        return kind.equals("MOVIE", true) || kind.equals("SERIES", true)
    }
}
