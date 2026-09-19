package com.nova.iptv.domain.contract

import com.nova.iptv.domain.model.AppSettings
import kotlinx.coroutines.flow.StateFlow

interface SettingsAccess {
    val settings: StateFlow<AppSettings>
    val loadedSettings: StateFlow<AppSettings?>
    suspend fun update(transform: (AppSettings) -> AppSettings)
}
