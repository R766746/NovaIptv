package com.nova.iptv.data.recordings

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * The `finally` of [RecordingService]'s `record()`. It returns the provider lease, then always
 * runs [cleanup].
 *
 * `ProviderConnectionCoordinator.release()` takes a `Mutex`. `RecordingService.onDestroy()` cancels
 * the service scope. If the mutex was held by someone else at that moment, calling `release()`
 * from the cancelled coroutine threw `CancellationException` straight away. Every cleanup line
 * after it was then skipped: the lease stayed held in the app-wide coordinator (a provider
 * connection slot lost until restart), and `RecordingSessionRegistry` (also app-wide) kept the id
 * marked active.
 *
 * [release] runs under [NonCancellable] so the lease is always returned. A failure is passed to
 * [onReleaseFailure] instead of replacing the exception the recording is already failing with.
 * [cleanup] runs whatever happens.
 */
internal suspend fun releaseThenCleanup(
    release: suspend () -> Unit,
    onReleaseFailure: (Throwable) -> Unit,
    cleanup: () -> Unit,
) {
    try {
        withContext(NonCancellable) { release() }
    } catch (e: Exception) {
        onReleaseFailure(e)
    } finally {
        cleanup()
    }
}
