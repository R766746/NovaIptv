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
 * The TV checks locks at the point of the tap (Home) and hides the rows in the Guide. The phone does
 * both through one handle so the two behaviours cannot drift apart:
 *
 * - callers hand over the *channel id* and the action they wanted to run, and the gate decides
 *   whether it can run now ([MobileParentalGate.play]);
 * - the gate is created once for the whole phone app, so a channel unlocked for one screen does not
 *   ask again when the same channel is opened full screen seconds later;
 * - that memory is dropped the moment any setting changes, so locking a group takes effect at once
 *   rather than after a restart.
 *
 * The PIN itself is verified by [com.nova.iptv.domain.contract.SettingsAccess.verifyPin], the same
 * hash the TV checks, so a PIN set on either device works on both.
 */
class MobileParentalGate {
    internal var ask: (channelId: String, action: () -> Unit) -> Unit = { _, action -> action() }

    internal var forgetUnlocked: () -> Unit = {}

    /** Runs [action] straight away when the channel is not locked, otherwise after the PIN. */
    fun play(channelId: String, action: () -> Unit) = ask(channelId, action)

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

private class PendingPlay(val channelId: String, val action: () -> Unit)

/**
 * Builds the gate and renders its PIN dialog.
 *
 * [isLocked] is a suspend lambda because answering it needs the channel (locked flag and group) and
 * the current settings; both live in repositories, not in the composition.
 */
@Composable
fun rememberMobileParentalGate(
    isLocked: suspend (String) -> Boolean,
    verifyPin: suspend (String) -> Boolean,
): MobileParentalGate {
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<PendingPlay?>(null) }
    var wrongPin by remember { mutableStateOf(false) }
    var unlocked by remember { mutableStateOf(emptySet<String>()) }

    val gate = remember {
        MobileParentalGate().apply {
            ask = { channelId, action ->
                scope.launch {
                    // One prompt at a time: a second tap while the dialog is up must not replace the
                    // action the user is already being asked about.
                    if (pending != null) return@launch
                    if (channelId in unlocked || !isLocked(channelId)) {
                        action()
                    } else {
                        wrongPin = false
                        pending = PendingPlay(channelId, action)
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
                        unlocked = unlocked + waiting.channelId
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
