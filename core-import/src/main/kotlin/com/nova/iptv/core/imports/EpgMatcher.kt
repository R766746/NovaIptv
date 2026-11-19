package com.nova.iptv.core.imports

import com.nova.iptv.domain.smart.SmartEpgMatcher
import java.util.Locale

data class ParsedMatchResult(
    val channelId: String,
    val xmltvId: String,
    val method: Method,
) {
    enum class Method { EXACT_ID, NORMALIZED_NAME, COMPACT_NAME, SIMILAR_NAME, MANUAL }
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
        val byId = xmltv.associateBy { it.id.lowercase(Locale.ROOT) }
        val byExactName = HashMap<String, ParsedXmltvChannel>(xmltv.size * 2)
        val byQualityName = HashMap<String, ParsedXmltvChannel>(xmltv.size * 2)
        val byNormalizedName = HashMap<String, ParsedXmltvChannel>(xmltv.size * 2)
        // Last resort: letters and digits only, with country/group prefixes removed. A key that two
        // different guide channels share is dropped, so this pass never picks between them.
        val byCompact = HashMap<String, ParsedXmltvChannel>(xmltv.size * 2)
        val ambiguousCompact = HashSet<String>()
        fun addCompact(key: String, xc: ParsedXmltvChannel) {
            if (key.length < MIN_COMPACT_LENGTH || key in ambiguousCompact) return
            val previous = byCompact.putIfAbsent(key, xc)
            if (previous != null && previous.id != xc.id) {
                byCompact.remove(key)
                ambiguousCompact += key
            }
        }

        xmltv.forEach { xc ->
            xc.displayNames.forEach { displayName ->
                val exact = exactKey(displayName)
                if (exact.isNotBlank()) byExactName.putIfAbsent(exact, xc)

                val qualityKey = normalize(displayName, extraTokens, stripResolution = false)
                if (qualityKey.isNotBlank()) byQualityName.putIfAbsent(qualityKey, xc)

                val normKey = normalize(displayName, extraTokens, stripResolution = true)
                if (normKey.isNotBlank()) byNormalizedName.putIfAbsent(normKey, xc)
            }
            val idQuality = normalize(xc.id, extraTokens, stripResolution = false)
            if (idQuality.isNotBlank()) byQualityName.putIfAbsent(idQuality, xc)

            val idNorm = normalize(xc.id, extraTokens, stripResolution = true)
            if (idNorm.isNotBlank()) byNormalizedName.putIfAbsent(idNorm, xc)

            xc.displayNames.map { compactKey(it, extraTokens) }.distinct().forEach { addCompact(it, xc) }
            addCompact(compactKey(xmltvIdName(xc.id), extraTokens), xc)
        }

        // Built only if some channel reaches the similarity pass.
        val similarIndex by lazy {
            SmartEpgMatcher.Index(xmltv.map { SmartEpgMatcher.GuideChannel(it.id, it.displayNames) })
        }

        val out = ArrayList<ParsedMatchResult>(channels.size)
        channels.forEach { ch ->
            val exactId = ch.epgId.takeIf { it.isNotBlank() }?.let { byId[it.lowercase(Locale.ROOT)] }
            if (exactId != null) {
                out += ParsedMatchResult(ch.id, exactId.id, ParsedMatchResult.Method.EXACT_ID)
                return@forEach
            }
            val exactKey = exactKey(ch.name)
            val qualityKey = normalize(ch.name, extraTokens, stripResolution = false)
            val normKey = normalize(ch.name, extraTokens, stripResolution = true)
            val matched = (if (exactKey.isNotBlank()) byExactName[exactKey] else null)
                ?: (if (qualityKey.isNotBlank()) byQualityName[qualityKey] else null)
                ?: (if (normKey.isNotBlank()) byNormalizedName[normKey] else null)
            if (matched != null) {
                out += ParsedMatchResult(ch.id, matched.id, ParsedMatchResult.Method.NORMALIZED_NAME)
                return@forEach
            }
            val compact = compactKey(ch.name, extraTokens)
            if (compact.length >= MIN_COMPACT_LENGTH) {
                val byKey = byCompact[compact]
                if (byKey != null) {
                    out += ParsedMatchResult(ch.id, byKey.id, ParsedMatchResult.Method.COMPACT_NAME)
                    return@forEach
                }
            }
            // Similarity pass for names the key passes miss ("Sky Sport Football 4K" vs "Sky Sports
            // Football"). High threshold, clear lead over the runner-up, digits must agree.
            similarIndex.bestMatch(ch.name)?.let {
                out += ParsedMatchResult(ch.id, it.guideId, ParsedMatchResult.Method.SIMILAR_NAME)
            }
        }
        return out
    }

    /**
     * "US: Sky Sports F1 ᴴᴰ" and "SkySports F1" both become "SKYSPORTSF1": a leading 2-4 letter
     * country/group prefix followed by ':' or '|' is dropped, quality tags are dropped, '&' reads as
     * AND, and only letters and digits remain.
     */
    private fun compactKey(name: String, extraTokens: String): String {
        var s = name.uppercase(Locale.US)
        SUPERSCRIPTS.forEach { (from, to) -> s = s.replace(from, to) }
        s = PREFIX_RE.replace(s, "")
        s = normalize(s, extraTokens, stripResolution = true)
        s = s.replace("&", " AND ").replace("+", " PLUS ")
        return s.filter { it.isLetterOrDigit() }
    }

    /** "bbcone.uk", "BBCOne.uk@SD", "bbc.one.hd.uk" → the name part, without the country suffix. */
    private fun xmltvIdName(id: String): String =
        COUNTRY_SUFFIX_RE.replace(id.substringBefore('@'), "").replace('.', ' ').replace('_', ' ').replace('-', ' ')

    private fun exactKey(name: String): String =
        WHITESPACE_RE.replace(name.trim().lowercase(Locale.ROOT), " ")

    private fun normalize(name: String, extraTokens: String, stripResolution: Boolean): String {
        var s = name.uppercase(Locale.US)
        s = BRACKET_RE.replace(s, " ")
        val baseTokens = if (stripResolution) {
            RESOLUTION_TOKENS + STREAM_TAG_TOKENS
        } else {
            STREAM_TAG_TOKENS
        }
        val extra = extraTokens.split(',')
            .map { it.trim() }
            .filter { it.isNotBlank() && (stripResolution || it.uppercase(Locale.US) !in RESOLUTION_TOKEN_SET) }
        val tokens = (baseTokens + extra).distinct()
        tokens.forEach { token ->
            s = s.replace(Regex("""(?<![A-Z0-9])${Regex.escape(token.uppercase(Locale.US))}(?![A-Z0-9])"""), " ")
        }
        return WHITESPACE_RE.replace(s, " ").trim()
    }

    companion object {
        private val BRACKET_RE = Regex("""[\[(].*?[\])]""")
        private val PREFIX_RE = Regex("""^\s*[A-Z]{2,4}\s*[:|]\s*""")
        private val COUNTRY_SUFFIX_RE = Regex("""\.[A-Za-z]{2,3}$""")
        private const val MIN_COMPACT_LENGTH = 3
        private val SUPERSCRIPTS = listOf("ᵁᴴᴰ" to " UHD ", "ᶠᴴᴰ" to " FHD ", "ᴴᴰ" to " HD ", "ᴿᴬᵂ" to " ", "ʀᴀᴡ" to " ")
        private val WHITESPACE_RE = Regex("""\s+""")
        private val RESOLUTION_TOKENS = listOf("HD", "FHD", "UHD", "4K", "8K")
        private val RESOLUTION_TOKEN_SET = RESOLUTION_TOKENS.toSet()
        private val STREAM_TAG_TOKENS = listOf(
            "HEVC", "H265", "H264", "50FPS", "60FPS",
            "HDR", "SDR", "HQ", "LQ", "BACKUP", "BAK", "VIP",
        )
    }
}
