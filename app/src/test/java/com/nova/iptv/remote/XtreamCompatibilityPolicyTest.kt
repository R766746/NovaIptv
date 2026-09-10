package com.nova.iptv.data.remote

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class XtreamCompatibilityPolicyTest {
    @Test
    fun `retries a forbidden credentialed Xtream API request`() {
        assertTrue(
            XtreamCompatibilityPolicy.shouldRetry(
                responseCode = 403,
                encodedPath = "/player_api.php",
                queryNames = setOf("username", "password"),
                userAgent = "Mozilla/5.0",
            ),
        )
    }

    @Test
    fun `retries a forbidden Xtream media path`() {
        assertTrue(
            XtreamCompatibilityPolicy.shouldRetry(
                responseCode = 403,
                encodedPath = "/movie/account/secret/42.mp4",
                queryNames = emptySet(),
                userAgent = "Mozilla/5.0",
            ),
        )
    }

    @Test
    fun `does not retry invalid credentials or unrelated hosts`() {
        assertFalse(
            XtreamCompatibilityPolicy.shouldRetry(
                responseCode = 401,
                encodedPath = "/player_api.php",
                queryNames = setOf("username", "password"),
                userAgent = "Mozilla/5.0",
            ),
        )
        assertFalse(
            XtreamCompatibilityPolicy.shouldRetry(
                responseCode = 403,
                encodedPath = "/metadata/movie/search",
                queryNames = emptySet(),
                userAgent = "Mozilla/5.0",
            ),
        )
    }

    @Test
    fun `does not loop after compatibility profile was already used`() {
        assertFalse(
            XtreamCompatibilityPolicy.shouldRetry(
                responseCode = 403,
                encodedPath = "/get.php",
                queryNames = setOf("username", "password"),
                userAgent = XtreamCompatibilityPolicy.MEDIA_USER_AGENT,
            ),
        )
    }
}
