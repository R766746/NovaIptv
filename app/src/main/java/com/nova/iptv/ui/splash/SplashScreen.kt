package com.nova.iptv.ui.splash

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import androidx.compose.ui.res.stringResource
import com.nova.iptv.R
import com.nova.iptv.ui.theme.LocalNovaPalette
import com.nova.iptv.ui.theme.NovaEmphasized
import com.nova.iptv.ui.theme.NovaFontFamily

/**
 * Startup mark: an accent ring that sweeps in around a play glyph, with the
 * VESPER wordmark settling from wide tracking. Everything is drawn in a single
 * Canvas with deferred animation reads, so the splash costs nothing per frame.
 */
@Composable
fun SplashScreen() {
    val colors = LocalNovaPalette.current
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { ready = true }
    val t by animateFloatAsState(
        targetValue = if (ready) 1f else 0f,
        animationSpec = tween(700, easing = NovaEmphasized),
        label = "splash",
    )
    val accent = colors.accent

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    listOf(accent.copy(alpha = 0.05f), colors.background),
                    radius = 1100f,
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer {
                val s = 0.94f + 0.06f * t
                scaleX = s
                scaleY = s
                alpha = t
            },
        ) {
            Canvas(Modifier.size(124.dp)) {
                // Ring: sweeps in with a 40-degree gap, like a signal locking on.
                drawArc(
                    brush = Brush.sweepGradient(
                        listOf(accent, accent.copy(alpha = 0.30f), accent),
                    ),
                    startAngle = -90f,
                    sweepAngle = 320f * t,
                    useCenter = false,
                    style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
                )
                // Play glyph, growing in with the ring.
                val cx = size.width / 2f
                val cy = size.height / 2f
                val w = size.minDimension * 0.26f * (0.70f + 0.30f * t)
                val h = w * 1.55f
                val x0 = cx - w * 0.62f
                val play = Path().apply {
                    moveTo(x0, cy - h / 2f)
                    lineTo(x0, cy + h / 2f)
                    lineTo(x0 + w * 1.5f, cy)
                    close()
                }
                drawPath(play, accent.copy(alpha = t))
            }
            Spacer(Modifier.height(26.dp))
            Text(
                stringResource(R.string.app_mark),
                color = colors.onBackground,
                fontFamily = NovaFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 42.sp,
                letterSpacing = (11f - 4f * t).sp,
            )
            Spacer(Modifier.height(7.dp))
            Text(
                "A player. Not a provider.",
                color = colors.muted,
                fontFamily = NovaFontFamily,
                fontSize = 13.sp,
                letterSpacing = 1.2.sp,
            )
        }
    }
}
