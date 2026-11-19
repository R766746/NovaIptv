package com.nova.iptv.data.player

import com.nova.iptv.domain.model.AppSettings

/** When to hand a stream to VLC / MX instead of the in-app ExoPlayer. */
object ExternalPlayerPolicy {
    fun shouldHandOff(kind: String, vodOnly: Boolean): Boolean {
        if (!vodOnly) return false
        return kind.equals("MOVIE", true) || kind.equals("SERIES", true)
    }

    /**
     * Reconciles external player settings when the package name is changed:
     * - Setting a non-blank package automatically enables [externalPlayerVodOnly].
     * - Clearing / blanking the package automatically disables [externalPlayerVodOnly].
     */
    fun onPackageChanged(current: AppSettings, newPackage: String): AppSettings {
        val trimmed = newPackage.trim()
        return if (trimmed.isNotBlank()) {
            current.copy(
                externalPlayerPackage = trimmed,
                externalPlayerVodOnly = true,
            )
        } else {
            current.copy(
                externalPlayerPackage = "",
                externalPlayerVodOnly = false,
            )
        }
    }

    /**
     * Allows manual toggling of [externalPlayerVodOnly].
     */
    fun onToggleVodOnly(current: AppSettings, enabled: Boolean): AppSettings {
        return current.copy(externalPlayerVodOnly = enabled)
    }
}
