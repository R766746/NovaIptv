package com.nova.iptv.util

import com.nova.iptv.core.util.GenreSimilarity
import com.nova.iptv.domain.model.VodItem
import com.nova.iptv.domain.model.VodKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GenreSimilarityTest {
    @Test
    fun parseNormalizesCommonProviderSeparatorsAndDuplicates() {
        assertEquals(
            listOf("Action", "Adventure", "Comedy", "horror"),
            GenreSimilarity.parse(" Action / Adventure, Comedy | horror; action "),
        )
    }

    @Test
    fun titlesSharingMoreSemanticGenresRankFirst() {
        val reference = vod("reference", listOf("Action", "Thriller"), year = 2025)
        val oneMatch = vod("one", listOf("Action"), year = 2025)
        val twoMatches = vod("two", listOf("Thriller", "Action"), year = 2021)

        assertTrue(GenreSimilarity.score(reference, twoMatches) > GenreSimilarity.score(reference, oneMatch))
    }

    private fun vod(id: String, genres: List<String>, year: Int) = VodItem(
        id = id,
        playlistId = "playlist",
        kind = VodKind.MOVIE,
        title = id,
        year = year,
        genres = listOf("Provider folder"),
        metadataGenres = genres,
    )
}
