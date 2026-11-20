package com.nova.iptv.core.util

import org.junit.Assert.assertEquals
import org.junit.Test

class PosterUrlsTest {
    private val big = "https://image.tmdb.org/t/p/w600_and_h900_bestv2/abc.jpg"

    @Test
    fun tmdbPostersShrinkToTheCardWidth() {
        assertEquals("https://image.tmdb.org/t/p/w342/abc.jpg", PosterUrls.sized(big, 287))
        assertEquals("https://image.tmdb.org/t/p/w500/abc.jpg", PosterUrls.sized(big, 400))
        assertEquals("https://image.tmdb.org/t/p/w185/abc.jpg", PosterUrls.sized("https://image.tmdb.org/t/p/original/abc.jpg", 120))
    }

    @Test
    fun neverUpsizesOrTouchesOtherHosts() {
        val small = "https://image.tmdb.org/t/p/w342/abc.jpg"
        assertEquals(small, PosterUrls.sized(small, 287))
        assertEquals(small, PosterUrls.sized(small, 700))
        // Wider than any smaller rendition: keep what the catalog has.
        assertEquals(big, PosterUrls.sized(big, 900))
        val provider = "http://provider.example:8080/images/abc.jpg"
        assertEquals(provider, PosterUrls.sized(provider, 287))
        assertEquals("", PosterUrls.sized("", 287))
        assertEquals(big, PosterUrls.sized(big, 0))
    }
}
