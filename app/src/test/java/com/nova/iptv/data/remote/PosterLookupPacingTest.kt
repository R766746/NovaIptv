package com.nova.iptv.data.remote

import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.HttpException
import retrofit2.Response
import java.io.File

class PosterLookupPacingTest {
    @get:Rule val tmp = TemporaryFolder()

    private var clock = 0L
    private val slept = ArrayList<Long>()

    private fun limiter() = ArtworkRateLimiter(now = { clock }, sleep = { ms -> slept += ms; clock += ms })

    private fun http(code: Int, retryAfter: String? = null): HttpException {
        val raw = okhttp3.Response.Builder()
            .request(okhttp3.Request.Builder().url("https://example.invalid/").build())
            .protocol(okhttp3.Protocol.HTTP_1_1)
            .code(code).message("x")
            .apply { if (retryAfter != null) header("Retry-After", retryAfter) }
            .build()
        return HttpException(Response.error<Any>("".toResponseBody(), raw))
    }

    @Test
    fun `calls to one source are spaced by its interval`() = runBlocking {
        val l = limiter()
        l.call(ArtworkSource.WIKIPEDIA) { 1 }
        l.call(ArtworkSource.WIKIPEDIA) { 2 }
        l.call(ArtworkSource.TMDB) { 3 } // another source does not wait for Wikipedia
        assertEquals(listOf(1_000L), slept)
    }

    @Test
    fun `too many requests blocks the source, honouring Retry-After`() = runBlocking {
        val l = limiter()
        assertNull(l.call(ArtworkSource.WIKIPEDIA) { throw http(429, retryAfter = "120") })
        assertTrue(l.isBlocked(ArtworkSource.WIKIPEDIA))
        assertNull(l.call(ArtworkSource.WIKIPEDIA) { "never runs" })
        clock += 120_001
        assertEquals("ok", l.call(ArtworkSource.WIKIPEDIA) { "ok" })
    }

    @Test
    fun `repeated refusals double the back-off up to the cap`() {
        val l = limiter()
        l.refused(ArtworkSource.ITUNES)
        assertTrue(l.isBlocked(ArtworkSource.ITUNES))
        clock += ArtworkRateLimiter.MIN_BACKOFF_MS
        assertFalse(l.isBlocked(ArtworkSource.ITUNES))
        l.refused(ArtworkSource.ITUNES)
        clock += ArtworkRateLimiter.MIN_BACKOFF_MS
        assertTrue("second refusal waits twice as long", l.isBlocked(ArtworkSource.ITUNES))
        repeat(10) { l.refused(ArtworkSource.ITUNES) }
        clock += ArtworkRateLimiter.MAX_BACKOFF_MS
        assertFalse(l.isBlocked(ArtworkSource.ITUNES))
    }

    @Test
    fun `other HTTP errors are not treated as rate limits`() {
        val l = limiter()
        val thrown = runCatching { runBlocking { l.call(ArtworkSource.TMDB) { throw http(404) } } }.exceptionOrNull()
        assertTrue(thrown is HttpException)
        assertFalse(l.isBlocked(ArtworkSource.TMDB))
    }

    @Test
    fun `a host is dead after three failures in a row and rechecked every half hour`() {
        val hosts = PosterHostLogic(now = { clock })
        val h = "http://posters.invalid:8080"
        hosts.failure(h)
        hosts.failure(h)
        assertTrue(hosts.shouldTry(h))
        assertTrue(hosts.failure(h))
        assertTrue(hosts.isDead(h))
        assertFalse(hosts.shouldTry(h))
        clock += PosterHostLogic.RECHECK_MS
        assertTrue("one recheck goes through", hosts.shouldTry(h))
        assertFalse("but only one", hosts.shouldTry(h))
        assertTrue("a success revives it", hosts.success(h))
        assertFalse(hosts.isDead(h))
    }

    @Test
    fun `a success between failures keeps a host alive`() {
        val hosts = PosterHostLogic(now = { clock })
        val h = "https://image.tmdb.org:443"
        hosts.failure(h)
        hosts.failure(h)
        hosts.success(h)
        hosts.failure(h)
        assertFalse(hosts.isDead(h))
    }

    @Test
    fun `attempts are remembered across restarts and forgotten after two weeks`() {
        val file = File(tmp.root, "attempts.tsv")
        ArtworkAttempts(file, now = { clock }).markTried("movie:1")
        assertTrue(ArtworkAttempts(file, now = { clock }).recentlyTried("movie:1"))
        assertFalse(ArtworkAttempts(file, now = { clock }).recentlyTried("movie:2"))
        clock += ArtworkAttempts.RETRY_AFTER_MS
        assertFalse(ArtworkAttempts(file, now = { clock }).recentlyTried("movie:1"))
    }
}
