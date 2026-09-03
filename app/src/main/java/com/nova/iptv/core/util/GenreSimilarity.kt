package com.nova.iptv.core.util

import com.nova.iptv.domain.model.VodItem
import kotlin.math.abs

/** Parsing and deterministic ranking for semantic movie/series genres. */
object GenreSimilarity {
    private val separators = Regex("[,/|;]+")

    fun parse(raw: String?): List<String> = raw.orEmpty()
        .split(separators)
        .map(String::trim)
        .filter(String::isNotEmpty)
        .distinctBy(String::lowercase)

    fun score(reference: VodItem, candidate: VodItem): Int {
        val referenceGenres = semanticGenres(reference)
        val candidateGenres = semanticGenres(candidate)
        val shared = referenceGenres.intersect(candidateGenres).size
        if (shared == 0) return 0

        var score = shared * 100
        if (referenceGenres == candidateGenres) score += 20
        if (
            reference.director.isNotBlank() &&
            reference.director.equals(candidate.director, ignoreCase = true)
        ) score += 8
        if (reference.year > 0 && candidate.year > 0) {
            score += (6 - abs(reference.year - candidate.year)).coerceAtLeast(0)
        }
        // Titles with otherwise equal metadata should not produce the same
        // first six posters on every detail page in the genre.
        score += stableAffinity(reference.id, candidate.id)
        return score
    }

    private fun stableAffinity(referenceId: String, candidateId: String): Int =
        (("$referenceId\u0000$candidateId".hashCode() ushr 1) % 13)

    private fun semanticGenres(item: VodItem): Set<String> =
        item.metadataGenres.ifEmpty { item.genres }
            .map { it.trim().lowercase() }
            .filter(String::isNotEmpty)
            .toSet()
}
