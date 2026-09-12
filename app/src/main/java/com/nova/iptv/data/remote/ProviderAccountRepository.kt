package com.nova.iptv.data.remote

import android.os.SystemClock
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.PlaylistType
import com.nova.iptv.domain.model.isXtreamLike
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
                require(playlist.type.isXtreamLike) { "Provider status is available for Xtream playlists" }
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
                // Provider-supplied messages are untrusted and can echo credentials or request URLs.
                check(authenticated) { "Provider authentication failed" }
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
            accountStatus = safeStatus(user?.status, user?.auth == 1),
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
                .map(String::lowercase)
                .filter { it in SAFE_OUTPUT_FORMATS }
                .distinct(),
            serverTimezone = safeTimezone(auth.serverInfo?.timezone),
            latencyMs = latencyMs,
            checkedAtMs = checkedAtMs,
        )
    }

    fun positiveInt(raw: String?): Int? = raw?.trim()?.toIntOrNull()?.takeIf { it > 0 }

    private fun safeStatus(raw: String?, authenticated: Boolean): String = when (raw?.trim()?.lowercase()) {
        "active" -> "Active"
        "expired" -> "Expired"
        "disabled" -> "Disabled"
        "banned" -> "Banned"
        else -> if (authenticated) "Active" else "Unknown"
    }

    private fun safeTimezone(raw: String?): String {
        val value = raw?.trim().orEmpty()
        return value.takeIf {
            it.length in 1..64 &&
                SAFE_TIMEZONE.matches(it) &&
                !it.contains("http", ignoreCase = true) &&
                !it.contains("token", ignoreCase = true) &&
                !it.contains("password", ignoreCase = true) &&
                !it.contains("username", ignoreCase = true)
        }.orEmpty()
    }

    private fun nonNegativeInt(raw: String?): Int? = raw?.trim()?.toIntOrNull()?.takeIf { it >= 0 }

    private fun positiveLong(raw: String?): Long? = raw?.trim()?.toLongOrNull()?.takeIf { it > 0L }

    private val SAFE_OUTPUT_FORMATS = setOf("m3u8", "ts", "rtmp")
    private val SAFE_TIMEZONE = Regex("""[A-Za-z0-9_+./:-]+""")
}
