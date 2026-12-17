@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package com.nova.iptv.ui.mobile.player

import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.nova.iptv.MainActivity
import com.nova.iptv.R
import com.nova.iptv.core.network.CellularStreamingPolicy
import com.nova.iptv.data.cast.CastDevice
import com.nova.iptv.core.util.TimeFmt
import com.nova.iptv.data.player.PlayerManager
import com.nova.iptv.domain.model.AspectMode
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.nav.PlayTarget
import com.nova.iptv.ui.mobile.components.MobileEmptyState
import com.nova.iptv.ui.mobile.components.MobileLoadingState
import com.nova.iptv.ui.mobile.parental.MobilePinDialog
import com.nova.iptv.ui.mobile.rememberMobileHaptics
import com.nova.iptv.ui.player.PlayerUiState
import com.nova.iptv.ui.player.PlayerViewModel
import com.nova.iptv.ui.player.SleepTimerBadge
import com.nova.iptv.ui.theme.MobileDimens
import com.nova.iptv.ui.player.QuickChannelItem
import com.nova.iptv.ui.player.QuickListState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Controls disappear after this long without interaction while playback is running. */
private const val CONTROLS_TIMEOUT_MS = 4_000L

/**
 * Touch-first player for phones and tablets.
 *
 * Everything the TV player can do is here, but shaped for fingers: a tap toggles the controls, a
 * double tap seeks, vertical swipes change volume (right half) and brightness (left half), and the
 * full option set (audio tracks, subtitles, aspect, sleep timer, PiP, recording, start over,
 * channel switching, external player) lives in bottom sheets.
 *
 * Performance notes:
 * - Recomposition is scoped per widget: [playerField] derives a `distinctUntilChanged` flow per
 *   field, so the 500 ms position tick only invalidates the progress row instead of the whole
 *   screen (including the `PlayerView`).
 * - The surface is created once per player instance; target changes are handled by `vm.bind` and
 *   surface updates, never by re-creating the view.
 * - A single decoder is used for the whole session: fullscreen promotion and preview handoff stay
 *   in [PlayerViewModel], so switching channels or backing out does not re-open the stream.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MobilePlayerScreen(
    target: PlayTarget,
    onBack: () -> Unit,
    vm: PlayerViewModel,
    onMinimize: ((PlayTarget) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val activity = remember(context) { context.findActivity() }
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    val mobileHaptics = rememberMobileHaptics()
    val coroutineScope = rememberCoroutineScope()
    val appSettings by vm.settings.settings.collectAsStateWithLifecycle()
    val seekStepSec = remember(appSettings.seekStepSec) {
        PlayerTouchGestureMath.clampSeekStepSec(appSettings.seekStepSec)
    }
    val seekStepMs = seekStepSec * 1_000L
    val inPipMode = if (activity != null) {
        activity.pictureInPictureMode.collectAsStateWithLifecycle().value
    } else {
        false
    }

    val playing by playerField(vm, false) { it.isPlaying }
    val buffering by playerField(vm, false) { it.isBuffering }
    val seekable by playerField(vm, false) { it.seekable }
    val duration by playerField(vm, 0L) { it.duration }
    val error by playerField(vm, null as String?) { it.error }
    val message by playerField(vm, null as String?) { it.message }
    val isLive by playerField(vm, false) { it.isLive }
    val clock24h by playerField(vm, true) { it.clock24h }
    val aspect by playerField(vm, AspectMode.FIT) { it.aspect }
    val channelName by playerField(vm, null as String?) { it.channel?.name }
    val quickListVisible by playerField(vm, false) { it.quickList.visible }
    val zapTransition by playerField(vm, 0L) { it.zapTransition }
    val nextCountdown by playerField(vm, null as Int?) { it.nextEpisodeCountdown }
    val sleepTimerEndAtMs by playerField(vm, 0L) { it.sleepTimerEndAtMs }
    val castAvailable by playerField(vm, false) { it.castAvailable }
    val castDeviceName by playerField(vm, "") { it.castDeviceName }
    val castDevices by playerField(vm, emptyList<CastDevice>()) { it.castDevices }

    val onCellular by vm.playerManager.cellularObserver.isOnCellular.collectAsStateWithLifecycle()
    val cellularSessionApproved by vm.playerManager.cellularObserver.sessionApproved.collectAsStateWithLifecycle()
    val showCellularPrompt = !inPipMode && CellularStreamingPolicy.shouldWarnOnCellular(
        isTv = false,
        hasCellularTransport = onCellular,
        hasWifiOrEthernetTransport = !onCellular,
        warnEnabled = appSettings.warnOnCellular,
        sessionApproved = cellularSessionApproved,
    )

    val displayTitle = channelName?.takeIf { it.isNotBlank() }
        ?: target.title?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.player_error)

    var controlsVisible by remember { mutableStateOf(true) }
    var optionsOpen by remember { mutableStateOf(false) }
    var channelsOpen by remember { mutableStateOf(false) }
    var castOpen by remember { mutableStateOf(false) }
    var seekBadge by remember { mutableStateOf<Int?>(null) }
    var gestureIndicator by remember { mutableStateOf<PlayerGestureIndicator?>(null) }
    var zapCardVisible by remember { mutableStateOf(false) }
    var minimizedToBar by remember { mutableStateOf(false) }
    val gestureVolume = remember(audioManager) { audioManager?.let { VolumeGesture(it) } }
    val gestureBrightness = remember(activity) { BrightnessGesture(activity) }

    LaunchedEffect(target.id, target.kind, target.url) {
        vm.bind(target)
    }

    DisposableEffect(activity) {
        activity?.setPlayerImmersiveMode(true)
        onDispose {
            activity?.setPlayerImmersiveMode(false)
            activity?.setPlayerKeepScreenOn(false)
            activity?.updatePlayerSessionAndPip(
                active = false,
                playing = false,
                buffering = false,
                title = "",
            )
        }
    }

    LaunchedEffect(activity, playing, buffering) {
        activity?.setPlayerKeepScreenOn(playing || buffering)
    }

    LaunchedEffect(activity, playing, buffering, displayTitle) {
        val player = vm.playerManager.attachablePlayer()
        val videoSize = player?.videoSize
        activity?.updatePlayerSessionAndPip(
            active = true,
            playing = playing,
            buffering = buffering,
            title = displayTitle,
            videoWidth = videoSize?.width ?: 0,
            videoHeight = videoSize?.height ?: 0,
            positionMs = runCatching { player?.currentPosition ?: 0L }.getOrDefault(0L),
        )
    }

    LaunchedEffect(inPipMode) {
        if (inPipMode) {
            optionsOpen = false
            channelsOpen = false
            castOpen = false
            controlsVisible = false
            gestureIndicator = null
            seekBadge = null
        }
    }

    LaunchedEffect(showCellularPrompt, playing) {
        if (showCellularPrompt && playing) {
            vm.playerManager.attachablePlayer()?.pause()
        }
    }

    DisposableEffect(vm.playerManager) {
        onDispose {
            vm.onLeavePlayer()
            gestureBrightness.restore()
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            // Live decoders are adopted back into the mini preview by the Live screen itself
            // (MobileLiveViewModel.bindPreview) when that screen returns; when minimized to the
            // docked mini-player bar, keep `main` decoding across browsing tabs.
            if (!minimizedToBar && vm.playerManager.currentPreviewPlayer() == null) {
                vm.playerManager.releaseMain()
            }
        }
    }

    // Auto-hide: only while something is actually playing and nothing is open.
    LaunchedEffect(controlsVisible, playing, optionsOpen, channelsOpen, buffering) {
        if (controlsVisible && playing && !optionsOpen && !channelsOpen) {
            delay(CONTROLS_TIMEOUT_MS)
            controlsVisible = false
        }
    }

    // Channel switch feedback, mirroring the TV quick-zap card.
    LaunchedEffect(zapTransition) {
        if (zapTransition != 0L) {
            zapCardVisible = true
            delay(2_500)
            zapCardVisible = false
        }
    }

    fun flashSeek(deltaMs: Long) {
        vm.seek(deltaMs, revealControls = true)
        seekBadge = (deltaMs / 1_000L).toInt()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        PlayerSurface(
            vm = vm,
            aspect = aspect,
            playing = playing,
            buffering = buffering,
            subtitleRaised = controlsVisible && !optionsOpen && !channelsOpen,
            modifier = Modifier.fillMaxSize(),
        )

        if (inPipMode) {
            if (buffering) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(24.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        } else {
            // Unified touch layer: taps toggle, double taps seek/play with haptics,
            // horizontal swipes scrub VOD/catchup, vertical swipes adjust brightness/volume immediately.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(seekStepMs, optionsOpen) {
                        detectTapGestures(
                            onTap = {
                                if (optionsOpen) {
                                    optionsOpen = false
                                } else {
                                    controlsVisible = !controlsVisible
                                }
                            },
                            onDoubleTap = { offset ->
                                when (PlayerTouchGestureMath.doubleTapZone(offset.x, size.width.toFloat())) {
                                    DoubleTapZone.BACKWARD -> {
                                        mobileHaptics.tick()
                                        flashSeek(-seekStepMs)
                                    }
                                    DoubleTapZone.FORWARD -> {
                                        mobileHaptics.tick()
                                        flashSeek(seekStepMs)
                                    }
                                    DoubleTapZone.CENTER -> {
                                        mobileHaptics.confirm()
                                        vm.togglePlayback()
                                    }
                                }
                            },
                        )
                    }
                    .pointerInput(seekable, duration) {
                        val slop = viewConfiguration.touchSlop
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val leftSide = down.position.x < size.width / 2f
                            var axis = DragAxis.NONE
                            var totalDx = 0f
                            var totalDy = 0f
                            var prevPos = down.position
                            var scrubStartMs = 0L
                            var scrubTargetMs: Long? = null

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                val stepDx = change.position.x - prevPos.x
                                val stepDy = change.position.y - prevPos.y
                                prevPos = change.position
                                totalDx += stepDx
                                totalDy += stepDy

                                if (axis == DragAxis.NONE) {
                                    axis = PlayerTouchGestureMath.classifyDragAxis(
                                        dxPx = totalDx,
                                        dyPx = totalDy,
                                        touchSlopPx = slop,
                                        seekable = seekable && duration > 0L,
                                    )
                                    if (axis == DragAxis.HORIZONTAL) {
                                        scrubStartMs = vm.state.value.position.coerceAtLeast(0L)
                                        mobileHaptics.tick()
                                    }
                                }

                                when (axis) {
                                    DragAxis.HORIZONTAL -> {
                                        change.consume()
                                        val targetMs = PlayerTouchGestureMath.computeHorizontalScrubTargetMs(
                                            startPositionMs = scrubStartMs,
                                            totalDxPx = totalDx,
                                            widthPx = size.width.toFloat(),
                                            durationMs = duration,
                                        )
                                        scrubTargetMs = targetMs
                                        gestureIndicator = PlayerGestureIndicator.Scrub(
                                            targetMs = targetMs,
                                            deltaMs = targetMs - scrubStartMs,
                                            durationMs = duration,
                                        )
                                    }
                                    DragAxis.VERTICAL -> {
                                        change.consume()
                                        val span = size.height.toFloat().coerceAtLeast(1f)
                                        val delta = -stepDy / span
                                        val volume = gestureVolume
                                        if (leftSide || volume == null) {
                                            val value = gestureBrightness.adjust(delta)
                                            gestureIndicator = PlayerGestureIndicator.Brightness(value)
                                        } else {
                                            val level = volume.adjust(delta)
                                            gestureIndicator = PlayerGestureIndicator.Volume(level, volume.max)
                                        }
                                    }
                                    DragAxis.NONE -> Unit
                                }
                            }

                            if (axis == DragAxis.HORIZONTAL) {
                                scrubTargetMs?.let { targetMs ->
                                    vm.playerManager.seekTo(targetMs)
                                    mobileHaptics.tick()
                                }
                            }
                            gestureIndicator = null
                        }
                    },
            )

            if (buffering) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            gestureIndicator?.let { indicator ->
                PlayerGestureBadge(
                    indicator = indicator,
                    modifier = Modifier.align(Alignment.Center),
                )
            }

            seekBadge?.let { seconds ->
                PlayerSeekBadge(
                    seconds = seconds,
                    modifier = Modifier.align(Alignment.Center),
                )
                LaunchedEffect(seconds) {
                    delay(600)
                    seekBadge = null
                }
            }

            if (zapCardVisible && isLive) {
                PlayerZapCard(
                    vm = vm,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 72.dp),
                )
            }

            PlayerNextEpisodeCard(vm = vm, countdown = nextCountdown, modifier = Modifier.align(Alignment.BottomEnd))

            error?.let { text ->
                PlayerErrorCard(
                    message = text,
                    onRetry = { vm.retry() },
                    onExternal = {
                        val url = vm.state.value.target?.url.orEmpty()
                        val opened = vm.playerManager.openExternal(
                            url,
                            vm.settings.settings.value.externalPlayerPackage.ifBlank { null },
                        )
                        if (!opened) {
                            Toast.makeText(
                                context,
                                context.getString(R.string.player_external_unavailable),
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    },
                    modifier = Modifier.align(Alignment.Center),
                )
            }

            message?.let { text ->
                PlayerMessageBadge(text = text, modifier = Modifier.align(Alignment.TopCenter))
            }

            AnimatedVisibility(
                visible = controlsVisible && !optionsOpen && !channelsOpen,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize(),
            ) {
                val handleMinimize: (() -> Unit)? = if (onMinimize != null) {
                    {
                        val active = (vm.state.value.target ?: target).copy(title = displayTitle)
                        minimizedToBar = true
                        onMinimize(active)
                    }
                } else null
                Column(modifier = Modifier.fillMaxSize()) {
                    PlayerTopBar(
                        title = displayTitle,
                        vm = vm,
                        clock24h = clock24h,
                        sleepTimerEndAtMs = sleepTimerEndAtMs,
                        isLive = isLive,
                        onBack = onBack,
                        onMinimize = handleMinimize,
                        onChannels = if (isLive) {
                            {
                                vm.openQuickChannelList()
                                channelsOpen = true
                            }
                        } else null,
                        onPictureInPicture = activity?.let { host ->
                            if (host.supportsPlayerPictureInPicture()) {
                                {
                                    vm.prepareForPictureInPicture()
                                    if (!host.enterPlayerPictureInPicture(displayTitle)) {
                                        vm.showPictureInPictureUnavailable(
                                            context.getString(R.string.player_picture_in_picture_unavailable),
                                        )
                                    }
                                }
                            } else null
                        },
                        onOptions = { optionsOpen = true },
                        onCast = if (castAvailable) {
                            {
                                vm.openCastSheet()
                                castOpen = true
                            }
                        } else null,
                        castDeviceName = castDeviceName,
                        isLandscape = configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE,
                        onToggleOrientation = {
                            activity?.let { act ->
                                val current = act.resources.configuration.orientation
                                act.requestedOrientation = if (current == android.content.res.Configuration.ORIENTATION_LANDSCAPE) {
                                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                } else {
                                    ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                                }
                            }
                        },
                    )

                    Spacer(modifier = Modifier.weight(1f))

                    PlayerBottomControls(
                        vm = vm,
                        isLive = isLive,
                        clock24h = clock24h,
                        seekStepSec = seekStepSec,
                        onSeekBack = {
                            mobileHaptics.tick()
                            flashSeek(-seekStepMs)
                        },
                        onSeekForward = {
                            mobileHaptics.tick()
                            flashSeek(seekStepMs)
                        },
                        landscape = configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE,
                    )
                }
            }
        }
    }

    if (showCellularPrompt) {
        AlertDialog(
            onDismissRequest = onBack,
            title = { Text(stringResource(R.string.mobile_cellular_warn_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.mobile_cellular_warn_body))
                    TextButton(
                        onClick = {
                            coroutineScope.launch {
                                vm.settings.update {
                                    it.copy(cellularMaxBitrateKbps = CellularStreamingPolicy.BITRATE_DATA_SAVER_720P_KBPS)
                                }
                            }
                            vm.playerManager.cellularObserver.approveForSession()
                            vm.playerManager.attachablePlayer()?.play()
                        },
                        modifier = Modifier.fillMaxWidth().sizeIn(minHeight = 48.dp),
                    ) {
                        Text(stringResource(R.string.mobile_cellular_play_saver))
                    }
                    TextButton(
                        onClick = {
                            coroutineScope.launch {
                                vm.settings.update { it.copy(warnOnCellular = false) }
                            }
                            vm.playerManager.cellularObserver.approveForSession()
                            vm.playerManager.attachablePlayer()?.play()
                        },
                        modifier = Modifier.fillMaxWidth().sizeIn(minHeight = 48.dp),
                    ) {
                        Text(stringResource(R.string.mobile_cellular_always_allow))
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.playerManager.cellularObserver.approveForSession()
                        vm.playerManager.attachablePlayer()?.play()
                    },
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                ) {
                    Text(stringResource(R.string.mobile_cellular_play_once))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onBack,
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (castOpen) {
        PlayerCastSheet(
            vm = vm,
            devices = castDevices,
            castingDeviceName = castDeviceName,
            onDismiss = {
                castOpen = false
                vm.closeCastSheet()
            },
        )
    }

    if (optionsOpen) {
        PlayerOptionsSheet(
            vm = vm,
            isLive = isLive,
            sleepTimerEndAtMs = sleepTimerEndAtMs,
            pictureInPictureSupported = activity?.supportsPlayerPictureInPicture() == true,
            onEnterPictureInPicture = {
                val host = activity
                if (host == null) {
                    vm.showPictureInPictureUnavailable(
                        context.getString(R.string.player_picture_in_picture_unavailable),
                    )
                } else {
                    vm.prepareForPictureInPicture()
                    if (!host.enterPlayerPictureInPicture(displayTitle)) {
                        vm.showPictureInPictureUnavailable(
                            context.getString(R.string.player_picture_in_picture_unavailable),
                        )
                    }
                }
                optionsOpen = false
            },
            onOpenChannels = {
                vm.openQuickChannelList()
                optionsOpen = false
                channelsOpen = true
            },
            onDismiss = { optionsOpen = false },
        )
    }

    // The quick channel list auto-hides itself after 20 s of no interaction (a TV behaviour);
    // keep it alive while the sheet is on screen, and mirror a close that happens anyway.
    LaunchedEffect(channelsOpen, quickListVisible) {
        if (!channelsOpen) return@LaunchedEffect
        if (!quickListVisible) {
            channelsOpen = false
            return@LaunchedEffect
        }
        while (true) {
            delay(10_000)
            vm.bumpQuickListAutoHide()
        }
    }

    if (channelsOpen) {
        PlayerChannelSheet(
            vm = vm,
            onPick = { channel ->
                vm.zapToQuickChannel(channel)
                vm.closeQuickChannelList()
                channelsOpen = false
                controlsVisible = false
            },
            onDismiss = {
                vm.closeQuickChannelList()
                channelsOpen = false
            },
        )
    }

    val pinPromptChannel by playerField(vm, null as Channel?) { it.pinPromptChannel }
    val pinPromptError by playerField(vm, false) { it.pinPromptError }

    pinPromptChannel?.let { _ ->
        MobilePinDialog(
            title = stringResource(R.string.mobile_parental_pin_title),
            message = stringResource(R.string.mobile_parental_pin_body),
            error = pinPromptError,
            onSubmit = { pin -> vm.submitPin(pin) },
            onDismiss = { vm.dismissPin() },
        )
    }
}

// ---------------------------------------------------------------------------------------------
// State plumbing
// ---------------------------------------------------------------------------------------------

/**
 * Field-scoped state.
 *
 * `vm.state` is one `StateFlow<PlayerUiState>` that changes twice a second while playing. Reading
 * it at the top of the screen would recompose the entire player (surface included) on every
 * position tick. Deriving a `distinctUntilChanged` flow per field means only the widget that shows
 * that field recomposes.
 */
