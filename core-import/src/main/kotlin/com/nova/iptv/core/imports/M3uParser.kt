package com.nova.iptv.core.imports

import okio.BufferedSource
import okio.buffer
import okio.source
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** Pure, streaming M3U parser. It returns import DTOs and has no Android/UI dependency. */
data class ParsedM3u(
    val channels: List<ParsedChannel>,
    val vod: List<ParsedVod>,
    val headerUserAgent: String = "",
    val headerEpgUrl: String = "",
    val headerReferrer: String = "",
)

data class ParsedChannel(
    val id: String,
    val playlistId: String,
    val number: Int,
    val name: String,
    val groupName: String,
    val logoUrl: String,
    val logoText: String,
    val logoColor: Int,
    val streamUrl: String,
    val epgId: String,
    val catchup: Boolean,
    val catchupDays: Int,
    val catchupSource: String,
    val timeshift: String,
    val userAgent: String,
    val referrer: String,
)

data class ParsedVod(
    val id: String,
    val playlistId: String,
    val kind: ParsedVodKind,
    val title: String,
    val year: Int,
    val posterUrl: String,
    val streamUrl: String,
    val genre: String,
    val addedMs: Long,
    val releaseMs: Long,
)

enum class ParsedVodKind { MOVIE, SERIES }

data class ExtInf(val duration: Double, val attrs: Map<String, String>, val name: String)

object M3uParser {
    private val attrRegex = Regex("""([\w-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s,]+))""")

    fun parse(input: InputStream, playlistId: String, onProgress: (parsed: Int) -> Unit = {}, isActive: () -> Boolean = { true }): ParsedM3u =
        input.source().buffer().use { parse(it, playlistId, onProgress, isActive) }

    fun parse(source: BufferedSource, playlistId: String, onProgress: (parsed: Int) -> Unit = {}, isActive: () -> Boolean = { true }): ParsedM3u {
        val channels = ArrayList<ParsedChannel>(256)
        val vod = ArrayList<ParsedVod>(64)
        var headerUa = ""; var headerEpg = ""; var headerRef = ""
        var pending: ExtInf? = null; var pendingUa = ""; var pendingRef = ""; var pendingGroup = ""
        var count = 0; var nextNumber = 1
        var lines = 0
        while (!source.exhausted()) {
            if (++lines % 500 == 0 && !isActive()) break
            val raw = source.readUtf8Line() ?: break
            val line = raw.trim().removePrefix("\uFEFF").trim()
            if (line.isEmpty()) continue
            when {
                line.startsWith("#EXTM3U", true) -> {
                    val attrs = parseAttrs(line.substring(7))
                    headerUa = attrs["user-agent"].orEmpty()
                    headerEpg = attrs["url-tvg"] ?: attrs["x-tvg-url"] ?: attrs["tvg-url"].orEmpty()
                    headerRef = attrs["http-referrer"] ?: attrs["referrer"] ?: attrs["http-referer"].orEmpty()
                }
                line.startsWith("#EXTINF", true) -> {
                    val parsed = parseExtInf(line)
                    pending = if (parsed.attrs["group-title"].isNullOrBlank() && pendingGroup.isNotBlank()) parsed.copy(attrs = parsed.attrs + ("group-title" to pendingGroup)) else parsed
                    pendingGroup = ""
                }
                line.startsWith("#EXTVLCOPT:", true) -> {
                    val body = line.substringAfter(':')
                    when {
                        body.startsWith("http-user-agent=", true) -> pendingUa = body.substringAfter('=')
                        body.startsWith("http-referrer=", true) || body.startsWith("http-referer=", true) -> pendingRef = body.substringAfter('=')
                    }
                }
                line.startsWith("#EXTGRP:", true) -> {
                    val group = line.substringAfter(':').trim()
                    if (pending == null) pendingGroup = group
                    pending = pending?.let { if (it.attrs["group-title"].isNullOrBlank()) it.copy(attrs = it.attrs + ("group-title" to group)) else it }
                }
                line.startsWith("#") -> Unit
                else -> {
                    val info = pending; pending = null
                    if (info != null) {
                        if (isVod(info, line)) vod += toVod(info, line, playlistId)
                        else {
                            val number = info.attrs["tvg-chno"]?.toIntOrNull() ?: nextNumber
                            if (info.attrs["tvg-chno"].isNullOrBlank()) nextNumber = number + 1 else nextNumber = maxOf(nextNumber, number + 1)
                            val ua = pendingUa.ifBlank { info.attrs["user-agent"].orEmpty() }.ifBlank { headerUa }
                            val ref = pendingRef.ifBlank { (info.attrs["http-referrer"] ?: info.attrs["referrer"] ?: info.attrs["referer"]).orEmpty() }.ifBlank { headerRef }
                            channels += toChannel(info, line, playlistId, number, ua, ref)
                        }
                    }
                    pendingUa = ""; pendingRef = ""; count++
                    if (count % 250 == 0) onProgress(count)
                }
            }
        }
        onProgress(count)
        return ParsedM3u(channels, vod, headerUa, headerEpg, headerRef)
    }

