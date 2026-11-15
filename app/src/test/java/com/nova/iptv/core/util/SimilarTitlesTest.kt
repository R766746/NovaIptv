package com.nova.iptv.core.util

import com.nova.iptv.domain.model.VodItem
import com.nova.iptv.domain.model.VodKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SimilarTitlesTest {
    private fun movie(id: String, title: String, category: String = "", rating: String = "7", poster: String = "p") =
        VodItem(id = id, playlistId = "P", kind = VodKind.MOVIE, title = title, genres = listOfNotNull(category.ifBlank { null }), rating = rating, posterUrl = poster)

    // Rows as the provider lists them (measured catalog).
    private val jw4Telugu = movie("jw4te", "John Wick: Chapter 4 (2023) (Telugu)", "TELUGU | 2023")
    private val jw4English = movie("jw4en", "John Wick: Chapter 4 (2023)", "ENGLISH | 4K")
    private val jw4Spaced = movie("jw4sp", "John Wick : Chapter 4 (2023)", "ENGLISH | FHD 2023")
    private val jw3English = movie("jw3en", "John Wick: Chapter 3 - Parabellum (2019)", "ENGLISH | 4K")
    private val jw3Telugu = movie("jw3te", "John Wick: Chapter 3 - Parabellum (2019) (Telugu)", "TELUGU | GENERAL")
    private val jw3Dash = movie("jw3da", "John Wick: Chapter 3-Parabellum (2019)", "(MULTI LANGUAGE)")
    private val killer2023 = movie("k23", "The Killer (2023)", "ENGLISH | FHD 2023")
    private val killer1989 = movie("k89", "The Killer (1989)", "ENGLISH 1999-2020")

    @Test
    fun `keys ignore year, language, multi-language tags and punctuation`() {
        assertEquals("john wick chapter 4", SimilarTitles.key(jw4Telugu.title))
        assertEquals(SimilarTitles.key(jw4English.title), SimilarTitles.key(jw4Spaced.title))
        assertEquals(SimilarTitles.key(jw3English.title), SimilarTitles.key(jw3Dash.title))
        assertEquals("john wick", SimilarTitles.key("John Wick (2014)[Tam, Tel, Hin, Kan, Eng]"))
    }

    @Test
    fun `language comes from the title tag, then the category`() {
        assertEquals("telugu", SimilarTitles.languageOf(jw4Telugu))
        assertEquals("english", SimilarTitles.languageOf(jw4English))
        assertEquals("hindi", SimilarTitles.languageOf(movie("x", "Movie (2017)", "ENGLISH | HINDI DUBBED")))
        assertEquals("", SimilarTitles.languageOf(movie("y", "Movie (2017)", "BLOCKBUSTER")))
    }

    @Test
    fun `recommendations keep their order, prefer the viewer's language and skip this film`() {
        val recs = listOf(
            RecommendedTitle("John Wick: Chapter 4", year = 2023), // the film itself: never shown
            RecommendedTitle("John Wick: Chapter 3 - Parabellum", year = 2019),
            RecommendedTitle("The Killer", year = 2023),
            RecommendedTitle("Not In Catalog", year = 2020),
        )
        val candidates = listOf(jw4English, jw4Spaced, jw3English, jw3Telugu, jw3Dash, killer1989, killer2023)
        val result = SimilarTitles.match(jw4Telugu, recs, candidates, limit = 10)
        assertEquals(listOf("jw3te", "k23"), result.map { it.id })
    }

    @Test
    fun `a recommendation needs the same year when both are known`() {
        val result = SimilarTitles.match(jw4Telugu, listOf(RecommendedTitle("The Killer", year = 2023)), listOf(killer1989), 10)
        assertTrue(result.isEmpty())
    }

    @Test
    fun `without a copy in the viewer's language English is preferred`() {
        val hindiDub = movie("k23hi", "The Killer (2023)", "ENGLISH | HINDI DUBBED")
        val result = SimilarTitles.match(jw4Telugu, listOf(RecommendedTitle("The Killer", year = 2023)), listOf(hindiDub, killer2023), 10)
        assertEquals(listOf("k23"), result.map { it.id })
    }

    @Test
    fun `distinct films drops copies of the current film and duplicates`() {
        val result = SimilarTitles.distinctFilms(jw4Telugu, listOf(jw4English, jw3English, jw3Telugu, jw3Dash, killer2023))
        assertEquals(listOf("jw3te", "k23"), result.map { it.id })
        assertFalse(SimilarTitles.sameFilm(killer1989, killer2023))
    }
}
