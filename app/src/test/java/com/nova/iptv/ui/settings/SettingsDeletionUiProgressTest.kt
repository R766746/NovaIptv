package com.nova.iptv.ui.settings

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsDeletionUiProgressTest {

    private val deletingIds = MutableStateFlow<Set<String>>(emptySet())

    private suspend fun performDelete(
        id: String,
        action: suspend () -> Unit,
    ) {
        deletingIds.update { it + id }
        try {
            action()
        } finally {
            deletingIds.update { it - id }
        }
    }

    @Test
    fun deletingIndicatorActiveDuringOperationAndClearsOnSuccess() = runBlocking {
        assertEquals(emptySet<String>(), deletingIds.value)
        val duringActionExecuted = CompletableDeferred<Unit>()

        performDelete("pl-1") {
            assertEquals(setOf("pl-1"), deletingIds.value)
            duringActionExecuted.complete(Unit)
        }

        assertTrue(duringActionExecuted.isCompleted)
        assertEquals("deletingIds must be empty after success", emptySet<String>(), deletingIds.value)
    }

    @Test
    fun deletingIndicatorClearsOnException() = runBlocking {
        assertEquals(emptySet<String>(), deletingIds.value)
        var exceptionCaught = false

        try {
            performDelete("pl-1") {
                assertEquals(setOf("pl-1"), deletingIds.value)
                error("Simulated I/O failure during deletion")
            }
        } catch (e: IllegalStateException) {
            exceptionCaught = true
        }

        assertTrue("Exception must be propagated", exceptionCaught)
        assertEquals("deletingIds must be cleared after exception", emptySet<String>(), deletingIds.value)
    }

    @Test
    fun deletingIndicatorClearsOnCancellation() = runBlocking {
        assertEquals(emptySet<String>(), deletingIds.value)
        val started = CompletableDeferred<Unit>()
        val hold = CompletableDeferred<Unit>()

        val job = launch(Dispatchers.Default) {
            performDelete("pl-1") {
                assertEquals(setOf("pl-1"), deletingIds.value)
                started.complete(Unit)
                hold.await()
            }
        }

        started.await()
        assertEquals(setOf("pl-1"), deletingIds.value)

        // Cancel in-flight job
        job.cancel()
        job.join()

        assertEquals("deletingIds must be cleared after coroutine cancellation", emptySet<String>(), deletingIds.value)
    }
}
