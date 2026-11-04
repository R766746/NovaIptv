package com.nova.iptv.playlist

import com.nova.iptv.data.playlist.PlaylistOperationGate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistOperationGateTest {

    @Test
    fun canStartRefreshReturnsFalseWhenMarkedDeleting() {
        val gate = PlaylistOperationGate()
        assertTrue("Initially refresh can start", gate.canStartRefresh("p1"))

        gate.markDeleting("p1")
        assertFalse("Cannot start refresh when deleting", gate.canStartRefresh("p1"))
        assertTrue("Other playlist can still start refresh", gate.canStartRefresh("p2"))

        gate.clearDeleting("p1")
        assertTrue("Can start refresh after clearing deleting state", gate.canStartRefresh("p1"))
    }

    @Test
    fun tryRegisterRefreshRejectsAtomicallyWhenDeleting() {
        val gate = PlaylistOperationGate()
        var blockCalled = false

        val registered = gate.tryRegisterRefresh("p1") {
            blockCalled = true
            "job1"
        }
        assertEquals("job1", registered)
        assertTrue(blockCalled)

        // Reserve deletion
        gate.reserveDeletion("p1") { }

        blockCalled = false
        val rejected = gate.tryRegisterRefresh("p1") {
            blockCalled = true
            "job2"
        }
        assertNull("tryRegisterRefresh must return null when deleting is reserved", rejected)
        assertFalse("Registration block must not be invoked once deletion is reserved", blockCalled)
    }

    @Test
    fun repositoryDeletionDoesNotClearImporterReservation() = runBlocking {
        val gate = PlaylistOperationGate()

        // cancelRefreshAndJoin reserves deletion before the repository enters its deletion gate.
        gate.reserveDeletion("p1") { }
        assertTrue(gate.isDeleting("p1"))

        gate.withDeletionAdmission("p1") {
            assertTrue("Deletion stays reserved inside repository admission", gate.isDeleting("p1"))
        }

        assertTrue("Repository cleanup must not clear the importer's reservation", gate.isDeleting("p1"))
        gate.clearDeleting("p1")
        assertFalse("The last owner releases the deleting state", gate.isDeleting("p1"))
    }

    @Test
    fun withImportAdmissionRejectsWhenDeleting() = runBlocking {
        val gate = PlaylistOperationGate()
        gate.markDeleting("p1")

        var threw = false
        try {
            gate.withImportAdmission("p1") {
                // Should not reach here
            }
        } catch (e: CancellationException) {
            threw = true
        }
        assertTrue("withImportAdmission must throw CancellationException when marked deleting", threw)
    }

    @Test
    fun withImportAdmissionAndDeletionAdmissionAreMutuallyExclusive() = runBlocking {
        val gate = PlaylistOperationGate()
        val importEntered = CompletableDeferred<Unit>()
        val allowImportToFinish = CompletableDeferred<Unit>()
        val deleteEntered = CompletableDeferred<Unit>()

        var importFinished = false
        var deleteExecuted = false

        val importJob = launch(Dispatchers.Default) {
            gate.withImportAdmission("p1") {
                importEntered.complete(Unit)
                allowImportToFinish.await()
                importFinished = true
            }
        }

        // Wait until import has acquired admission and is inside its critical section
        importEntered.await()

        val deleteJob = launch(Dispatchers.Default) {
            gate.withDeletionAdmission("p1") {
                deleteEntered.complete(Unit)
                deleteExecuted = true
            }
        }

        // Wait until the deletion has reserved the ID and is blocked on the import's mutex.
        withTimeout(5_000) {
            while (!gate.isDeleting("p1")) yield()
        }
        assertFalse("Deletion must not enter admission while import is active", deleteEntered.isCompleted)
        assertFalse("Delete body must not execute before import finishes", deleteExecuted)

        // Allow import to finish and exit
        allowImportToFinish.complete(Unit)
        importJob.join()

        // Deletion can now acquire admission and finish
        deleteEntered.await()
        deleteJob.join()

        assertTrue("Import must have completed", importFinished)
        assertTrue("Delete must have completed", deleteExecuted)
    }

    @Test
    fun operationsForDifferentPlaylistsDoNotBlockEachOther() = runBlocking {
        val gate = PlaylistOperationGate()
        val p1Started = CompletableDeferred<Unit>()
        val allowP1ToFinish = CompletableDeferred<Unit>()
        var p2Executed = false

        val p1Job = launch(Dispatchers.Default) {
            gate.withImportAdmission("p1") {
                p1Started.complete(Unit)
                allowP1ToFinish.await()
            }
        }

        p1Started.await()

        // p2 import admission should succeed immediately without waiting for p1
        val p2Job = launch(Dispatchers.Default) {
            gate.withImportAdmission("p2") {
                p2Executed = true
            }
        }

        p2Job.join()
        assertTrue("p2 operation must execute without waiting for p1", p2Executed)

        allowP1ToFinish.complete(Unit)
        p1Job.join()
    }

    @Test
    fun lockMapIsCleanedUpWhenIdleAvoidingMemoryLeak() = runBlocking {
        val gate = PlaylistOperationGate()
        assertEquals("Initial lock map is empty", 0, gate.activeLockCount())

        // Run multiple operations for 50 distinct playlist IDs
        for (i in 1..50) {
            val id = "playlist_$i"
            gate.withImportAdmission(id) {
                assertEquals("Only 1 lock entry active during execution", 1, gate.activeLockCount())
            }
            // Once operation finishes, lock is removed
            assertEquals("Lock entry cleaned up after import completes", 0, gate.activeLockCount())

            gate.withDeletionAdmission(id) {
                assertEquals("Only 1 lock entry active during deletion", 1, gate.activeLockCount())
            }
            assertEquals("Lock entry cleaned up after deletion completes", 0, gate.activeLockCount())
        }

        assertEquals("Lock map remains 0 after 50 distinct playlists", 0, gate.activeLockCount())
    }
}
