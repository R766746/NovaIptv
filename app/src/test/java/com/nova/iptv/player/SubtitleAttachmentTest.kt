package com.nova.iptv.player

import com.nova.iptv.data.player.SideloadResult
import com.nova.iptv.data.player.awaitSubtitleAttachment
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class SubtitleAttachmentTest {

    @Test
    fun `timeout restores the previous source once`() = runTest {
        val outcome = CompletableDeferred<SideloadResult>()
        var loaded = 0
        var restored = 0

        val result = awaitSubtitleAttachment(outcome, 100, { restored++ }) { loaded++ }

        assertEquals(SideloadResult.NOT_LOADED, result)
        assertEquals(1, loaded)
        assertEquals(1, restored)
    }

    @Test
    fun `playback error or unsupported track restores the previous source`() = runTest {
        for (failure in listOf(SideloadResult.ERROR, SideloadResult.UNSUPPORTED)) {
            val outcome = CompletableDeferred<SideloadResult>()
            var restored = 0

            val result = awaitSubtitleAttachment(outcome, 100, { restored++ }) {
                outcome.complete(failure)
            }

            assertEquals(failure, result)
            assertEquals(1, restored)
        }
    }

    @Test
    fun `confirmation and an item change both leave the current source alone`() = runTest {
        for (status in listOf(SideloadResult.ATTACHED, SideloadResult.WRONG_ITEM)) {
            val outcome = CompletableDeferred<SideloadResult>()
            var restored = 0

            val result = awaitSubtitleAttachment(outcome, 100, { restored++ }) {
                outcome.complete(status)
            }

            assertEquals(status, result)
            assertEquals(0, restored)
        }
    }

    @Test
    fun `cancelling after load restores the previous source`() = runTest {
        val outcome = CompletableDeferred<SideloadResult>()
        var loaded = 0
        var restored = 0
        val attempt = launch {
            awaitSubtitleAttachment(outcome, 100, { restored++ }) { loaded++ }
        }
        runCurrent()
        attempt.cancelAndJoin()

        assertEquals(1, loaded)
        assertEquals(1, restored)
    }
}

