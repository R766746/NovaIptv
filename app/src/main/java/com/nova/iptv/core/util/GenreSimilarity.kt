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

    fun score(
        reference: VodItem,
        candidate: VodItem,
        idfMap: Map<String, Double>
    ): Double {
        val refGenres = semanticGenres(reference)
        val candGenres = semanticGenres(candidate)

        val cosine = cosineSimilarity(refGenres, candGenres, idfMap)
        var score = cosine * 1000.0

        if (score == 0.0) return 0.0

        if (reference.cast.isNotEmpty() && candidate.cast.isNotEmpty()) {
            val refCast = reference.cast.map { it.trim().lowercase() }.filter { it.isNotBlank() }
            val candCast = candidate.cast.map { it.trim().lowercase() }.filter { it.isNotBlank() }
            
            var castScore = 0.0
            candCast.forEach { actor ->
                val idx = refCast.indexOf(actor)
                if (idx != -1) {
                    castScore += if (idx < 5) 1.0 else 0.4
                }
            }
            score += castScore * 120.0
        }

        if (reference.director.isNotBlank() && reference.director.equals(candidate.director, ignoreCase = true)) {
            score += 80.0
        }

        if (reference.year > 0 && candidate.year > 0) {
            val diff = abs(reference.year - candidate.year)
            score += (6 - diff).coerceIn(0, 6) * 5.0
        }

        score += stableAffinity(reference.id, candidate.id)
        return score
    }

    private fun cosineSimilarity(refGenres: Set<String>, candGenres: Set<String>, idfMap: Map<String, Double>): Double {
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (genre in refGenres) {
            val weight = idfMap[genre] ?: 1.0
            if (candGenres.contains(genre)) {
                dot += weight * weight
            }
            normA += weight * weight
        }
        for (genre in candGenres) {
            val weight = idfMap[genre] ?: 1.0
            normB += weight * weight
        }
        if (normA == 0.0 || normB == 0.0) return 0.0
        return dot / (kotlin.math.sqrt(normA) * kotlin.math.sqrt(normB))
    }

    private fun stableAffinity(referenceId: String, candidateId: String): Int =
        (("$referenceId\u0000$candidateId".hashCode() ushr 1) % 13)

    private fun semanticGenres(item: VodItem): Set<String> =
        item.metadataGenres.ifEmpty { item.genres }
            .map { it.trim().lowercase() }
            .filter(String::isNotEmpty)
            .toSet()
}
