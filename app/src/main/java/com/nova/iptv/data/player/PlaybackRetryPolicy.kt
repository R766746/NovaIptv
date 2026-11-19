package com.nova.iptv.data.player

import androidx.media3.common.PlaybackException
import androidx.media3.datasource.HttpDataSource
import com.nova.iptv.core.util.UserErrorKind
import com.nova.iptv.core.util.UserErrorPolicy

object PlaybackRetryPolicy {
    const val MAX_ATTEMPTS = 5
    const val WATCHDOG_TIMEOUT_MS = 15_000L
    const val VOD_KEYFRAME_BACKSTEP_MS = 2_000L

    fun backoffDelayMs(attempt: Int): Long = when (attempt) {
        1 -> 750L
        2 -> 1_500L
        3 -> 3_000L
        4 -> 5_000L
        else -> 10_000L
    }

    /**
     * The device could not start a decoder for the stream. Reconnecting to the same stream never
     * helps: either the box's hardware decoder is stuck (seen on the Onn 4K, where every start
     * times out until the box restarts) or it cannot take this stream at all (a 4K copy).
     */
    fun isDecoderStartFailure(errorCode: Int): Boolean =
        errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
            errorCode == PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED

    fun computeVodResumePosition(currentPositionMs: Long): Long =
        (currentPositionMs - VOD_KEYFRAME_BACKSTEP_MS).coerceAtLeast(0L)

    /**
     * Determines whether an error is transient and eligible for automatic retry.
     * Non-recoverable errors (decoder failures, unsupported formats, 401/403 auth rejections,
     * local file missing/permission errors) return false so the player immediately shows the error card.
     */
    fun isRetryable(error: PlaybackException): Boolean =
        isRetryable(error.errorCode, error)

    fun isRetryable(errorCode: Int, cause: Throwable? = null): Boolean {
        val classified = if (cause != null) UserErrorPolicy.classify(cause) else null
        if (classified == UserErrorKind.UNAUTHORIZED ||
            classified == UserErrorKind.FILE_ACCESS ||
            classified == UserErrorKind.CANCELLED ||
            classified == UserErrorKind.EMPTY_DATA
        ) {
            return false
        }

        var curr: Throwable? = cause
        while (curr != null) {
            if (curr is HttpDataSource.InvalidResponseCodeException) {
                val code = curr.responseCode
                if (code in 400..499 && code != 408 && code != 429) {
                    return false
                }
            }
            curr = curr.cause
        }

        if (classified in setOf(
                UserErrorKind.NETWORK,
                UserErrorKind.TIMEOUT,
                UserErrorKind.UNKNOWN_HOST,
                UserErrorKind.PROVIDER,
            )
        ) {
            return true
        }

        when (errorCode) {
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
            PlaybackException.ERROR_CODE_IO_NO_PERMISSION -> return false
        }

        return when (errorCode) {
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
            PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW -> true
            else -> false
        }
    }
}
