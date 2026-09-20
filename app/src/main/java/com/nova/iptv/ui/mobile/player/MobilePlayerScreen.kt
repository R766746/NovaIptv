package com.nova.iptv.ui.mobile.player

import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.nova.iptv.core.util.TimeFmt
import com.nova.iptv.nav.PlayTarget
import com.nova.iptv.ui.player.PlayerViewModel
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
fun MobilePlayerScreen(
    target: PlayTarget,
    onBack: () -> Unit,
    vm: PlayerViewModel,
    modifier: Modifier = Modifier,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    var showControls by remember { mutableStateOf(true) }

    LaunchedEffect(target.id, target.kind, target.url) {
        vm.bind(target)
    }

    DisposableEffect(vm.playerManager) {
        onDispose {
            vm.onLeavePlayer()
            // Live decoders are adopted back into the mini preview by the Live screen itself
            // (MobileLiveViewModel.bindPreview) when that screen returns; landing anywhere else
            // must release, otherwise a stream would keep playing with no UI attached.
            if (vm.playerManager.currentPreviewPlayer() == null) {
                vm.playerManager.releaseMain()
            }
        }
    }

    // Auto-hide controls after 4 seconds of inactivity
    LaunchedEffect(showControls, state.isPlaying) {
        if (showControls && state.isPlaying) {
            delay(4000)
            showControls = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        // Media3 Video Surface
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    keepScreenOn = true
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    player = vm.playerManager.attachablePlayer()
                }
            },
            update = { view ->
                view.keepScreenOn = state.isPlaying || state.isBuffering
                val attachable = vm.playerManager.attachablePlayer()
                if (view.player !== attachable) {
                    view.player = attachable
                }
            },
        )

        // Transparent touch overlay layer to toggle controls
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {
                    showControls = !showControls
                },
        )

        // Loading Indicator
        if (state.isBuffering) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = MaterialTheme.colorScheme.primary,
            )
        }

        // Error message overlay
        if (!state.error.isNullOrBlank()) {
            Text(
                text = state.error.orEmpty(),
                color = Color.Red,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
            )
        }

        // Animated Controls Overlay
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top Bar with gradient background
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0xCC000000), Color.Transparent),
                            ),
                        )
                        .padding(top = 40.dp, start = 16.dp, end = 16.dp, bottom = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .background(Color(0x55000000), shape = CircleShape)
                            .size(40.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White,
                        )
                    }

                    Spacer(modifier = Modifier.width(16.dp))

                    val displayTitle = target.title?.takeIf { it.isNotBlank() }
                        ?: state.channel?.name
                        ?: "Playing"

                    Text(
                        text = displayTitle,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }

                // Bottom Transport Bar with gradient background
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color(0xCC000000)),
                            ),
                        )
                        .padding(start = 16.dp, end = 16.dp, bottom = 32.dp, top = 20.dp),
                ) {
                    // Timeline Slider for VOD or seekable streams
                    if (state.seekable && state.duration > 0L) {
                        var sliderPosition by remember { mutableFloatStateOf(0f) }
                        var isDragging by remember { mutableStateOf(false) }

                        val currentProgress = if (isDragging) {
                            sliderPosition
                        } else {
                            (state.position.toFloat() / state.duration.toFloat()).coerceIn(0f, 1f)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = TimeFmt.duration(if (isDragging) (sliderPosition * state.duration).toLong() else state.position),
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                            )

                            Slider(
                                value = currentProgress,
                                onValueChange = { newProgress ->
                                    isDragging = true
                                    sliderPosition = newProgress
                                },
                                onValueChangeFinished = {
                                    isDragging = false
                                    val targetMs = (sliderPosition * state.duration).toLong()
                                    vm.playerManager.seekTo(targetMs)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 8.dp),
                                colors = SliderDefaults.colors(
                                    thumbColor = Color(0xFFC9A36A),
                                    activeTrackColor = Color(0xFFC9A36A),
                                    inactiveTrackColor = Color(0x66FFFFFF),
                                ),
                            )

                            Text(
                                text = TimeFmt.duration(state.duration),
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Play / Pause Toggle Button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = { vm.togglePlayback() },
                            modifier = Modifier
                                .background(Color(0xFFC9A36A), shape = CircleShape)
                                .size(56.dp),
                        ) {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (state.isPlaying) "Pause" else "Play",
                                tint = Color.Black,
                                modifier = Modifier.size(32.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
