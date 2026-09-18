package com.nova.iptv.core.util

import com.nova.iptv.domain.model.VodItem
import com.nova.iptv.domain.model.VodKind
import org.junit.Assert.assertTrue
import org.junit.Test

class GenreSimilarityTest {

    private fun mockVod(
        id: String = "1",
        genres: String = "",
        cast: String = "",
        director: String = "",
        year: Int = 0
    ) = VodItem(
        id = id,
        playlistId = "1",
        kind = VodKind.MOVIE,
        title = "Mock Title",
        genres = genres.split(",").map { it.trim() }.filter { it.isNotEmpty() },
        metadataGenres = genres.split(",").map { it.trim() }.filter { it.isNotEmpty() },
        cast = cast.split(",").map { it.trim() }.filter { it.isNotEmpty() },
        director = director,
        year = year,
        posterUrl = "", backdropUrl = "", description = "", streamUrl = "", rating = "",
        durationMin = 0, tmdbId = "", xtreamId = ""
    )

    @Test
    fun `rare genre outscores common genre due to IDF`() {
        val idfMap = mapOf("sci-fi" to 3.0, "action" to 1.0)
        val reference = mockVod(genres = "Sci-Fi, Action")
        val candidateRare = mockVod(genres = "Sci-Fi, Comedy")
        val candidateCommon = mockVod(genres = "Action, Drama")

        val scoreRare = GenreSimilarity.score(reference, candidateRare, idfMap)
        val scoreCommon = GenreSimilarity.score(reference, candidateCommon, idfMap)

        assertTrue("Rare genre match should score higher than common genre match", scoreRare > scoreCommon)
    }

    @Test
    fun `cosine length normalization favors exact tight matches`() {
        val idfMap = mapOf("drama" to 1.0, "thriller" to 1.0, "action" to 1.0)
        val reference = mockVod(genres = "Drama, Thriller")
        val tightMatch = mockVod(genres = "Drama, Thriller")
        val bloatedMatch = mockVod(genres = "Drama, Thriller, Action, Comedy, Romance, Sci-Fi, Horror, Fantasy")

        val scoreTight = GenreSimilarity.score(reference, tightMatch, idfMap)
        val scoreBloated = GenreSimilarity.score(reference, bloatedMatch, idfMap)

        assertTrue("Tight match should score higher due to length normalization", scoreTight > scoreBloated)
    }

    @Test
    fun `top-billed actor outranks extra`() {
        val reference = mockVod(genres = "Action", cast = "Tom Hanks, Tim Allen, Don Rickles, Jim Varney, Wallace Shawn, John Ratzenberger")
        val candidateTop = mockVod(genres = "Action", cast = "Tom Hanks")
        val candidateExtra = mockVod(genres = "Action", cast = "John Ratzenberger")

        val scoreTop = GenreSimilarity.score(reference, candidateTop, emptyMap())
        val scoreExtra = GenreSimilarity.score(reference, candidateExtra, emptyMap())

        assertTrue("Top-billed actor should score higher than extra", scoreTop > scoreExtra)
    }

    @Test
    fun `deterministic output across runs`() {
        val ref = mockVod(id = "100", genres = "Action")
        val cand = mockVod(id = "200", genres = "Action")
        
        val score1 = GenreSimilarity.score(ref, cand, emptyMap())
        val score2 = GenreSimilarity.score(ref, cand, emptyMap())
        
        assertTrue(score1 == score2)
    }
}
