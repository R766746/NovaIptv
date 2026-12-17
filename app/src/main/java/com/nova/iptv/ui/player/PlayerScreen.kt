@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package com.nova.iptv.ui.player

import android.content.Context
import android.content.ContextWrapper
import android.view.KeyEvent
import android.util.TypedValue
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.SkipPrevious
import com.nova.iptv.MainActivity
import com.nova.iptv.R
import com.nova.iptv.core.util.TimeFmt
import com.nova.iptv.core.util.RemoteButtonPolicy
import com.nova.iptv.data.player.MatchConfidence
import com.nova.iptv.data.player.OnlineSubtitleHit
import com.nova.iptv.data.player.PlayerManager
import com.nova.iptv.data.player.StreamStatsFormat
import com.nova.iptv.data.player.SubtitleLangs
import com.nova.iptv.domain.model.AspectMode
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.Program
import com.nova.iptv.domain.model.RemoteButtonAction
import com.nova.iptv.nav.PlayTarget
import com.nova.iptv.ui.components.PinDialog
import com.nova.iptv.ui.guide.isCatchupEligible
import com.nova.iptv.nav.digitFromKey
import com.nova.iptv.ui.components.FocusButton
import com.nova.iptv.ui.components.ConfirmDialog
import com.nova.iptv.ui.components.GlassPanel
import com.nova.iptv.nav.dpadClickable
import com.nova.iptv.nav.focusHighlight
import com.nova.iptv.ui.components.LogoTile
import com.nova.iptv.domain.model.VirtualGroup
import com.nova.iptv.ui.home.ChannelActionsDialog
import com.nova.iptv.ui.home.ChangeChannelNumberDialog
import com.nova.iptv.ui.home.ChannelVirtualGroupsDialog
import com.nova.iptv.ui.theme.GlassPanelWidthContent
import com.nova.iptv.ui.theme.GlassPanelWidthDialog
import com.nova.iptv.ui.theme.inkOn
import com.nova.iptv.ui.theme.LocalNovaPalette
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import timber.log.Timber

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun PlayerRoute(
    target: PlayTarget,
    onBack: () -> Unit,
    onGuide: () -> Unit,
    onMulti: () -> Unit,
    onZapTarget: (PlayTarget) -> Unit,
    // True only when Back lands on a screen that hosts a live preview pane (Home, Guide).
    // Anywhere else a demoted player would keep playing audio with nothing showing it.
    returnToPreviewHost: Boolean = false,
    // True when that host's preview always plays (Home). Guide follows "Autoplay preview".
    previewHostAutoplays: Boolean = true,
    vm: PlayerViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = remember(context) { context.findMainActivity() }
    val pictureInPictureMode by remember(activity) {
        activity?.pictureInPictureMode ?: flowOf(false)
    }.collectAsStateWithLifecycle(initialValue = false)
    val pictureInPictureSupported = remember(activity) {
        activity?.supportsPlayerPictureInPicture() == true
    }
    val noTimeshift = stringResource(R.string.player_no_timeshift)
    val pictureInPictureUnavailable = stringResource(R.string.player_picture_in_picture_unavailable)
    val externalPlayerUnavailable = stringResource(R.string.player_external_unavailable)
    var activePlayerView by remember { mutableStateOf<PlayerView?>(null) }
    // Set on Back. attachablePlayer() falls back to the preview player once main is demoted, so
    // without this a recomposition during the pop transition re-attaches this dying view to it.
    var leaving by remember { mutableStateOf(false) }
    LaunchedEffect(target.id, target.kind, target.url) { vm.bind(target) }
    LaunchedEffect(state.leaveAfterExternal) {
        if (state.leaveAfterExternal) onBack()
    }
    LaunchedEffect(state.openMultiView) {
        if (state.openMultiView) {
            vm.consumeMultiViewNavigation()
            onMulti()
        }
    }
    LaunchedEffect(state.sleepTimerExpired) {
        if (state.sleepTimerExpired) {
            vm.consumeSleepTimerExpiration()
            onBack()
        }
    }
    DisposableEffect(vm.playerManager) {
        onDispose {
            activePlayerView?.player = null
            activePlayerView = null
            vm.onLeavePlayer()
            if (vm.playerManager.currentPreviewPlayer() == null) {
                vm.playerManager.releaseMain()
            }
        }
    }
    PlayerScreen(
        state = state,
        pictureInPictureMode = pictureInPictureMode,
        pictureInPictureSupported = pictureInPictureSupported,
        playerManager = vm.playerManager,
        playerView = {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        // Preserve the last rendered frame when reloading the item (e.g. sideloading subtitles).
                        setKeepContentOnPlayerReset(true)
                        resizeMode = when (state.aspect) {
                            AspectMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            AspectMode.RATIO_16_9 -> AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH
                            AspectMode.RATIO_4_3 -> AspectRatioFrameLayout.RESIZE_MODE_FIXED_HEIGHT
                            else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                        subtitleView?.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, state.subtitleSize.toFloat())
                        player = vm.playerManager.attachablePlayer()
                        activePlayerView = this
                    }
                },
                update = { view ->
                    activePlayerView = view
                    // Android TV enters Ambient Mode after inactivity unless the
                    // foreground video surface explicitly keeps the screen on.
                    // Clear this automatically whenever playback is paused.
                    view.resizeMode = when (state.aspect) {
                        AspectMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        AspectMode.RATIO_16_9 -> AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH
                        AspectMode.RATIO_4_3 -> AspectRatioFrameLayout.RESIZE_MODE_FIXED_HEIGHT
                        else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                    view.subtitleView?.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, state.subtitleSize.toFloat())
                    view.subtitleView?.setBottomPaddingFraction(
                        if (state.overlay && !state.sheet) 0.28f
                        else androidx.media3.ui.SubtitleView.DEFAULT_BOTTOM_PADDING_FRACTION,
                    )
                    val player = if (leaving) null else vm.playerManager.attachablePlayer()
                    if (view.player !== player) view.player = player
                },
                onRelease = { view ->
                    if (activePlayerView === view) {
                        activePlayerView = null
                    }
                    view.player = null
                },
                modifier = Modifier.fillMaxSize(),
            )
        },
        onKey = { code, down, isLongPress ->
            fun executeAction(action: RemoteButtonAction): Boolean {
                when (action) {
                    RemoteButtonAction.NONE -> Unit
                    RemoteButtonAction.SHOW_CONTROLS -> vm.bumpOverlay()
                    RemoteButtonAction.QUICK_CHANNEL_LIST -> {
                        if (state.isLive) {
                            vm.toggleQuickChannelList()
                        } else {
                            onGuide()
                        }
                    }
                    RemoteButtonAction.GUIDE -> onGuide()
                    RemoteButtonAction.LAST_CHANNEL -> vm.playLastChannel()
                    RemoteButtonAction.CAPTIONS -> vm.toggleSubtitles()
                    RemoteButtonAction.AUDIO_TRACK -> vm.toggleSheet()
                    RemoteButtonAction.ASPECT -> vm.cycleAspect()
                    RemoteButtonAction.RECORD -> vm.startRecording()
                    RemoteButtonAction.CHANNEL_UP -> vm.zap(1)
                    RemoteButtonAction.CHANNEL_DOWN -> vm.zap(-1)
                    RemoteButtonAction.SEEK_FORWARD -> {
                        if (state.seekable) vm.skipOnce(true) else vm.zap(1)
                    }
                    RemoteButtonAction.SEEK_BACKWARD -> {
                        if (state.seekable) vm.skipOnce(false) else vm.zap(-1)
                    }
                    RemoteButtonAction.OPTIONS -> vm.toggleSheet()
                    RemoteButtonAction.MULTI_VIEW -> onMulti()
                    RemoteButtonAction.PICTURE_IN_PICTURE -> {
                        vm.prepareForPictureInPicture()
                        if (activity?.enterPlayerPictureInPicture(
                                state.channel?.name ?: state.target?.title.orEmpty(),
                            ) != true
                        ) {
                            vm.showPictureInPictureUnavailable(pictureInPictureUnavailable)
                        }
                    }
                    RemoteButtonAction.CONTEXT_MENU -> {
                        state.channel?.let { vm.openQuickListContext(it) }
                    }
                }
                return true
            }

            // Dedicated TV hardware keys and legacy color buttons
            RemoteButtonPolicy.actionFor(code, vm.settings.settings.value)?.let { action ->
                return@PlayerScreen if (down) executeAction(action) else false
            }

            // Pending numeric channel jump keys
            if (state.zapDigits.isNotBlank()) {
                if (code == KeyEvent.KEYCODE_BACK) {
                    if (down) vm.cancelZapDigits()
                    return@PlayerScreen true
                }
                if (NumericChannelJumpPolicy.isCommitKey(code)) {
                    if (down) vm.commitZapDigitsNow()
                    return@PlayerScreen true
                }
            }

            // Quick-zap channel surfer keys (group switch on Left/Right, tune preview on OK)
            if (state.quickZapVisible && state.isLive && !state.overlay && !state.sheet && !state.quickList.visible) {
                if (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                    if (down) vm.stepQuickZapGroup(if (code == KeyEvent.KEYCODE_DPAD_RIGHT) 1 else -1)
                    return@PlayerScreen true
                }
                val qzChannel = state.quickZapChannel
                if (NumericChannelJumpPolicy.isCommitKey(code) &&
                    qzChannel != null &&
                    qzChannel.id != state.channel?.id
                ) {
                    if (down) vm.commitQuickZapPreview()
                    return@PlayerScreen true
                }
            }

            // Hardware media keys always seek/skip
            if (code in setOf(
                    KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
                    KeyEvent.KEYCODE_MEDIA_REWIND,
                    KeyEvent.KEYCODE_MEDIA_SKIP_FORWARD,
                    KeyEvent.KEYCODE_MEDIA_SKIP_BACKWARD,
                )
            ) {
                if (state.sheet) return@PlayerScreen false
                if (state.target == null || (state.seekable && state.duration <= 0L)) return@PlayerScreen true
                val forward = code == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD || code == KeyEvent.KEYCODE_MEDIA_SKIP_FORWARD
                if (code == KeyEvent.KEYCODE_MEDIA_SKIP_FORWARD || code == KeyEvent.KEYCODE_MEDIA_SKIP_BACKWARD) {
                    if (down) vm.skipOnce(forward)
                    return@PlayerScreen true
                }
                return@PlayerScreen vm.onSeekKey(down, forward)
            }

            // Once the overlay, options sheet, or dialog is visible, the D-pad belongs to
            // Compose focus navigation. Consuming these events here would prevent
            // navigating between player controls or dialog buttons.
            if ((state.overlay || state.sheet || state.error != null || state.nextEpisodeCountdown != null) && code in setOf(
                    KeyEvent.KEYCODE_DPAD_UP,
                    KeyEvent.KEYCODE_DPAD_DOWN,
                    KeyEvent.KEYCODE_DPAD_LEFT,
                    KeyEvent.KEYCODE_DPAD_RIGHT,
                    KeyEvent.KEYCODE_DPAD_CENTER,
                    KeyEvent.KEYCODE_ENTER,
                    KeyEvent.KEYCODE_NUMPAD_ENTER,
                )
            ) {
                if (state.overlay || state.sheet) {
                    vm.bumpOverlay()
                }
                return@PlayerScreen false
            }

            // Contextual navigation keys when overlay and sheet are hidden
            when (code) {
                KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_ENTER,
                KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                    val pressType = if (isLongPress) RemoteButtonPolicy.PressType.LONG else RemoteButtonPolicy.PressType.SHORT
                    val action = RemoteButtonPolicy.resolveContextualAction(code, pressType, state.isLive, vm.settings.settings.value)
                        ?: RemoteButtonAction.SHOW_CONTROLS
                    if (down) executeAction(action) else true
                }
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    val action = RemoteButtonPolicy.resolveContextualAction(
                        code,
                        RemoteButtonPolicy.PressType.SHORT,
                        state.isLive,
                        vm.settings.settings.value,
                    )
                    val forward = code == KeyEvent.KEYCODE_DPAD_RIGHT
                    if (action == RemoteButtonAction.SEEK_FORWARD || action == RemoteButtonAction.SEEK_BACKWARD) {
                        if (state.target == null || (state.seekable && state.duration <= 0L)) return@PlayerScreen true
                        vm.onSeekKey(down, forward)
                    } else if (action != null) {
                        if (down) executeAction(action) else true
                    } else {
                        vm.onSeekKey(down, forward)
                    }
                }
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                    val action = RemoteButtonPolicy.resolveContextualAction(
                        code,
                        RemoteButtonPolicy.PressType.SHORT,
                        state.isLive,
                        vm.settings.settings.value,
                    )
                    if (action != null) {
                        if (down) executeAction(action) else true
                    } else {
                        if (down) {
                            if (state.isLive) vm.zap(if (code == KeyEvent.KEYCODE_DPAD_UP) 1 else -1) else vm.bumpOverlay()
                        }
                        true
                    }
                }
                KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_INFO -> {
                    val action = RemoteButtonPolicy.resolveContextualAction(
                        code,
                        RemoteButtonPolicy.PressType.SHORT,
                        state.isLive,
                        vm.settings.settings.value,
                    ) ?: RemoteButtonAction.OPTIONS
                    if (down) executeAction(action) else true
                }
                KeyEvent.KEYCODE_CHANNEL_UP -> { if (down) vm.zap(1); true }
                KeyEvent.KEYCODE_CHANNEL_DOWN -> { if (down) vm.zap(-1); true }
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                    if (!down) return@PlayerScreen true
                    val p = vm.playerManager.attachablePlayer() ?: return@PlayerScreen true
                    if (p.isPlaying) {
                        if (!state.seekable && p.isCurrentMediaItemLive && !p.isCurrentMediaItemSeekable) {
                            vm.showTimeshiftUnavailable(noTimeshift)
                        } else p.pause()
                    } else p.play()
                    true
                }
                KeyEvent.KEYCODE_MEDIA_NEXT -> { if (down) vm.next(); true }
                KeyEvent.KEYCODE_MEDIA_PREVIOUS -> { if (down) vm.previous(); true }
                else -> {
                    val d = digitFromKey(code)
                    if (d != null) {
                        if (down && state.isLive) vm.digit(d)
                        true
                    } else {
                        vm.bumpOverlay()
                        false
                    }
                }
            }
        },
        onBack = {
            leaving = true
            activePlayerView?.player = null
            activePlayerView = null
            vm.onLeavePlayer()
            if (!(returnToPreviewHost && vm.playerManager.returnLiveToPreview(previewHostAutoplays))) {
                vm.playerManager.releaseMain()
            }
            onBack()
        },
        onFavorite = vm::toggleFavorite,
        onHideChannel = { vm.hideCurrentChannel() },
        onGuide = onGuide,
        onMulti = vm::addCurrentChannelToMultiView,
        onLastChannel = vm::playLastChannel,
        onReplaceMultiViewSlot = vm::replaceMultiViewSlot,
        onDismissMultiViewReplacement = vm::dismissMultiViewReplacement,
        onRecord = vm::startRecording,
        onStopRecording = vm::stopRecording,
        onRetry = vm::retry,
        onExternal = {
            val url = state.target?.url.orEmpty()
            if (!vm.playerManager.openExternal(
                    url,
                    vm.settings.settings.value.externalPlayerPackage.ifBlank { null },
                )
            ) {
                Toast.makeText(context, externalPlayerUnavailable, Toast.LENGTH_LONG).show()
            }
        },
        onCloseSheet = { vm.toggleSheet() },
        onTogglePlayback = vm::togglePlayback,
        onSeekBack = { vm.skipOnce(false) },
        onSeekForward = { vm.skipOnce(true) },
        onSeekKey = vm::onSeekKey,
        onScrubFraction = vm::setScrubFraction,
        onCommitScrub = vm::commitScrub,
        onCancelScrub = vm::cancelScrub,
        onPrevious = vm::previous,
        onNext = vm::next,
        onHideOverlay = vm::hideOverlay,
        onCycleAspect = vm::cycleAspect,
        onEnterPictureInPicture = {
            vm.prepareForPictureInPicture()
            if (activity?.enterPlayerPictureInPicture(
                    state.channel?.name ?: state.target?.title.orEmpty(),
                ) != true
            ) {
                vm.showPictureInPictureUnavailable(pictureInPictureUnavailable)
            }
        },
        onSetSleepTimer = vm::setSleepTimerMinutes,
        onSleepAtProgramEnd = vm::setSleepTimerEndOfProgram,
        onCancelSleepTimer = vm::cancelSleepTimer,
        onStartOver = { vm.startOver(noTimeshift) },
        onPlayNextNow = vm::playNextNow,
        onCancelAutoNext = vm::cancelAutoNext,
            onDownloadOnlineSubtitle = { vm.downloadBestOnlineSubtitle() },
        onCycleSubtitleLang = vm::cycleOnlineSubtitleLang,
        onSearchOnlineSubtitles = vm::searchOnlineSubtitles,
        onPickOnlineSubtitle = vm::applyOnlineSubtitle,
        onGroupPrevious = { vm.switchQuickListGroup(-1) },
        onGroupNext = { vm.switchQuickListGroup(1) },
        onQuickChannelFocused = vm::onQuickChannelFocused,
        onQuickChannelClick = vm::zapToQuickChannel,
        onQuickChannelLongClick = vm::openQuickListContext,
        onDismissQuickList = vm::closeQuickChannelList,
        onDismissQuickListContext = vm::dismissQuickListContext,
        onToggleChannelFavorite = vm::toggleFavorite,
        onHideQuickChannel = { channelId ->
            vm.hideChannel(channelId) {
                vm.dismissQuickListContext()
            }
        },
        onOpenChannelArchive = vm::openChannelArchive,
        onCloseChannelArchive = vm::closeChannelArchive,
        onArchiveProgramClick = vm::playCatchup,
        onArchiveProgramFocused = vm::onArchiveProgramFocused,
        onSetChannelNumber = vm::setCustomChannelNumber,
        virtualGroups = vm.virtualGroups.collectAsStateWithLifecycle().value,
        channelVirtualGroupIds = vm::channelVirtualGroupIds,
        onToggleChannelInVirtualGroup = vm::toggleChannelInVirtualGroup,
        onCreateVirtualGroup = vm::createVirtualGroup,
        onSubmitPin = vm::submitPin,
        onDismissPin = vm::dismissPin,
        onCancelZapDigits = vm::cancelZapDigits,
        onDismissQuickZap = vm::dismissQuickZap,
        onToggleQuickZapBrowseMode = vm::toggleQuickZapBrowseMode,
    )
}