@Composable
private fun <T> playerField(vm: PlayerViewModel, initial: T, selector: (PlayerUiState) -> T): State<T> =
    remember(vm) { vm.state.map(selector).distinctUntilChanged() }
        .collectAsStateWithLifecycle(initial)

// ---------------------------------------------------------------------------------------------
// Surface
// ---------------------------------------------------------------------------------------------

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun PlayerSurface(
    vm: PlayerViewModel,
    aspect: AspectMode,
    playing: Boolean,
    buffering: Boolean,
    subtitleRaised: Boolean,
    modifier: Modifier = Modifier,
) {
    // `bind` publishes the target synchronously before the (async) player preparation, so keying
    // the attach on it guarantees the ExoPlayer instance is picked up as soon as it exists.
    val target by playerField(vm, null as PlayTarget?) { it.target }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false
                isFocusable = false
                isFocusableInTouchMode = false
                // Preserve the last frame across item reloads (e.g. online subtitle attach).
                setKeepContentOnPlayerReset(true)
                setShutterBackgroundColor(android.graphics.Color.BLACK)
                player = vm.playerManager.attachablePlayer()
            }
        },
        update = { view ->
            view.resizeMode = when (aspect) {
                AspectMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                AspectMode.RATIO_16_9 -> AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH
                AspectMode.RATIO_4_3 -> AspectRatioFrameLayout.RESIZE_MODE_FIXED_HEIGHT
                else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
            }
            view.subtitleView?.setBottomPaddingFraction(
                if (subtitleRaised) 0.28f
                else androidx.media3.ui.SubtitleView.DEFAULT_BOTTOM_PADDING_FRACTION,
            )
            if (target != null) {
                val attachable = vm.playerManager.attachablePlayer()
                if (view.player !== attachable) {
                    view.player = attachable
                }
            }
        },
        onRelease = { view -> view.player = null },
    )
}

