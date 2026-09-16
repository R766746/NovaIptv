package com.nova.iptv.player

import com.nova.iptv.core.util.TimeFmt
import com.nova.iptv.data.player.CatchupUrlBuilder
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.PlaylistType
import com.nova.iptv.domain.model.Program
import com.nova.iptv.nav.PlayTarget
import com.nova.iptv.ui.guide.isCatchupAvailable
import com.nova.iptv.ui.guide.isCatchupEligible
import com.nova.iptv.ui.player.QuickChannelItem
import com.nova.iptv.ui.player.QuickListMode
import com.nova.iptv.ui.player.QuickListState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class MiniEpgArchiveNavigationTest {

    @Test
    fun quickChannelItemDetectsCatchupSupport() {
        val channelWithCatchup = Channel(
            id = "ch_catchup",
            playlistId = "p1",
            number = 1,
            name = "Catchup Channel",
            groupName = "General",
            streamUrl = "http://stream.test/live.m3u8",
            catchup = true,
            catchupDays = 7,
        )
        val channelWithTimeshift = Channel(
            id = "ch_timeshift",
            playlistId = "p1",
            number = 2,
            name = "Timeshift Channel",
            groupName = "General",
            streamUrl = "http://stream.test/live2.m3u8",
            timeshift = "3",
        )
        val channelWithoutCatchup = Channel(
            id = "ch_none",
            playlistId = "p1",
            number = 3,
            name = "Standard Channel",
            groupName = "General",
            streamUrl = "http://stream.test/live3.m3u8",
        )

        val item1 = QuickChannelItem(channelWithCatchup, hasCatchup = isCatchupEligible(channelWithCatchup))
        val item2 = QuickChannelItem(channelWithTimeshift, hasCatchup = isCatchupEligible(channelWithTimeshift))
        val item3 = QuickChannelItem(channelWithoutCatchup, hasCatchup = isCatchupEligible(channelWithoutCatchup))

        assertTrue(item1.hasCatchup)
        assertTrue(item2.hasCatchup)
        assertFalse(item3.hasCatchup)
    }

    @Test
    fun guidePolicyValidatesCatchupWindow() {
        val now = 1_700_000_000_000L // arbitrary epoch ms
        val channel = Channel(
            id = "ch1",
            playlistId = "p1",
            number = 1,
            name = "Test Channel",
            groupName = "General",
            streamUrl = "http://test.com/stream.m3u8",
            catchup = true,
            catchupDays = 3,
        )

        // Program ended 1 day ago (within 3 days window) -> eligible
        val programRecent = Program(
            id = "p1",
            channelId = "ch1",
            title = "Yesterday Show",
            startMs = now - TimeUnit.DAYS.toMillis(1) - TimeUnit.HOURS.toMillis(1),
            endMs = now - TimeUnit.DAYS.toMillis(1),
        )
        assertTrue(isCatchupAvailable(channel, programRecent, now))

        // Program ended 5 days ago (beyond 3 days window) -> expired
        val programExpired = Program(
            id = "p2",
            channelId = "ch1",
            title = "Old Show",
            startMs = now - TimeUnit.DAYS.toMillis(5) - TimeUnit.HOURS.toMillis(1),
            endMs = now - TimeUnit.DAYS.toMillis(5),
        )
        assertFalse(isCatchupAvailable(channel, programExpired, now))

        // Program that ends in the future -> not past yet
        val programFuture = Program(
            id = "p3",
            channelId = "ch1",
            title = "Future Show",
            startMs = now + TimeUnit.HOURS.toMillis(1),
            endMs = now + TimeUnit.HOURS.toMillis(2),
        )
        assertFalse(isCatchupAvailable(channel, programFuture, now))
    }

    @Test
    fun quickListStateTransitionsBetweenChannelsAndArchive() {
        val channel = Channel(
            id = "ch_sport",
            playlistId = "p1",
            number = 10,
            name = "Sports HD",
            groupName = "Sports",
            streamUrl = "http://stream.example/live.m3u8",
            catchup = true,
            catchupDays = 7,
        )

        val prog1 = Program(id = "p1", channelId = "ch_sport", title = "Match 1", startMs = 1000L, endMs = 2000L)
        val prog2 = Program(id = "p2", channelId = "ch_sport", title = "Match 2", startMs = 2000L, endMs = 3000L)
        val archiveList = listOf(prog2, prog1) // sorted descending by startMs

        // Default is CHANNELS mode
        val initialState = QuickListState(visible = true)
        assertEquals(QuickListMode.CHANNELS, initialState.mode)
        assertNull(initialState.archiveChannel)
        assertTrue(initialState.archivePrograms.isEmpty())

        // Transition to ARCHIVE mode
        val archiveState = initialState.copy(
            mode = QuickListMode.ARCHIVE,
            archiveChannel = channel,
            archivePrograms = archiveList,
            focusedArchiveProgramId = prog2.id,
        )

        assertEquals(QuickListMode.ARCHIVE, archiveState.mode)
        assertEquals(channel, archiveState.archiveChannel)
        assertEquals(2, archiveState.archivePrograms.size)
        assertEquals("p2", archiveState.focusedArchiveProgramId)

        // Close archive returns to CHANNELS mode
        val returnedState = archiveState.copy(
            mode = QuickListMode.CHANNELS,
            archiveChannel = null,
            archivePrograms = emptyList(),
            focusedArchiveProgramId = null,
        )

        assertEquals(QuickListMode.CHANNELS, returnedState.mode)
        assertNull(returnedState.archiveChannel)
        assertTrue(returnedState.archivePrograms.isEmpty())
    }

    @Test
    fun timeFmtDayLabelFormatsProperly() {
        val now = System.currentTimeMillis()
        val yesterday = now - TimeUnit.DAYS.toMillis(1)
        val twoDaysAgo = now - TimeUnit.DAYS.toMillis(2)

        val todayLabel = TimeFmt.dayLabel(now, "Today", "Yesterday")
        assertEquals("Today", todayLabel)

        val yesterdayLabel = TimeFmt.dayLabel(yesterday, "Today", "Yesterday")
        assertEquals("Yesterday", yesterdayLabel)

        val olderLabel = TimeFmt.dayLabel(twoDaysAgo, "Today", "Yesterday")
        assertFalse(olderLabel == "Today")
        assertFalse(olderLabel == "Yesterday")
        assertTrue(olderLabel.isNotBlank())
    }

    @Test
    fun fallbackProgramConstructsValidCatchupUrl() {
        val now = System.currentTimeMillis()
        val channel = Channel(
            id = "ch_xtream",
            playlistId = "p1",
            number = 1,
            name = "Xtream Live",
            groupName = "General",
            streamUrl = "http://demo.server:8080/live/user/pass/123.ts",
            catchup = true,
            catchupDays = 7,
            catchupSource = "http://demo.server:8080/streaming/timeshift.php",
            xtreamStreamId = "123",
        )

        val playlist = Playlist(
            id = "p1",
            name = "Xtream Service",
            type = PlaylistType.XTREAM,
            url = "http://demo.server:8080",
            username = "user",
            resolvedPassword = "pass",
        )

        val target = PlayTarget.catchup(
            channelId = "ch_xtream",
            programId = "prog_archive_99",
            start = now - 2 * 3600_000L,
            end = now - 1 * 3600_000L, // 60 min duration
            title = "Championship Finals",
            url = null,
        )

        val builder = CatchupUrlBuilder()
        // Synthesize fallback Program as PlayerViewModel does
        val fallbackProgram = Program(
            id = target.id,
            channelId = target.channelId.orEmpty(),
            title = target.title.orEmpty(),
            startMs = target.startMs ?: 0L,
            endMs = target.endMs ?: 0L,
        )

        val catchupUrl = builder.build(channel, fallbackProgram, playlist)
        assertNotNull(catchupUrl)
        assertTrue(catchupUrl!!.contains("timeshift.php"))
        assertTrue(catchupUrl.contains("duration=60"))
    }
}
