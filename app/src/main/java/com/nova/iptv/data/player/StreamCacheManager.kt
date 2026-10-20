package com.nova.iptv.data.player

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import com.nova.iptv.core.perf.LowRam
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

@UnstableApi
object StreamCacheManager {
    private var cache: SimpleCache? = null

    @Synchronized
    fun getCache(context: Context): SimpleCache {
        return cache ?: run {
            val legacyDir = File(context.filesDir, "media3_live_cache")
            if (legacyDir.exists()) {
                CoroutineScope(Dispatchers.IO).launch {
                    runCatching { legacyDir.deleteRecursively() }
                }
            }
            val cacheDir = File(context.cacheDir, "media3_live_cache")
            val baseMax = if (LowRam.isLowRam) 128L * 1024 * 1024 else 256L * 1024 * 1024
            val maxBytes = minOf(baseMax, (context.cacheDir.usableSpace * 15L / 100L).coerceAtLeast(32L * 1024 * 1024))
            val evictor = LeastRecentlyUsedCacheEvictor(maxBytes)
            val databaseProvider = StandaloneDatabaseProvider(context)
            SimpleCache(cacheDir, evictor, databaseProvider).also { cache = it }
        }
    }

    @Synchronized
    fun release() {
        cache?.runCatching { release() }
        cache = null
    }
}
