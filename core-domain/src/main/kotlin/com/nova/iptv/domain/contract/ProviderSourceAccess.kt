package com.nova.iptv.domain.contract

import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.ProviderAccountStatus
import com.nova.iptv.domain.model.ProviderAuthResult

/**
 * Pure domain contract for validating and querying IPTV provider accounts (Xtream, Stalker, 1-Stream).
 */
interface ProviderSourceAccess {
    suspend fun authenticate(playlist: Playlist): ProviderAuthResult
    suspend fun checkAccountStatus(playlist: Playlist): ProviderAccountStatus?
    suspend fun resolveStreamUrl(playlist: Playlist, rawStreamUrl: String): String
}
