package com.nova.iptv.domain.smart

/**
 * Last-resort, similarity-based matching of playlist channel names to guide (XMLTV) channels, for
 * names the exact and normalised passes miss: "US: ESPN 2 HEVC" vs "ESPN2", "UK | Sky Sport
 * Football FHD" vs "Sky Sports Football".
 *
 * It only answers when it is sure:
 * - the best score must reach [threshold], and
 * - beat the runner-up (a different guide channel) by [margin],
 * - and digits must agree ("ESPN 2" never matches "ESPN"), so numbered siblings are not confused.
 * Anything less is left unmatched: a missing guide is better than the wrong one.
 */
object SmartEpgMatcher {

    data class GuideChannel(val id: String, val names: List<String>)

    data class Match(val guideId: String, val score: Double)

    private val PREFIX = Regex("""^\s*[a-z]{2,4}\s*[:|]\s*""")
    private val BRACKETS = Regex("""[\[(].*?[\])]""")

    /** Quality, codec and feed tags that say nothing about which channel it is. */
    private val NOISE = setOf(
        "hd", "fhd", "uhd", "sd", "4k", "8k", "hevc", "h265", "h264", "x265", "raw", "hdr", "sdr",
        "50fps", "60fps", "hq", "lq", "backup", "bak", "vip", "feed", "tv", "channel", "plus1",
    )

    /** Region words dropped only at the start or end of a name, where providers put them. */
    private val REGION = setOf(
        "us", "usa", "uk", "gb", "ca", "au", "in", "ie", "de", "fr", "es", "it", "nl", "ar",
        "en", "east", "west", "pacific",
    )

    /** "US: ESPN 2 HEVC (backup)" → ["espn", "2"]. Superscript quality marks are folded first. */
    fun channelTokens(name: String): List<String> {
        var s = name
            .replace("ᵁᴴᴰ", " uhd ").replace("ᶠᴴᴰ", " fhd ").replace("ᴴᴰ", " hd ")
            .lowercase()
        s = PREFIX.replace(s, " ")
        s = BRACKETS.replace(s, " ")
        s = s.replace("&", " and ").replace("+", " plus ")
        val words = TextSimilarity.tokens(s).filterNot { it in NOISE }.toMutableList()
        while (words.size > 1 && words.first() in REGION) words.removeAt(0)
        while (words.size > 1 && words.last() in REGION) words.removeAt(words.lastIndex)
        return words
    }

    /** Similarity in [0, 1] of two names after cleaning: compact bigram overlap, digits must agree. */
    fun similarity(a: String, b: String): Double = similarityOfTokens(channelTokens(a), channelTokens(b))

    private fun similarityOfTokens(a: List<String>, b: List<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (digits(a) != digits(b)) return 0.0
        val compactA = a.joinToString("")
        val compactB = b.joinToString("")
        if (compactA == compactB) return 1.0
        // "skysport" vs "skysports": a plural or a missing space should still score highly.
        val dice = TextSimilarity.bigramDice(compactA, compactB)
        val jw = TextSimilarity.jaroWinkler(compactA, compactB)
        return maxOf(dice, (dice + jw) / 2)
    }

    private fun digits(tokens: List<String>): String = tokens.joinToString("") { t -> t.filter(Char::isDigit) }

    /** The best guide channel for [channelName], or null when no candidate is clearly right. */
    fun bestMatch(
        channelName: String,
        guide: List<GuideChannel>,
        threshold: Double = DEFAULT_THRESHOLD,
        margin: Double = DEFAULT_MARGIN,
    ): Match? = Index(guide).bestMatch(channelName, threshold, margin)

    /**
     * Pre-built lookup for matching many channels against one guide: candidates are only scored
     * when they share a word (or a 4-letter word start) with the channel, so a 15,000-channel
     * playlist against a few thousand guide channels stays fast.
     */
    class Index(guide: List<GuideChannel>) {
        private class Entry(val id: String, val tokens: List<String>)

        private val entries: List<Entry> = guide.flatMap { g ->
            g.names.map { Entry(g.id, channelTokens(it)) }.filter { it.tokens.isNotEmpty() }
        }
        private val byKey: Map<String, List<Int>> = HashMap<String, MutableList<Int>>().also { map ->
            entries.forEachIndexed { index, entry ->
                keys(entry.tokens).forEach { key -> map.getOrPut(key) { ArrayList() }.add(index) }
            }
        }

        private fun keys(tokens: List<String>): Set<String> = buildSet {
            tokens.forEach { t -> if (t.length >= 2) add(t.take(4)) }
            add(tokens.joinToString("").take(4))
        }

        fun bestMatch(
            channelName: String,
            threshold: Double = DEFAULT_THRESHOLD,
            margin: Double = DEFAULT_MARGIN,
        ): Match? {
            val tokens = channelTokens(channelName)
            if (tokens.joinToString("").length < MIN_LENGTH) return null
            val candidates = keys(tokens).flatMap { byKey[it].orEmpty() }.distinct()
            if (candidates.isEmpty()) return null
            // Best score per guide channel (a channel can have several display names).
            val bestPerGuide = HashMap<String, Double>()
            for (i in candidates) {
                val entry = entries[i]
                val score = similarityOfTokens(tokens, entry.tokens)
                if (score > (bestPerGuide[entry.id] ?: -1.0)) bestPerGuide[entry.id] = score
            }
            val ranked = bestPerGuide.entries.sortedByDescending { it.value }
            val best = ranked.firstOrNull() ?: return null
            if (best.value < threshold) return null
            val runnerUp = ranked.getOrNull(1)?.value ?: 0.0
            if (best.value - runnerUp < margin) return null
            return Match(best.key, best.value)
        }
    }

    const val DEFAULT_THRESHOLD = 0.88
    const val DEFAULT_MARGIN = 0.05
    private const val MIN_LENGTH = 3
}
