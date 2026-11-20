package com.nova.iptv.ui.guide

import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.Program

private const val DAY_MS = 24L * 60 * 60 * 1_000

/** Null keeps the now-line off-screen instead of pinning it to an edge. */
fun guideNowFraction(nowMs: Long, windowStartMs: Long, windowEndMs: Long): Float? {
    if (windowEndMs <= windowStartMs || nowMs !in windowStartMs..windowEndMs) return null
    return ((nowMs - windowStartMs).toDouble() / (windowEndMs - windowStartMs)).toFloat()
}

fun isCatchupEligible(channel: Channel): Boolean = channel.hasCatchup

fun catchupExpiresAt(channel: Channel, program: Program): Long? = when {
    !channel.hasCatchup -> null
    else -> program.endMs + channel.catchupWindowDays * DAY_MS
}

fun isCatchupAvailable(channel: Channel, program: Program, nowMs: Long): Boolean {
    if (!program.isPast(nowMs)) return false
    return catchupExpiresAt(channel, program)?.let { nowMs < it } == true
}

fun findGuideRowIndexByNumber(rows: List<com.nova.iptv.domain.model.GuideRow>, number: Int): Int =
    rows.indexOfFirst { it.channel.number == number }

fun appendDigitBuffer(current: String, digit: Int, maxDigits: Int = 4): String =
    (current + digit).take(maxDigits)

/**
 * The row to focus when the guide is rebuilt (Back from fullscreen): the channel that had focus,
 * or -1 when it is no longer listed (another category, or it was removed).
 */
fun guideReturnRowIndex(channelIds: List<String>, focusedChannelId: String?): Int =
    focusedChannelId?.let(channelIds::indexOf) ?: -1
