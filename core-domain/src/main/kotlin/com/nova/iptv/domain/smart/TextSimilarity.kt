package com.nova.iptv.domain.smart

import java.text.Normalizer
import java.util.Locale

/**
 * Small, dependency-free text helpers shared by the on-device "smart" features. Everything here is
 * deterministic and runs locally: no network, no model files.
 */
object TextSimilarity {

    private val MARKS = Regex("\\p{Mn}+")
    private val NON_WORD = Regex("[^\\p{L}\\p{N}]+")

    /** Lower-case, accents removed, punctuation turned into single spaces. "Pokémon: XY!" → "pokemon xy". */
    fun normalize(text: String): String {
        val decomposed = Normalizer.normalize(text, Normalizer.Form.NFD)
        return MARKS.replace(decomposed, "")
            .lowercase(Locale.ROOT)
            .replace(NON_WORD, " ")
            .trim()
    }

    fun tokens(text: String): List<String> = normalize(text).split(' ').filter(String::isNotBlank)

    /**
     * Jaro-Winkler similarity in [0, 1]. Forgiving of the typos people make on a TV keyboard
     * (a dropped, doubled or swapped letter) while rewarding a shared beginning.
     */
    fun jaroWinkler(a: String, b: String): Double {
        if (a == b) return if (a.isEmpty()) 0.0 else 1.0
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val window = (maxOf(a.length, b.length) / 2 - 1).coerceAtLeast(0)
        val aMatched = BooleanArray(a.length)
        val bMatched = BooleanArray(b.length)
        var matches = 0
        for (i in a.indices) {
            val from = maxOf(0, i - window)
            val to = minOf(b.length - 1, i + window)
            for (j in from..to) {
                if (!bMatched[j] && a[i] == b[j]) {
                    aMatched[i] = true
                    bMatched[j] = true
                    matches++
                    break
                }
            }
        }
        if (matches == 0) return 0.0
        var transpositions = 0
        var k = 0
        for (i in a.indices) {
            if (!aMatched[i]) continue
            while (!bMatched[k]) k++
            if (a[i] != b[k]) transpositions++
            k++
        }
        val m = matches.toDouble()
        val jaro = (m / a.length + m / b.length + (m - transpositions / 2.0) / m) / 3.0
        var prefix = 0
        while (prefix < minOf(4, a.length, b.length) && a[prefix] == b[prefix]) prefix++
        return jaro + prefix * 0.1 * (1 - jaro)
    }

    /**
     * How well [query] is found in [title], in [0, 1]: each query word is paired with its most
     * similar title word, and the scores are averaged. "breking bad" vs "Breaking Bad (2008)" ≈ 0.97.
     * Query words of one or two letters only count when they match exactly.
     */
    fun queryInTitle(query: String, title: String): Double {
        val q = tokens(query)
        val t = tokens(title)
        if (q.isEmpty() || t.isEmpty()) return 0.0
        var total = 0.0
        for (word in q) {
            total += if (word.length <= 2) {
                if (word in t) 1.0 else 0.0
            } else {
                t.maxOf { jaroWinkler(word, it) }
            }
        }
        return total / q.size
    }

    /** Sørensen–Dice coefficient over character bigrams of the two strings, in [0, 1]. */
    fun bigramDice(a: String, b: String): Double {
        if (a.length < 2 || b.length < 2) return if (a == b && a.isNotEmpty()) 1.0 else 0.0
        val counts = HashMap<String, Int>()
        for (i in 0 until a.length - 1) {
            val g = a.substring(i, i + 2)
            counts[g] = (counts[g] ?: 0) + 1
        }
        var shared = 0
        for (i in 0 until b.length - 1) {
            val g = b.substring(i, i + 2)
            val c = counts[g] ?: 0
            if (c > 0) {
                shared++
                counts[g] = c - 1
            }
        }
        return 2.0 * shared / ((a.length - 1) + (b.length - 1))
    }
}
