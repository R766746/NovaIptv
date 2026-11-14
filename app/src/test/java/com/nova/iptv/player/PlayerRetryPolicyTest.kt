package com.nova.iptv.player

import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.PlaylistType
import com.nova.iptv.nav.PlayTarget
import com.nova.iptv.ui.player.PlayerRetryAction
import com.nova.iptv.ui.player.PlayerRetryPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.fail
import org.junit.Test

class PlayerRetryPolicyTest {
    private val stalker = Playlist("portal-b", "Portal B", PlaylistType.STALKER)

    @Test
    fun firstFailedBindRetriesRequestedSourceWithoutAnySuccessfulChannel() = runTest {
        val target = PlayTarget.live("failed-channel")
        val lookups = mutableListOf<String>()
        val action = PlayerRetryPolicy.select(target.channelId, {
            lookups += it
            stalker
        }, { true })

        assertEquals(listOf("failed-channel"), lookups)
        assertEquals(PlayerRetryAction.RebindStalker(stalker), action)
    }

    @Test
    fun failedSwitchFromXtreamUsesRequestedStalkerNotPreviousSource() = runTest {
        val previous = Playlist("portal-a", "Portal A", PlaylistType.XTREAM)
        val sources = mapOf("previous-channel" to previous, "failed-channel" to stalker)
        val action = PlayerRetryPolicy.select("failed-channel", { sources[it] }, { true })

        assertEquals(PlayerRetryAction.RebindStalker(stalker), action)
    }

    @Test
    fun twoStalkerSourcesReturnTheRequestedAccountForInvalidation() = runTest {
        val previous = stalker.copy(id = "portal-a", username = "account-a")
        val requested = stalker.copy(username = "account-b")
        val sources = mapOf("a" to previous, "b" to requested)

        assertEquals(
            PlayerRetryAction.RebindStalker(requested),
            PlayerRetryPolicy.select("b", { sources[it] }, { true }),
        )
    }

    @Test
    fun directLocalVodAndRecordingTargetsKeepExistingPlayerRetry() = runTest {
        for (kind in listOf("STREAM", "LOCAL_MEDIA", "MOVIE", "SERIES", "RECORDING")) {
            val target = PlayTarget(kind = kind, id = "item")
            val action = PlayerRetryPolicy.select(target.channelId, {
                error("A $kind target must not look up a previous channel")
            }, { true })
            assertEquals(kind, PlayerRetryAction.RetryPlayer, action)
        }
    }

    @Test
    fun nonStalkerChannelKeepsExistingPlayerRetry() = runTest {
        for (type in listOf(PlaylistType.M3U, PlaylistType.FILE, PlaylistType.XTREAM, PlaylistType.ONE_STREAM)) {
            assertEquals(
                PlayerRetryAction.RetryPlayer,
                PlayerRetryPolicy.select("channel", { stalker.copy(type = type) }, { true }),
            )
        }
    }

    @Test
    fun missingSourceDoesNotReplayPreviousPlayerTarget() = runTest {
        assertEquals(
            PlayerRetryAction.Unavailable,
            PlayerRetryPolicy.select("deleted-channel", { null }, { true }),
        )
    }

    @Test
    fun failedLookupBecomesSafeUnavailableAction() = runTest {
        assertEquals(
            PlayerRetryAction.Unavailable,
            PlayerRetryPolicy.select("channel", { error("lookup failed") }, { true }),
        )
    }

    @Test
    fun alreadyObsoleteRetryDoesNotEvenLookUpSource() = runTest {
        assertEquals(
            PlayerRetryAction.Ignore,
            PlayerRetryPolicy.select("channel", { error("must not run") }, { false }),
        )
    }

    @Test
    fun targetChangeDuringLookupCannotRebindOldSnapshot() = runTest {
        var generation = 1
        val expectedGeneration = generation
        val lookup = CompletableDeferred<Playlist?>()
        val pending = async {
            PlayerRetryPolicy.select("old-channel", { lookup.await() }, { generation == expectedGeneration })
        }
        runCurrent()
        generation++ // A new bind, even to the same channel, supersedes this retry.
        lookup.complete(stalker)

        assertEquals(PlayerRetryAction.Ignore, pending.await())
    }

    @Test
    fun leavingPlayerDuringFailedLookupDoesNotPublishOldError() = runTest {
        var active = true
        val lookup = CompletableDeferred<Playlist?>()
        val pending = async {
            PlayerRetryPolicy.select("channel", { lookup.await() }, { active })
        }
        runCurrent()
        active = false
        lookup.completeExceptionally(IllegalStateException("late database failure"))

        assertEquals(PlayerRetryAction.Ignore, pending.await())
    }

    @Test
    fun cancellationIsNotConvertedIntoUnavailable() = runTest {
        val cancelled = CancellationException("new bind")
        try {
            PlayerRetryPolicy.select("channel", { throw cancelled }, { true })
            fail("Cancellation must propagate")
        } catch (actual: CancellationException) {
            assertSame(cancelled, actual)
        }
    }
}
