package com.nova.iptv.ui.support

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Text
import com.nova.iptv.R
import com.nova.iptv.data.support.SupportLinks
import com.nova.iptv.ui.components.FocusButton
import com.nova.iptv.ui.components.GlassPanel
import com.nova.iptv.ui.theme.LocalNovaPalette

/**
 * The occasional "support / rate Vesper" reminder. Shown only on Home, never during playback
 * (see SupportPromptPolicy). It asks no opinion question and offers nothing in return.
 */
@Composable
fun SupportPromptDialog(
    onRate: () -> Unit,
    onSupport: () -> Unit,
    onLater: () -> Unit,
    onNever: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    val first = remember { FocusRequester() }
    val playBuild = SupportLinks.isPlayBuild
    Dialog(onDismissRequest = onLater, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BackHandler(onBack = onLater)
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { first.requestFocus() }
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(0.5f)), contentAlignment = Alignment.Center) {
            GlassPanel(Modifier.widthIn(max = 520.dp).padding(16.dp)) {
                Column(Modifier.padding(28.dp)) {
                    Text(stringResource(R.string.support_prompt_title), color = colors.onBackground, fontSize = 22.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(if (playBuild) R.string.support_prompt_body_play else R.string.support_prompt_body_web),
                        color = colors.muted,
                        fontSize = 14.sp,
                    )
                    Spacer(Modifier.height(20.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (playBuild) {
                            FocusButton(stringResource(R.string.support_prompt_rate), onRate, Modifier.fillMaxWidth().focusRequester(first))
                            FocusButton(stringResource(R.string.support_prompt_support), onSupport, Modifier.fillMaxWidth())
                        } else {
                            FocusButton(stringResource(R.string.support_prompt_support), onSupport, Modifier.fillMaxWidth().focusRequester(first))
                        }
                        FocusButton(stringResource(R.string.support_prompt_later), onLater, Modifier.fillMaxWidth())
                        FocusButton(stringResource(R.string.support_prompt_never), onNever, Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}