// ---------------------------------------------------------------------------------------------
// Controls
// ---------------------------------------------------------------------------------------------

@Composable
private fun PlayerTopBar(
    title: String,
    vm: PlayerViewModel,
    clock24h: Boolean,
    sleepTimerEndAtMs: Long,
    isLive: Boolean,
    onBack: () -> Unit,
    onMinimize: (() -> Unit)? = null,
    onChannels: (() -> Unit)?,
    onPictureInPicture: (() -> Unit)?,
    onOptions: () -> Unit,
    onCast: (() -> Unit)? = null,
    castDeviceName: String = "",
    isLandscape: Boolean = false,
    onToggleOrientation: (() -> Unit)? = null,
) {
    val nowNext by playerField(vm, null as Pair<String, String>?) { state ->
        val now = state.nowNext.now ?: return@playerField null
        now.title to "${TimeFmt.range(now.startMs, now.endMs, clock24h)}  ·  ${TimeFmt.remaining(now.endMs, System.currentTimeMillis())} left"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)))
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
            .padding(horizontal = 8.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = Color.White,
                )
            }
            if (onMinimize != null) {
                IconButton(
                    onClick = onMinimize,
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.ExpandMore,
                        contentDescription = stringResource(R.string.player_minimize),
                        tint = Color.White,
                    )
                }
            }
            // Portrait has no room for the name beside the buttons: it moves to its own line below.
            if (isLandscape) {
                PlayerTitleBlock(title = title, nowNext = nowNext, modifier = Modifier.weight(1f))
                if (isLive) PlayerFavoriteButton(vm)
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }
            if (isLive && onChannels != null) {
                IconButton(
                    onClick = onChannels,
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.List,
                        contentDescription = stringResource(R.string.mobile_player_channel_list),
                        tint = Color.White,
                    )
                }
            }
            if (onPictureInPicture != null) {
                IconButton(
                    onClick = onPictureInPicture,
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.PictureInPictureAlt,
                        contentDescription = stringResource(R.string.player_picture_in_picture),
                        tint = Color.White,
                    )
                }
            }
            // Only where Cast exists and the phone has a LAN address the TV can reach.
            if (onCast != null) {
                IconButton(
                    onClick = onCast,
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Cast,
                        contentDescription = if (castDeviceName.isBlank()) {
                            stringResource(R.string.mobile_cast_button)
                        } else {
                            stringResource(R.string.mobile_cast_playing_on, castDeviceName)
                        },
                        tint = if (castDeviceName.isBlank()) Color.White else MaterialTheme.colorScheme.primary,
                    )
                }
            }
            if (onToggleOrientation != null) {
                IconButton(
                    onClick = onToggleOrientation,
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                ) {
                    Icon(
                        imageVector = if (isLandscape) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                        contentDescription = stringResource(
                            if (isLandscape) R.string.multiview_fullscreen_exit else R.string.multiview_fullscreen,
                        ),
                        tint = Color.White,
                    )
                }
            }
            IconButton(
                onClick = onOptions,
                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = stringResource(R.string.remote_action_options),
                    tint = Color.White,
                )
            }
        }
        if (!isLandscape) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 12.dp),
            ) {
                PlayerTitleBlock(title = title, nowNext = nowNext, modifier = Modifier.weight(1f))
                if (isLive) PlayerFavoriteButton(vm)
            }
        }
        if (sleepTimerEndAtMs > System.currentTimeMillis()) {
            SleepTimerBadge(
                deadlineMs = sleepTimerEndAtMs,
                modifier = Modifier.padding(start = 56.dp, top = 2.dp),
            )
        }
    }
}

