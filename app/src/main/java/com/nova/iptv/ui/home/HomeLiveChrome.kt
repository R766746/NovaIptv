package com.nova.iptv.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.nova.iptv.nav.TrackedFocus
import com.nova.iptv.nav.trackedFocusRequester
import com.nova.iptv.R
import com.nova.iptv.core.util.TimeFmt
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.HomeCategory
import com.nova.iptv.domain.model.Program
import com.nova.iptv.nav.TvLazyColumn
import com.nova.iptv.nav.dpadClickable
import com.nova.iptv.nav.focusHighlight
import com.nova.iptv.ui.components.CategoryIcon
import com.nova.iptv.ui.components.ConfirmDialog
import com.nova.iptv.ui.components.FocusButton
import com.nova.iptv.ui.components.GlassPanel
import com.nova.iptv.ui.components.categoryLabel
import com.nova.iptv.ui.theme.inkOn
import com.nova.iptv.ui.theme.LocalNovaPalette
import kotlinx.coroutines.delay

@Composable
internal fun CategoryPane(
    selected: HomeCategory,
    selectedFocusRequester: TrackedFocus,
    collapsed: Boolean,
    recordingActive: Boolean,
    onSelect: (HomeCategory) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalNovaPalette.current
    val cats = listOf(
        HomeCategory.HOME, HomeCategory.LIVE, HomeCategory.MOVIES, HomeCategory.SERIES, HomeCategory.GUIDE,
        HomeCategory.RECORDINGS, HomeCategory.MULTIVIEW,
        HomeCategory.SETTINGS,
    )
    TvLazyColumn(
        modifier = modifier.padding(start = 12.dp, end = 8.dp, top = 4.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        items(cats, key = { it.name }, contentType = { "category" }) { cat ->
            val active = cat == selected
            var focused by remember { mutableStateOf(false) }
            val rowFocus = remember { FocusRequester() }
            // The selected item uses the tracked target so Left from the folder list never points at
            // an item that is scrolled away.
            val focusModifier = if (active) Modifier.trackedFocusRequester(selectedFocusRequester) else Modifier.focusRequester(rowFocus)
            // A pointer/touch click does not reliably move TV focus. More
            // importantly, changing the category replaces the content pane and
            // can leave the old content child as the platform's fallback target.
            // Re-assert the selected rail item after that change so the category
            // the user clicked remains focused instead of jumping into its list.
            LaunchedEffect(active) {
                if (active) {
                    withFrameNanos { }
                    selectedFocusRequester.requestFocus()
                }
            }
            val onTint = inkOn(colors.accent)
            Row(
                Modifier
                    .fillMaxWidth()
                    .testTag("home_category_${cat.name.lowercase()}")
                    .then(focusModifier)
                    .padding(vertical = 3.dp)
                    .onFocusChanged { focused = it.isFocused }
                    .focusHighlight(
                        focusedScale = 1.02f,
                        cornerRadius = 0.dp,
                        tint = colors.accent,
                        unfocusedTint = if (active) colors.accent.copy(alpha = 0.14f) else Color.Transparent,
                        showBorder = false,
                    )
                    .clip(RoundedCornerShape(0.dp))
                    .dpadClickable {
                        // Focus the clicked rail item before changing the content
                        // branch. This prevents the outgoing content child from
                        // becoming the platform fallback while the new list is
                        // being composed.
                        if (active) selectedFocusRequester.requestFocus() else runCatching { rowFocus.requestFocus() }
                        onSelect(cat)
                    }
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .width(3.dp)
                        .height(20.dp)
                        .background(if (active && !focused) colors.accent else Color.Transparent, RoundedCornerShape(2.dp)),
                )
                Spacer(Modifier.width(9.dp))
                Icon(CategoryIcon(cat), contentDescription = stringResource(categoryLabel(cat)), tint = if (focused) onTint else if (active) colors.accent else colors.muted, modifier = Modifier.size(19.dp))
                if (!collapsed) {
                    Spacer(Modifier.width(9.dp))
                    Text(
                        stringResource(categoryLabel(cat)),
                        color = if (focused) onTint else colors.onBackground,
                        fontSize = 14.sp,
                        fontWeight = if (active || focused) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                    )
                }
                if (cat == HomeCategory.RECORDINGS && recordingActive) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier
                            .size(8.dp)
                            .background(colors.live, CircleShape),
                    )
                }
            }
        }
    }
}

