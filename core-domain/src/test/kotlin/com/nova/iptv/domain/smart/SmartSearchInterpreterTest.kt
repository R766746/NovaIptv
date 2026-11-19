package com.nova.iptv.domain.smart

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class SmartSearchInterpreterTest {

    private fun interpret(q: String) = SmartSearchInterpreter.interpret(q, currentYear = 2026)

    @Test
    fun liveFootballRightNow() {
        val i = interpret("live football right now")
        assertTrue(i.isNaturalLanguage)
        assertEquals(SearchKind.LIVE, i.kindFilter)
        assertEquals(TimeIntent.NOW, i.timeIntent)
        assertEquals(setOf("football"), i.genreTokens)
        assertEquals("", i.keywordQuery)
    }

    @Test
    fun ninetiesSciFiMovies() {
        val i = interpret("90s sci-fi movies")
        assertEquals(SearchKind.MOVIE, i.kindFilter)
        assertEquals(1990..1999, i.yearRange)
        assertEquals(setOf("sci-fi"), i.genreTokens)
        assertEquals("", i.keywordQuery)
        assertNull(i.timeIntent)
    }

    @Test
    fun kidsShowsTonightIsAGuideQuery() {
        val i = interpret("kids shows tonight")
        assertEquals(TimeIntent.TONIGHT, i.timeIntent)
        assertEquals(SearchKind.LIVE, i.kindFilter)
        assertEquals(setOf("kids"), i.genreTokens)
    }

    @Test
    fun fillerPhrasesAreStrippedFromTheKeyword() {
        val i = interpret("show me comedy series with Steve Carell")
        assertTrue(i.isNaturalLanguage)
        assertEquals(SearchKind.SERIES, i.kindFilter)
        assertEquals(setOf("comedy"), i.genreTokens)
        assertEquals("steve carell", i.keywordQuery)
    }

    @Test
    fun plainTitleQueriesStayPlain() {
        for (q in listOf("breaking bad", "bbc one", "the office", "1917", "2012", "something borrowed", "Pokémon")) {
            val i = interpret(q)
            assertFalse("'$q' must not be treated as a sentence", i.isNaturalLanguage)
            assertEquals(q, i.keywordQuery)
            assertNull(i.kindFilter)
            assertNull(i.yearRange)
        }
    }

    @Test
    fun decadesAndYears() {
        assertEquals(1980..1989, interpret("80s action movies").yearRange)
        assertEquals(1990..1999, interpret("1990s horror").yearRange)
        assertEquals(2000..2009, interpret("2000s comedy movies").yearRange)
        assertEquals(1990..1999, interpret("nineties thrillers").yearRange)
        assertEquals(2015..2015, interpret("movies 2015").yearRange)
        // A year that has not happened is a title, not a filter.
        assertEquals(null, interpret("movies 2049").yearRange)
        assertEquals("2049", interpret("movies 2049").keywordQuery)
    }

    @Test
    fun scienceFictionPhrasesAllMeanSciFi() {
        for (q in listOf("science fiction films", "scifi movies", "sci fi movies", "sci-fi")) {
            assertEquals(q, setOf("sci-fi"), interpret(q).genreTokens)
        }
    }

    @Test
    fun genreMatchingUsesAliasesWithoutSubstringFalsePositives() {
        assertTrue(SmartSearchInterpreter.matchesGenre("sci-fi", listOf("Science Fiction")))
        assertTrue(SmartSearchInterpreter.matchesGenre("sci-fi", listOf("Action, Sci-Fi")))
        assertTrue(SmartSearchInterpreter.matchesGenre("football", listOf("Soccer")))
        assertTrue(SmartSearchInterpreter.matchesGenre("kids", listOf("Children's")))
        assertFalse(SmartSearchInterpreter.matchesGenre("war", listOf("Star Wars")))
        assertFalse(SmartSearchInterpreter.matchesGenre("drama", listOf("Comedy")))
    }

    @Test
    fun timeWindows() {
        val zone = ZoneId.of("UTC")
        val at = { h: Int -> LocalDateTime.of(2026, 11, 19, h, 0).toInstant(ZoneOffset.UTC).toEpochMilli() }
        val now = interpret("news on now").timeWindow(at(14), zone)!!
        assertEquals(at(14), now.first)
        assertEquals(at(14), now.last)

        val afternoon = interpret("movies tonight").timeWindow(at(14), zone)!!
        assertEquals(at(18), afternoon.first)
        assertEquals(LocalDateTime.of(2026, 11, 20, 2, 0).toInstant(ZoneOffset.UTC).toEpochMilli(), afternoon.last)

        val evening = interpret("movies tonight").timeWindow(at(21), zone)!!
        assertEquals("starts now once the evening has begun", at(21), evening.first)
    }

    @Test
    fun typoTolerantTitleScore() {
        assertTrue(TextSimilarity.queryInTitle("breking bad", "Breaking Bad (2008)") > 0.9)
        assertTrue(TextSimilarity.queryInTitle("stranger thngs", "Stranger Things") > 0.9)
        assertTrue(TextSimilarity.queryInTitle("breking bad", "The Good Place") < 0.75)
    }

    @Test
    fun categoryScopeKeepsTheTabsKind() {
        val inMovies = SmartSearchInterpreter.interpret("90s comedy", 2026, scope = SearchKind.MOVIE)
        assertTrue(inMovies.isNaturalLanguage)
        assertEquals(SearchKind.MOVIE, inMovies.kindFilter)
        assertEquals(1990..1999, inMovies.yearRange)
        assertEquals(setOf("comedy"), inMovies.genreTokens)

        // A kind word for another tab does not move the search out of this one.
        val seriesWord = SmartSearchInterpreter.interpret("comedy series", 2026, scope = SearchKind.MOVIE)
        assertEquals(SearchKind.MOVIE, seriesWord.kindFilter)
        assertEquals(setOf("comedy"), seriesWord.genreTokens)
        assertEquals("", seriesWord.keywordQuery)

        val inLive = SmartSearchInterpreter.interpret("live sports", 2026, scope = SearchKind.LIVE)
        assertEquals(SearchKind.LIVE, inLive.kindFilter)
        assertEquals(setOf("sports"), inLive.genreTokens)
        assertEquals("", inLive.keywordQuery)
    }

    @Test
    fun categoryScopeLeavesPlainTitlesAlone() {
        // Naming the tab is not a hint: "movies" in Movies is still a title search.
        val tabWord = SmartSearchInterpreter.interpret("movies", 2026, scope = SearchKind.MOVIE)
        assertFalse(tabWord.isNaturalLanguage)
        assertEquals("movies", tabWord.keywordQuery)
        assertEquals(SearchKind.MOVIE, tabWord.kindFilter)

        val title = SmartSearchInterpreter.interpret("the office", 2026, scope = SearchKind.SERIES)
        assertFalse(title.isNaturalLanguage)
        assertEquals("the office", title.keywordQuery)

        // Movies have no guide: "tonight" there is a title, and "comedy tonight" is just comedy.
        assertFalse(SmartSearchInterpreter.interpret("tonight", 2026, scope = SearchKind.MOVIE).isNaturalLanguage)
        val comedyTonight = SmartSearchInterpreter.interpret("comedy tonight", 2026, scope = SearchKind.MOVIE)
        assertNull(comedyTonight.timeIntent)
        assertEquals(SearchKind.MOVIE, comedyTonight.kindFilter)
        assertEquals(setOf("comedy"), comedyTonight.genreTokens)

        // Live TV keeps the time.
        val liveTonight = SmartSearchInterpreter.interpret("football tonight", 2026, scope = SearchKind.LIVE)
        assertEquals(TimeIntent.TONIGHT, liveTonight.timeIntent)
        assertEquals(SearchKind.LIVE, liveTonight.kindFilter)
    }
}
