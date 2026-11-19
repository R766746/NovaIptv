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
        assertTrue(
            PlaybackRetryPolicy.isRetryable(
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                ConnectException("Connection refused"),
            )
        )

        assertTrue(
            PlaybackRetryPolicy.isRetryable(
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
                SocketTimeoutException("Read timed out"),
            )
        )

        assertTrue(
            PlaybackRetryPolicy.isRetryable(
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                UnknownHostException("example.test"),
            )
        )

        assertTrue(
            PlaybackRetryPolicy.isRetryable(
                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                IOException("Response code: 503"),
            )
        )

        assertTrue(
            PlaybackRetryPolicy.isRetryable(
                PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW,
                null,
            )
        )
    }

    @Test
    fun `fatal errors are not retryable`() {
        assertFalse(
            PlaybackRetryPolicy.isRetryable(
                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                IOException("Response code: 401"),
            )
        )

        assertFalse(
            PlaybackRetryPolicy.isRetryable(
                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                IOException("Response code: 403"),
            )
        )

        assertFalse(
            PlaybackRetryPolicy.isRetryable(
                PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                null,
            )
        )

        assertFalse(
            PlaybackRetryPolicy.isRetryable(
                PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
                null,
            )
        )

        assertFalse(
            PlaybackRetryPolicy.isRetryable(
                PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
                null,
            )
        )

        assertFalse(
            PlaybackRetryPolicy.isRetryable(
                PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
                FileNotFoundException("file not found"),
            )
        )
    }

    @Test
    fun `mid-stream network cut with parser exception is retryable`() {
        assertTrue(
            PlaybackRetryPolicy.isRetryable(
                PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
                UnknownHostException("example.com"),
            )
        )
    }

    @Test
    fun `a decoder that will not start is a device problem, not a stream to reconnect`() {
        // Onn 4K: c2.amlogic.avc.decoder start times out (0x80000000) until the box restarts.
        assertTrue(PlaybackRetryPolicy.isDecoderStartFailure(PlaybackException.ERROR_CODE_DECODER_INIT_FAILED))
        assertTrue(PlaybackRetryPolicy.isDecoderStartFailure(PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED))
        assertFalse(PlaybackRetryPolicy.isRetryable(PlaybackException.ERROR_CODE_DECODER_INIT_FAILED))

        // Network and mid-stream decode errors keep their own handling.
        assertFalse(PlaybackRetryPolicy.isDecoderStartFailure(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED))
        assertFalse(PlaybackRetryPolicy.isDecoderStartFailure(PlaybackException.ERROR_CODE_DECODING_FAILED))
        assertFalse(PlaybackRetryPolicy.isDecoderStartFailure(PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW))
    }
}
