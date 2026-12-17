@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package com.nova.iptv.ui.mobile.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.nova.iptv.R
import com.nova.iptv.data.player.PlayerManager
import com.nova.iptv.nav.PlayTarget
import com.nova.iptv.ui.theme.novaColors

internal object MiniPlayerVisibilityPolicy {
    fun shouldShow(miniTarget: PlayTarget?, currentRoute: String?): Boolean {
        if (miniTarget == null || currentRoute.isNullOrBlank()) return false
        if (currentRoute == "mobile/splash" || currentRoute == "mobile/add_playlist") return false
        if (currentRoute.startsWith("mobile/player")) return false
        return true
    }
}

@Composable
fun MobileMiniPlayerBar(
    target: PlayTarget,
    isPlaying: Boolean,
    playerManager: PlayerManager,
    onExpand: (PlayTarget) -> Unit,
    onTogglePlayPause: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = novaColors()
    val expandDesc = stringResource(R.string.mini_player_expand)
    val isLive = target.kind.equals("LIVE", ignoreCase = true)
    val statusText = when {
        !isPlaying -> stringResource(R.string.mini_player_paused)
        isLive -> stringResource(R.string.mini_player_live)
        else -> stringResource(R.string.mini_player_playing)
    }

    Surface(
        color = palette.surface2,
        contentColor = Color.White,
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = palette.accent.copy(alpha = 0.35f), thickness = 1.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .clickable { onExpand(target) }
                    .semantics { contentDescription = expandDesc }
                    .padding(start = 10.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .width(88.dp)
                        .height(50.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black),
                ) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                useController = false
                                isFocusable = false
                                isFocusableInTouchMode = false
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                setKeepContentOnPlayerReset(true)
                                setShutterBackgroundColor(android.graphics.Color.BLACK)
                                player = playerManager.attachablePlayer()
                            }
                        },
                        update = { view ->
                            val active = playerManager.attachablePlayer()
                            if (view.player !== active) {
                                view.player = active
                            }
                        },
                        onRelease = { view -> view.player = null },
                    )
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = target.title?.takeIf { it.isNotBlank() } ?: target.id,
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = statusText,
                        color = if (isLive && isPlaying) palette.accent else Color.White.copy(alpha = 0.68f),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isLive && isPlaying) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                    )
                }

                IconButton(
                    onClick = onTogglePlayPause,
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = stringResource(
                            if (isPlaying) R.string.mini_player_pause else R.string.mini_player_play,
                        ),
                        tint = Color.White,
                    )
                }

                IconButton(
                    onClick = onClose,
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.mini_player_close),
                        tint = Color.White.copy(alpha = 0.85f),
                    )
                }
            }
        }
    }
}
