package com.nova.iptv.ui.mobile.vod

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.sp
import com.nova.iptv.ui.mobile.home.MobilePosterFallback
import com.nova.iptv.ui.theme.inkOn
import com.nova.iptv.ui.theme.novaColors
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.nova.iptv.R
import com.nova.iptv.core.util.TimeFmt
import com.nova.iptv.domain.model.Episode
import com.nova.iptv.domain.model.VodItem
import com.nova.iptv.domain.model.VodKind
import com.nova.iptv.domain.model.WatchHistory
import com.nova.iptv.domain.model.fraction
import com.nova.iptv.ui.mobile.components.MobileRatingBadge
import com.nova.iptv.ui.mobile.components.MobileRatingStars
import com.nova.iptv.ui.mobile.home.MobilePillTab
import com.nova.iptv.ui.vod.DetailViewModel

/**
 * Poster-and-details screen for a movie or a series.
 *
 * Series get a season selector plus one expandable card per episode: tapping a card reveals the
 * provider's synopsis, the air date and the runtime, and the play button inside starts that exact
 * episode at its saved position. Trailers play in-app (see [MobileTrailerOverlay]) instead of
 * handing the user off to the YouTube application.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MobileDetailScreen(
    vm: DetailViewModel,
    onBack: () -> Unit,
    onPlay: (VodItem, Episode?) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val item = vm.item
    val episodes = vm.episodes
    val history = vm.history

    // Any hand-off the view model performs (external YouTube, failures) surfaces as a toast so the
    // detail layout never shifts underneath the user.
    LaunchedEffect(vm.trailerMessage) {
        val message = vm.trailerMessage
        if (message.isNotBlank()) Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color(0xFF0F1015))
        ) {
            if (item == null) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                ) {
                    // --- CINEMATIC HERO BACKDROP BANNER ---
                    val backdropImage = item.backdropUrl.ifBlank { item.posterUrl }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp)
                    ) {
                        MobilePosterFallback(
                            title = item.title,
                            isSeries = item.kind == VodKind.SERIES,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (backdropImage.isNotBlank()) {
                            AsyncImage(
                                model = ImageRequest.Builder(context).data(backdropImage).crossfade(true).build(),
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }

                        // Gradient fade at top for status bar / buttons
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(80.dp)
                                .align(Alignment.TopCenter)
                                .background(Brush.verticalGradient(listOf(Color(0xB3000000), Color.Transparent)))
                        )

                        // Gradient fade at bottom into content background
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(140.dp)
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.Transparent,
                                            Color(0x990F1015),
                                            Color(0xFF0F1015)
                                        )
                                    )
                                )
                        )

                        // Floating Back Button
                        Surface(
                            shape = CircleShape,
                            color = Color(0x66000000),
                            border = BorderStroke(1.dp, Color(0x2AFFFFFF)),
                            modifier = Modifier
                                .statusBarsPadding()
                                .displayCutoutPadding()
                                .padding(start = 16.dp, top = 12.dp)
                                .align(Alignment.TopStart)
                                .size(48.dp)
                        ) {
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
                        }

                        // Floating Watchlist Toggle
                        Surface(
                            shape = CircleShape,
                            color = Color(0x66000000),
                            border = BorderStroke(1.dp, Color(0x2AFFFFFF)),
                            modifier = Modifier
                                .statusBarsPadding()
                                .displayCutoutPadding()
                                .padding(end = 16.dp, top = 12.dp)
                                .align(Alignment.TopEnd)
                                .size(48.dp)
                        ) {
                            IconButton(
                                onClick = { vm.toggleWatchlist() },
                                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                            ) {
                                Icon(
                                    imageVector = if (item.watchlist) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                    contentDescription = stringResource(if (item.watchlist) R.string.watchlist_added else R.string.watchlist),
                                    tint = if (item.watchlist) novaColors().accent else Color.White,
                                )
                            }
                        }
                    }

                    // --- DETAIL CONTENT BODY ---
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        DetailHeader(
                            item = item,
                            trailerBusy = vm.trailerBusy,
                            onPlay = { onPlay(item, null) },
                            onTrailer = { vm.playTrailerInWindow() },
                            onToggleWatchlist = { vm.toggleWatchlist() },
                            onRate = { vm.rate(it) },
                        )

                        Spacer(modifier = Modifier.height(20.dp))

                        if (item.description.isNotBlank()) {
                            SectionTitle(stringResource(R.string.mobile_synopsis))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = item.description,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp,
                                ),
                                color = Color(0xFFD0D0D8),
                            )
                            Spacer(modifier = Modifier.height(20.dp))
                        }

                        if (item.cast.isNotEmpty() || item.director.isNotBlank()) {
                            SectionTitle(stringResource(R.string.mobile_cast_crew))
                            Spacer(modifier = Modifier.height(8.dp))
                            if (item.director.isNotBlank()) {
                                Text(
                                    text = stringResource(R.string.mobile_director, item.director),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFAAAAAA),
                                )
                            }
                            if (item.cast.isNotEmpty()) {
                                Text(
                                    text = stringResource(R.string.mobile_starring, item.cast.joinToString(", ")),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFAAAAAA),
                                )
                            }
                            Spacer(modifier = Modifier.height(24.dp))
                        }

                        if (item.kind == VodKind.SERIES && episodes.isNotEmpty()) {
                            EpisodeList(
                                episodes = episodes,
                                history = history,
                                onPlay = { episode -> onPlay(item, episode) },
                            )
                        }
                    }
                }
            }
        }

        val trailerSource = vm.currentTrailer
        val searchUrl = vm.trailerSearchUrl
        if (trailerSource != null || searchUrl != null) {
            MobileTrailerOverlay(
                source = trailerSource,
                searchUrl = searchUrl,
                onClose = { vm.closeTrailer() },
                onFailed = { vm.trailerFailedInWindow() },
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = Color.White,
    )
}

@Composable
private fun DetailHeader(
    item: VodItem,
    trailerBusy: Boolean,
    onPlay: () -> Unit,
    onTrailer: () -> Unit,
    onToggleWatchlist: () -> Unit,
    onRate: (Float) -> Unit,
) {
    val context = LocalContext.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = item.title,
            style = MaterialTheme.typography.headlineSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                lineHeight = 28.sp,
            ),
            color = Color.White,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Metadata badges row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                color = Color.White.copy(alpha = 0.12f),
                shape = RoundedCornerShape(4.dp),
            ) {
                Text(
                    text = if (item.kind == VodKind.SERIES) "SERIES" else "MOVIE",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                    ),
                    color = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                )
            }

            if (item.year > 0) {
                Surface(
                    color = Color.White.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(4.dp),
                ) {
                    Text(
                        text = item.year.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                }
            }

            if (item.durationMin > 0) {
                Surface(
                    color = Color.White.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.runtime_min, item.durationMin),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                }
            }

            if (item.rating.isNotBlank()) {
                MobileRatingBadge(rating = item.rating, compact = false)
            }
        }

        if (item.genres.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = item.genres.take(4).joinToString("  •  "),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                color = novaColors().accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Play and Trailer buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = onPlay,
                modifier = Modifier
                    .weight(1.3f)
                    .height(48.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = novaColors().accent,
                    contentColor = inkOn(novaColors().accent),
                ),
                shape = RoundedCornerShape(24.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = stringResource(R.string.play),
                    modifier = Modifier.size(24.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.play),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                    ),
                    maxLines = 1,
                )
            }

            OutlinedButton(
                onClick = onTrailer,
                enabled = !trailerBusy,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, Color(0x3AFFFFFF)),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = Color.White,
                ),
                contentPadding = PaddingValues(horizontal = 12.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Videocam,
                    contentDescription = null,
                    tint = if (trailerBusy) Color.Gray else Color.White,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (trailerBusy) "…" else stringResource(R.string.trailer),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    maxLines = 1,
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // User Rating Stars
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.rating_label),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.6f),
            )
            MobileRatingStars(rating = item.localRating, onRate = onRate)
        }
    }
}

/**
 * Season chips + one card per episode.
 *
 * Tapping a card expands it in place (only one open at a time so the list stays scannable); the
 * play button inside expands *and* starts playback, and a partially watched episode resumes.
 */