@Composable
fun PlayerScreen(
    state: PlayerUiState,
    pictureInPictureMode: Boolean,
    pictureInPictureSupported: Boolean,
    playerManager: PlayerManager,
    playerView: @Composable () -> Unit,
    onKey: (Int, Boolean, Boolean) -> Boolean,
    onBack: () -> Unit,
    onFavorite: () -> Unit,
    onGuide: () -> Unit,
    onMulti: () -> Unit,
    onLastChannel: () -> Unit,
    onReplaceMultiViewSlot: (Int) -> Unit,
    onDismissMultiViewReplacement: () -> Unit,
    onRecord: () -> Unit,
    onStopRecording: () -> Unit,
    onRetry: () -> Unit,
    onExternal: () -> Unit,
    onCloseSheet: () -> Unit,
    onTogglePlayback: () -> Unit,
    onSeekBack: () -> Unit,
    onSeekForward: () -> Unit,
    onSeekKey: (Boolean, Boolean) -> Boolean,
    onScrubFraction: (Float) -> Unit,
    onCommitScrub: () -> Unit,
    onCancelScrub: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onHideOverlay: () -> Unit,
    onCycleAspect: () -> Unit,
    onEnterPictureInPicture: () -> Unit,
    onSetSleepTimer: (Int) -> Unit,
    onSleepAtProgramEnd: () -> Unit,
    onCancelSleepTimer: () -> Unit,
    onStartOver: () -> Unit,
    onPlayNextNow: () -> Unit,
    onCancelAutoNext: () -> Unit,
    onDownloadOnlineSubtitle: () -> Unit = {},
    onCycleSubtitleLang: () -> Unit = {},
    onSearchOnlineSubtitles: () -> Unit = {},
    onPickOnlineSubtitle: (OnlineSubtitleHit) -> Unit = {},
    onHideChannel: () -> Unit = {},
    onGroupPrevious: () -> Unit = {},
    onGroupNext: () -> Unit = {},
    onQuickChannelFocused: (String) -> Unit = {},
    onQuickChannelClick: (Channel) -> Unit = {},
    onQuickChannelLongClick: (Channel) -> Unit = {},
    onDismissQuickList: () -> Unit = {},
    onDismissQuickListContext: () -> Unit = {},
    onToggleChannelFavorite: (String) -> Unit = {},
    onHideQuickChannel: (String) -> Unit = {},
    onOpenChannelArchive: (Channel) -> Unit = {},
    onCloseChannelArchive: () -> Unit = {},
    onArchiveProgramClick: (Channel, Program) -> Unit = { _, _ -> },
    onArchiveProgramFocused: (String) -> Unit = {},
    onSetChannelNumber: (String, Int?) -> Unit = { _, _ -> },
    virtualGroups: List<VirtualGroup> = emptyList(),
    channelVirtualGroupIds: (String) -> Flow<List<String>> = { flowOf(emptyList()) },
    onToggleChannelInVirtualGroup: (groupId: String, channelId: String, playlistId: String, isMember: Boolean) -> Unit = { _, _, _, _ -> },
    onCreateVirtualGroup: (name: String, channelId: String, playlistId: String) -> Unit = { _, _, _ -> },
    onSubmitPin: (String) -> Unit = {},
    onDismissPin: () -> Unit = {},
    onCancelZapDigits: () -> Unit = {},
    onDismissQuickZap: () -> Unit = {},
    onToggleQuickZapBrowseMode: () -> Unit = {},
) {
    val audioDelayMs by playerManager.currentAudioDelayMs.collectAsStateWithLifecycle()
    val subtitleDelayMs by playerManager.currentSubtitleDelayMs.collectAsStateWithLifecycle()
    val colors = LocalNovaPalette.current
    var subMenu by remember { mutableStateOf<String?>(null) }
    // Kept across channel changes so it can be compared from one stream to the next.
    var showStreamInfo by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val zapFade = remember { Animatable(0f) }
    val playerSurfaceFocus = remember { FocusRequester() }
    val playFocus = remember { FocusRequester() }
    val sheetFocus = remember { FocusRequester() }
    val replaceMultiViewFocus = remember { FocusRequester() }
    val errorRetryFocus = remember { FocusRequester() }
    val countdownPlayNowFocus = remember { FocusRequester() }
    var controlFocusInitializing by remember { mutableStateOf(false) }
    var confirmStopRecording by remember { mutableStateOf(false) }
    var confirmHideChannel by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    var okHoldJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var okHoldTriggered by remember { mutableStateOf(false) }

    LaunchedEffect(state.overlay, state.sheet, state.quickList.visible) {
        if (state.overlay && !state.sheet && !state.quickList.visible) {
            controlFocusInitializing = true
            // AnimatedVisibility may compose before its controls are placed. Wait
            // for two rendered frames so focus cannot fall back to another action.
            withFrameNanos { }
            withFrameNanos { }
            runCatching { playFocus.requestFocus() }
                .onFailure { Timber.d(it, "Player overlay: control focus request failed; OK retries it") }
        } else if (!state.overlay && !state.sheet && !state.quickList.visible) {
            controlFocusInitializing = false
            // The focused control is removed when the overlay hides. Move focus
            // back to the permanent player surface so OK can reopen controls,
            // unless an error card or countdown is actively demanding user focus.
            kotlinx.coroutines.delay(30)
            if (state.error != null) {
                runCatching { errorRetryFocus.requestFocus() }
            } else if (state.nextEpisodeCountdown != null) {
                runCatching { countdownPlayNowFocus.requestFocus() }
            } else {
                runCatching { playerSurfaceFocus.requestFocus() }
                    .onFailure { Timber.d(it, "Player overlay: surface focus request failed") }
            }
        }
    }

    LaunchedEffect(state.error) {
        if (state.error != null) {
            withFrameNanos { }
            withFrameNanos { }
            runCatching { errorRetryFocus.requestFocus() }
                .onFailure { Timber.d(it, "Player error panel: retry focus request failed") }
        } else if (!state.overlay && !state.sheet && !state.quickList.visible) {
            runCatching { playerSurfaceFocus.requestFocus() }
        }
    }

    LaunchedEffect(state.nextEpisodeCountdown != null) {
        if (state.nextEpisodeCountdown != null) {
            withFrameNanos { }
            withFrameNanos { }
            runCatching { countdownPlayNowFocus.requestFocus() }
                .onFailure { Timber.d(it, "Player countdown panel: focus request failed") }
        } else if (!state.overlay && !state.sheet && !state.quickList.visible) {
            runCatching { playerSurfaceFocus.requestFocus() }
        }
    }

    LaunchedEffect(state.sheet, state.isLive) {
        if (state.sheet) {
            // Land on a top-level tab immediately so the sheet is never an empty root menu.
            if (subMenu == null) {
                subMenu = if (state.isLive) "playback" else "picture"
            }
        } else {
            subMenu = null
        }
    }

    // Focus must be (re)claimed not only when the sheet opens, but whenever a
    // nested submenu is entered or left: the previously focused node (nested
    // header row on the way back, drill-in button on the way in) unmounts on
    // the transition, leaving focus on a disposed node and the sheet
    // unnavigable. Top-level tab switches must NOT re-request: the focused
    // tab stays composed, and re-requesting would yank focus back to tab 0.
    // sheetFocus resolves to whichever target exists — nested header row or
    // the first top-level tab.
    val sheetInNestedMenu = subMenu in setOf("audio", "video", "sub", "sleep")
    LaunchedEffect(state.sheet, sheetInNestedMenu) {
        if (state.sheet) {
            withFrameNanos { }
            withFrameNanos { }
            runCatching { sheetFocus.requestFocus() }
                .onFailure { Timber.d(it, "Player sheet: focus request failed") }
        }
    }

    LaunchedEffect(state.multiViewReplaceSlots) {
        if (state.multiViewReplaceSlots.isNotEmpty()) {
            withFrameNanos { }
            withFrameNanos { }
            runCatching { replaceMultiViewFocus.requestFocus() }
        }
    }

    LaunchedEffect(state.zapTransition) {
        if (state.zapTransition != 0L) {
            zapFade.snapTo(0f)
            zapFade.animateTo(1f, tween(60))
            zapFade.animateTo(0f, tween(60))
        }
    }

    val internalBackAction = PlayerBackPolicy.resolveInternalBack(state, subMenu)
    fun dispatchInternalBack(action: PlayerBackAction) {
        when (action) {
            PlayerBackAction.CANCEL_ZAP_DIGITS -> onCancelZapDigits()
            PlayerBackAction.CANCEL_SCRUB -> onCancelScrub()
            PlayerBackAction.DISMISS_QUICK_CONTEXT -> onDismissQuickListContext()
            PlayerBackAction.CLOSE_ARCHIVE -> onCloseChannelArchive()
            PlayerBackAction.DISMISS_QUICK_LIST -> onDismissQuickList()
            PlayerBackAction.DISMISS_QUICK_ZAP -> onDismissQuickZap()
            PlayerBackAction.SHEET_TO_PICTURE -> subMenu = "picture"
            PlayerBackAction.SHEET_TO_TOOLS -> subMenu = "tools"
            PlayerBackAction.CLOSE_SHEET -> {
                subMenu = null
                onCloseSheet()
            }
            PlayerBackAction.HIDE_OVERLAY -> onHideOverlay()
        }
    }

    BackHandler(enabled = true) {
        val action = PlayerBackPolicy.resolveInternalBack(state, subMenu)
        if (action != null) {
            dispatchInternalBack(action)
        } else {
            onBack()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(playerSurfaceFocus)
            .focusable()
            .onPreviewKeyEvent { ev ->
                if (ev.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_BACK) {
                    if (ev.type == KeyEventType.KeyDown) {
                        val action = PlayerBackPolicy.resolveInternalBack(state, subMenu)
                        if (action != null) dispatchInternalBack(action) else onBack()
                    }
                    true
                } else if (ev.nativeKeyEvent.keyCode in setOf(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER)) {
                    if (state.quickList.visible) {
                        false
                    } else if (state.error != null || state.nextEpisodeCountdown != null) {
                        false
                    } else if (state.overlay || state.sheet) {
                        if (controlFocusInitializing && ev.type == KeyEventType.KeyDown) {
                            runCatching { playFocus.requestFocus() }
                            true
                        } else false
                    } else {
                        if (ev.type == KeyEventType.KeyDown) {
                            if (ev.nativeKeyEvent.repeatCount == 0) {
                                okHoldTriggered = false
                                okHoldJob?.cancel()
                                okHoldJob = coroutineScope.launch {
                                    kotlinx.coroutines.delay(450)
                                    okHoldTriggered = true
                                    onKey(ev.nativeKeyEvent.keyCode, true, true)
                                }
                            }
                            true
                        } else if (ev.type == KeyEventType.KeyUp) {
                            okHoldJob?.cancel()
                            if (!okHoldTriggered) {
                                onKey(ev.nativeKeyEvent.keyCode, true, false)
                            }
                            okHoldTriggered = false
                            true
                        } else false
                    }
                } else if ((state.quickList.visible || state.overlay || state.error != null || state.nextEpisodeCountdown != null) && ev.nativeKeyEvent.keyCode in setOf(
                        KeyEvent.KEYCODE_DPAD_UP,
                        KeyEvent.KEYCODE_DPAD_DOWN,
                        KeyEvent.KEYCODE_DPAD_LEFT,
                        KeyEvent.KEYCODE_DPAD_RIGHT,
                    )
                ) {
                    false
                } else onKey(ev.nativeKeyEvent.keyCode, ev.type == KeyEventType.KeyDown, false)
            },
    ) {
        playerView()
        if (pictureInPictureMode) return@Box

        // Touch surface: Tapping video toggles overlay controls on touchscreen devices
        Box(
            Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {
                    if (state.sheet && subMenu in setOf("audio", "video", "sub")) subMenu = "picture"
                    else if (state.sheet && subMenu == "sleep") subMenu = "tools"
                    else if (state.sheet) onCloseSheet()
                    else if (state.overlay) onHideOverlay()
                    else onKey(KeyEvent.KEYCODE_DPAD_CENTER, true, false)
                },
        )

        if (zapFade.value > 0f) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = zapFade.value }.background(Color.Black))
        }

        if (state.scrubbing && state.seekable && !state.overlay) {
            val shown = state.scrubPosition
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(0.78f))))
                    .padding(horizontal = 36.dp, vertical = 28.dp),
            ) {
                PlayerSeekBar(
                    played = SeekController.fraction(shown, state.duration),
                    buffered = SeekController.fraction(state.bufferedPosition, state.duration),
                    scrubbing = true,
                    enabled = true,
                    captureFocus = false,
                    onSeekKey = onSeekKey,
                    onScrubFraction = onScrubFraction,
                    onCommitScrub = onCommitScrub,
                    onCancelScrub = onCancelScrub,
                )
                Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    Text(playerTime(shown), color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
                    Spacer(Modifier.weight(1f))
                    Text(playerTime(state.duration), color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
                }
            }
        }

        if (state.scrubbing && state.seekable) {
            Column(
                Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    if (state.scrubPosition >= state.position) "»»" else "««",
                    color = colors.accent,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    playerTime(state.scrubPosition),
                    color = Color.White,
                    fontSize = 40.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    playerTime(state.duration),
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 14.sp,
                )
            }
        }

        // Hidden under the Options sheet: both at once showed duplicate actions (TV Guide three times).
        AnimatedVisibility(state.overlay && !state.sheet, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(90.dp)
                        .background(Brush.verticalGradient(listOf(Color.Black.copy(0.65f), Color.Transparent))),
                )
                Row(
                    Modifier.padding(24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val pill = when {
                        state.isCatchup -> stringResource(R.string.catchup_pill)
                        state.isLive -> stringResource(R.string.live_pill)
                        else -> stringResource(R.string.vod_pill)
                    }
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (state.isLive) colors.live else colors.accent)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(pill, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                    if (state.activeRecordingId != null) {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(colors.live)
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(stringResource(R.string.player_recording_badge), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    if (state.sleepTimerEndAtMs > System.currentTimeMillis()) {
                        Spacer(Modifier.width(8.dp))
                        SleepTimerBadge(deadlineMs = state.sleepTimerEndAtMs)
                    }
                    if (state.isLive) {
                        Spacer(Modifier.width(10.dp))
                        FocusButton(
                            label = stringResource(R.string.overlay_guide),
                            onClick = onGuide,
                        )
                    }
                }

                Column(
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(0.75f))))
                        .padding(24.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        state.channel?.let {
                            LogoTile(it.name, it.logoUrl, it.logoText, it.logoColor, 48.dp)
                            Spacer(Modifier.width(12.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            val osdTitle = state.channel?.let { "${it.number} · ${it.name}" } ?: state.target?.title.orEmpty()
                            Text(osdTitle, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                            val now = state.nowNext.now
                            if (now != null) {
                                Text(now.title, color = Color.White.copy(0.85f), fontSize = 14.sp)
                                Text(
                                    "${TimeFmt.range(now.startMs, now.endMs, state.clock24h)}  ·  ${TimeFmt.remaining(now.endMs, System.currentTimeMillis())} left",
                                    color = Color.White.copy(0.6f),
                                    fontSize = 12.sp,
                                )
                            } else if (state.isLive) {
                                Text(
                                    text = stringResource(R.string.guide_no_information),
                                    color = Color.White.copy(0.85f),
                                    fontSize = 14.sp,
                                )
                                Spacer(Modifier.height(8.dp))
                                com.nova.iptv.ui.components.FocusButton(
                                    label = stringResource(R.string.player_open_guide_for_epg),
                                    onClick = onGuide
                                )
                            }
                            state.nowNext.next?.let {
                                Text(stringResource(R.string.next_program, it.title), color = Color.White.copy(0.55f), fontSize = 12.sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    val shownPosition = if (state.scrubbing) state.scrubPosition else state.position
                    val progress = if (state.seekable && state.duration > 0L) {
                        SeekController.fraction(shownPosition, state.duration)
                    } else {
                        state.nowNext.now?.progress(System.currentTimeMillis()) ?: 0f
                    }
                    val buffered = if (state.seekable && state.duration > 0L) {
                        SeekController.fraction(state.bufferedPosition, state.duration)
                    } else progress
                    if (state.seekable && state.duration > 0L) {
                        PlayerSeekBar(
                            played = progress,
                            buffered = buffered,
                            scrubbing = state.scrubbing,
                            enabled = true,
                            onSeekKey = onSeekKey,
                            onScrubFraction = onScrubFraction,
                            onCommitScrub = onCommitScrub,
                            onCancelScrub = onCancelScrub,
                        )
                    } else {
                        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(0.2f))) {
                            val bufferedSafe = buffered.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
                            val progressSafe = progress.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
                            if (bufferedSafe > 0f) {
                                Box(Modifier.fillMaxWidth(bufferedSafe).height(4.dp).background(Color.White.copy(alpha = 0.38f)))
                            }
                            if (progressSafe > 0f) {
                                Box(Modifier.fillMaxWidth(progressSafe).height(4.dp).background(colors.accent))
                            }
                        }
                    }
                    if (state.seekable && state.duration > 0L) {
                        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                            Text(playerTime(shownPosition), color = Color.White.copy(alpha = 0.72f), fontSize = 11.sp)
                            Spacer(Modifier.weight(1f))
                            Text(
                                stringResource(
                                    R.string.player_time_remaining,
                                    playerTime((state.duration - shownPosition).coerceAtLeast(0L)),
                                ),
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 11.sp,
                            )
                        }
                    } else if (state.isBuffering) {
                        Text(stringResource(R.string.player_buffering), color = colors.accent, fontSize = 10.sp, letterSpacing = 1.2.sp, modifier = Modifier.padding(top = 5.dp))
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Outside live TV and episode lists this button goes back to the start, so
                        // it says so instead of looking like a Previous with nothing before it.
                        val restartOnly = !state.isLive && !state.hasPreviousEpisode && !state.target?.kind.equals("SERIES", true)
                        PlayerControlIcon(
                            if (restartOnly) Icons.Default.Replay else Icons.Default.SkipPrevious,
                            stringResource(
                                when {
                                    state.isLive -> R.string.player_previous_channel
                                    restartOnly -> R.string.player_start_over
                                    else -> R.string.player_previous
                                },
                            ),
                            enabled = state.isLive || state.hasPreviousEpisode || !state.target?.kind.equals("SERIES", true),
                            onClick = onPrevious,
                        )
                        Spacer(Modifier.width(12.dp))
                        if (state.seekable) {
                            PlayerControlIcon(
                                Icons.Default.FastRewind,
                                stringResource(R.string.player_rewind),
                                enabled = state.duration > 0L,
                                onClick = onSeekBack,
                                seekHoldForward = false,
                                onSeekHold = onSeekKey,
                            )
                            Spacer(Modifier.width(14.dp))
                        }
                        PlayerControlIcon(
                            icon = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            label = stringResource(if (state.isPlaying) R.string.player_pause else R.string.play),
                            onClick = onTogglePlayback,
                            modifier = Modifier
                                .focusRequester(playFocus)
                                .onFocusChanged {
                                    if (it.isFocused) controlFocusInitializing = false
                                },
                            primary = true,
                        )
                        if (state.seekable) {
                            Spacer(Modifier.width(14.dp))
                            PlayerControlIcon(
                                Icons.Default.FastForward,
                                stringResource(R.string.player_forward),
                                enabled = state.duration > 0L,
                                onClick = onSeekForward,
                                seekHoldForward = true,
                                onSeekHold = onSeekKey,
                            )
                        }
                        // A film has no next item: a permanently greyed-out Next only looked broken.
                        if (state.isLive || state.target?.kind.equals("SERIES", true)) {
                            Spacer(Modifier.width(12.dp))
                            PlayerControlIcon(Icons.Default.SkipNext, stringResource(if (state.isLive) R.string.player_next_channel else R.string.player_next), enabled = state.isLive || state.hasNextEpisode, onClick = onNext)
                        }
                        Spacer(Modifier.width(28.dp))
                        PlayerControlIcon(Icons.Default.Audiotrack, stringResource(R.string.overlay_audio), onClick = {
                            subMenu = "audio"
                            if (!state.sheet) onCloseSheet()
                        })
                        Spacer(Modifier.width(12.dp))
                        PlayerControlIcon(Icons.Default.ClosedCaption, stringResource(R.string.overlay_subtitles), onClick = {
                            subMenu = "sub"
                            if (!state.sheet) onCloseSheet()
                        })
                        Spacer(Modifier.width(12.dp))
                        PlayerControlIcon(Icons.Default.MoreVert, stringResource(R.string.cd_menu), onClick = {
                            subMenu = null
                            if (!state.sheet) onCloseSheet()
                        })
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = state.quickZapVisible && state.isLive && !state.quickList.visible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 28.dp, bottom = 30.dp),
        ) {
            val surferChannel = state.quickZapChannel ?: state.channel
            val surferNowNext = if (state.quickZapChannel != null) state.quickZapNowNext else state.nowNext
            val isPreviewingOther = surferChannel != null && surferChannel.id != state.channel?.id
            val groupLabel = state.quickZapGroupLabel.ifBlank { surferChannel?.groupName.orEmpty() }
            val epgProgress = QuickZapEpgMath.programProgressFraction(
                nowMs = System.currentTimeMillis(),
                startMs = surferNowNext.now?.startMs,
                endMs = surferNowNext.now?.endMs,
            )

            Column(
                Modifier
                    .width(600.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black.copy(alpha = 0.86f))
                    .padding(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (groupLabel.isNotBlank()) {
                        Text(
                            text = "◀  $groupLabel  ▶",
                            color = colors.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    } else {
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        text = stringResource(
                            if (isPreviewingOther) R.string.player_surfer_tune_hint
                            else R.string.player_surfer_group_hint,
                        ),
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 11.sp,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    surferChannel?.let { channel ->
                        LogoTile(channel.name, channel.logoUrl, channel.logoText, channel.logoColor, 58.dp)
                        Spacer(Modifier.width(14.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            surferChannel?.number?.takeIf { it > 0 }?.let { number ->
                                Text(number.toString(), color = colors.accent, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.width(10.dp))
                            }
                            Text(
                                surferChannel?.name ?: state.target?.title.orEmpty(),
                                color = Color.White,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                        Spacer(Modifier.height(5.dp))
                        Text(
                            surferNowNext.now?.title ?: stringResource(R.string.guide_no_information),
                            color = Color.White.copy(alpha = 0.92f),
                            fontSize = 14.sp,
                            maxLines = 1,
                        )
                        epgProgress?.let { progress ->
                            Spacer(Modifier.height(6.dp))
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(Color.White.copy(alpha = 0.18f)),
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth(progress)
                                        .height(4.dp)
                                        .background(colors.accent),
                                )
                            }
                        }
                        surferNowNext.next?.title?.takeIf { it.isNotBlank() }?.let { next ->
                            Spacer(Modifier.height(4.dp))
                            Text(
                                stringResource(R.string.next_program, next),
                                color = Color.White.copy(alpha = 0.64f),
                                fontSize = 12.sp,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        if (state.zapDigits.isNotBlank()) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 36.dp, end = 36.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black.copy(alpha = 0.85f))
                    .padding(horizontal = 24.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = NumericChannelJumpPolicy.formatPreviewLabel(state.zapDigits, state.zapChannelName),
                    color = if (state.zapChannelName != null) colors.accent else Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }

        AnimatedVisibility(
            visible = state.message != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 28.dp),
        ) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.surface2)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Text(state.message.orEmpty(), color = colors.onBackground, fontSize = 14.sp)
            }
        }

        state.nextEpisodeCountdown?.let { seconds ->
            GlassPanel(Modifier.align(Alignment.BottomEnd).padding(end = 28.dp, bottom = 150.dp).width(GlassPanelWidthDialog)) {
                Column(Modifier.padding(18.dp)) {
                    Text(stringResource(R.string.player_next_episode_countdown, seconds), color = colors.onBackground, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text(state.nextEpisodeTitle, color = colors.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FocusButton(
                            label = stringResource(R.string.player_play_now),
                            onClick = onPlayNextNow,
                            modifier = Modifier.focusRequester(countdownPlayNowFocus),
                        )
                        FocusButton(label = stringResource(R.string.action_cancel), onClick = onCancelAutoNext)
                    }
                }
            }
        }

        if (state.error != null) {
            Box(Modifier.align(Alignment.Center)) {
                GlassPanel(Modifier.width(GlassPanelWidthContent)) {
                    Column(Modifier.padding(24.dp)) {
                        Text(stringResource(R.string.player_error), color = colors.onBackground, fontSize = 20.sp)
                        Text(state.error, color = colors.muted, fontSize = 13.sp)
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FocusButton(
                                label = stringResource(R.string.player_retry),
                                onClick = onRetry,
                                modifier = Modifier.focusRequester(errorRetryFocus),
                            )
                            FocusButton(label = stringResource(R.string.player_external), onClick = onExternal)
                            FocusButton(label = stringResource(R.string.action_open_guide), onClick = onGuide)
                        }
                    }
                }
            }
        }

        if (showStreamInfo) {
            val endPadding = StreamInfoLayoutPolicy.endPaddingDp(state.sheet).dp
            StreamInfoPanel(playerManager, Modifier.align(Alignment.TopEnd).padding(top = 24.dp, end = endPadding))
        }

        AnimatedVisibility(state.sheet, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.CenterEnd)) {
            GlassPanel(Modifier.width(300.dp).fillMaxHeight().padding(12.dp)) {
                Column(
                    Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val isAudio = subMenu == "audio"
                    val isVideo = subMenu == "video"
                    val isSleep = subMenu == "sleep"
                    val isPlayback = subMenu == "playback"
                    val isPicture = subMenu == "picture"
                    val isTools = subMenu == "tools"
                    val isNested = isAudio || isVideo || isSleep || subMenu == "sub"
                    val topTab = when {
                        isNested && (isAudio || isVideo || subMenu == "sub") -> "picture"
                        isNested && isSleep -> "tools"
                        isPlayback -> "playback"
                        isTools -> "tools"
                        else -> "picture"
                    }

                    if (isNested) {
                        val nestedTitle = when {
                            isAudio -> stringResource(R.string.overlay_audio)
                            isVideo -> stringResource(R.string.player_video_quality)
                            isSleep -> stringResource(R.string.player_sleep_timer)
                            else -> stringResource(R.string.overlay_subtitles)
                        }
                        val goNestedBack: () -> Unit = {
                            subMenu = when (subMenu) {
                                "audio", "video", "sub" -> "picture"
                                "sleep" -> "tools"
                                else -> if (state.isLive) "playback" else "picture"
                            }
                        }
                        // Nested drill-in (tracks, sleep picker): back + title, then body.
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .focusRequester(sheetFocus)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.surface2.copy(alpha = 0.6f))
                                .semantics { heading() }
                                .focusHighlight(
                                    focusedScale = 1f,
                                    cornerRadius = 8.dp,
                                    tint = colors.accent.copy(alpha = 0.12f),
                                )
                                .dpadClickable(onClick = goNestedBack)
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = colors.accent,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                nestedTitle.uppercase(),
                                color = colors.muted,
                                fontSize = 11.sp,
                                letterSpacing = 1.6.sp,
                            )
                        }
                    } else {
                        // Top-level tabs: left/right between sections (Settings-style chrome).
                        Text(
                            stringResource(R.string.player_options_header),
                            color = colors.muted,
                            fontSize = 11.sp,
                            letterSpacing = 1.6.sp,
                        )
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val tabs = buildList {
                                if (state.isLive) add("playback" to R.string.player_submenu_playback)
                                add("picture" to R.string.player_submenu_picture)
                                add("tools" to R.string.player_submenu_tools)
                            }
                            tabs.forEachIndexed { index, (id, labelRes) ->
                                key(id) {
                                    val active = topTab == id
                                    var focused by remember { mutableStateOf(false) }
                                    val onTint = inkOn(colors.accent)
                                    Row(
                                        Modifier
                                            .then(if (index == 0) Modifier.focusRequester(sheetFocus) else Modifier)
                                            .onFocusChanged { focused = it.isFocused }
                                            .focusHighlight(
                                                focusedScale = 1.02f,
                                                cornerRadius = 10.dp,
                                                tint = colors.accent,
                                                unfocusedTint = if (active) colors.accent.copy(alpha = 0.18f) else colors.surface2,
                                                showBorder = false,
                                            )
                                            .clip(RoundedCornerShape(10.dp))
                                            .dpadClickable { subMenu = id }
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            stringResource(labelRes),
                                            color = if (focused) onTint else colors.onBackground,
                                            fontSize = 12.sp,
                                            fontWeight = if (active || focused) FontWeight.SemiBold else FontWeight.Medium,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (isPlayback) {
                            if (state.isLive) {
                                FocusButton(label = stringResource(R.string.overlay_guide), onClick = onGuide, modifier = Modifier.fillMaxWidth())
                                if (state.previousChannelId.isNotBlank()) {
                                    FocusButton(
                                        label = stringResource(R.string.player_last_channel),
                                        onClick = onLastChannel,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                if (state.channel != null) {
                                    FocusButton(
                                        label = stringResource(R.string.action_hide),
                                        onClick = { confirmHideChannel = true },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                            if (state.isLive && state.nowNext.now != null) {
                                FocusButton(
                                    label = stringResource(
                                        if (state.activeRecordingId != null) R.string.overlay_stop_recording
                                        else R.string.overlay_record,
                                    ),
                                    onClick = {
                                        if (state.activeRecordingId != null) confirmStopRecording = true
                                        else onRecord()
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            if (state.isLive) {
                                FocusButton(label = stringResource(R.string.player_start_over), onClick = onStartOver, modifier = Modifier.fillMaxWidth())
                            }
                        }
                        
                        if (isPicture) {
                            FocusButton(label = stringResource(R.string.overlay_audio), onClick = { subMenu = "audio" }, modifier = Modifier.fillMaxWidth())
                            FocusButton(label = stringResource(R.string.overlay_subtitles), onClick = { subMenu = "sub" }, modifier = Modifier.fillMaxWidth())
                            FocusButton(label = stringResource(R.string.player_video_quality), onClick = { subMenu = "video" }, modifier = Modifier.fillMaxWidth())
                            FocusButton(
                                label = stringResource(R.string.player_aspect_value, state.aspect.name.replace('_', ':')),
                                onClick = onCycleAspect,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        
                        if (isTools) {
                            FocusButton(label = stringResource(R.string.overlay_favorite), onClick = onFavorite, modifier = Modifier.fillMaxWidth())
                            if (state.isLive) {
                                FocusButton(label = stringResource(R.string.overlay_multiview), onClick = onMulti, modifier = Modifier.fillMaxWidth())
                                FocusButton(
                                    label = stringResource(
                                        if (state.quickZapBrowseMode) R.string.player_surfer_browse_on
                                        else R.string.player_surfer_browse_off,
                                    ),
                                    onClick = onToggleQuickZapBrowseMode,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            FocusButton(
                                label = stringResource(if (showStreamInfo) R.string.player_stream_info_hide else R.string.player_stream_info_show),
                                onClick = {
                                    showStreamInfo = !showStreamInfo
                                    onCloseSheet()
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (pictureInPictureSupported) {
                                FocusButton(
                                    label = stringResource(R.string.player_picture_in_picture),
                                    onClick = onEnterPictureInPicture,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            val sleepMinutes = ((state.sleepTimerEndAtMs - System.currentTimeMillis() + 59_999L) / 60_000L).coerceAtLeast(0L)
                            FocusButton(
                                label = if (sleepMinutes > 0L) {
                                    stringResource(R.string.player_sleep_timer_active, sleepMinutes)
                                } else {
                                    stringResource(R.string.player_sleep_timer)
                                },
                                onClick = { subMenu = "sleep" },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (isSleep) {
                            if (state.sleepTimerEndAtMs > System.currentTimeMillis()) {
                                FocusButton(
                                    label = stringResource(R.string.player_sleep_timer_off),
                                    onClick = {
                                        onCancelSleepTimer()
                                        onCloseSheet()
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            listOf(15, 30, 60, 90).forEach { minutes ->
                                FocusButton(
                                    label = stringResource(R.string.player_sleep_timer_minutes, minutes),
                                    onClick = { onSetSleepTimer(minutes) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            if (state.isLive && state.nowNext.now?.endMs?.let { it > System.currentTimeMillis() } == true) {
                                FocusButton(
                                    label = stringResource(R.string.player_sleep_timer_program_end),
                                    onClick = onSleepAtProgramEnd,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        } else if (isAudio || isVideo || subMenu == "sub") {
                            // Tracks only on nested audio / video / subtitle — not under top-level tabs.
                            val type = when { isAudio -> C.TRACK_TYPE_AUDIO; isVideo -> C.TRACK_TYPE_VIDEO; else -> C.TRACK_TYPE_TEXT }
                            val groups = playerManager.currentTracks()?.groups ?: emptyList()

                            if (isVideo) {
                                FocusButton(
                                label = stringResource(R.string.live_delay_auto),
                                onClick = {
                                    playerManager.clearVideoOverride()
                                    onCloseSheet()
                                },
                                modifier = Modifier.fillMaxWidth(),
                                )
                            } else if (!isAudio) {
                                FocusButton(
                                label = stringResource(R.string.state_off),
                                onClick = {
                                    playerManager.clearSubtitle()
                                    onCloseSheet()
                                },
                                modifier = Modifier.fillMaxWidth()
                                )
                                if (!state.isLive && !state.isCatchup) {
                                    FocusButton(
                                    label = stringResource(
                                        R.string.player_online_subtitle_language,
                                        SubtitleLangs.label(state.onlineSubtitleLang),
                                    ),
                                    onClick = onCycleSubtitleLang,
                                    modifier = Modifier.fillMaxWidth(),
                                    )
                                    FocusButton(
                                    label = if (state.onlineSubtitleBusy) "…" else stringResource(R.string.subs_download_online),
                                    onClick = onDownloadOnlineSubtitle,
                                    modifier = Modifier.fillMaxWidth(),
                                    )
                                    FocusButton(
                                    label = stringResource(R.string.subs_search_online),
                                    onClick = onSearchOnlineSubtitles,
                                    modifier = Modifier.fillMaxWidth(),
                                    )
                                    if (state.onlineSubtitleStatus.isNotBlank()) {
                                        Text(state.onlineSubtitleStatus, color = colors.muted, fontSize = 12.sp)
                                    }
                                    state.onlineSubtitles.forEach { hit ->
                                        OnlineSubtitleRow(
                                            hit = hit,
                                            onClick = { onPickOnlineSubtitle(hit) },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            }

                            groups.forEachIndexed { gIdx, group ->
                                if (group.type == type) {
                                    for (tIdx in 0 until group.length) {
                                        val format = group.getTrackFormat(tIdx)
                                        if (type == C.TRACK_TYPE_TEXT && PlayerManager.isDummySubtitle(format)) continue
                                        val name = if (isVideo && format.height > 0) {
                                            format.bitrate.takeIf { it > 0 }?.let { bitrate ->
                                                stringResource(R.string.player_video_format_bitrate, format.height, bitrate / 1_000)
                                            } ?: stringResource(R.string.player_video_format, format.height)
                                        } else format.label ?: format.language ?: stringResource(R.string.player_track_number, tIdx + 1)
                                        val selected = group.isTrackSelected(tIdx)
                                        FocusButton(
                                            label = if (selected) stringResource(R.string.player_selected_track, name) else name,
                                        onClick = {
                                            when {
                                                isAudio -> playerManager.selectAudio(gIdx, tIdx)
                                                isVideo -> playerManager.selectVideo(gIdx, tIdx)
                                                else -> playerManager.selectSubtitle(gIdx, tIdx)
                                            }
                                            onCloseSheet()
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                            
                            if (isAudio || (!isVideo && !isAudio)) {
                                val currentOffset = if (isAudio) audioDelayMs else subtitleDelayMs
                                val label = stringResource(if (isAudio) R.string.player_audio_sync_offset else R.string.player_sub_sync_offset).uppercase()
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(label, color = colors.muted, fontSize = 11.sp, letterSpacing = 1.6.sp, modifier = Modifier.padding(start = 16.dp))
                                // Value on its own line: sharing the row left the buttons too narrow ("-100…").
                                Text(
                                    text = stringResource(R.string.player_sync_offset_ms, if (currentOffset > 0L) "+" else "", currentOffset),
                                    color = colors.onBackground,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 2.dp),
                                )
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                                    FocusButton(label = stringResource(R.string.player_sync_offset_minus), onClick = { 
                                        if (isAudio) {
                                            playerManager.currentAudioDelayMs.value = (playerManager.currentAudioDelayMs.value - 100L).coerceIn(-5000L, 5000L)
                                        } else {
                                            playerManager.currentSubtitleDelayMs.value = (playerManager.currentSubtitleDelayMs.value - 100L).coerceIn(-5000L, 5000L)
                                        }
                                    }, modifier = Modifier.weight(1f))
                                    FocusButton(label = stringResource(R.string.player_sync_offset_plus), onClick = { 
                                        if (isAudio) {
                                            playerManager.currentAudioDelayMs.value = (playerManager.currentAudioDelayMs.value + 100L).coerceIn(-5000L, 5000L)
                                        } else {
                                            playerManager.currentSubtitleDelayMs.value = (playerManager.currentSubtitleDelayMs.value + 100L).coerceIn(-5000L, 5000L)
                                        }
                                    }, modifier = Modifier.weight(1f))
                                }
                                if (currentOffset != 0L) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    FocusButton(
                                        label = stringResource(R.string.player_sync_reset),
                                        onClick = {
                                            if (isAudio) playerManager.currentAudioDelayMs.value = 0L
                                            else playerManager.currentSubtitleDelayMs.value = 0L
                                        },
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                                    )
                                }
                            }
                        }
                }
            }
        }

        if (confirmStopRecording) {
            ConfirmDialog(
                title = stringResource(R.string.recording_stop_title),
                body = stringResource(R.string.recording_stop_body, state.channel?.name ?: state.target?.title.orEmpty()),
                confirmLabel = stringResource(R.string.recording_stop_action),
                onConfirm = {
                    confirmStopRecording = false
                    onStopRecording()
                },
                onDismiss = { confirmStopRecording = false },
            )
        }

        if (confirmHideChannel) {
            ConfirmDialog(
                title = stringResource(R.string.action_hide),
                body = stringResource(R.string.player_hide_channel_confirm, state.channel?.name.orEmpty()),
                confirmLabel = stringResource(R.string.action_hide),
                onConfirm = {
                    confirmHideChannel = false
                    onHideChannel()
                },
                onDismiss = { confirmHideChannel = false },
            )
        }

        if (state.multiViewReplaceSlots.isNotEmpty()) {
            Dialog(
                onDismissRequest = onDismissMultiViewReplacement,
                properties = DialogProperties(usePlatformDefaultWidth = false),
            ) {
                Box(
                    Modifier.fillMaxSize().background(colors.background.copy(alpha = 0.92f)),
                    contentAlignment = Alignment.Center,
                ) {
                    GlassPanel(Modifier.width(520.dp)) {
                        Column(Modifier.padding(28.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                stringResource(R.string.multiview_replace_title),
                                color = colors.onBackground,
                                fontSize = 21.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                stringResource(R.string.multiview_replace_body),
                                color = colors.muted,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(bottom = 8.dp),
                            )
                            state.multiViewReplaceSlots.forEachIndexed { index, channel ->
                                FocusButton(
                                    label = stringResource(
                                        R.string.multiview_replace_slot,
                                        index + 1,
                                        channel?.name ?: stringResource(R.string.multiview_empty_tile),
                                    ),
                                    onClick = { onReplaceMultiViewSlot(index) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(if (index == 0) Modifier.focusRequester(replaceMultiViewFocus) else Modifier),
                                )
                            }
                            FocusButton(
                                label = stringResource(R.string.action_cancel),
                                onClick = onDismissMultiViewReplacement,
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = state.quickList.visible,
            enter = slideInHorizontally(initialOffsetX = { -it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { -it }) + fadeOut(),
            modifier = Modifier.align(Alignment.CenterStart),
        ) {
            MiniEpgDrawer(
                state = state.quickList,
                clock24h = state.clock24h,
                currentlyPlayingChannelId = state.channel?.id,
                onGroupPrevious = onGroupPrevious,
                onGroupNext = onGroupNext,
                onChannelFocused = onQuickChannelFocused,
                onChannelClick = onQuickChannelClick,
                onChannelLongClick = onQuickChannelLongClick,
                onOpenArchive = onOpenChannelArchive,
                onCloseArchive = onCloseChannelArchive,
                onArchiveProgramClick = onArchiveProgramClick,
                onArchiveProgramFocused = onArchiveProgramFocused,
            )
        }

        var changeNumberFor by remember { mutableStateOf<Channel?>(null) }
        var virtualGroupsFor by remember { mutableStateOf<Channel?>(null) }
        val memberGroupIds by remember(virtualGroupsFor) {
            virtualGroupsFor?.let { channelVirtualGroupIds(it.id) } ?: flowOf(emptyList<String>())
        }.collectAsStateWithLifecycle(emptyList<String>())

        state.quickList.contextChannel?.let { contextChannel ->
            val hasCatchup = state.quickList.channels.find { it.channel.id == contextChannel.id }?.hasCatchup
                ?: isCatchupEligible(contextChannel)
            ChannelActionsDialog(
                channel = contextChannel,
                onWatch = {
                    onDismissQuickListContext()
                    onQuickChannelClick(contextChannel)
                },
                onArchive = if (hasCatchup) {
                    {
                        onDismissQuickListContext()
                        onOpenChannelArchive(contextChannel)
                    }
                } else null,
                onFavorite = { onToggleChannelFavorite(contextChannel.id) },
                onGuide = {
                    onDismissQuickList()
                    onGuide()
                },
                onHide = { onHideQuickChannel(contextChannel.id) },
                onChangeNumber = {
                    changeNumberFor = contextChannel
                    onDismissQuickListContext()
                },
                onVirtualGroups = {
                    virtualGroupsFor = contextChannel
                    onDismissQuickListContext()
                },
                onAssign = { onDismissQuickListContext() },
                onDismiss = onDismissQuickListContext,
            )
        }

        changeNumberFor?.let { ch ->
            ChangeChannelNumberDialog(
                channel = ch,
                onSave = { num -> onSetChannelNumber(ch.id, num) },
                onDismiss = { changeNumberFor = null },
            )
        }

        virtualGroupsFor?.let { ch ->
            ChannelVirtualGroupsDialog(
                channel = ch,
                groups = virtualGroups,
                memberGroupIds = memberGroupIds.toSet(),
                onToggle = { groupId, isMember -> onToggleChannelInVirtualGroup(groupId, ch.id, ch.playlistId, isMember) },
                onCreateGroup = { name -> onCreateVirtualGroup(name, ch.id, ch.playlistId) },
                onDismiss = { virtualGroupsFor = null },
            )
        }

        state.pinPromptChannel?.let { _ ->
            PinDialog(
                title = stringResource(R.string.parental_enter_pin),
                error = state.pinPromptError,
                onSubmit = onSubmitPin,
                onDismiss = onDismissPin,
            )
        }
    }
}

private fun Context.findMainActivity(): MainActivity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is MainActivity) return current
        val base = current.baseContext
        if (base === current) return null
        current = base
    }
    return current as? MainActivity
}

private fun playerTime(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) "%d:%02d:%02d".format(hours, minutes, seconds)
    else "%d:%02d".format(minutes, seconds)
}

/**
 * One online subtitle result. The release name is shown in full (wrapped, up to three lines) because
 * it is how versions are told apart; dots and underscores become break points so a long name like
 * `John.Wick.3.2019.720p.BluRay.x264` wraps instead of being cut. Below it: language, downloads and
 * whether the result is an exact match for this title.
 */
@Composable
private fun OnlineSubtitleRow(hit: OnlineSubtitleHit, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalNovaPalette.current
    var focused by remember { mutableStateOf(false) }
    val match = stringResource(
        if (hit.confidence == MatchConfidence.HIGH) R.string.player_online_subtitle_exact else R.string.player_online_subtitle_possible,
    )
    val downloads = java.text.NumberFormat.getIntegerInstance().format(hit.downloads)
    Column(
        modifier
            .onFocusChanged { focused = it.isFocused }
            .focusHighlight(
                focusedScale = 1.02f,
                cornerRadius = 0.dp,
                tint = colors.accent,
                unfocusedTint = colors.surface2,
                showBorder = false,
            )
            .clip(RoundedCornerShape(0.dp))
            .dpadClickable(onClick = onClick)
            .defaultMinSize(minHeight = 48.dp)
            .padding(horizontal = 20.dp, vertical = 9.dp),
    ) {
        Text(
            breakableReleaseName(hit.label),
            color = if (focused) inkOn(colors.accent) else colors.onBackground,
            fontSize = 14.sp,
            fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            stringResource(R.string.player_online_subtitle_detail, SubtitleLangs.label(hit.language), downloads, match),
            color = if (focused) inkOn(colors.accent).copy(alpha = 0.8f) else colors.muted,
            fontSize = 12.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Release names have no spaces; a zero-width space after each separator lets them wrap there. */
internal fun breakableReleaseName(name: String): String =
    name.replace(Regex("""([._\-\]\)])"""), "$1​")

/** Corner panel with what is being decoded, refreshed every second while shown. */
@Composable
private fun StreamInfoPanel(playerManager: PlayerManager, modifier: Modifier = Modifier) {
    var stats by remember { mutableStateOf(playerManager.streamStats()) }
    LaunchedEffect(Unit) {
        while (true) {
            stats = playerManager.streamStats()
            kotlinx.coroutines.delay(1_000)
        }
    }
    val current = stats ?: return
    Column(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black.copy(alpha = 0.72f))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(stringResource(R.string.player_stream_info_title).uppercase(), color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp, letterSpacing = 1.4.sp)
        StreamInfoLine(stringResource(R.string.player_stream_info_video), StreamStatsFormat.video(current))
        StreamInfoLine(stringResource(R.string.player_stream_info_audio), StreamStatsFormat.audio(current))
        StreamInfoLine(stringResource(R.string.player_stream_info_dropped), current.droppedFrames.toString())
        StreamInfoLine(stringResource(R.string.player_stream_info_buffer), StreamStatsFormat.buffer(current.bufferedMs))
    }
}

@Composable
private fun StreamInfoLine(label: String, value: String) {
    Row {
        Text(label, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, modifier = Modifier.width(64.dp))
        Text(value.ifBlank { "–" }, color = Color.White, fontSize = 12.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
    }
}
