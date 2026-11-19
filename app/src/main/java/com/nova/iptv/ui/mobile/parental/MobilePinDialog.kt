package com.nova.iptv.ui.mobile.parental

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.nova.iptv.R
import com.nova.iptv.ui.mobile.rememberMobileHaptics
import kotlinx.coroutines.delay

/**
 * The PIN prompt the phone uses, which is the TV `PinDialog`'s job done for a touchscreen.
 *
 * The TV version is a hardware-keypad panel (its own digits, D-pad focus, glass chrome); that reads as
 * broken on a phone, where the right control is the system numeric keyboard. Same contract though:
 * [onSubmit] receives the typed PIN, and [error] flips back to an empty field so the next attempt starts
 * clean rather than making the user delete a rejected PIN.
 */
@Composable
fun MobilePinDialog(
    title: String,
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit,
    error: Boolean,
    message: String? = null,
    confirmLabel: String? = null,
    attempts: Int = 0,
    errorKey: Any? = null,
) {
    var value by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val mobileHaptics = rememberMobileHaptics()

    // A rejected PIN clears the field: the prompt stays open, the user retypes.
    LaunchedEffect(error, attempts, errorKey) {
        if (error) {
            mobileHaptics.reject()
            value = ""
        }
    }
    LaunchedEffect(Unit) {
        delay(120) // let the dialog window exist before asking the keyboard to focus the field
        runCatching { focusRequester.requestFocus() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                if (message != null) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                }
                OutlinedTextField(
                    value = value,
                    onValueChange = { typed -> value = typed.filter(Char::isDigit).take(8) },
                    label = { Text(stringResource(R.string.mobile_pin_label)) },
                    singleLine = true,
                    isError = error,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.NumberPassword,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (value.length >= 4) {
                                val submitted = value
                                value = ""
                                mobileHaptics.confirm()
                                onSubmit(submitted)
                            }
                        },
                    ),
                    supportingText = if (error) {
                        { Text(stringResource(R.string.parental_wrong)) }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val submitted = value
                    value = ""
                    mobileHaptics.confirm()
                    onSubmit(submitted)
                },
                enabled = value.length >= 4,
            ) {
                Text(confirmLabel ?: stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