@Composable
private fun EpisodeList(
    episodes: List<Episode>,
    history: Map<String, WatchHistory>,
    onPlay: (Episode) -> Unit,
) {
    val ordered = remember(episodes) {
        episodes.sortedWith(compareBy({ it.season }, { it.episode }))
    }
    val seasons = remember(ordered) { ordered.map { it.season }.distinct() }
    var selectedSeason by rememberSaveable { mutableStateOf(seasons.firstOrNull() ?: 1) }
    var expandedId by remember(ordered) { mutableStateOf<String?>(null) }

    // Open on the season that was watched last, like the TV episode browser does. Both keys settle
    // after load, so a manual season tap afterwards is never overridden.
    val resumeSeason = remember(history, ordered) {
        ordered.mapNotNull { episode -> history[episode.id]?.let { episode.season to it.watchedAt } }
            .maxByOrNull { it.second }
            ?.first
    }
    LaunchedEffect(resumeSeason, seasons) {
        if (seasons.isEmpty()) return@LaunchedEffect
        selectedSeason = resumeSeason?.takeIf { it in seasons } ?: seasons.first()
    }

    val seasonEpisodes = remember(ordered, selectedSeason) {
        ordered.filter { it.season == selectedSeason }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        SectionTitle(stringResource(R.string.mobile_episodes_header, ordered.size))

        if (seasons.size > 1) {
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(seasons, key = { it }) { season ->
                    MobilePillTab(
                        selected = season == selectedSeason,
                        onClick = {
                            selectedSeason = season
                            expandedId = null
                        },
                        label = stringResource(R.string.season, season),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        seasonEpisodes.forEach { episode ->
            MobileEpisodeRow(
                episode = episode,
                state = history[episode.id],
                expanded = expandedId == episode.id,
                onToggle = {
                    expandedId = if (expandedId == episode.id) null else episode.id
                },
                onPlay = { onPlay(episode) },
            )
        }
    }
}

@Composable
private fun MobileEpisodeRow(
    episode: Episode,
    state: WatchHistory?,
    expanded: Boolean,
    onToggle: () -> Unit,
    onPlay: () -> Unit,
) {
    val fraction = state?.fraction ?: 0f
    val watched = fraction >= 0.97f
    val partial = !watched && (state?.positionMs ?: 0L) > 10_000L
    val upcoming = episode.airMs > System.currentTimeMillis()
    val plot = episode.description.trim()

    // Deliberately a plain clickable Column rather than a clickable `Surface`: the Material3
    // clickable-surface overload is still experimental and this row must not depend on it.
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF1F232C).copy(alpha = if (expanded) 1f else 0.72f))
            .clickable(onClick = onToggle),
    ) {
        Column(modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.episode_n, episode.episode, episode.title),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val detail = buildList {
                            if (upcoming) {
                                add(stringResource(R.string.episode_upcoming, TimeFmt.day(episode.airMs)))
                            } else if (episode.airMs > 0L) {
                                add(TimeFmt.day(episode.airMs))
                            }
                            if (episode.durationMin > 0) add(stringResource(R.string.runtime_min, episode.durationMin))
                        }.joinToString("  •  ")
                        if (detail.isNotBlank()) {
                            Text(
                                text = detail,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (upcoming) MaterialTheme.colorScheme.primary else Color.Gray,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                        if (watched || partial) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(if (watched) R.string.watched_badge else R.string.resume),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (watched) Color.Gray else MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
                IconButton(onClick = onPlay) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = stringResource(R.string.mobile_episode_play),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = stringResource(R.string.mobile_episode_details),
                    tint = Color.Gray,
                    modifier = Modifier.size(22.dp),
                )
            }

            if (expanded) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = if (plot.isNotBlank()) plot else stringResource(R.string.episode_no_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFCCCCCC),
                    lineHeight = MaterialTheme.typography.bodySmall.lineHeight,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onPlay,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = novaColors().accent,
                        contentColor = inkOn(novaColors().accent),
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = stringResource(R.string.play), modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(if (partial) R.string.resume else R.string.play),
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