@Composable
internal fun LiveProgramDialog(
    channel: Channel,
    program: Program,
    recording: Boolean,
    clock24h: Boolean,
    onWatch: () -> Unit,
    onCatchup: () -> Unit,
    onRecord: () -> Unit,
    onStopRecording: () -> Unit,
    onRemind: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    var confirmStopRecording by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.58f)), contentAlignment = Alignment.Center) {
            GlassPanel(Modifier.width(860.dp)) {
                Column(Modifier.padding(24.dp)) {
                    Text(channel.name, color = colors.accentText, fontSize = 13.sp, maxLines = 1)
                    Spacer(Modifier.height(5.dp))
                    Text(program.title, color = colors.onBackground, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
                    Text(TimeFmt.range(program.startMs, program.endMs, clock24h), color = colors.muted, fontSize = 13.sp)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        program.description.ifBlank { stringResource(R.string.guide_no_description) },
                        color = colors.onBackground,
                        fontSize = 14.sp,
                        maxLines = 5,
                    )
                    Spacer(Modifier.height(18.dp))
                    Row {
            FocusButton(stringResource(R.string.watch_live), onWatch)
                        if (program.isPast(System.currentTimeMillis()) && channel.catchup) {
                            Spacer(Modifier.width(10.dp))
                FocusButton(stringResource(R.string.play_catchup), onCatchup)
                        }
                        Spacer(Modifier.width(10.dp))
                        FocusButton(
                    stringResource(if (recording) R.string.overlay_stop_recording else R.string.overlay_record),
                            if (recording) ({ confirmStopRecording = true }) else onRecord,
                        )
                        Spacer(Modifier.width(10.dp))
                FocusButton(stringResource(R.string.remind), onRemind)
                        Spacer(Modifier.width(10.dp))
            FocusButton(stringResource(R.string.cd_close), onDismiss)
                    }
                }
            }
        }
        if (confirmStopRecording) {
            ConfirmDialog(
                title = stringResource(R.string.recording_stop_title),
                body = stringResource(R.string.recording_stop_body, channel.name),
                confirmLabel = stringResource(R.string.recording_stop_action),
                onConfirm = {
                    confirmStopRecording = false
                    onStopRecording()
                },
                onDismiss = { confirmStopRecording = false },
            )
        }
    }
}

@Composable
internal fun LiveGuideHeader(clock24h: Boolean) {
    val colors = LocalNovaPalette.current
    val now by produceState(initialValue = System.currentTimeMillis()) {
        while (true) {
            delay(30_000)
            value = System.currentTimeMillis()
        }
    }
    val halfHour = TimeFmt.floorToHalfHour(now)
    val position = ((now - halfHour).toFloat() / (30 * 60_000f)).coerceIn(0.01f, 0.99f)
    Row(
        Modifier.fillMaxWidth().height(38.dp).padding(end = 16.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.guide_channel_header), color = colors.muted, fontSize = 10.sp, letterSpacing = 1.1.sp, modifier = Modifier.weight(0.42f).padding(start = 18.dp))
        Box(Modifier.weight(0.34f).fillMaxHeight()) {
            Text(TimeFmt.clock(halfHour, clock24h), color = colors.muted, fontSize = 11.sp, modifier = Modifier.align(Alignment.TopStart))
            Text(TimeFmt.clock(halfHour + 30 * 60_000L, clock24h), color = colors.muted, fontSize = 11.sp, modifier = Modifier.align(Alignment.TopEnd))
            Row(Modifier.fillMaxSize().padding(top = 20.dp)) {
                Spacer(Modifier.weight(position))
                Box(Modifier.width(2.dp).fillMaxHeight().background(colors.live))
                Spacer(Modifier.weight(1f - position))
            }
        }
        Spacer(Modifier.width(3.dp))
        Text(
            TimeFmt.clock(halfHour + 60 * 60_000L, clock24h),
            color = colors.muted,
            fontSize = 11.sp,
            modifier = Modifier.weight(0.24f).padding(start = 8.dp),
        )
    }
}
