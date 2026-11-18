package com.nova.iptv.data.local

import com.nova.iptv.domain.model.AppSettings

object SettingsResetPolicy {
    /**
     * Resets UI, player, guide, appearance, remote, and parental preferences to defaults,
     * while preserving device identity, recording storage, active playlist, and third-party credentials.
     */
    fun reset(current: AppSettings): AppSettings = AppSettings(
        firstRunDone = current.firstRunDone,
        recTreeUri = current.recTreeUri,
        lastPlaylistId = current.lastPlaylistId,
        tmdbKey = current.tmdbKey,
        omdbKey = current.omdbKey,
        openSubtitlesKey = current.openSubtitlesKey,
        openSubtitlesUser = current.openSubtitlesUser,
        openSubtitlesPassword = current.openSubtitlesPassword,
    )
}
