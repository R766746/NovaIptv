package com.nova.iptv.core.util

import kotlinx.coroutines.CancellationException

/**
 * Like [kotlin.runCatching], except [CancellationException] is always rethrown so structured
 * concurrency and cancellation are never mistaken for recoverable I/O or API errors.
 */
inline fun <T> cancellableRunCatching(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (error: Throwable) {
    Result.failure(error)
}
