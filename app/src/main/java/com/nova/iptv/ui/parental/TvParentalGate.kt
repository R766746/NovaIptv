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
 * Enforces PIN authentication for locked channels across all TV navigation play paths
 * before initiating playback.
 */
class TvParentalGate {
    internal var ask: (channelId: String, action: () -> Unit) -> Unit = { _, action -> action() }

    fun play(channelId: String, action: () -> Unit) = ask(channelId, action)
}

@Composable
fun rememberTvParentalGate(
    isLocked: suspend (String) -> Boolean,
    verifyPin: suspend (String) -> Boolean,
): TvParentalGate {
    val scope = rememberCoroutineScope()
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pinError by remember { mutableStateOf(false) }

    val gate = remember {
        TvParentalGate().apply {
            ask = { channelId, action ->
                scope.launch {
                    if (pendingAction != null) return@launch
                    if (!isLocked(channelId)) {
                        action()
                    } else {
                        pinError = false
                        pendingAction = action
                    }
                }
            }
        }
    }

    pendingAction?.let { action ->
        PinDialog(
            title = stringResource(R.string.parental_enter_pin),
            error = pinError,
            onSubmit = { pin ->
                scope.launch {
                    if (verifyPin(pin)) {
                        pinError = false
                        val act = pendingAction
                        pendingAction = null
                        act?.invoke()
                    } else {
                        pinError = true
                    }
                }
            },
            onDismiss = {
                pinError = false
                pendingAction = null
            },
        )
    }

    return gate
}
