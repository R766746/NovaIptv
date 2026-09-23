package com.nova.iptv.core.util

import java.util.Locale

/**
 * The recording settings the phone exposes, and the rules behind them.
 *
 * The recording subsystem has always had fixed limits — at most [DEFAULT_CONCURRENT] captures at once,
 * three minutes of padding, files kept until they are deleted — but only the TV Settings screen showed
 * any of them, and the concurrent limit was not adjustable at all. This is the one place those choices
 * are clamped and described, so the service, the scheduler and the screen cannot disagree.
 */
object RecordingSettingsPolicy {

    /** Matches the hard cap the recording service shipped with; used when the setting is unusable. */
    const val DEFAULT_CONCURRENT = 2
    const val DEFAULT_PADDING_MIN = 3

    val CONCURRENT_CHOICES = listOf(1, 2, 3)
    val PADDING_CHOICES_MIN = listOf(0, 1, 3, 5, 10)

    /** A stored value that is not one of the choices (an old backup, a hand-edited file) falls back. */
    fun concurrent(limit: Int): Int =
        limit.takeIf { it in CONCURRENT_CHOICES } ?: DEFAULT_CONCURRENT

    fun paddingMinutes(minutes: Int): Int =
        minutes.takeIf { it in PADDING_CHOICES_MIN } ?: DEFAULT_PADDING_MIN

    /** True when one more capture may start with [active] already running. */
    fun canStartAnother(active: Int, limit: Int): Boolean =
        active.coerceAtLeast(0) < concurrent(limit)

    /** The next value of a tap-to-cycle row, wrapping at the end of [choices]. */
    fun nextChoice(current: Int, choices: List<Int>): Int {
        if (choices.isEmpty()) return current
        val index = choices.indexOf(current)
        return choices[(index + 1).mod(choices.size)]
    }

    /** Storage used by recordings, in the units a person reads. Deterministic: tests pin the strings. */
    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return if (safe < 1_000_000_000L) {
            String.format(Locale.US, "%.1f MB", safe / 1_000_000.0)
        } else {
            String.format(Locale.US, "%.2f GB", safe / 1_000_000_000.0)
        }
    }
}
