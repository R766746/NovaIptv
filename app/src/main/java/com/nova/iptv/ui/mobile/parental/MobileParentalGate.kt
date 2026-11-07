package com.nova.iptv.ui.mobile.parental

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.nova.iptv.R
import kotlinx.coroutines.launch

/**
 * "Ask for the PIN, then do the thing", for the phone.
 *
 * Enforces parental PIN verification across live channels, VOD movies/series, and episodes:
 * - callers hand over the target id and the action they wanted to run;
 * - the gate is created once for the whole phone app, so an item unlocked for one screen does not
 *   ask again when opened full screen seconds later;
 * - that memory is dropped the moment any setting changes, so locking a group takes effect at once
 *   rather than after a restart.
 */
class MobileParentalGate {
    internal var ask: (targetKey: String, action: () -> Unit) -> Unit = { _, action -> action() }

    internal var forgetUnlocked: () -> Unit = {}

    /** Runs [action] straight away when the channel is not locked, otherwise after the PIN. */
    fun play(channelId: String, action: () -> Unit) = ask("channel:$channelId", action)

    /** Runs [action] straight away when the movie or series is not locked, otherwise after the PIN. */
    fun openVod(vodId: String, action: () -> Unit) = ask("vod:$vodId", action)

    /** Runs [action] straight away when the episode's series is not locked, otherwise after the PIN. */
    fun playEpisode(episodeId: String, action: () -> Unit) = ask("episode:$episodeId", action)

    /** Called when settings change so nothing stays unlocked behind the user's back. */
    fun forgetUnlockedChannels() = forgetUnlocked()

    companion object {
        /**
         * A gate that never asks. Lets a preview render (and keeps tests and screenshots simple)
         * without a PIN, which is also the behaviour when parental controls are off.
         */
        fun open(): MobileParentalGate = MobileParentalGate()
    }
}

private class PendingPlay(val targetKey: String, val action: () -> Unit)

/**
 * Builds the gate and renders its PIN dialog.
 */
@Composable
fun rememberMobileParentalGate(
    isLocked: suspend (String) -> Boolean,
    verifyPin: suspend (String) -> Boolean,
    isVodLocked: suspend (String) -> Boolean = { false },
    isEpisodeLocked: suspend (String) -> Boolean = { false },
): MobileParentalGate {
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<PendingPlay?>(null) }
    var wrongPin by remember { mutableStateOf(false) }
    var unlocked by remember { mutableStateOf(emptySet<String>()) }

    val gate = remember {
        MobileParentalGate().apply {
            ask = { targetKey, action ->
                scope.launch {
                    // One prompt at a time: a second tap while the dialog is up must not replace the
                    // action the user is already being asked about.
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
                        wrongPin = false
                        pending = PendingPlay(targetKey, action)
                    }
                }
            }
            forgetUnlocked = { unlocked = emptySet() }
        }
    }

    pending?.let { waiting ->
        MobilePinDialog(
            title = stringResource(R.string.mobile_parental_pin_title),
            message = stringResource(R.string.mobile_parental_pin_body),
            error = wrongPin,
            onSubmit = { pin ->
                scope.launch {
                    if (verifyPin(pin)) {
                        unlocked = unlocked + waiting.targetKey
                        pending = null
                        wrongPin = false
                        waiting.action()
                    } else {
                        wrongPin = true
                    }
                }
            },
            onDismiss = {
                pending = null
                wrongPin = false
            },
        )
    }

    return gate
}
