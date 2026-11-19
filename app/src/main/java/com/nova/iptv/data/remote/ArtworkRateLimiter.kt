package com.nova.iptv.data.remote

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException

/** The outside services poster lookup talks to, each with its own pace. */
enum class ArtworkSource(val minIntervalMs: Long) {
    // TMDB allows about 50 requests a second; stay far below it.
    TMDB(100),
    // Apple documents roughly 20 searches a minute for the iTunes Search API.
    ITUNES(3_000),
    OMDB(1_000),
    // TVMaze: 20 calls per 10 seconds.
    TVMAZE(600),
    // Wikimedia asks API clients to keep requests serial and modest.
    WIKIPEDIA(1_000),
}

/**
 * Paces poster lookups per source and backs off when a source says "too many requests".
 *
 * Without it a single title could fire up to ~30 requests in a burst; measured on an Onn TV,
 * Wikipedia then refused 58 of one startup's lookups with HTTP 429. After a 429 or 503 the source
 * is skipped (calls return null at once) for its Retry-After time, or for a minute doubling up to
 * 30 minutes on repeated refusals.
 */
class ArtworkRateLimiter(
    private val now: () -> Long = System::currentTimeMillis,
    private val sleep: suspend (Long) -> Unit = { delay(it) },
) {
    // Written under the coroutine mutex or the object monitor and read without either, so every
    // field is volatile: a 429 recorded on one thread must stop calls on all the others.
    private class State {
        val mutex = Mutex()
        @Volatile var nextAllowedAt = 0L
        @Volatile var blockedUntil = 0L
        @Volatile var backoffMs = 0L
    }

    private val states = ArtworkSource.entries.associateWith { State() }

    fun isBlocked(source: ArtworkSource): Boolean = now() < states.getValue(source).blockedUntil

    /** Runs [block] when [source] may be called; null when the source is backing off or refused. */
    suspend fun <T> call(source: ArtworkSource, block: suspend () -> T): T? {
        val state = states.getValue(source)
        if (now() < state.blockedUntil) return null
        state.mutex.withLock {
            if (now() < state.blockedUntil) return null
            val wait = state.nextAllowedAt - now()
            if (wait > 0) {
                sleep(wait)
                if (now() < state.blockedUntil) return null
            }
            state.nextAllowedAt = now() + source.minIntervalMs
        }
        if (now() < state.blockedUntil) return null
        return try {
            block().also { synchronized(state) { state.backoffMs = 0L } }
        } catch (e: HttpException) {
            if (e.code() == 429 || e.code() == 503) {
                val retryAfterMs = e.response()?.headers()?.get("Retry-After")?.trim()?.toLongOrNull()?.times(1_000)
                refused(source, retryAfterMs)
                null
            } else {
                throw e
            }
        }
    }

    /** Records a "too many requests" answer and blocks [source] for a while. */
    fun refused(source: ArtworkSource, retryAfterMs: Long? = null) {
        val state = states.getValue(source)
        synchronized(state) {
            state.backoffMs = (if (state.backoffMs == 0L) MIN_BACKOFF_MS else state.backoffMs * 2).coerceAtMost(MAX_BACKOFF_MS)
            val wait = retryAfterMs?.takeIf { it > 0 }?.coerceAtMost(MAX_BACKOFF_MS) ?: state.backoffMs
            state.blockedUntil = now() + wait
        }
    }

    companion object {
        const val MIN_BACKOFF_MS = 60_000L
        const val MAX_BACKOFF_MS = 30 * 60_000L
    }
}
