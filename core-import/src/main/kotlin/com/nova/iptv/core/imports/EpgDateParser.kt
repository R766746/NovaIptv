package com.nova.iptv.core.imports

import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** Pure utility for parsing EPG date formats. */
object EpgDateParser {
    private val utc: TimeZone = TimeZone.getTimeZone("UTC")
    private val xmltvFmt = SimpleDateFormat("yyyyMMddHHmmss", Locale.US).apply { timeZone = utc }

    fun xmltvToEpoch(raw: String): Long {
        val cleaned = raw.trim()
        if (cleaned.length < 14) return 0L
        val body = cleaned.substring(0, 14)
        val tzPart = cleaned.substring(14).trim()
        val tz = when {
            tzPart.isEmpty() -> utc
            tzPart.startsWith("+") || tzPart.startsWith("-") -> {
                val sign = if (tzPart.startsWith("-")) -1 else 1
                val digits = tzPart.drop(1).filter { it.isDigit() }.padEnd(4, '0')
                val hours = digits.take(2).toIntOrNull() ?: 0
                val mins = digits.drop(2).take(2).toIntOrNull() ?: 0
                TimeZone.getTimeZone("GMT${if (sign < 0) "-" else "+"}${String.format("%02d", hours)}:${String.format("%02d", mins)}")
            }
            else -> utc
        }
        return try {
            xmltvFmt.timeZone = tz
            xmltvFmt.parse(body)?.time ?: 0L
        } catch (_: Exception) { 0L }
    }
}
