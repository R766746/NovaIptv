package com.nova.iptv.core.util

import java.util.Locale

/** The fields needed to tell whether two channels carry the same programme feed. */
data class ChannelIdentity(
    val id: String,
    val playlistId: String,
    val name: String,
    val epgId: String,
)

/**
 * Picks another stream for the same channel when the current one keeps failing: another playlist's
 * copy first (a different server), then a sibling in the same playlist ("HD" → "FHD", "Backup").
 *
 * Two channels are the same when they share a guide id, or when their names agree after dropping
 * country/group prefixes ("UK |", "US:"), quality and stream tags, brackets and punctuation. "+1"
 * channels stay distinct ("+" reads as PLUS), and very short names never match on name alone.
 */
object BackupSourcePolicy {
    const val MAX_SWITCHES = 3

    /** Reconnect attempts in a row on the same stream before looking for another one. */
    const val FAILURES_BEFORE_SWITCH = 2

    fun nameKey(name: String): String {
        var s = name.uppercase(Locale.US)
        SUPERSCRIPTS.forEach { (from, to) -> s = s.replace(from, to) }
        s = PREFIX_RE.replace(s, "")
        s = BRACKET_RE.replace(s, " ")
        s = s.replace("&", " AND ").replace("+", " PLUS ")
        s = TOKEN_RE.replace(s, " ")
        return s.filter { it.isLetterOrDigit() }
    }

    fun pick(current: ChannelIdentity, candidates: List<ChannelIdentity>, tried: Set<String>): ChannelIdentity? {
        val currentEpg = current.epgId.trim().lowercase(Locale.ROOT)
        val currentKey = nameKey(current.name).takeIf { it.length >= MIN_KEY_LENGTH }
        if (currentEpg.isEmpty() && currentKey == null) return null
        return candidates
            .asSequence()
            .filter { it.id != current.id && it.id !in tried }
            .mapNotNull { other ->
                val epgMatch = currentEpg.isNotEmpty() && other.epgId.trim().lowercase(Locale.ROOT) == currentEpg
                val nameMatch = currentKey != null && nameKey(other.name) == currentKey
                if (!epgMatch && !nameMatch) return@mapNotNull null
                // Lower is better: another provider first, then a guide-id match over a name match.
                val rank = (if (other.playlistId != current.playlistId) 0 else 2) + (if (epgMatch) 0 else 1)
                rank to other
            }
            .sortedBy { it.first }
            .firstOrNull()
            ?.second
    }

    private const val MIN_KEY_LENGTH = 3
    private val PREFIX_RE = Regex("""^\s*[A-Z]{2,4}\s*[:|]\s*""")
    private val BRACKET_RE = Regex("""[\[(].*?[\])]""")
    private val TOKEN_RE = Regex(
        """(?<![A-Z0-9])(HD|FHD|UHD|SD|4K|8K|HEVC|H265|H264|50FPS|60FPS|HDR|SDR|HQ|LQ|BACKUP|BAK|VIP|RAW)(?![A-Z0-9])""",
    )
    private val SUPERSCRIPTS = listOf("ᵁᴴᴰ" to " UHD ", "ᶠᴴᴰ" to " FHD ", "ᴴᴰ" to " HD ", "ᴿᴬᵂ" to " ", "ʀᴀᴡ" to " ")
}
