package com.nova.iptv.core.util

import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import kotlinx.coroutines.CancellationException
import timber.log.Timber

/**
 * Promotes a [CoroutineWorker] to foreground execution when permitted by the OS, while falling
 * back to regular background WorkManager execution if Android 12+ (API 31+) denies background
 * foreground-service starts (`ForegroundServiceStartNotAllowedException`, a subclass of
 * [IllegalStateException]).
 */
suspend fun CoroutineWorker.trySetForeground(info: ForegroundInfo): Boolean =
    runForegroundPromotion(javaClass.simpleName) { setForeground(info) }

internal suspend fun runForegroundPromotion(
    workerName: String,
    promote: suspend () -> Unit,
): Boolean = try {
    promote()
    true
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (denied: IllegalStateException) {
    Timber.w(denied, "%s continuing without foreground service promotion", workerName)
    false
}