@Composable
private fun PlayerTitleBlock(title: String, nowNext: Pair<String, String>?, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = title,
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        nowNext?.let { (nowTitle, timing) ->
            Text(
                text = nowTitle,
                color = Color.White.copy(alpha = 0.9f),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = timing,
                color = Color.White.copy(alpha = 0.6f),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
            )
        }
    }
}

/** Live only: adds the playing channel to Favorites or takes it out. */
@Composable
private fun PlayerFavoriteButton(vm: PlayerViewModel) {
    val favorite by playerField(vm, false) { it.channel?.favorite == true }
    val channelName by playerField(vm, null as String?) { it.channel?.name }
    val context = LocalContext.current
    if (channelName != null) {
        IconButton(
            onClick = {
                val nowFavorite = !favorite
                vm.toggleFavorite()
                Toast.makeText(
                    context,
                    context.getString(
                        if (nowFavorite) R.string.mobile_live_favorite_added else R.string.mobile_live_favorite_removed,
                        channelName,
                    ),
                    Toast.LENGTH_SHORT,
                ).show()
            },
            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
        ) {
            Icon(
                imageVector = if (favorite) Icons.Default.Star else Icons.Default.StarBorder,
                contentDescription = stringResource(
                    if (favorite) R.string.mobile_live_favorite_remove else R.string.mobile_live_favorite_add,
                ),
                tint = if (favorite) MaterialTheme.colorScheme.primary else Color.White,
            )
        }
    }
}

