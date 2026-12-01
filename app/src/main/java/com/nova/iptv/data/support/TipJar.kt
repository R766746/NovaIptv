package com.nova.iptv.data.support

import android.app.Activity
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/** Optional thank-you tips. They unlock nothing; every feature is free. */
object TipProducts {
    const val SMALL = "vesper_tip_small"
    const val MEDIUM = "vesper_tip_medium"
    const val LARGE = "vesper_tip_large"
    val all = listOf(SMALL, MEDIUM, LARGE)
}

data class TipOption(val productId: String, val formattedPrice: String)

sealed interface TipJarState {
    data object Loading : TipJarState
    data object Unavailable : TipJarState
    data class Ready(val options: List<TipOption>) : TipJarState
}

enum class TipEvent { THANKS, PENDING, FAILED }

interface TipJar {
    /** False in the web build, which offers Ko-fi / GitHub Sponsors links instead. */
    val supported: Boolean
    val state: StateFlow<TipJarState>
    val events: SharedFlow<TipEvent>

    /** Loads prices and finishes any tip left pending from an earlier session. */
    fun connect()
    fun tip(activity: Activity, productId: String)
}
