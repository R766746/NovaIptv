package com.nova.iptv.core.perf

import com.nova.iptv.domain.model.Channel
import java.util.Locale

/** Finds a provider-supplied lower-quality sibling for a named 4K channel. */
object MultiViewQualityMatcher {
    private val ultraHd = Regex("""(?i)(?<![a-z0-9])(4k|uhd|2160p?)(?:25|30|50|60)?(?![a-z0-9])""")
    private val fullHd = Regex("""(?i)(?<![a-z0-9])(fhd|full\s*hd|1080p?)(?:25|30|50|60)?(?![a-z0-9])""")
    private val tileHd = Regex("""(?i)(?<![a-z0-9])(hd|720p?)(?:25|30|50|60)?(?![a-z0-9])""")
    private val sd = Regex("""(?i)(?<![a-z0-9])(sd|576p?|480p?)(?:25|30|50|60)?(?![a-z0-9])""")
    private val codec = Regex("""(?i)(?<![a-z0-9])(hevc|h\.?265|avc|h\.?264)(?![a-z0-9])""")
    private val separators = Regex("""[\s|:_\-–—.()\[\]{}]+""")

    fun bestAlternative(selected: Channel, candidates: List<Channel>): Channel? {
        if (!ultraHd.containsMatchIn(selected.name)) return null
        val selectedBase = baseName(selected.name)
        if (selectedBase.isBlank()) return null

        return candidates.asSequence()
            .filter { it.id != selected.id && it.playlistId == selected.playlistId }
            .filter { baseName(it.name) == selectedBase }
            .filterNot { ultraHd.containsMatchIn(it.name) }
            .sortedWith(
                compareBy<Channel> { qualityRank(it.name) }
                    .thenByDescending { selected.epgId.isNotBlank() && it.epgId == selected.epgId }
                    .thenByDescending { selected.logoUrl.isNotBlank() && it.logoUrl == selected.logoUrl }
                    .thenBy { it.number },
            )
            .firstOrNull()
    }

    internal fun baseName(name: String): String = name
        .replace(ultraHd, " ")
        .replace(fullHd, " ")
        .replace(tileHd, " ")
        .replace(sd, " ")
        .replace(codec, " ")
        .replace(separators, " ")
        .trim()
        .lowercase(Locale.ROOT)

    fun searchToken(name: String): String = baseName(name)
        .split(' ')
        .filter { it.length >= 3 }
        .maxByOrNull(String::length)
        .orEmpty()

    private fun qualityRank(name: String): Int = when {
        fullHd.containsMatchIn(name) -> 3
        tileHd.containsMatchIn(name) -> 0
        sd.containsMatchIn(name) -> 1
        else -> 2
    }
}
