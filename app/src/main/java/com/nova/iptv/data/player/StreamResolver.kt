package com.nova.iptv.data.player

import com.nova.iptv.data.playlist.stalker.StalkerAuthSession
import com.nova.iptv.data.playlist.stalker.StalkerPortalClient
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.PlaylistType
import kotlinx.coroutines.CancellationException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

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

    private val stalkerSessionCache = ConcurrentHashMap<String, CachedStalkerSession>()
    private val stalkerUrlCache = ConcurrentHashMap<String, CachedStalkerUrl>()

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
        stalkerUrlCache[linkKey]?.takeIf { it.expiresAtMs > now }?.let { return it.url }
        stalkerUrlCache.remove(linkKey)

        val cachedSession = stalkerSessionCache[sourceKey]?.takeIf { it.expiresAtMs > now }
        val session = cachedSession?.session ?: stalkerClient.authenticate(playlist.url, playlist.username)
            .getOrElse { failure -> throw IllegalStateException("Stalker authentication failed", failure) }
            .also {
                stalkerSessionCache[sourceKey] = CachedStalkerSession(
                    session = it,
                    expiresAtMs = now + STALKER_SESSION_CACHE_TTL_MS,
                )
            }

        return try {
            stalkerClient.resolveStreamUrl(session, cmd).also { resolved ->
                stalkerUrlCache[linkKey] = CachedStalkerUrl(
                    url = resolved,
                    expiresAtMs = now + STALKER_URL_CACHE_TTL_MS,
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (firstFailure: Exception) {
            stalkerSessionCache.remove(sourceKey)
            stalkerUrlCache.remove(linkKey)
            val freshSession = stalkerClient.authenticate(playlist.url, playlist.username)
                .getOrElse { failure -> throw IllegalStateException("Stalker re-authentication failed", failure) }
            stalkerSessionCache[sourceKey] = CachedStalkerSession(
                session = freshSession,
                expiresAtMs = System.currentTimeMillis() + STALKER_SESSION_CACHE_TTL_MS,
            )
            stalkerClient.resolveStreamUrl(freshSession, cmd).also { resolved ->
                stalkerUrlCache[linkKey] = CachedStalkerUrl(
                    url = resolved,
                    expiresAtMs = System.currentTimeMillis() + STALKER_URL_CACHE_TTL_MS,
                )
            }
        }
    }

    fun invalidateStalkerCaches(playlist: Playlist) {
        val sourceKey = stalkerSourceKey(playlist)
        stalkerSessionCache.remove(sourceKey)
        stalkerUrlCache.keys.removeAll { it.startsWith("$sourceKey|") }
    }

    private fun stalkerSourceKey(playlist: Playlist): String =
        "${playlist.id}|${playlist.url}|${playlist.username}"

    companion object {
        const val STALKER_URL_CACHE_TTL_MS = 5 * 60 * 1000L
        const val STALKER_SESSION_CACHE_TTL_MS = 10 * 60 * 1000L
    }
}
