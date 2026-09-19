package com.nova.iptv.domain.contract

import com.nova.iptv.domain.model.AppSettings
import com.nova.iptv.domain.model.ProviderConnectionLimits
import kotlinx.coroutines.flow.StateFlow

interface SettingsAccess {
    val settings: StateFlow<AppSettings>
    val loadedSettings: StateFlow<AppSettings?>
    val providerConnectionLimits: StateFlow<ProviderConnectionLimits>

    suspend fun update(transform: (AppSettings) -> AppSettings)
    suspend fun setPin(pin: String)
    suspend fun verifyPin(pin: String): Boolean
    suspend fun setReportedProviderConnectionLimit(playlistId: String, limit: Int?)
    suspend fun setManualProviderConnectionLimit(playlistId: String, limit: Int?)
    suspend fun clearProviderConnectionLimits(playlistId: String)
}