    fun parseExtInf(line: String): ExtInf {
        val afterTag = line.substringAfter(':'); val comma = afterTag.lastIndexOf(',')
        val name = if (comma >= 0) afterTag.substring(comma + 1).trim() else afterTag.trim()
        val head = if (comma >= 0) afterTag.substring(0, comma) else afterTag
        val durationToken = head.trim().takeWhile { it != ' ' && it != '\t' }
        return ExtInf(durationToken.toDoubleOrNull() ?: -1.0, parseAttrs(head.drop(durationToken.length)), name)
    }

    fun parseAttrs(raw: String): Map<String, String> = LinkedHashMap<String, String>().also { out ->
        attrRegex.findAll(raw).forEach { m -> out[m.groupValues[1].lowercase()] = m.groupValues[2].ifEmpty { m.groupValues[3].ifEmpty { m.groupValues[4] } } }
    }

    fun isVod(info: ExtInf, url: String): Boolean {
        val path = url.lowercase()
        val typeAttr = info.attrs["type"].orEmpty().lowercase()
        val contentType = info.attrs["content-type"].orEmpty().lowercase()
        val vodAttr = info.attrs["vod"].orEmpty().lowercase()
        val isExplicitVod = typeAttr == "vod" || typeAttr == "series" || typeAttr == "movie" ||
            contentType.contains("vod") || vodAttr == "1" || vodAttr == "true"

        return isExplicitVod ||
            path.contains("/movie/") || path.contains("/series/") || path.contains("/vod/") ||
            (info.duration > 0 && info.duration != -1.0)
    }

    fun stableKey(url: String, name: String): String {
        var hash = 1125899906842597L
        "$url|$name".forEach { hash = 31 * hash + it.code }
        return hash.toULong().toString(16)
    }

    fun parseString(text: String, playlistId: String = "test"): ParsedM3u = parse(text.byteInputStream(), playlistId)

    private fun toChannel(i: ExtInf, url: String, playlistId: String, number: Int, ua: String, referrer: String): ParsedChannel {
        val name = i.name.ifBlank { i.attrs["tvg-name"].orEmpty().ifBlank { "Channel $number" } }
        return ParsedChannel(
            id = "$playlistId:${stableKey(url, name)}", playlistId = playlistId, number = number, name = name,
            groupName = i.attrs["group-title"].orEmpty().ifBlank { "All Channels" }, logoUrl = i.attrs["tvg-logo"].orEmpty(),
            logoText = logoInitials(name), logoColor = colorFromName(name), streamUrl = url, epgId = i.attrs["tvg-id"].orEmpty(),
            catchup = !i.attrs["catchup"].isNullOrBlank() || !i.attrs["catchup-days"].isNullOrBlank() || !i.attrs["timeshift"].isNullOrBlank(),
            catchupDays = i.attrs["catchup-days"]?.toIntOrNull() ?: 0, catchupSource = i.attrs["catchup-source"].orEmpty(),
            timeshift = i.attrs["timeshift"].orEmpty(), userAgent = ua, referrer = referrer,
        )
    }

