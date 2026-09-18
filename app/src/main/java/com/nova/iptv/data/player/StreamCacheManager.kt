package com.nova.iptv.data.player

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File

@UnstableApi
object StreamCacheManager {
    private var cache: SimpleCache? = null
    // 500 MB rolling ring-buffer for live timeshift
    private const val MAX_CACHE_SIZE_BYTES = 500L * 1024 * 1024 

    @Synchronized
    fun getCache(context: Context): SimpleCache {
        return cache ?: run {
            val cacheDir = File(context.filesDir, "media3_live_cache")
            val evictor = LeastRecentlyUsedCacheEvictor(MAX_CACHE_SIZE_BYTES)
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
