package com.nova.iptv.core.imports

import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Pure utility for parsing EPG date formats. Thread-safe. */
object EpgDateParser {
    private val BODY_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmmss")

    fun xmltvToEpoch(raw: String): Long {
        val cleaned = raw.trim()
        if (cleaned.length < 14) return 0L
        val body = cleaned.substring(0, 14)
        val tzPart = cleaned.substring(14).trim()
        val offset = when {
            tzPart.isEmpty() || tzPart.equals("Z", ignoreCase = true) || tzPart.equals("UTC", ignoreCase = true) -> ZoneOffset.UTC
            tzPart.startsWith("+") || tzPart.startsWith("-") -> {
                val sign = if (tzPart.startsWith("-")) -1 else 1
                val digits = tzPart.drop(1).filter { it.isDigit() }.padEnd(4, '0')
                val hours = digits.take(2).toIntOrNull() ?: 0
                val mins = digits.drop(2).take(2).toIntOrNull() ?: 0
                val totalSeconds = sign * (hours * 3600 + mins * 60)
                try {
                    ZoneOffset.ofTotalSeconds(totalSeconds)
                } catch (_: Exception) {
                    ZoneOffset.UTC
                }
            }
            else -> ZoneOffset.UTC
        }
        return try {
            val ldt = LocalDateTime.parse(body, BODY_FORMATTER)
            ldt.toInstant(offset).toEpochMilli()
        } catch (_: Exception) {
            0L
        }
    }
}
