package com.nova.iptv.player

import com.nova.iptv.data.player.MatchConfidence
import com.nova.iptv.data.player.SubtitleCandidate
import com.nova.iptv.data.player.SubtitleMatchPolicy
import com.nova.iptv.data.player.SubtitleMediaType
import com.nova.iptv.data.player.SubtitleRequest
import com.nova.iptv.data.player.SubtitleTitles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleMatchPolicyTest {

    private fun movie(title: String = "Dune", year: Int? = 2021, tmdb: Int? = 438631, lang: String = "en") =
        SubtitleRequest(SubtitleMediaType.MOVIE, title, year, tmdb, lang)

    private fun episodeReq(title: String = "Dark", tmdb: Int? = 70523, season: Int? = 1, episode: Int? = 3) =
        SubtitleRequest(SubtitleMediaType.EPISODE, title, 2017, tmdb, "en", season, episode)

    private fun cand(
        fileId: Int,
        title: String = "Dune",
        year: Int? = 2021,
        tmdb: Int? = 438631,
        type: String = "Movie",
        lang: String = "en",
        downloads: Int = 100,
        trusted: Boolean = false,
        parentTitle: String = "",
        parentTmdb: Int? = null,
        season: Int? = null,
        episode: Int? = null,
        foreignOnly: Boolean = false,
        machine: Boolean = false,
        ai: Boolean = false,
    ) = SubtitleCandidate(
        fileId = fileId, fileName = "f$fileId.srt", language = lang, release = "release $fileId",
        downloads = downloads, featureType = type, title = title, year = year, tmdbId = tmdb, imdbId = null,
        parentTitle = parentTitle, parentTmdbId = parentTmdb, parentImdbId = null, season = season, episode = episode,
        fromTrusted = trusted, foreignPartsOnly = foreignOnly, machineTranslated = machine, aiTranslated = ai,
        votes = 0, ratings = 0.0,
    )

    private fun confidenceOf(request: SubtitleRequest, c: SubtitleCandidate): MatchConfidence =
        SubtitleMatchPolicy.rate(request, listOf(c)).single().confidence

    // --- movies ---------------------------------------------------------------------------------

    @Test
    fun `exact id and title is HIGH`() {
        assertEquals(MatchConfidence.HIGH, confidenceOf(movie(), cand(1)))
    }

    @Test
    fun `wrong movie with a different id and title is rejected`() {
        assertEquals(MatchConfidence.LOW, confidenceOf(movie(), cand(1, title = "Dune Drifter", tmdb = 999)))
    }

    @Test
    fun `same title with a different year is a remake and is rejected`() {
        assertEquals(MatchConfidence.LOW, confidenceOf(movie(year = 2021, tmdb = null), cand(1, year = 1984, tmdb = 841)))
    }

    @Test
    fun `year one apart is plausible but not proof`() {
        assertEquals(MatchConfidence.MEDIUM, confidenceOf(movie(year = 2021, tmdb = null), cand(1, year = 2020, tmdb = 1)))
    }

    @Test
    fun `title and exact year without any id is HIGH when unambiguous`() {
        assertEquals(MatchConfidence.HIGH, confidenceOf(movie(tmdb = null), cand(1, tmdb = 438631)))
    }

    @Test
    fun `title without a year is never auto-applied`() {
        assertEquals(MatchConfidence.MEDIUM, confidenceOf(movie(year = null, tmdb = null), cand(1)))
    }

    @Test
    fun `a wrong stored id does not block the correct title and year`() {
        // The playlist id came from a loose poster match; the subtitle's own identity is right.
        assertEquals(MatchConfidence.HIGH, confidenceOf(movie(tmdb = 12345), cand(1, tmdb = 438631)))
    }

    @Test
    fun `matching id with a different title is left to the user`() {
        assertEquals(MatchConfidence.MEDIUM, confidenceOf(movie(title = "Dune Part One"), cand(1, title = "Dune")))
    }

    @Test
    fun `two films with the same title and year are ambiguous`() {
        val rated = SubtitleMatchPolicy.rate(
            movie(title = "Heat", year = 1995, tmdb = null),
            listOf(cand(1, title = "Heat", year = 1995, tmdb = 949), cand(2, title = "Heat", year = 1995, tmdb = 77777)),
        )
        assertTrue(rated.all { it.confidence == MatchConfidence.MEDIUM })
        assertNull(SubtitleMatchPolicy.autoPick(rated))
    }

    @Test
    fun `an id-confirmed match stays HIGH despite a same-name film`() {
        val rated = SubtitleMatchPolicy.rate(
            movie(title = "Heat", year = 1995, tmdb = 949),
            listOf(cand(1, title = "Heat", year = 1995, tmdb = 949), cand(2, title = "Heat", year = 1995, tmdb = 77777)),
        )
        assertEquals(1, SubtitleMatchPolicy.autoPick(rated)?.candidate?.fileId)
    }

    @Test
    fun `high download count never beats identity`() {
        val rated = SubtitleMatchPolicy.rate(
            movie(),
            listOf(
                cand(1, title = "Dune", year = 1984, tmdb = 841, downloads = 900_000),
                cand(2, downloads = 12),
            ),
        )
        assertEquals(2, SubtitleMatchPolicy.autoPick(rated)?.candidate?.fileId)
        assertFalse(SubtitleMatchPolicy.manualList(rated).any { it.candidate.fileId == 1 })
    }

    @Test
    fun `an episode result is never used for a movie`() {
        assertEquals(MatchConfidence.LOW, confidenceOf(movie(), cand(1, type = "Episode")))
    }

    // --- episodes -------------------------------------------------------------------------------

    @Test
    fun `exact series, season and episode is HIGH`() {
        val c = cand(1, title = "Secrets", type = "Episode", parentTitle = "Dark", parentTmdb = 70523, season = 1, episode = 3)
        assertEquals(MatchConfidence.HIGH, confidenceOf(episodeReq(), c))
    }

    @Test
    fun `wrong series is rejected`() {
        val c = cand(1, type = "Episode", parentTitle = "Dark Matter", parentTmdb = 1111, season = 1, episode = 3)
        assertEquals(MatchConfidence.LOW, confidenceOf(episodeReq(), c))
    }

    @Test
    fun `wrong season or episode is rejected`() {
        val season2 = cand(1, type = "Episode", parentTitle = "Dark", parentTmdb = 70523, season = 2, episode = 3)
        val episode4 = cand(2, type = "Episode", parentTitle = "Dark", parentTmdb = 70523, season = 1, episode = 4)
        assertEquals(MatchConfidence.LOW, confidenceOf(episodeReq(), season2))
        assertEquals(MatchConfidence.LOW, confidenceOf(episodeReq(), episode4))
    }

    @Test
    fun `result without season and episode cannot match an episode`() {
        val c = cand(1, type = "Episode", parentTitle = "Dark", parentTmdb = 70523)
        assertEquals(MatchConfidence.LOW, confidenceOf(episodeReq(), c))
    }

    @Test
    fun `a movie result is never used for an episode`() {
        assertEquals(MatchConfidence.LOW, confidenceOf(episodeReq(), cand(1, title = "Dark", type = "Movie", season = 1, episode = 3)))
    }

    @Test
    fun `missing episode metadata fails instead of searching as a movie`() {
        assertEquals(SubtitleRequest.MISSING_EPISODE_METADATA, episodeReq(season = null).problem())
        assertEquals(SubtitleRequest.MISSING_EPISODE_METADATA, episodeReq(episode = 0).problem())
        assertEquals(SubtitleRequest.MISSING_TITLE, episodeReq(title = "").problem())
        assertNull(episodeReq().problem())
    }

    // --- quality filters and ordering -----------------------------------------------------------

    @Test
    fun `wrong language is rejected and regional variants are accepted`() {
        assertEquals(MatchConfidence.LOW, confidenceOf(movie(lang = "en"), cand(1, lang = "fr")))
        assertEquals(MatchConfidence.HIGH, confidenceOf(movie(lang = "pt"), cand(1, lang = "pt-BR")))
    }

    @Test
    fun `machine and AI translations are rejected`() {
        assertEquals(MatchConfidence.LOW, confidenceOf(movie(), cand(1, machine = true)))
        assertEquals(MatchConfidence.LOW, confidenceOf(movie(), cand(1, ai = true)))
    }

    @Test
    fun `foreign-parts-only subtitles are offered but never auto-applied`() {
        assertEquals(MatchConfidence.MEDIUM, confidenceOf(movie(), cand(1, foreignOnly = true)))
    }

    @Test
    fun `trusted uploader wins among equally correct results`() {
        val rated = SubtitleMatchPolicy.rate(movie(), listOf(cand(1, downloads = 5000), cand(2, downloads = 10, trusted = true)))
        assertEquals(2, SubtitleMatchPolicy.autoPick(rated)?.candidate?.fileId)
    }

    @Test
    fun `merge keeps the better rating of a result found twice`() {
        val low = SubtitleMatchPolicy.rate(movie(year = 1984, tmdb = null), listOf(cand(1)))
        val high = SubtitleMatchPolicy.rate(movie(), listOf(cand(1)))
        assertEquals(MatchConfidence.HIGH, SubtitleMatchPolicy.merge(low, high).single().confidence)
    }

    // --- titles and ids -------------------------------------------------------------------------

    @Test
    fun `provider titles are normalised before matching`() {
        assertTrue(SubtitleTitles.matches("TM: Leo (2023) [Tamil] 1080p", "Leo"))
        assertTrue(SubtitleTitles.matches("Amélie", "Amelie"))
        assertTrue(SubtitleTitles.matches("Fast & Furious", "Fast and Furious"))
        assertFalse(SubtitleTitles.matches("The Batman", "Batman"))
        assertTrue(SubtitleTitles.matches("Jaws: The Revenge", "Jaws: The Revenge"))
        assertEquals("Jaws: The Revenge", SubtitleTitles.searchQuery("Jaws: The Revenge"))
        assertEquals("Dune", SubtitleTitles.searchQuery("EN | Dune (2021) 4K"))
        assertFalse(SubtitleTitles.matches("", ""))
    }

    @Test
    fun `stored tmdb ids are parsed safely`() {
        assertEquals(123, SubtitleRequest.parseTmdbId("00123"))
        assertEquals(123, SubtitleRequest.parseTmdbId("tv/123"))
        assertNull(SubtitleRequest.parseTmdbId("0"))
        assertNull(SubtitleRequest.parseTmdbId(""))
        assertNull(SubtitleRequest.parseTmdbId(null))
    }

    // --- a longer official title on OpenSubtitles ----------------------------------------------

    private val jw4 = movie(title = "John Wick: Chapter 4 (2023) (Telugu)", year = 2023, tmdb = 1)

    @Test
    fun `a longer official title with the same year is offered, not auto-applied`() {
        // Measured: OpenSubtitles names this film "John Wick: Chapter 4 - Hagakure".
        val hagakure = cand(1, title = "John Wick: Chapter 4 - Hagakure", year = 2023, tmdb = 603692)
        assertEquals(MatchConfidence.MEDIUM, confidenceOf(jw4, hagakure))
    }

    @Test
    fun `a longer official title with the matching id is exact`() {
        val hagakure = cand(1, title = "John Wick: Chapter 4 - Hagakure", year = 2023, tmdb = 603692)
        assertEquals(MatchConfidence.HIGH, confidenceOf(jw4.copy(tmdbId = 603692), hagakure))
    }

    @Test
    fun `a longer title needs the same year`() {
        assertEquals(MatchConfidence.LOW, confidenceOf(jw4, cand(1, title = "John Wick: Chapter 4 - Hagakure", year = null, tmdb = 9)))
        assertEquals(MatchConfidence.LOW, confidenceOf(jw4.copy(year = null), cand(1, title = "John Wick: Chapter 4 - Hagakure", year = 2023, tmdb = 9)))
        // The first film is a stem of the request too, but its year rules it out.
        assertEquals(MatchConfidence.LOW, confidenceOf(jw4, cand(1, title = "John Wick", year = 2014, tmdb = 9)))
    }

    @Test
    fun `extended titles only drop whole segments after a separator`() {
        assertTrue(SubtitleTitles.matchesExtended("John Wick: Chapter 4", "John Wick: Chapter 4 - Hagakure"))
        assertTrue(SubtitleTitles.matchesExtended("Mission: Impossible - Dead Reckoning Part One", "Mission: Impossible"))
        assertFalse(SubtitleTitles.matchesExtended("Alien", "Aliens"))
        assertFalse(SubtitleTitles.matchesExtended("Dune", "Dune"))
        assertFalse(SubtitleTitles.matchesExtended("Dune", "Dune Drifter"))
    }
}
