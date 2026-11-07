package com.nova.iptv.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber

/**
 * Pure policy for cellular / metered streaming warnings and automatic mobile bitrate caps.
 */
object CellularStreamingPolicy {
    const val BITRATE_UNLIMITED_KBPS = 0
    const val BITRATE_DATA_SAVER_720P_KBPS = 2_500
    const val BITRATE_BALANCED_1080P_KBPS = 5_000

    val BITRATE_CHOICES_KBPS: List<Int> = listOf(
        BITRATE_UNLIMITED_KBPS,
        BITRATE_DATA_SAVER_720P_KBPS,
        BITRATE_BALANCED_1080P_KBPS,
    )

    fun normalizeBitrateKbps(rawKbps: Int): Int = when {
        rawKbps <= 0 -> BITRATE_UNLIMITED_KBPS
        rawKbps in BITRATE_CHOICES_KBPS -> rawKbps
        rawKbps < 3_750 -> BITRATE_DATA_SAVER_720P_KBPS
        else -> BITRATE_BALANCED_1080P_KBPS
    }

    fun nextBitrateChoiceKbps(currentKbps: Int): Int {
        val normalized = normalizeBitrateKbps(currentKbps)
        val idx = BITRATE_CHOICES_KBPS.indexOf(normalized)
        return if (idx < 0) BITRATE_DATA_SAVER_720P_KBPS
        else BITRATE_CHOICES_KBPS[(idx + 1) % BITRATE_CHOICES_KBPS.size]
    }

    fun isPureCellularTransport(
        hasCellularTransport: Boolean,
        hasWifiOrEthernetTransport: Boolean,
    ): Boolean = hasCellularTransport && !hasWifiOrEthernetTransport

    fun shouldWarnOnCellular(
        isTv: Boolean,
        hasCellularTransport: Boolean,
        hasWifiOrEthernetTransport: Boolean,
        warnEnabled: Boolean,
        sessionApproved: Boolean,
    ): Boolean {
        if (isTv || !warnEnabled || sessionApproved) return false
        return isPureCellularTransport(
            hasCellularTransport = hasCellularTransport,
            hasWifiOrEthernetTransport = hasWifiOrEthernetTransport,
        )
    }

    /**
     * Returns the video bitrate cap in bits/sec when streaming on cellular with a configured cap,
     * or `null` when unlimited / on Wi-Fi or Ethernet.
     */
    fun effectiveMaxVideoBitrateBps(
        hasCellularTransport: Boolean,
        hasWifiOrEthernetTransport: Boolean,
        configuredKbps: Int,
    ): Int? {
        if (!isPureCellularTransport(hasCellularTransport, hasWifiOrEthernetTransport)) return null
        val kbps = normalizeBitrateKbps(configuredKbps)
        return if (kbps > 0) kbps * 1_000 else null
    }
}

/**
 * Tracks active transport changes (`TRANSPORT_CELLULAR` vs Wi-Fi/Ethernet) and holds the
 * in-memory "Play once" session approval for cellular playback.
 */
class CellularNetworkObserver(context: Context) {
    private val appContext = context.applicationContext ?: context
    private val connectivity = appContext.getSystemService(ConnectivityManager::class.java)

    private val _isOnCellular = MutableStateFlow(queryIsOnCellular())
    val isOnCellular: StateFlow<Boolean> = _isOnCellular.asStateFlow()

    private val _sessionApproved = MutableStateFlow(false)
    val sessionApproved: StateFlow<Boolean> = _sessionApproved.asStateFlow()

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            refresh()
        }

        override fun onLost(network: Network) {
            refresh()
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            refresh()
        }
    }

    init {
        runCatching { connectivity?.registerDefaultNetworkCallback(callback) }
            .onFailure { Timber.w(it, "Unable to register cellular network observer") }
    }

    fun refresh() {
        _isOnCellular.value = queryIsOnCellular()
    }

    fun approveForSession() {
        _sessionApproved.value = true
    }

    private fun queryIsOnCellular(): Boolean = runCatching {
        val cm = connectivity ?: return@runCatching false
        val active = cm.activeNetwork ?: return@runCatching false
        val caps = cm.getNetworkCapabilities(active) ?: return@runCatching false
        val hasCellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
        val hasUnmeteredLan = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        CellularStreamingPolicy.isPureCellularTransport(
            hasCellularTransport = hasCellular,
            hasWifiOrEthernetTransport = hasUnmeteredLan,
        )
    }.getOrDefault(false)
}
