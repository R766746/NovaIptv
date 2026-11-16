package com.nova.iptv.core.util

import java.util.Locale
import kotlin.math.roundToInt

/**
 * One way to show a title's rating everywhere: one decimal at most ("6.8", "7"), and nothing at
 * all when the provider sends no rating, zero, or text that is not a number. Providers and TMDB
 * send "0", "", "6.841" or "N/A"; a "★ 0" badge reads as a terrible score rather than "unknown".
 */
object RatingFormat {
    fun label(raw: String?): String {
        val value = raw?.trim()?.replace(',', '.')?.toDoubleOrNull() ?: return ""
        if (value.isNaN() || value <= 0.0) return ""
        val tenths = (value * 10).roundToInt()
        if (tenths <= 0) return ""
        return if (tenths % 10 == 0) (tenths / 10).toString() else String.format(Locale.US, "%.1f", tenths / 10.0)
    }
}