    private fun toVod(i: ExtInf, url: String, playlistId: String): ParsedVod {
        val name = i.name.ifBlank { "Untitled" }; val group = i.attrs["group-title"].orEmpty()
        val kind = if (group.contains("series", true) || url.contains("/series/", true)) ParsedVodKind.SERIES else ParsedVodKind.MOVIE
        val year = yearOf(i.attrs["tvg-year"] ?: i.attrs["year"]).takeIf { it > 0 } ?: Regex("""((?:19|20)\d{2})""").find(name)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        return ParsedVod(
            id = "$playlistId:vod:${stableKey(url, name)}", playlistId = playlistId, kind = kind,
            title = name.replace(Regex("""\((?:19|20)\d{2}\)"""), "").trim(), year = year,
            posterUrl = i.attrs["tvg-logo"].orEmpty(), streamUrl = url, genre = group.trim(),
            addedMs = parseTimestamp(i.attrs["tvg-rec"] ?: i.attrs["added"] ?: i.attrs["tvg-added"]),
            releaseMs = firstDate(i.attrs["tvg-rec"], i.attrs["releasedate"], i.attrs["release-date"], i.attrs["tvg-year"]),
        )
    }

    private fun parseTimestamp(raw: String?): Long {
        val value = raw?.trim().orEmpty(); if (value.isEmpty() || value == "0") return 0L
        value.toLongOrNull()?.let { return if (it > 10_000_000_000L) it else if (it > 1_000_000_000L) it * 1000L else 0L }
        return runCatching { SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC"); isLenient = false }.parse(value.take(10))?.time ?: 0L }.getOrDefault(0L)
    }

    private fun yearOf(raw: String?): Int = Regex("""\b(?:19|20)\d{2}\b""").find(raw.orEmpty())?.value?.toIntOrNull()?.takeIf { it in 1900..2100 } ?: 0
    private fun firstDate(vararg raw: String?): Long = raw.asSequence().map(::parseDate).firstOrNull { it > 0L } ?: 0L

    private fun parseDate(raw: String?): Long {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty() || value == "0" || value.equals("null", true)) return 0L
        parseTimestamp(value).takeIf { it > 0L }?.let { return startOfUtcDay(it) }
        val dayFirst = Regex("""^(\d{1,2})[./-](\d{1,2})[./-]((?:19|20)\d{2})(?:[ T].*)?$""")
        val yearFirst = Regex("""^((?:19|20)\d{2})[./-](\d{1,2})[./-](\d{1,2})(?:[ T].*)?$""")
        val compact = Regex("""^((?:19|20)\d{2})(\d{2})(\d{2})$""")
        dayFirst.matchEntire(value)?.let { m -> return utcDate(m.groupValues[3].toInt(), m.groupValues[2].toInt(), m.groupValues[1].toInt()) }
        yearFirst.matchEntire(value)?.let { m -> return utcDate(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt()) }
        compact.matchEntire(value)?.let { m -> return utcDate(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt()) }
        return 0L
    }

    private fun utcDate(year: Int, month: Int, day: Int): Long {
        if (year !in 1900..2100 || month !in 1..12 || day !in 1..31) return 0L
        return runCatching {
            Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                isLenient = false
                clear()
                set(year, month - 1, day, 0, 0, 0)
            }.timeInMillis
        }.getOrDefault(0L)
    }

    private fun startOfUtcDay(ms: Long): Long = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        timeInMillis = ms
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun logoInitials(name: String): String { val p = name.split(' ', '.', '-', '_').filter { it.isNotBlank() }; return when { p.isEmpty() -> "?"; p.size == 1 -> p[0].take(2).uppercase(); else -> (p[0].take(1) + p[1].take(1)).uppercase() } }
    private fun colorFromName(name: String): Int { var h = 0; name.forEach { h = 31 * h + it.code }; val colors = intArrayOf(0xFFC9A36A.toInt(), 0xFF3D8BFD.toInt(), 0xFF6C5CE7.toInt(), 0xFFFF6B6B.toInt(), 0xFF00B894.toInt(), 0xFFE17055.toInt(), 0xFF0984E3.toInt(), 0xFFD63031.toInt(), 0xFF00CEC9.toInt(), 0xFFE84393.toInt(), 0xFFF39C12.toInt()); return colors[Math.floorMod(h, colors.size)] }
}
