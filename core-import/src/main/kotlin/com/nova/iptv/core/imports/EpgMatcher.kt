package com.nova.iptv.core.imports

import java.util.Locale

data class ParsedMatchResult(
    val channelId: String,
    val xmltvId: String,
    val method: Method,
) {
    enum class Method { EXACT_ID, NORMALIZED_NAME, MANUAL }
}

interface MatchableChannel {
    val id: String
    val name: String
    val epgId: String
}

class EpgMatcher {

    fun match(
        channels: List<MatchableChannel>,
        xmltv: List<ParsedXmltvChannel>,
        extraTokens: String,
    ): List<ParsedMatchResult> {
        val byId = xmltv.associateBy { it.id.lowercase() }
        val byName = HashMap<String, ParsedXmltvChannel>(xmltv.size * 2)
        xmltv.forEach { xc ->
            xc.displayNames.forEach { n ->
                byName.putIfAbsent(normalize(n, extraTokens), xc)
                byName.putIfAbsent(n.lowercase(), xc)
            }
            byName.putIfAbsent(normalize(xc.id, extraTokens), xc)
        }
        val out = ArrayList<ParsedMatchResult>(channels.size)
        channels.forEach { ch ->
            val exact = ch.epgId.takeIf { it.isNotBlank() }?.let { byId[it.lowercase()] }
            if (exact != null) {
                out += ParsedMatchResult(ch.id, exact.id, ParsedMatchResult.Method.EXACT_ID)
                return@forEach
            }
            val norm = normalize(ch.name, extraTokens)
            val named = byName[norm] ?: byName[ch.name.lowercase()]
            if (named != null) {
                out += ParsedMatchResult(ch.id, named.id, ParsedMatchResult.Method.NORMALIZED_NAME)
            }
        }
        return out
    }

    private fun normalize(name: String, extraTokens: String): String {
        var s = name.uppercase(Locale.US)
        s = Regex("""[\[(].*?[\])]""").replace(s, " ")
        val tokens = (listOf("HD", "FHD", "UHD", "4K", "8K", "HEVC", "H265", "H264", "50FPS", "60FPS", "HDR", "SDR", "HQ", "LQ", "BACKUP", "BAK", "VIP") + extraTokens.split(',').map { it.trim() })
            .filter { it.isNotBlank() }.distinct()
        tokens.forEach { token ->
            s = s.replace(Regex("""(?<![A-Z0-9])${Regex.escape(token.uppercase(Locale.US))}(?![A-Z0-9])"""), " ")
        }
        return Regex("""\s+""").replace(s, " ").trim()
    }
}
