package com.nova.iptv.data.player

import com.nova.iptv.data.playlist.stalker.StalkerAuthSession
import com.nova.iptv.data.playlist.stalker.StalkerPortalClient
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.PlaylistType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class StreamResolverTest {

    @Test
    fun concurrencyLimitsAuthentications() = runBlocking {
        val authCalls = AtomicInteger(0)
        
        val fakeClient = object : StalkerPortalClient(okhttp3.OkHttpClient()) {
            override suspend fun authenticate(portal: String, mac: String): Result<StalkerAuthSession> {
                authCalls.incrementAndGet()
                delay(50) // simulate network delay
                return Result.success(StalkerAuthSession("fake", "fake", "fake"))
            }

            override suspend fun resolveStreamUrl(session: StalkerAuthSession, cmd: String): String {
                return "resolved://${cmd}"
            }
        }
        
        val resolver = StreamResolver(fakeClient)
        val playlist = Playlist(
            id = "p1", 
            name = "Stalker", 
            type = PlaylistType.STALKER, 
            url = "http://fake.com", 
            username = "u"
        )
        
        // Spawn 10 concurrent requests for the SAME playlist and command
        val jobs = List(10) {
            async(Dispatchers.IO) {
                resolver.resolveStalkerUrl(playlist, "cmd_123")
            }
        }
        
        val results = jobs.map { it.await() }
        
        assertEquals(10, results.size)
        assertTrue("All results should resolve correctly", results.all { it == "resolved://cmd_123" })
        assertEquals("Should only authenticate ONCE due to stripe locking", 1, authCalls.get())
    }
}
