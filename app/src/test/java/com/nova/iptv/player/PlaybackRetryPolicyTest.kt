package com.nova.iptv.player

import androidx.media3.common.PlaybackException
import androidx.media3.datasource.HttpDataSource
import com.nova.iptv.data.player.PlaybackRetryPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.FileNotFoundException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class PlaybackRetryPolicyTest {

    @Test
    fun `backoff delay follows expected schedule`() {
        assertEquals(750L, PlaybackRetryPolicy.backoffDelayMs(1))
        assertEquals(1_500L, PlaybackRetryPolicy.backoffDelayMs(2))
        assertEquals(3_000L, PlaybackRetryPolicy.backoffDelayMs(3))
        assertEquals(5_000L, PlaybackRetryPolicy.backoffDelayMs(4))
        assertEquals(10_000L, PlaybackRetryPolicy.backoffDelayMs(5))
        assertEquals(10_000L, PlaybackRetryPolicy.backoffDelayMs(6))
    }

    @Test
    fun `vod resume position steps back two seconds bounded at zero`() {
        assertEquals(118_000L, PlaybackRetryPolicy.computeVodResumePosition(120_000L))
        assertEquals(500L, PlaybackRetryPolicy.computeVodResumePosition(2_500L))
        assertEquals(0L, PlaybackRetryPolicy.computeVodResumePosition(1_500L))
        assertEquals(0L, PlaybackRetryPolicy.computeVodResumePosition(0L))
    }

    @Test
    fun `transient network and io errors are retryable`() {
        val netErr = PlaybackException(
            "network down",
            ConnectException("Connection refused"),
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        )
        assertTrue(PlaybackRetryPolicy.isRetryable(netErr))

        val timeoutErr = PlaybackException(
            "timed out",
            SocketTimeoutException("Read timed out"),
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        )
        assertTrue(PlaybackRetryPolicy.isRetryable(timeoutErr))

        val dnsErr = PlaybackException(
            "dns failed",
            UnknownHostException("example.test"),
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        )
        assertTrue(PlaybackRetryPolicy.isRetryable(dnsErr))

        val server503Err = PlaybackException(
            "server down",
            IOException("Response code: 503"),
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
        )
        assertTrue(PlaybackRetryPolicy.isRetryable(server503Err))

        val behindLive = PlaybackException(
            "behind window",
            null,
            PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW,
        )
        assertTrue(PlaybackRetryPolicy.isRetryable(behindLive))
    }

    @Test
    fun `fatal errors are not retryable`() {
        val unauthorizedErr = PlaybackException(
            "HTTP 401 Unauthorized",
            IOException("Response code: 401"),
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
        )
        assertFalse(PlaybackRetryPolicy.isRetryable(unauthorizedErr))

        val forbiddenErr = PlaybackException(
            "HTTP 403 Forbidden",
            IOException("Response code: 403"),
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
        )
        assertFalse(PlaybackRetryPolicy.isRetryable(forbiddenErr))

        val decoderInitErr = PlaybackException(
            "decoder failed",
            null,
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        )
        assertFalse(PlaybackRetryPolicy.isRetryable(decoderInitErr))

        val unsupportedFormat = PlaybackException(
            "format not supported",
            null,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        )
        assertFalse(PlaybackRetryPolicy.isRetryable(unsupportedFormat))

        val malformedContainer = PlaybackException(
            "malformed stream",
            null,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        )
        assertFalse(PlaybackRetryPolicy.isRetryable(malformedContainer))

        val fileNotFound = PlaybackException(
            "file missing",
            FileNotFoundException("file not found"),
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
        )
        assertFalse(PlaybackRetryPolicy.isRetryable(fileNotFound))
    }
}
