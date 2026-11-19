package com.nova.iptv.domain.smart

/**
 * How a stream has behaved lately on this device.
 *
 * [score] is in [-1, 1]: positive after recent successful starts, negative after recent failures,
 * fading back to 0 as the events age. [recentlyFailing] is true when its latest event is a failure
 * within [StreamHealthTracker.failingWindowMs].
 */
data class StreamHealth(val score: Double, val recentlyFailing: Boolean) {
    companion object {
        val UNKNOWN = StreamHealth(0.0, recentlyFailing = false)
    }
}

/**
 * Remembers, in memory only, whether each stream (keyed by channel id: never a URL) recently
 * started or failed, so backup choices can prefer streams that have just worked over ones that have
 * just broken. Nothing is persisted or logged; the record is gone when the app process ends.
 *
 * Bounded to [maxStreams] entries (least recently updated dropped first). Thread-safe.
 */
class StreamHealthTracker(
    private val clock: () -> Long = System::currentTimeMillis,
    private val halfLifeMs: Long = 30 * 60_000L,
    val failingWindowMs: Long = 10 * 60_000L,
    private val maxStreams: Int = 2_000,
) {
    private class Record(var lastSuccessMs: Long = 0L, var lastFailureMs: Long = 0L, var successes: Double = 0.0, var failures: Double = 0.0, var updatedMs: Long = 0L)

    private val records = object : LinkedHashMap<String, Record>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Record>?) = size > maxStreams
    }

    fun recordSuccess(streamId: String) = update(streamId) { r, now ->
        decay(r, now)
        r.successes += 1.0
        r.lastSuccessMs = now
    }

    fun recordFailure(streamId: String) = update(streamId) { r, now ->
        decay(r, now)
        r.failures += 1.0
        r.lastFailureMs = now
    }

    fun health(streamId: String): StreamHealth = synchronized(records) {
        val r = records[streamId] ?: return StreamHealth.UNKNOWN
        val now = clock()
        val s = r.successes * fade(now - r.updatedMs)
        val f = r.failures * fade(now - r.updatedMs)
        val score = if (s + f <= 0.0) 0.0 else ((s - f) / (s + f + 1.0)).coerceIn(-1.0, 1.0)
        val failing = r.lastFailureMs > r.lastSuccessMs && now - r.lastFailureMs <= failingWindowMs
        StreamHealth(score, failing)
    }

    fun clear() = synchronized(records) { records.clear() }

    private inline fun update(streamId: String, block: (Record, Long) -> Unit) {
        if (streamId.isBlank()) return
        synchronized(records) {
            val now = clock()
            val r = records.getOrPut(streamId) { Record() }
            block(r, now)
            r.updatedMs = now
        }
    }

    private fun decay(r: Record, now: Long) {
        if (r.updatedMs == 0L) return
        val f = fade(now - r.updatedMs)
        r.successes *= f
        r.failures *= f
    }

    private fun fade(ageMs: Long): Double =
        if (ageMs <= 0) 1.0 else Math.pow(0.5, ageMs.toDouble() / halfLifeMs)
}

/**
 * Orders backup candidates: streams that failed in the last few minutes go last; then the caller's
 * own preference rank (lower is better, e.g. "another provider, guide-id match first"); then the
 * healthier stream first. With no health data this is exactly the caller's rank order.
 */
object HealthAwareRanking {
    fun <T> order(
        candidates: List<T>,
        rank: (T) -> Int,
        health: (T) -> StreamHealth,
    ): List<T> = candidates
        .map { Triple(it, rank(it), health(it)) }
        .sortedWith(
            compareBy<Triple<T, Int, StreamHealth>> { it.third.recentlyFailing }
                .thenBy { it.second }
                .thenByDescending { it.third.score },
        )
        .map { it.first }
}
