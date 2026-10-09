package com.nova.iptv.data.remote

import com.nova.iptv.data.player.StreamResolver
import com.nova.iptv.data.playlist.stalker.StalkerPortalClient
import com.nova.iptv.domain.contract.ProviderSourceAccess
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.PlaylistType
import com.nova.iptv.domain.model.ProviderAccountStatus
import com.nova.iptv.domain.model.ProviderAuthResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Adapter implementing the pure [ProviderSourceAccess] contract in :core-domain
 * using the existing Retrofit Xtream APIs, Stalker portal client, and stream resolver.
 */
@Singleton
class ProviderSourceAdapter @Inject constructor(
    private val xtreamApi: XtreamApi,
    private val stalkerClient: StalkerPortalClient,
    private val streamResolver: StreamResolver,
    private val providerAccounts: ProviderAccountRepository,
) : ProviderSourceAccess {

    override suspend fun authenticate(playlist: Playlist): ProviderAuthResult = withContext(Dispatchers.IO) {
        when (playlist.type) {
            PlaylistType.XTREAM, PlaylistType.ONE_STREAM -> {
                runCatching {
                    val auth = xtreamApi.authenticate(playlist.url, playlist.username, playlist.resolvedPassword)
                    val status = providerAccounts.check(playlist, playlist.resolvedPassword).getOrNull()
                    ProviderAuthResult(
                        success = auth.userInfo?.auth == 1,
                        message = auth.userInfo?.status,
                        accountStatus = status,
                    )
                }.getOrElse { error ->
                    ProviderAuthResult(
                        success = false,
                        message = error.message,
                    )
                }
            }
            PlaylistType.STALKER -> {
                val mac = playlist.resolvedMac.ifBlank { playlist.username }
                val authResult = stalkerClient.authenticate(playlist.url, mac)
                val status = providerAccounts.check(playlist, "").getOrNull()
                ProviderAuthResult(
                    success = authResult.isSuccess,
                    message = authResult.exceptionOrNull()?.message,
                    accountStatus = status,
                )
            }
            PlaylistType.M3U, PlaylistType.FILE -> {
                ProviderAuthResult(
                    success = playlist.url.isNotBlank(),
                    message = if (playlist.url.isNotBlank()) "OK" else "Empty URL",
                )
            }
        }
    }

    override suspend fun checkAccountStatus(playlist: Playlist): ProviderAccountStatus? = withContext(Dispatchers.IO) {
        providerAccounts.check(playlist, playlist.resolvedPassword).getOrNull()
    }

    override suspend fun resolveStreamUrl(playlist: Playlist, rawStreamUrl: String): String =
        streamResolver.resolveUrl(playlist, rawStreamUrl)
}
