package com.nova.iptv.ui.recordings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import com.nova.iptv.ui.components.TvTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemKey
import androidx.tv.material3.Text
import com.nova.iptv.R
import com.nova.iptv.core.util.TimeFmt
import com.nova.iptv.data.recordings.ManualRecordingPolicy
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.RecordingRecurrence
import com.nova.iptv.nav.TvLazyColumn
import com.nova.iptv.ui.components.CenteredProgressIndicator
import com.nova.iptv.ui.components.FocusButton
import com.nova.iptv.ui.theme.LocalNovaPalette
import java.util.concurrent.TimeUnit

@Composable
internal fun ManualRecordingDialog(
    channels: LazyPagingItems<Channel>,
    clock24h: Boolean,
    submitting: Boolean,
    error: String?,
    onQueryChange: (String) -> Unit,
    onSchedule: (Channel, Long, Long, RecordingRecurrence?) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<Channel?>(null) }
    var startMs by remember { mutableLongStateOf(ManualRecordingPolicy.defaultStart(System.currentTimeMillis())) }
    var durationMinutes by remember { mutableIntStateOf(60) }
    var recurrence by remember { mutableStateOf<RecordingRecurrence?>(null) }

    val searchFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { searchFocus.requestFocus() }
    }

    Dialog(
        onDismissRequest = { if (!submitting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BackHandler(enabled = !submitting, onBack = onDismiss)
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .fillMaxWidth(0.94f)
                    .fillMaxHeight(0.90f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surface2)
                    .padding(24.dp),
            ) {
                Text(
                    stringResource(R.string.rec_manual_dialog_title),
                    color = colors.onBackground,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    stringResource(R.string.rec_manual_dialog_hint),
                    color = colors.muted,
                    fontSize = 13.sp,
                )
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxSize()) {
                    Column(Modifier.weight(1.1f).fillMaxHeight()) {
                        ManualChannelSearchField(
                            value = query,
                            focusRequester = searchFocus,
                            onValueChange = { next ->
                                query = next.take(120)
                                onQueryChange(query)
                            },
                        )
                        Spacer(Modifier.height(8.dp))
                        when {
                            channels.loadState.refresh is LoadState.Loading -> {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CenteredProgressIndicator()
                                }
                            }
                            channels.itemCount == 0 -> {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(stringResource(R.string.rec_manual_no_channels), color = colors.muted)
                                }
                            }
                            else -> TvLazyColumn(Modifier.fillMaxSize()) {
                                items(
                                    count = channels.itemCount,
                                    key = channels.itemKey { it.id },
                                    contentType = { "manual-channel" },
                                ) { index ->
                                    val channel = channels[index] ?: return@items
                                    val selectedPrefix = if (selected?.id == channel.id) "✓  " else ""
                                    FocusButton(
                                        label = "$selectedPrefix${channel.name}",
                                        onClick = { selected = channel },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    if (channel.groupName.isNotBlank()) {
                                        Text(
                                            channel.groupName,
                                            color = colors.muted,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(start = 20.dp, bottom = 4.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.width(24.dp))
                    Column(Modifier.weight(0.9f).fillMaxHeight()) {
                        val endMs = startMs + TimeUnit.MINUTES.toMillis(durationMinutes.toLong())
                        TvLazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                            item(key = "manual-controls", contentType = "manual-controls") {
                                Column(Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.rec_manual_channel), color = colors.muted, fontSize = 12.sp)
                        Text(
                            selected?.name ?: stringResource(R.string.rec_manual_select_channel),
                            color = colors.onBackground,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.rec_manual_start), color = colors.muted, fontSize = 12.sp)
                                Text(TimeFmt.dateTime(startMs, clock24h), color = colors.onBackground, fontSize = 16.sp)
                            }
                            FocusButton(
                                stringResource(R.string.rec_manual_time_back),
                                onClick = {
                                    startMs = ManualRecordingPolicy.clampStart(
                                        startMs - TimeUnit.MINUTES.toMillis(ManualRecordingPolicy.STEP_MINUTES.toLong()),
                                        System.currentTimeMillis(),
                                    )
                                },
                            )
                            Spacer(Modifier.width(8.dp))
                            FocusButton(
                                stringResource(R.string.rec_manual_time_forward),
                                onClick = {
                                    startMs = ManualRecordingPolicy.clampStart(
                                        startMs + TimeUnit.MINUTES.toMillis(ManualRecordingPolicy.STEP_MINUTES.toLong()),
                                        System.currentTimeMillis(),
                                    )
                                },
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth()) {
                            FocusButton(
                                stringResource(R.string.rec_manual_day_back),
                                onClick = {
                                    startMs = ManualRecordingPolicy.clampStart(
                                        startMs - TimeUnit.DAYS.toMillis(1),
                                        System.currentTimeMillis(),
                                    )
                                },
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            FocusButton(
                                stringResource(R.string.rec_manual_day_forward),
                                onClick = {
                                    startMs = ManualRecordingPolicy.clampStart(
                                        startMs + TimeUnit.DAYS.toMillis(1),
                                        System.currentTimeMillis(),
                                    )
                                },
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            FocusButton(
                                stringResource(R.string.rec_manual_hour_back),
                                onClick = {
                                    startMs = ManualRecordingPolicy.clampStart(
                                        startMs - TimeUnit.HOURS.toMillis(1),
                                        System.currentTimeMillis(),
                                    )
                                },
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            FocusButton(
                                stringResource(R.string.rec_manual_hour_forward),
                                onClick = {
                                    startMs = ManualRecordingPolicy.clampStart(
                                        startMs + TimeUnit.HOURS.toMillis(1),
                                        System.currentTimeMillis(),
                                    )
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stringResource(R.string.rec_manual_duration, durationMinutes),
                                color = colors.onBackground,
                                fontSize = 15.sp,
                                modifier = Modifier.weight(1f),
                            )
                            FocusButton(
                                stringResource(R.string.rec_manual_duration_less),
                                onClick = {
                                    durationMinutes = ManualRecordingPolicy.clampDurationMinutes(durationMinutes - 15)
                                },
                            )
                            Spacer(Modifier.width(8.dp))
                            FocusButton(
                                stringResource(R.string.rec_manual_duration_more),
                                onClick = {
                                    durationMinutes = ManualRecordingPolicy.clampDurationMinutes(durationMinutes + 15)
                                },
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            stringResource(R.string.rec_manual_ends, TimeFmt.dateTime(endMs, clock24h)),
                            color = colors.muted,
                            fontSize = 12.sp,
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(stringResource(R.string.rec_repeat), color = colors.muted, fontSize = 12.sp)
                        Row(Modifier.fillMaxWidth()) {
                            FocusButton(
                                if (recurrence == null) "✓ ${stringResource(R.string.rec_repeat_once)}"
                                else stringResource(R.string.rec_repeat_once),
                                onClick = { recurrence = null },
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(6.dp))
                            FocusButton(
                                if (recurrence == RecordingRecurrence.DAILY) "✓ ${stringResource(R.string.rec_repeat_daily)}"
                                else stringResource(R.string.rec_repeat_daily),
                                onClick = { recurrence = RecordingRecurrence.DAILY },
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(6.dp))
                            FocusButton(
                                if (recurrence == RecordingRecurrence.WEEKLY) "✓ ${stringResource(R.string.rec_repeat_weekly)}"
                                else stringResource(R.string.rec_repeat_weekly),
                                onClick = { recurrence = RecordingRecurrence.WEEKLY },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        error?.let {
                            Spacer(Modifier.height(10.dp))
                            Text(it, color = colors.danger, fontSize = 13.sp)
                        }
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        if (submitting) {
                            Text(stringResource(R.string.rec_manual_scheduling), color = colors.muted, fontSize = 14.sp)
                        } else {
                            Row(Modifier.fillMaxWidth()) {
                                selected?.let { channel ->
                                    FocusButton(
                                        stringResource(R.string.rec_manual_confirm),
                                        onClick = { onSchedule(channel, startMs, endMs, recurrence) },
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                }
                                FocusButton(
                                    stringResource(R.string.action_cancel),
                                    onClick = onDismiss,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ManualChannelSearchField(
    value: String,
    focusRequester: FocusRequester,
    onValueChange: (String) -> Unit,
) {
    val colors = LocalNovaPalette.current
    var focused by remember { mutableStateOf(false) }
    Text(stringResource(R.string.rec_manual_search_channel), color = colors.muted, fontSize = 12.sp)
    TvTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .onFocusChanged { focused = it.isFocused }
            .background(colors.background, RoundedCornerShape(8.dp))
            .border(
                if (focused) 2.dp else 1.dp,
                if (focused) colors.accent else colors.muted.copy(alpha = 0.3f),
                RoundedCornerShape(8.dp),
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        textStyle = TextStyle(color = colors.onBackground, fontSize = 14.sp),
        cursorBrush = SolidColor(colors.accent),
        singleLine = true,
    )
}

