package com.nova.iptv.core.util

import java.util.Locale

/**
 * Short, readable duration for Diagnostics: "850 ms", "12.4 s", "7 min 4 s", "7 h 7 min".
 * Raw milliseconds ("25635560 ms") were unreadable for anything longer than a second.
 * Zero or negative means "never measured" and gives an empty string.
 */
object DurationLabel {
    fun format(ms: Long): String {
        if (ms <= 0L) return ""
        if (ms < 1_000L) return "$ms ms"
        if (ms < 60_000L) {
            val tenths = ms / 100L
            return if (tenths % 10L == 0L) "${tenths / 10L} s" else String.format(Locale.US, "%.1f s", tenths / 10.0)
        }
        val totalSec = ms / 1_000L
        val hours = totalSec / 3_600L
        val minutes = (totalSec % 3_600L) / 60L
        val seconds = totalSec % 60L
        return if (hours > 0L) "$hours h $minutes min" else "$minutes min $seconds s"
    }
}
