package com.nova.iptv.data.epg

import com.nova.iptv.core.util.TimeFmt

/** Parse Xtream short-EPG timestamps, which come as epoch seconds, epoch ms, or XMLTV/ISO text. */
object XtreamEpgTime {
    fun parse(timestamp: String?, xmltvOrIso: String? = null): Long {
        parseOne(timestamp).takeIf { it > 0L }?.let { return it }
        return parseOne(xmltvOrIso)
    }

    private fun parseOne(raw: String?): Long {
        val ts = raw?.trim().orEmpty()
        if (ts.isEmpty()) return 0L
        val n = ts.toLongOrNull()
        if (n != null && n > 0L) {
            return if (n < 10_000_000_000L) n * 1000L else n
        }
        return xmltvMillis(ts)
    }

    private fun xmltvMillis(raw: String): Long {
        if (raw.isEmpty()) return 0L
        TimeFmt.xmltvToEpoch(raw).takeIf { it > 0L }?.let { return it }
        val digits = raw.filter { it.isDigit() }
        return if (digits.length >= 14) TimeFmt.xmltvToEpoch(digits.take(14)) else 0L
    }
}
