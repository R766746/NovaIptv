package com.nova.iptv.core.util

import java.util.Calendar
import java.util.TimeZone

/**
 * Provider release / air dates arrive as unix seconds, `yyyy-MM-dd`,
 * `dd-MM-yyyy`, or a bare year. Full calendar dates become [releaseMs];
 * year-only stays as the existing `year` field.
 */
object ReleaseDates {
    private val utc: TimeZone = TimeZone.getTimeZone("UTC")
    private val dayFirst = Regex("""^(\d{1,2})[./-](\d{1,2})[./-]((?:19|20)\d{2})(?:[ T].*)?$""")
    private val yearFirst = Regex("""^((?:19|20)\d{2})[./-](\d{1,2})[./-](\d{1,2})(?:[ T].*)?$""")
    private val compact = Regex("""^((?:19|20)\d{2})(\d{2})(\d{2})$""")
    private val yearOnly = Regex("""^\s*((?:19|20)\d{2})\s*$""")

    fun parse(raw: String?): Long {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty() || value == "0" || value.equals("null", true)) return 0L
        ArtworkTitle.parseProviderTimestamp(value).takeIf { it > 0L }?.let { return startOfUtcDay(it) }
        dayFirst.matchEntire(value)?.let { m ->
            return utcDate(m.groupValues[3].toInt(), m.groupValues[2].toInt(), m.groupValues[1].toInt())
        }
        yearFirst.matchEntire(value)?.let { m ->
            return utcDate(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
        }
        compact.matchEntire(value)?.let { m ->
            return utcDate(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
        }
        return 0L
    }

    fun yearOf(raw: String?): Int {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return 0
        yearOnly.matchEntire(value)?.let { return it.groupValues[1].toInt() }
        parse(value).takeIf { it > 0L }?.let { ms ->
            return Calendar.getInstance(utc).apply { timeInMillis = ms }.get(Calendar.YEAR)
        }
        return value.take(4).toIntOrNull()?.takeIf { it in 1900..2100 }
            ?: ArtworkTitle.yearOf(value)
            ?: 0
    }

    fun first(vararg raw: String?): Long {
        for (value in raw) {
            val ms = parse(value)
            if (ms > 0L) return ms
        }
        return 0L
    }

    fun label(releaseMs: Long, year: Int, nowMs: Long = System.currentTimeMillis()): String {
        if (releaseMs > 0L) {
            val date = TimeFmt.day(releaseMs)
            val upcoming = releaseMs > nowMs + 18 * 60 * 60 * 1000L
            return if (upcoming) "Upcoming · $date" else date
        }
        return if (year > 0) year.toString() else ""
    }

    private fun utcDate(year: Int, month: Int, day: Int): Long {
        if (year !in 1900..2100 || month !in 1..12 || day !in 1..31) return 0L
        return runCatching {
            val cal = Calendar.getInstance(utc).apply {
                isLenient = false
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, month - 1)
                set(Calendar.DAY_OF_MONTH, day)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            cal.timeInMillis
        }.getOrDefault(0L)
    }

    private fun startOfUtcDay(ms: Long): Long {
        val cal = Calendar.getInstance(utc).apply { timeInMillis = ms }
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }
}
