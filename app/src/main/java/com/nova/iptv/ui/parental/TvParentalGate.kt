package com.nova.iptv.ui.parental

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.nova.iptv.R
import com.nova.iptv.ui.components.PinDialog
import kotlinx.coroutines.launch

/**
 * TV Parental Gate.
 * Enforces PIN authentication for locked channels, movies, series, and episodes across TV
 * navigation paths before opening detail screens or initiating playback.
 */
class TvParentalGate {
    internal var ask: (targetKey: String, action: () -> Unit) -> Unit = { _, action -> action() }
    internal var forget: () -> Unit = {}

    fun play(channelId: String, action: () -> Unit) = ask("channel:$channelId", action)
    fun openVod(vodId: String, action: () -> Unit) = ask("vod:$vodId", action)
    fun playEpisode(episodeId: String, action: () -> Unit) = ask("episode:$episodeId", action)
    fun forgetUnlocked() = forget()
}

private class PendingTvAction(val targetKey: String, val action: () -> Unit)

@Composable
fun rememberTvParentalGate(
    isLocked: suspend (String) -> Boolean,
    verifyPin: suspend (String) -> Boolean,
    isVodLocked: suspend (String) -> Boolean = { false },
    isEpisodeLocked: suspend (String) -> Boolean = { false },
): TvParentalGate {
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<PendingTvAction?>(null) }
    var pinError by remember { mutableStateOf(false) }
    var unlocked by remember { mutableStateOf(emptySet<String>()) }

    val gate = remember {
        TvParentalGate().apply {
            ask = { targetKey, action ->
                scope.launch {
                    if (pending != null) return@launch
                    val locked = when {
                        targetKey in unlocked -> false
                        targetKey.startsWith("vod:") -> isVodLocked(targetKey.removePrefix("vod:"))
                        targetKey.startsWith("episode:") -> isEpisodeLocked(targetKey.removePrefix("episode:"))
                        targetKey.startsWith("channel:") -> isLocked(targetKey.removePrefix("channel:"))
                        else -> isLocked(targetKey)
                    }
                    if (!locked) {
                        action()
                    } else {
                        pinError = false
                        pending = PendingTvAction(targetKey, action)
                    }
                }
            }
            forget = { unlocked = emptySet() }
        }
    }

    pending?.let { waiting ->
        PinDialog(
            title = stringResource(R.string.parental_enter_pin),
            error = pinError,
            onSubmit = { pin ->
                scope.launch {
                    if (verifyPin(pin)) {
                        unlocked = unlocked + waiting.targetKey
                        pinError = false
                        pending = null
                        waiting.action()
                    } else {
                        pinError = true
                    }
                }
            },
            onDismiss = {
                pinError = false
                pending = null
            },
        )
    }

    return gate
}