@Composable
private fun PlayerBottomControls(
    vm: PlayerViewModel,
    isLive: Boolean,
    clock24h: Boolean,
    seekStepSec: Int,
    onSeekBack: () -> Unit,
    onSeekForward: () -> Unit,
    landscape: Boolean,
) {
    val playing by playerField(vm, false) { it.isPlaying }
    val seekable by playerField(vm, false) { it.seekable }
    val hasPreviousEpisode by playerField(vm, false) { it.hasPreviousEpisode }
    val hasNextEpisode by playerField(vm, false) { it.hasNextEpisode }
    val nextEpisodeTitle by playerField(vm, "") { it.nextEpisodeTitle }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))))
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .padding(horizontal = 12.dp, vertical = if (landscape) 12.dp else 20.dp),
    ) {
        PlayerProgressRow(vm = vm, isLive = isLive, clock24h = clock24h)

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Series: previous/next episode. Live: previous/next channel.
            if (!isLive && (hasPreviousEpisode || hasNextEpisode)) {
                PlayerActionIcon(
                    icon = Icons.Default.SkipPrevious,
                    label = stringResource(R.string.player_previous),
                    enabled = hasPreviousEpisode,
                    onClick = { vm.previous() },
                )
            } else if (isLive) {
                PlayerActionIcon(
                    icon = Icons.Default.SkipPrevious,
                    label = stringResource(R.string.mobile_player_channel_down),
                    onClick = { vm.zap(-1) },
                )
            }
            Spacer(modifier = Modifier.width(10.dp))

            // Live channels that cannot be rewound show no skip buttons rather than dimmed ones.
            if (!isLive || seekable) {
                PlayerActionIcon(
                    icon = Icons.Default.FastRewind,
                    label = stringResource(R.string.player_rewind),
                    enabled = seekable,
                    badge = seekStepSec.toString(),
                    onClick = onSeekBack,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))

            IconButton(
                onClick = { vm.togglePlayback() },
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
                    .size(64.dp),
            ) {
                Icon(
                    imageVector = if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = stringResource(if (playing) R.string.player_pause else R.string.play),
                    tint = Color.Black,
                    modifier = Modifier.size(36.dp),
                )
            }

            Spacer(modifier = Modifier.width(12.dp))
            // Live channels that cannot be rewound show no skip buttons rather than dimmed ones.
            if (!isLive || seekable) {
                PlayerActionIcon(
                    icon = Icons.Default.FastForward,
                    label = stringResource(R.string.player_forward),
                    enabled = seekable,
                    badge = seekStepSec.toString(),
                    onClick = onSeekForward,
                )
            }
            Spacer(modifier = Modifier.width(10.dp))

            if (!isLive && (hasPreviousEpisode || hasNextEpisode)) {
                PlayerActionIcon(
                    icon = Icons.Default.SkipNext,
                    label = stringResource(R.string.player_next),
                    enabled = hasNextEpisode,
                    onClick = { vm.next() },
                )
            } else if (isLive) {
                PlayerActionIcon(
                    icon = Icons.Default.SkipNext,
                    label = stringResource(R.string.mobile_player_channel_up),
                    onClick = { vm.zap(1) },
                )
            }
        }

        if (!isLive && hasNextEpisode && nextEpisodeTitle.isNotBlank()) {
            Text(
                text = stringResource(R.string.next_program, nextEpisodeTitle),
                color = Color.White.copy(alpha = 0.65f),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun PlayerProgressRow(
    vm: PlayerViewModel,
    isLive: Boolean,
    clock24h: Boolean,
) {
    val position by playerField(vm, 0L) { it.position }
    val duration by playerField(vm, 0L) { it.duration }
    val buffered by playerField(vm, 0L) { it.bufferedPosition }
    val seekable by playerField(vm, false) { it.seekable }
    val scrubbing by playerField(vm, false) { it.scrubbing }
    val scrubPosition by playerField(vm, 0L) { it.scrubPosition }
    val liveProgress by playerField(vm, 0f) { state ->
        val now = state.nowNext.now ?: return@playerField 0f
        val total = (now.endMs - now.startMs).coerceAtLeast(1L)
        ((System.currentTimeMillis() - now.startMs).toFloat() / total).coerceIn(0f, 1f)
    }

    // Local drag state: while the finger is down the bar follows the finger, and the seek is
    // committed once it lifts (one player call per gesture instead of one per pixel).
    var dragFraction by remember { mutableStateOf<Float?>(null) }

    val shownPosition = when {
        dragFraction != null -> (dragFraction!! * duration).toLong()
        scrubbing -> scrubPosition
        else -> position
    }
    val fraction = when {
        dragFraction != null -> dragFraction!!
        seekable && duration > 0L -> (shownPosition.toFloat() / duration).coerceIn(0f, 1f)
        else -> liveProgress
    }
    val bufferedFraction = if (duration > 0L) (buffered.toFloat() / duration).coerceIn(0f, 1f) else 0f

    Column(modifier = Modifier.fillMaxWidth()) {
        if (seekable && duration > 0L) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .pointerInput(duration) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            dragFraction = (down.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (change.pressed) {
                                    change.consume()
                                    dragFraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                } else {
                                    change.consume()
                                    break
                                }
                            }
                            val fractionAtRelease = dragFraction
                            if (fractionAtRelease != null) {
                                vm.playerManager.seekTo((fractionAtRelease * duration).toLong())
                            }
                            dragFraction = null
                        }
                    },
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.24f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(bufferedFraction)
                            .height(4.dp)
                            .background(Color.White.copy(alpha = 0.4f)),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(4.dp)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
                Box(modifier = Modifier.fillMaxWidth(fraction), contentAlignment = Alignment.CenterEnd) {
                    Box(
                        modifier = Modifier
                            .size(if (dragFraction != null) 18.dp else 14.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape),
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = TimeFmt.duration(shownPosition),
                    color = Color.White.copy(alpha = 0.75f),
                    style = MaterialTheme.typography.labelSmall,
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = stringResource(
                        R.string.player_time_remaining,
                        TimeFmt.duration((duration - shownPosition).coerceAtLeast(0L)),
                    ),
                    color = Color.White.copy(alpha = 0.75f),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        } else {
            val now by playerField(vm, null as com.nova.iptv.domain.model.Program?) { it.nowNext.now }
            val currentNow = now
            // A live channel without guide data has no progress to show: an empty bar with
            // Material's end-of-track dot looked like a seek bar parked at 100%.
            if (!isLive || currentNow != null) {
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = Color.White.copy(alpha = 0.24f),
                    drawStopIndicator = {},
                )
            }
            if (isLive) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.live_pill),
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier
                            .background(Color(0xFFE53935), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                    if (currentNow != null) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = currentNow.title,
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
            if (isLive && currentNow != null) {
                Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    Text(
                        text = TimeFmt.clock(currentNow.startMs, clock24h),
                        color = Color.White.copy(alpha = 0.7f),
                        style = MaterialTheme.typography.labelSmall,
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = TimeFmt.clock(currentNow.endMs, clock24h),
                        color = Color.White.copy(alpha = 0.7f),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerActionIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    badge: String? = null,
) {
    Box(contentAlignment = Alignment.Center) {
        IconButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (enabled) Color.White else Color.White.copy(alpha = 0.35f),
                modifier = Modifier.size(30.dp),
            )
        }
        if (badge != null) {
            Text(
                text = badge,
                color = if (enabled) Color.White else Color.White.copy(alpha = 0.35f),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 26.dp),
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Overlays
// ---------------------------------------------------------------------------------------------

@Composable
private fun PlayerSeekBadge(seconds: Int, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        color = Color.Black.copy(alpha = 0.62f),
    ) {
        Text(
            text = if (seconds >= 0) "+$seconds s" else "$seconds s",
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
        )
    }
}

@Composable
private fun PlayerGestureBadge(indicator: PlayerGestureIndicator, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = Color.Black.copy(alpha = 0.7f),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = when (indicator) {
                        is PlayerGestureIndicator.Volume -> Icons.Default.VolumeUp
                        is PlayerGestureIndicator.Brightness -> Icons.Default.Tv
                        is PlayerGestureIndicator.Scrub -> if (indicator.deltaMs >= 0L) Icons.Default.FastForward else Icons.Default.FastRewind
                    },
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when (indicator) {
                        is PlayerGestureIndicator.Volume -> "${indicator.level * 100 / indicator.max}%"
                        is PlayerGestureIndicator.Brightness -> "${(indicator.value * 100).roundToInt()}%"
                        is PlayerGestureIndicator.Scrub -> {
                            val deltaSec = (indicator.deltaMs / 1_000L).toInt()
                            val deltaLabel = if (deltaSec >= 0) "+${deltaSec}s" else "${deltaSec}s"
                            "${TimeFmt.duration(indicator.targetMs)} ($deltaLabel)"
                        }
                    },
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            val progress = when (indicator) {
                is PlayerGestureIndicator.Volume -> indicator.level.toFloat() / indicator.max
                is PlayerGestureIndicator.Brightness -> indicator.value
                is PlayerGestureIndicator.Scrub ->
                    if (indicator.durationMs > 0L) {
                        (indicator.targetMs.toFloat() / indicator.durationMs).coerceIn(0f, 1f)
                    } else 0f
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .width(160.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = Color.White.copy(alpha = 0.24f),
            )
        }
    }
}

@Composable
private fun PlayerZapCard(vm: PlayerViewModel, modifier: Modifier = Modifier) {
    val channel by playerField(vm, null as com.nova.iptv.domain.model.Channel?) { it.channel }
    val nowTitle by playerField(vm, null as String?) { it.nowNext.now?.title }
    val current = channel ?: return
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = Color.Black.copy(alpha = 0.78f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.Tv,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = if (current.number > 0) "${current.number}  ${current.name}" else current.name,
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Text(
                    text = nowTitle ?: current.groupName,
                    color = Color.White.copy(alpha = 0.75f),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun PlayerMessageBadge(text: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.padding(top = 64.dp),
        shape = RoundedCornerShape(8.dp),
        color = Color.Black.copy(alpha = 0.8f),
    ) {
        Text(
            text = text,
            color = Color.White,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun PlayerErrorCard(
    message: String,
    onRetry: () -> Unit,
    onExternal: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.padding(24.dp),
        shape = RoundedCornerShape(12.dp),
        color = Color.Black.copy(alpha = 0.85f),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = stringResource(R.string.player_error),
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = message,
                color = Color.White.copy(alpha = 0.8f),
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onRetry) {
                    Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.player_retry), tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.player_retry), color = MaterialTheme.colorScheme.primary)
                }
                TextButton(onClick = onExternal) {
                    Text(stringResource(R.string.player_external), color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun PlayerNextEpisodeCard(vm: PlayerViewModel, countdown: Int?, modifier: Modifier = Modifier) {
    if (countdown == null) return
    val title by playerField(vm, "") { it.nextEpisodeTitle }
    Surface(
        modifier = modifier.padding(end = 16.dp, bottom = 150.dp),
        shape = RoundedCornerShape(12.dp),
        color = Color.Black.copy(alpha = 0.85f),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.player_next_episode_countdown, countdown),
                color = Color.White,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = title,
                color = Color.White.copy(alpha = 0.75f),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = 10.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { vm.playNextNow() }) {
                    Text(stringResource(R.string.player_play_now), color = MaterialTheme.colorScheme.primary)
                }
                TextButton(onClick = { vm.cancelAutoNext() }) {
                    Text(stringResource(R.string.action_cancel), color = Color.White.copy(alpha = 0.8f))
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Sheets
// ---------------------------------------------------------------------------------------------

private enum class PlayerSheetPage { MAIN, AUDIO, SUBTITLES, ASPECT, SLEEP }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
/**
 * Device chooser. Cast devices appear on the network a few seconds after discovery starts, so the list
 * is polled while the sheet is open instead of showing a one-shot "nothing found".
 */
private fun PlayerCastSheet(
    vm: PlayerViewModel,
    devices: List<CastDevice>,
    castingDeviceName: String,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    LaunchedEffect(Unit) {
        // Discovery is up to ~10 s; poll so a device that wakes up mid-sheet still shows up.
        repeat(CAST_DISCOVERY_POLLS) {
            delay(CAST_DISCOVERY_POLL_MS)
            vm.refreshCastDevices()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = MobileDimens.ScreenPadX)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.mobile_cast_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            if (castingDeviceName.isNotBlank()) {
                Text(
                    text = stringResource(R.string.mobile_cast_playing_on, castingDeviceName),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                ListItem(
                    headlineContent = { Text(stringResource(R.string.mobile_cast_stop)) },
                    leadingContent = {
                        Icon(Icons.Default.Cast, contentDescription = stringResource(R.string.mobile_cast_stop), tint = MaterialTheme.colorScheme.error)
                    },
                    modifier = Modifier.clickable {
                        vm.stopCasting()
                        onDismiss()
                    },
                )
            }
            if (devices.isEmpty()) {
                Text(
                    text = stringResource(R.string.mobile_cast_searching),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            } else {
                devices.forEach { device ->
                    ListItem(
                        headlineContent = { Text(device.name) },
                        leadingContent = {
                            Icon(Icons.Default.Cast, contentDescription = stringResource(R.string.mobile_cast_title), tint = MaterialTheme.colorScheme.primary)
                        },
                        modifier = Modifier.clickable {
                            vm.castTo(device)
                            onDismiss()
                        },
                    )
                }
            }
        }
    }
}

private const val CAST_DISCOVERY_POLL_MS = 1_000L
private const val CAST_DISCOVERY_POLLS = 12

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerOptionsSheet(
    vm: PlayerViewModel,
    isLive: Boolean,
    sleepTimerEndAtMs: Long,
    pictureInPictureSupported: Boolean,
    onEnterPictureInPicture: () -> Unit,
    onOpenChannels: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var page by remember { mutableStateOf(PlayerSheetPage.MAIN) }
    val aspect by playerField(vm, AspectMode.FIT) { it.aspect }
    val recordingId by playerField(vm, null as String?) { it.activeRecordingId }
    val liveProgram by playerField(vm, null as com.nova.iptv.domain.model.Program?) { it.nowNext.now }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
        ) {
            when (page) {
                PlayerSheetPage.MAIN -> {
                    SheetTitle(stringResource(R.string.player_options_header))
                    if (isLive) {
                        SheetRow(
                            icon = Icons.Default.List,
                            label = stringResource(R.string.mobile_player_channel_list),
                            onClick = onOpenChannels,
                        )
                    }
                    SheetRow(
                        icon = Icons.Default.Bedtime,
                        label = if (sleepTimerEndAtMs > System.currentTimeMillis()) {
                            stringResource(
                                R.string.player_sleep_timer_active,
                                ((sleepTimerEndAtMs - System.currentTimeMillis() + 59_999L) / 60_000L),
                            )
                        } else {
                            stringResource(R.string.player_sleep_timer)
                        },
                        onClick = { page = PlayerSheetPage.SLEEP },
                    )
                    SheetRow(
                        icon = Icons.Default.Audiotrack,
                        label = stringResource(R.string.overlay_audio),
                        onClick = { page = PlayerSheetPage.AUDIO },
                    )
                    SheetRow(
                        icon = Icons.Default.ClosedCaption,
                        label = stringResource(R.string.overlay_subtitles),
                        onClick = { page = PlayerSheetPage.SUBTITLES },
                    )
                    SheetRow(
                        icon = Icons.Default.Fullscreen,
                        label = stringResource(R.string.player_aspect_value, aspect.name.replace('_', ':')),
                        onClick = { page = PlayerSheetPage.ASPECT },
                    )
                    if (isLive) {
                        val recording = recordingId != null
                        if (liveProgram != null) {
                            SheetRow(
                                icon = Icons.Default.Tv,
                                label = stringResource(
                                    if (recording) R.string.overlay_stop_recording else R.string.overlay_record,
                                ),
                                onClick = {
                                    if (recording) vm.stopRecording() else vm.startRecording()
                                    onDismiss()
                                },
                            )
                        }
                        val noTimeshift = stringResource(R.string.player_no_timeshift)
                        SheetRow(
                            icon = Icons.Default.SkipPrevious,
                            label = stringResource(R.string.player_start_over),
                            onClick = {
                                vm.startOver(noTimeshift)
                                onDismiss()
                            },
                        )
                    }
                    if (pictureInPictureSupported) {
                        SheetRow(
                            icon = Icons.Default.PictureInPictureAlt,
                            label = stringResource(R.string.player_picture_in_picture),
                            onClick = onEnterPictureInPicture,
                        )
                    }
                    SheetRow(
                        icon = Icons.Default.Refresh,
                        label = stringResource(R.string.player_retry),
                        onClick = {
                            vm.retry()
                            onDismiss()
                        },
                    )
                }

                PlayerSheetPage.AUDIO -> {
                    SheetTitle(stringResource(R.string.overlay_audio))
                    TrackPage(
                        vm = vm,
                        trackType = C.TRACK_TYPE_AUDIO,
                        onPick = { g, t ->
                            vm.playerManager.selectAudio(g, t)
                            onDismiss()
                        },
                    )
                }

                PlayerSheetPage.SUBTITLES -> {
                    val hasActiveSubtitle = vm.playerManager.currentTracks()?.groups.orEmpty().any { group ->
                        group.type == C.TRACK_TYPE_TEXT && (0 until group.length).any { idx ->
                            group.isTrackSelected(idx) && !PlayerManager.isDummySubtitle(group.getTrackFormat(idx))
                        }
                    }
                    SheetTitle(stringResource(R.string.overlay_subtitles))
                    SheetRow(
                        icon = if (hasActiveSubtitle) Icons.Default.Close else Icons.Default.Check,
                        label = stringResource(R.string.state_off),
                        onClick = {
                            vm.playerManager.clearSubtitle()
                            onDismiss()
                        },
                    )
                    TrackPage(
                        vm = vm,
                        trackType = C.TRACK_TYPE_TEXT,
                        onPick = { g, t ->
                            vm.playerManager.selectSubtitle(g, t)
                            onDismiss()
                        },
                    )
                    if (!isLive) {
                        OnlineSubtitleSection(vm = vm)
                    }
                }

                PlayerSheetPage.ASPECT -> {
                    SheetTitle(stringResource(R.string.player_aspect))
                    AspectMode.entries.forEach { mode ->
                        SheetRow(
                            icon = if (mode == aspect) Icons.Default.Check else Icons.Default.Fullscreen,
                            label = mode.name.replace('_', ':'),
                            onClick = {
                                // The player cycles; walk it to the requested mode.
                                var guard = 0
                                while (vm.state.value.aspect != mode && guard < AspectMode.entries.size) {
                                    vm.cycleAspect()
                                    guard++
                                }
                                onDismiss()
                            },
                        )
                    }
                }

                PlayerSheetPage.SLEEP -> {
                    SheetTitle(stringResource(R.string.player_sleep_timer))
                    if (sleepTimerEndAtMs > System.currentTimeMillis()) {
                        SheetRow(
                            icon = Icons.Default.Check,
                            label = stringResource(R.string.player_sleep_timer_off),
                            onClick = {
                                vm.cancelSleepTimer()
                                onDismiss()
                            },
                        )
                    }
                    listOf(15, 30, 60, 90).forEach { minutes ->
                        SheetRow(
                            icon = Icons.Default.Bedtime,
                            label = stringResource(R.string.player_sleep_timer_minutes, minutes),
                            onClick = {
                                vm.setSleepTimerMinutes(minutes)
                                onDismiss()
                            },
                        )
                    }
                    if (isLive && liveProgram != null && liveProgram!!.endMs > System.currentTimeMillis()) {
                        SheetRow(
                            icon = Icons.Default.Bedtime,
                            label = stringResource(R.string.player_sleep_timer_program_end),
                            onClick = {
                                vm.setSleepTimerEndOfProgram()
                                onDismiss()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackPage(
    vm: PlayerViewModel,
    trackType: Int,
    onPick: (groupIndex: Int, trackIndex: Int) -> Unit,
) {
    val groups = vm.playerManager.currentTracks()?.groups.orEmpty()
    var hasAny = false
    groups.forEachIndexed { gIdx, group ->
        if (group.type != trackType) return@forEachIndexed
        for (tIdx in 0 until group.length) {
            val format = group.getTrackFormat(tIdx)
            if (trackType == C.TRACK_TYPE_TEXT && PlayerManager.isDummySubtitle(format)) continue
            hasAny = true
            val selected = group.isTrackSelected(tIdx)
            val name = format.label
                ?: format.language
                ?: stringResource(R.string.player_track_number, tIdx + 1)
            SheetRow(
                icon = if (selected) Icons.Default.Check else Icons.Default.Audiotrack,
                label = if (selected) stringResource(R.string.player_selected_track, name) else name,
                onClick = { onPick(gIdx, tIdx) },
            )
        }
    }
    if (!hasAny) {
        Text(
            text = stringResource(R.string.guide_no_information),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun OnlineSubtitleSection(vm: PlayerViewModel) {
    val status by playerField(vm, "") { it.onlineSubtitleStatus }
    val busy by playerField(vm, false) { it.onlineSubtitleBusy }
    val lang by playerField(vm, "en") { it.onlineSubtitleLang }
    val hits by playerField(vm, emptyList<com.nova.iptv.data.player.OnlineSubtitleHit>()) { it.onlineSubtitles }

    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
    SheetRow(
        icon = Icons.Default.ClosedCaption,
        label = stringResource(R.string.player_online_subtitle_language, lang.uppercase()),
        onClick = { vm.cycleOnlineSubtitleLang() },
    )
    SheetRow(
        icon = Icons.Default.ClosedCaption,
        label = if (busy) "…" else stringResource(R.string.subs_download_online),
        onClick = { vm.downloadBestOnlineSubtitle() },
    )
    SheetRow(
        icon = Icons.Default.ClosedCaption,
        label = stringResource(R.string.subs_search_online),
        onClick = { vm.searchOnlineSubtitles() },
    )
    if (status.isNotBlank()) {
        Text(
            text = status,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
        )
    }
    hits.forEach { hit ->
        val match = stringResource(
            if (hit.confidence == com.nova.iptv.data.player.MatchConfidence.HIGH) {
                R.string.player_online_subtitle_exact
            } else {
                R.string.player_online_subtitle_possible
            },
        )
        val detail = stringResource(
            R.string.player_online_subtitle_detail,
            com.nova.iptv.data.player.SubtitleLangs.label(hit.language),
            java.text.NumberFormat.getIntegerInstance().format(hit.downloads),
            match,
        )
        // Full release name (it tells versions apart), then language, downloads and match.
        SheetRow(
            icon = Icons.Default.ClosedCaption,
            label = com.nova.iptv.ui.player.breakableReleaseName(hit.label) + "\n" + detail,
            onClick = { vm.applyOnlineSubtitle(hit) },
            maxLines = 5,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerChannelSheet(
    vm: PlayerViewModel,
    onPick: (com.nova.iptv.domain.model.Channel) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val quickList by playerField(vm, QuickListState()) { it.quickList }
    val currentChannelId by playerField(vm, null as String?) { it.channel?.id }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            SheetTitle(stringResource(R.string.mobile_player_channel_list))

            if (quickList.groups.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 8.dp),
                ) {
                    items(quickList.groups) { group ->
                        val selected = quickList.groups.getOrNull(quickList.selectedGroupIndex)?.id == group.id
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            },
                            modifier = Modifier.clickable {
                                val index = quickList.groups.indexOf(group)
                                if (index >= 0) vm.selectQuickListGroup(index)
                            },
                        ) {
                            Text(
                                text = group.name,
                                color = if (selected) Color.Black else MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }

            when {
                quickList.isLoading && quickList.channels.isEmpty() -> MobileLoadingState(
                    modifier = Modifier.height(220.dp),
                    message = stringResource(R.string.mobile_live_loading),
                )

                quickList.channels.isEmpty() -> MobileEmptyState(
                    modifier = Modifier.height(220.dp),
                    message = stringResource(R.string.guide_no_channels),
                )

                else -> LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                    items(quickList.channels, key = { it.channel.id }) { item ->
                        ChannelRow(
                            item = item,
                            current = item.channel.id == currentChannelId,
                            onClick = { onPick(item.channel) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelRow(
    item: QuickChannelItem,
    current: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .background(
                if (current) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent,
            )
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (item.channel.number > 0) "${item.channel.number}" else "",
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.width(42.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.channel.name,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val now = item.now
            Text(
                text = now?.title ?: item.channel.groupName,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (current) {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun SheetTitle(text: String) {
    Text(
        text = text.uppercase(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.labelSmall,
        modifier = Modifier.padding(start = 24.dp, top = 8.dp, bottom = 6.dp),
    )
}

@Composable
private fun SheetRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    maxLines: Int = 2,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Gesture helpers
// ---------------------------------------------------------------------------------------------

private sealed interface PlayerGestureIndicator {
    data class Volume(val level: Int, val max: Int) : PlayerGestureIndicator
    data class Brightness(val value: Float) : PlayerGestureIndicator
    data class Scrub(val targetMs: Long, val deltaMs: Long, val durationMs: Long) : PlayerGestureIndicator
}

/**
 * Volume swipes move the media stream volume. [adjust] takes a fraction of the full range so a
 * full-height swipe covers 0–100 % regardless of the device's step count.
 */
private class VolumeGesture(private val audioManager: AudioManager) {
    val max: Int = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)

    fun adjust(fractionDelta: Float): Int {
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val next = (current + (fractionDelta * max)).roundToInt().coerceIn(0, max)
        if (next != current) {
            runCatching { audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0) }
        }
        return next
    }
}

/**
 * Brightness swipes override the window brightness for this screen only and restore the user's
 * system setting when the player is left.
 */
private class BrightnessGesture(private val activity: MainActivity?) {
    private val initial: Float = activity?.window?.attributes?.screenBrightness ?: -1f
    private var value: Float = if (initial < 0f) 0.5f else initial

    fun adjust(fractionDelta: Float): Float {
        value = (value + fractionDelta).coerceIn(0.02f, 1f)
        apply()
        return value
    }

    private fun apply() {
        val window = activity?.window ?: return
        window.attributes = window.attributes.apply { screenBrightness = value }
    }

    fun restore() {
        val window = activity?.window ?: return
        window.attributes = window.attributes.apply { screenBrightness = initial }
    }
}

/** Compose's `LocalContext` can be a `ContextWrapper` chain; unwrap it to the hosting Activity. */
private tailrec fun Context.findActivity(): MainActivity? = when (this) {
    is MainActivity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}



