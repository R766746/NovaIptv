package com.nova.iptv.data.remote

import android.os.SystemClock
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.PlaylistType
import com.nova.iptv.domain.model.ProviderAccountStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProviderAccountRepository @Inject constructor(
    private val api: XtreamApi,
    private val settings: SettingsRepository,
) {
    suspend fun check(playlist: Playlist, password: String): Result<ProviderAccountStatus> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(playlist.type == PlaylistType.XTREAM) { "Provider status is available for Xtream playlists" }
                require(playlist.url.isNotBlank() && playlist.username.isNotBlank() && password.isNotBlank()) {
                    "Provider credentials are incomplete"
                }
                val endpoint = "${playlist.url.trim().trimEnd('/')}/player_api.php"
                val started = SystemClock.elapsedRealtime()
                val auth = api.authenticate(endpoint, playlist.username, password)
                val latencyMs = (SystemClock.elapsedRealtime() - started).coerceAtLeast(0L)
                val status = ProviderAccountParser.fromAuth(
                    playlistId = playlist.id,
                    auth = auth,
                    latencyMs = latencyMs,
                    checkedAtMs = System.currentTimeMillis(),
                )
                val authenticated = auth.userInfo?.auth == 1 || status.accountStatus.equals("Active", true)
                check(authenticated) { auth.userInfo?.message?.takeIf(String::isNotBlank) ?: "Provider authentication failed" }
                rememberReportedLimit(playlist.id, auth)
                status
            }
        }

    suspend fun rememberReportedLimit(playlistId: String, auth: XtreamAuth) {
        settings.setReportedProviderConnectionLimit(
            playlistId,
            ProviderAccountParser.positiveInt(auth.userInfo?.maxConnections),
        )
    }

    suspend fun setManualLimit(playlistId: String, limit: Int?) {
        settings.setManualProviderConnectionLimit(playlistId, limit)
    }
}

internal object ProviderAccountParser {
    fun fromAuth(
        playlistId: String,
        auth: XtreamAuth,
        latencyMs: Long,
        checkedAtMs: Long,
    ): ProviderAccountStatus {
        val user = auth.userInfo
        return ProviderAccountStatus(
            playlistId = playlistId,
            accountStatus = user?.status.orEmpty().ifBlank {
                if (user?.auth == 1) "Active" else "Unknown"
            },
            expiresAtMs = positiveLong(user?.expDate)?.let { seconds ->
                runCatching { Math.multiplyExact(seconds, 1_000L) }.getOrNull()
            },
            maxConnections = positiveInt(user?.maxConnections),
            activeConnections = nonNegativeInt(user?.activeConnections),
            trial = when (user?.isTrial?.trim()?.lowercase()) {
                "1", "true", "yes" -> true
                "0", "false", "no" -> false
                else -> null
            },
            allowedFormats = user?.allowedOutputFormats.orEmpty()
                .map(String::trim)
                .filter(String::isNotBlank)
                .distinct(),
            serverTimezone = auth.serverInfo?.timezone.orEmpty(),
            latencyMs = latencyMs,
            checkedAtMs = checkedAtMs,
        )
    }

    fun positiveInt(raw: String?): Int? = raw?.trim()?.toIntOrNull()?.takeIf { it > 0 }

    private fun nonNegativeInt(raw: String?): Int? = raw?.trim()?.toIntOrNull()?.takeIf { it >= 0 }

    private fun positiveLong(raw: String?): Long? = raw?.trim()?.toLongOrNull()?.takeIf { it > 0L }
}
