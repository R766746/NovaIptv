package com.nova.iptv.ui.mobile.guide

import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.Program
import org.junit.Assert.assertEquals
import org.junit.Test

class MobileGuideTapPolicyTest {

    private val liveOnlyChannel = Channel(
        id = "ch-1",
        playlistId = "p1",
        number = 101,
        name = "Sports HD",
        groupName = "Sports",
        streamUrl = "http://provider/live/101.ts",
        catchup = false,
        catchupDays = 0,
    )

    private val catchupChannel = liveOnlyChannel.copy(
        id = "ch-2",
        catchup = true,
        catchupDays = 3,
    )

    @Test
    fun `currently airing program tunes live channel`() {
        val now = 1_000_000L
        val airing = Program(
            id = "prog-now",
            channelId = catchupChannel.id,
            title = "Live Match",
            startMs = now - 600_000L,
            endMs = now + 1_200_000L,
        )
        assertEquals(
            GuideProgramTapAction.TUNE_LIVE,
            resolveGuideProgramTap(airing, catchupChannel, now),
        )
    }

    @Test
    fun `future program opens future action sheet instead of tuning live`() {
        val now = 1_000_000L
        val upcoming = Program(
            id = "prog-future",
            channelId = liveOnlyChannel.id,
            title = "Late Night News",
            startMs = now + 3_600_000L,
            endMs = now + 5_400_000L,
        )
        assertEquals(
            GuideProgramTapAction.OPEN_FUTURE_SHEET,
            resolveGuideProgramTap(upcoming, liveOnlyChannel, now),
        )
    }

    @Test
    fun `past program plays catchup when channel supports archive and tunes live otherwise`() {
        val now = 5_000_000L
        val past = Program(
            id = "prog-past",
            channelId = catchupChannel.id,
            title = "Morning Highlights",
            startMs = now - 7_200_000L,
            endMs = now - 3_600_000L,
        )
        assertEquals(
            GuideProgramTapAction.PLAY_CATCHUP,
            resolveGuideProgramTap(past, catchupChannel, now),
        )
        assertEquals(
            GuideProgramTapAction.TUNE_LIVE,
            resolveGuideProgramTap(past, liveOnlyChannel, now),
        )
    }
}
