package com.nova.iptv.ui.guide

import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.Program

private const val DAY_MS = 24L * 60 * 60 * 1_000

/** Null keeps the now-line off-screen instead of pinning it to an edge. */
fun guideNowFraction(nowMs: Long, windowStartMs: Long, windowEndMs: Long): Float? {
    if (windowEndMs <= windowStartMs || nowMs !in windowStartMs..windowEndMs) return null
    return ((nowMs - windowStartMs).toDouble() / (windowEndMs - windowStartMs)).toFloat()
}

fun isCatchupEligible(channel: Channel): Boolean =
    channel.catchup || channel.catchupSource.isNotBlank() || channel.timeshift.isNotBlank()

fun catchupExpiresAt(channel: Channel, program: Program): Long? = when {
    !isCatchupEligible(channel) -> null
    channel.catchupDays <= 0 -> Long.MAX_VALUE
    else -> program.endMs + channel.catchupDays * DAY_MS
}

fun isCatchupAvailable(channel: Channel, program: Program, nowMs: Long): Boolean {
    if (!program.isPast(nowMs)) return false
    return catchupExpiresAt(channel, program)?.let { it == Long.MAX_VALUE || nowMs < it } == true
}

fun findGuideRowIndexByNumber(rows: List<com.nova.iptv.domain.model.GuideRow>, number: Int): Int =
    rows.indexOfFirst { it.channel.number == number }

fun appendDigitBuffer(current: String, digit: Int, maxDigits: Int = 4): String =
    (current + digit).take(maxDigits)

