package com.nova.iptv.data.player

import com.nova.iptv.data.playlist.stalker.StalkerAuthSession
import com.nova.iptv.data.playlist.stalker.StalkerPortalClient
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.PlaylistType
import kotlinx.coroutines.CancellationException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import androidx.collection.LruCache
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Singleton
class StreamResolver @Inject constructor(
    private val stalkerClient: StalkerPortalClient,
) {
    data class CachedStalkerSession(
        val session: StalkerAuthSession,
        val expiresAtMs: Long,
    )

    data class CachedStalkerUrl(
        val url: String,
        val expiresAtMs: Long,
    )

    private val stalkerSessionCache = LruCache<String, CachedStalkerSession>(50)
    private val stalkerUrlCache = LruCache<String, CachedStalkerUrl>(2000)
    
    private val urlStripes = Array(64) { Mutex() }
    private val sessionStripes = Array(64) { Mutex() }

    private suspend fun <T> withUrlStripe(k: String, b: suspend () -> T): T {
        val idx = (k.hashCode() and 0x7FFFFFFF) % 64
        return urlStripes[idx].withLock { b() }
    }

    private suspend fun <T> withSessionStripe(k: String, b: suspend () -> T): T {
        val idx = (k.hashCode() and 0x7FFFFFFF) % 64
        return sessionStripes[idx].withLock { b() }
    }

    suspend fun resolveUrl(playlist: Playlist?, rawUrl: String): String {
        if (playlist == null || playlist.type != PlaylistType.STALKER || rawUrl.isBlank()) {
            return rawUrl
        }
        return resolveStalkerUrl(playlist, rawUrl)
    }

    suspend fun resolveStalkerUrl(playlist: Playlist, cmd: String): String {
        val now = System.currentTimeMillis()
        val sourceKey = stalkerSourceKey(playlist)
        val linkKey = "$sourceKey|$cmd"
        
        return withUrlStripe(linkKey) {
            stalkerUrlCache.get(linkKey)?.takeIf { it.expiresAtMs > now }?.let { return@withUrlStripe it.url }
            stalkerUrlCache.remove(linkKey)

            val session = stalkerSessionCache.get(sourceKey)?.takeIf { it.expiresAtMs > now }?.session
                ?: withSessionStripe(sourceKey) {
                    val freshNow = System.currentTimeMillis()
                    stalkerSessionCache.get(sourceKey)?.takeIf { it.expiresAtMs > freshNow }?.session
                        ?: stalkerClient.authenticate(playlist.url, stalkerMac(playlist))
                            .getOrElse { failure -> throw IllegalStateException("Stalker authentication failed", failure) }
                            .also {
                                stalkerSessionCache.put(sourceKey, CachedStalkerSession(
                                    session = it,
                                    expiresAtMs = freshNow + STALKER_SESSION_CACHE_TTL_MS,
                                ))
                            }
                }

            try {
                stalkerClient.resolveStreamUrl(session, cmd).also { resolved ->
                    stalkerUrlCache.put(linkKey, CachedStalkerUrl(
                        url = resolved,
                        expiresAtMs = now + STALKER_URL_CACHE_TTL_MS,
                    ))
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (firstFailure: Exception) {
                stalkerSessionCache.remove(sourceKey)
                stalkerUrlCache.remove(linkKey)
                
                val freshSession = withSessionStripe(sourceKey) {
                    val nowAgain = System.currentTimeMillis()
                    stalkerSessionCache.get(sourceKey)?.takeIf { it.expiresAtMs > nowAgain }?.session
                        ?: stalkerClient.authenticate(playlist.url, stalkerMac(playlist))
                            .getOrElse { failure -> throw IllegalStateException("Stalker re-authentication failed", failure) }
                            .also {
                                stalkerSessionCache.put(sourceKey, CachedStalkerSession(
                                    session = it,
                                    expiresAtMs = nowAgain + STALKER_SESSION_CACHE_TTL_MS,
                                ))
                            }
                }
                
                stalkerClient.resolveStreamUrl(freshSession, cmd).also { resolved ->
                    stalkerUrlCache.put(linkKey, CachedStalkerUrl(
                        url = resolved,
                        expiresAtMs = System.currentTimeMillis() + STALKER_URL_CACHE_TTL_MS,
                    ))
                }
            }
        }
    }

    fun invalidateStalkerCaches(playlist: Playlist) {
        val sourceKey = stalkerSourceKey(playlist)
        stalkerSessionCache.remove(sourceKey)
        val keysToRemove = mutableListOf<String>()
        val snapshot = stalkerUrlCache.snapshot()
        for ((k, _) in snapshot) {
            if (k.startsWith("$sourceKey|")) keysToRemove.add(k)
        }
        for (k in keysToRemove) stalkerUrlCache.remove(k)
    }

    private fun stalkerMac(playlist: Playlist): String =
        playlist.resolvedMac.ifBlank { playlist.username }

    private fun stalkerSourceKey(playlist: Playlist): String =
        "${playlist.id}|${playlist.url}|${stalkerMac(playlist)}"

    companion object {
        const val STALKER_URL_CACHE_TTL_MS = 5 * 60 * 1000L
        const val STALKER_SESSION_CACHE_TTL_MS = 10 * 60 * 1000L
    }
}

