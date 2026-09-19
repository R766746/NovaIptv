package com.nova.iptv.domain.model

data class ProviderConnectionLimits(
    val reported: Map<String, Int> = emptyMap(),
    val manual: Map<String, Int> = emptyMap(),
) {
    fun reportedFor(playlistId: String): Int? = reported[playlistId]?.takeIf { it > 0 }
    fun manualFor(playlistId: String): Int? = manual[playlistId]?.takeIf { it > 0 }
    fun effectiveFor(playlistId: String): Int? = manualFor(playlistId) ?: reportedFor(playlistId)
    fun enforcedFor(playlistId: String): Int? = manualFor(playlistId)
}

data class ProviderAccountStatus(
    val playlistId: String,
    val accountStatus: String,
    val expiresAtMs: Long? = null,
    val maxConnections: Int? = null,
    val activeConnections: Int? = null,
    val trial: Boolean? = null,
    val allowedFormats: List<String> = emptyList(),
    val serverTimezone: String = "",
    val latencyMs: Long,
    val checkedAtMs: Long,
) {
    val daysUntilExpiration: Long?
        get() = expiresAtMs?.let { exp ->
            val diffMs = exp - System.currentTimeMillis()
            (diffMs / (1000L * 60 * 60 * 24)).coerceAtLeast(0L)
        }

    val isExpired: Boolean
        get() = expiresAtMs?.let { it < System.currentTimeMillis() } ?: false

    val isExpiringSoon: Boolean
        get() = expiresAtMs?.let { exp ->
            val diffMs = exp - System.currentTimeMillis()
            diffMs in 0..(7L * 24 * 60 * 60 * 1000)
        } ?: false
}

data class ProviderAuthResult(
    val success: Boolean,
    val message: String? = null,
    val accountStatus: ProviderAccountStatus? = null,
)
