package com.nova.iptv.ui.player

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nova.iptv.R
import kotlinx.coroutines.delay

/** A non-focusable timer badge whose minute-boundary updates stay local to this small composable. */
@Composable
fun SleepTimerBadge(
    deadlineMs: Long,
    modifier: Modifier = Modifier,
) {
    var nowMs by remember(deadlineMs) { mutableStateOf(System.currentTimeMillis()) }

    LaunchedEffect(deadlineMs) {
        while (deadlineMs > System.currentTimeMillis()) {
            val remainingMs = deadlineMs - System.currentTimeMillis()
            val untilNextMinute = remainingMs % MILLIS_PER_MINUTE
            delay(untilNextMinute.takeIf { it > 0L } ?: MILLIS_PER_MINUTE)
            nowMs = System.currentTimeMillis()
        }
        nowMs = System.currentTimeMillis()
    }

    if (deadlineMs > nowMs) {
        val minutesLeft = ((deadlineMs - nowMs + MILLIS_PER_MINUTE - 1L) / MILLIS_PER_MINUTE)
            .coerceAtLeast(1L)
        Surface(
            modifier = modifier,
            color = Color.Black.copy(alpha = 0.76f),
            contentColor = Color.White,
            shape = RoundedCornerShape(5.dp),
        ) {
            Text(
                text = stringResource(R.string.player_sleep_timer_active, minutesLeft),
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                maxLines = 1,
            )
        }
    }
}

private const val MILLIS_PER_MINUTE = 60_000L
