package com.nova.iptv.domain.support

/** What the app remembers about the optional "support / rate Vesper" reminder. */
data class SupportPromptRecord(
    val firstSeenAtMs: Long = 0L,
    val playbackCount: Int = 0,
    val timesShown: Int = 0,
    val lastShownAtMs: Long = 0L,
    val optedOut: Boolean = false,
)

/**
 * The reminder is deliberately rare: first after [MIN_DAYS] days and [MIN_PLAYBACKS]
 * playbacks, then at most once more, [SNOOZE_DAYS] days after "Maybe later".
 * Rating, opening Support or "Don't ask again" ends it for good.
 */
object SupportPromptPolicy {
    const val MIN_DAYS = 14L
    const val MIN_PLAYBACKS = 10
    const val SNOOZE_DAYS = 90L
    const val MAX_SHOWS = 2
    private const val DAY_MS = 24L * 60 * 60 * 1000

    fun shouldShow(record: SupportPromptRecord, nowMs: Long): Boolean {
        if (record.optedOut || record.timesShown >= MAX_SHOWS) return false
        if (record.firstSeenAtMs <= 0L || record.playbackCount < MIN_PLAYBACKS) return false
        if (nowMs - record.firstSeenAtMs < MIN_DAYS * DAY_MS) return false
        return record.timesShown == 0 || nowMs - record.lastShownAtMs >= SNOOZE_DAYS * DAY_MS
    }
}
