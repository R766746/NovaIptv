package com.nova.iptv.core.util

import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForegroundWorkTest {

    @Test
    fun `runForegroundPromotion returns true when promotion succeeds`() = runTest {
        var promoted = false
        val result = runForegroundPromotion("EpgRefreshWorker") {
            promoted = true
        }
        assertTrue(result)
        assertTrue(promoted)
    }

    @Test
    fun `runForegroundPromotion catches IllegalStateException when OS denies background FGS`() = runTest {
        val result = runForegroundPromotion("PlaylistUpdateWorker") {
            throw IllegalStateException("ForegroundServiceStartNotAllowedException: app is in background")
        }
        assertFalse(result)
    }

    @Test(expected = CancellationException::class)
    fun `runForegroundPromotion rethrows coroutine cancellation`() = runTest {
        runForegroundPromotion("EpgRefreshWorker") {
            throw CancellationException("worker stopped")
        }
    }

    @Test
    fun `manifest declares CastGatewayService as mediaPlayback foreground service`() {
        val candidates = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml"),
        )
        val manifest = candidates.firstOrNull { it.isFile }?.readText()
            ?: error("Could not locate app/src/main/AndroidManifest.xml from ${File(".").absolutePath}")
        val regex = Regex(
            """<service\s+[^>]*android:name="\.data\.cast\.CastGatewayService"[^>]*android:foregroundServiceType="mediaPlayback"[^>]*/?>""",
        )
        assertTrue(
            "Expected CastGatewayService to declare foregroundServiceType=\"mediaPlayback\"",
            regex.containsMatchIn(manifest),
        )
    }
}
