package com.nova.iptv.ui.guide

import androidx.compose.ui.graphics.Color
import com.nova.iptv.domain.model.Program
import java.util.Locale

/** UI-only category accents for the TV guide; raw EPG categories remain unchanged in storage. */
object GuideCategoryPolicy {
    private val sports = Color(0xFF43A047)
    private val movies = Color(0xFFE53935)
    private val news = Color(0xFF1E88E5)
    private val kids = Color(0xFFFB8C00)
    private val documentary = Color(0xFF8E24AA)

    fun colorFor(program: Program): Color? =
        (program.categories + program.category)
            .firstNotNullOfOrNull(::colorForCategory)

    fun colorForCategory(category: String): Color? {
        val normalized = category.trim().lowercase(Locale.ROOT)
        if (normalized.isEmpty()) return null
        return when {
            listOf("sport", "football", "soccer", "basketball", "tennis", "racing", "motorsport")
                .any { normalized.contains(it) } -> sports
            listOf("movie", "movies", "film", "cinema")
                .any { normalized.contains(it) } -> movies
            listOf("news", "current affairs")
                .any { normalized.contains(it) } -> news
            listOf("kids", "children", "cartoon", "animation")
                .any { normalized.contains(it) } -> kids
            listOf("documentary", "documentaries", "drama")
                .any { normalized.contains(it) } -> documentary
            else -> null
        }
    }
}
