package com.nova.iptv.ui.components

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.ViewModule
import androidx.compose.material.icons.outlined.FiberManualRecord
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.nova.iptv.R
import com.nova.iptv.core.util.TimeFmt
import com.nova.iptv.core.util.logoInitials
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.HomeCategory
import com.nova.iptv.domain.model.ListStyle
import com.nova.iptv.domain.model.NowNext
import com.nova.iptv.domain.model.Program
import com.nova.iptv.nav.digitFromKey
import com.nova.iptv.nav.dpadClickable
import com.nova.iptv.nav.focusHighlight
import com.nova.iptv.ui.theme.GlassPanelWidthContent
import com.nova.iptv.ui.theme.GlassPanelWidthDialog
import com.nova.iptv.ui.theme.inkOn
import com.nova.iptv.ui.theme.LocalNovaPalette
import com.nova.iptv.ui.theme.NovaFontFamily
import kotlinx.coroutines.delay

/** How long a poster-less card must stay on screen before it asks for a poster lookup. */
private const val POSTER_REPAIR_DELAY_MS = 800L

@Composable
fun NovaTopBar(
    clock24h: Boolean,
    modifier: Modifier = Modifier,
    showClock: Boolean = true,
    showBrand: Boolean = true,
    headline: String? = null,
    headlineContent: (@Composable () -> Unit)? = null,
    trailing: @Composable () -> Unit = {},
) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        // The clock shows hours and minutes — a per-second tick recomposed the
        // whole bar 60x more often than the display can ever change.
        while (true) {
            delay(15_000)
            now = System.currentTimeMillis()
        }
    }
    val colors = LocalNovaPalette.current
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showBrand) {
                Image(
                    painter = painterResource(R.drawable.ic_nova_mark),
                    contentDescription = stringResource(R.string.cd_app_mark),
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.app_mark),
                    color = colors.onBackground,
                    fontFamily = NovaFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                    letterSpacing = 3.sp,
                )
            }
            if (headlineContent != null) {
                if (showBrand) Spacer(Modifier.width(18.dp))
                Box(Modifier.weight(1f)) { headlineContent() }
            } else if (!headline.isNullOrBlank()) {
                if (showBrand) Spacer(Modifier.width(18.dp))
                Text(
                    text = headline,
                    color = colors.onBackground,
                    fontSize = if (showBrand) 15.sp else 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            trailing()
            if (showClock && headlineContent == null && headline.isNullOrBlank()) {
                Text(
                    text = TimeFmt.clockWithDate(now, clock24h),
                    color = colors.muted,
                    fontSize = 14.sp,
                    fontFamily = NovaFontFamily,
                )
            }
        }
        // Accent gradient hairline: a premium cue without a heavy scrim.
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp)
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            colors.accent.copy(alpha = 0.40f),
                            colors.accent.copy(alpha = 0.08f),
                            Color.Transparent,
                        ),
                    ),
                ),
        )
    }
}

@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = LocalNovaPalette.current
    Box(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(colors.glass)
            .border(1.dp, colors.onBackground.copy(alpha = (colors.panelOpacity * 0.1f).coerceAtMost(0.15f)), RoundedCornerShape(14.dp)),
    ) { content() }
}

@Composable
fun LogoTile(
    name: String,
    logoUrl: String,
    logoText: String,
    logoColor: Int,
    size: Dp,
    modifier: Modifier = Modifier,
    canLoadImage: (() -> Boolean)? = null,
) {
    val initials = logoText.ifBlank { logoInitials(name) }
    val bg = Color(logoColor)
    // Latch like PosterCard: already-shown logos stay mounted during hold-Down.
    var showImage by remember { mutableStateOf(false) }
    if (logoUrl.isNotBlank() && (canLoadImage?.invoke() ?: true)) showImage = true
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(8.dp))
            .background(bg.copy(alpha = 0.85f)),
        contentAlignment = Alignment.Center,
    ) {
        if (showImage && logoUrl.isNotBlank()) {
            Initials(initials)
            AsyncImage(
                model = logoUrl,
                contentDescription = name,
                modifier = Modifier.fillMaxSize().padding(4.dp),
                contentScale = ContentScale.Fit,
                error = androidx.compose.ui.graphics.painter.ColorPainter(Color.Transparent)
            )
        } else {
            Initials(initials)
        }
    }
}

@Composable
private fun Initials(text: String) {
    Text(text, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
}

@Composable
fun ChannelRow(
    channel: Channel,
    nowNext: NowNext?,
    style: ListStyle,
    showNumber: Boolean,
    clock24h: Boolean,
    nowMs: Long,
    recording: Boolean = false,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    onProgramClick: (Program) -> Unit = {},
    modifier: Modifier = Modifier,
    simpleRow: Boolean = false,
    canLoadImage: (() -> Boolean)? = null,
) {
    if (style == ListStyle.LIST && !simpleRow) {
        LiveGuideChannelRow(
            channel = channel,
            nowNext = nowNext,
            showNumber = showNumber,
            clock24h = clock24h,
            nowMs = nowMs,
            recording = recording,
            onClick = onClick,
            onLongPress = onLongPress,
            onProgramClick = onProgramClick,
            modifier = modifier,
            canLoadImage = canLoadImage,
        )
        return
    }
    val colors = LocalNovaPalette.current
    var focused by remember { mutableStateOf(false) }
    val now = nowNext?.now
    val progress = now?.progress(nowMs) ?: 0f
    val height = when (style) {
        ListStyle.COMPACT -> 50.dp
        ListStyle.LOGOS -> 88.dp
        ListStyle.LIST -> 66.dp
    }
    Row(
        modifier
            .onFocusChanged { focused = it.isFocused }
            .fillMaxWidth()
            .height(height)
            .focusHighlight(
                focusedScale = 1.01f,
                cornerRadius = 0.dp,
                tint = colors.accent.copy(alpha = 0.16f),
                unfocusedTint = colors.surface2.copy(alpha = 0.30f),
            )
            .clip(RoundedCornerShape(0.dp))
            .dpadClickable(onLongPress = onLongPress, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showNumber) {
            Text(
                text = channel.number.toString().padStart(3, ' '),
                color = if (focused) colors.accentText else colors.muted,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.width(40.dp),
            )
        }
        LogoTile(channel.name, channel.logoUrl, channel.logoText, channel.logoColor, if (style == ListStyle.LOGOS) 64.dp else 40.dp, canLoadImage = canLoadImage)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                channel.name,
                color = if (focused) colors.onBackground else colors.onBackground.copy(alpha = 0.88f),
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.Medium,
                modifier = if (focused) Modifier.basicMarquee() else Modifier,
            )
            // No placeholder line when nothing is on: a blank second line pinned the name to the
            // top of the row while the number and logo stayed centred.
            if (style != ListStyle.COMPACT && now != null) {
                Text(
                    now.title,
                    color = colors.muted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (recording) {
            Text(stringResource(R.string.player_recording_badge), color = colors.live, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(8.dp))
        }
        if (now != null && style == ListStyle.LIST && !simpleRow) {
            Column(horizontalAlignment = Alignment.End) {
                Text(TimeFmt.range(now.startMs, now.endMs, clock24h), color = colors.muted, fontSize = 11.sp)
                Spacer(Modifier.height(5.dp))
                Box(
                    Modifier
                        .width(76.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(colors.surface2),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(progress)
                            .height(3.dp)
                            .background(colors.accent),
                    )
                }
            }
        }
    }
}

@Composable
fun EmptyState(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val colors = LocalNovaPalette.current
    Column(
        modifier.padding(28.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .width(26.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(colors.accent),
        )
        Spacer(Modifier.height(12.dp))
        Text(title, color = colors.onBackground, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(body, color = colors.muted, fontSize = 13.sp, lineHeight = 18.sp)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(20.dp))
            FocusButton(
                label = actionLabel,
                onClick = onAction,
                modifier = Modifier.width(160.dp)
            )
        }
    }
}

@Composable
fun PosterCard(
    title: String,
    year: Int,
    posterUrl: String,
    rating: String = "",
    progress: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    posterWidth: Dp = 140.dp,
    focusable: Boolean = true,
    loadImage: Boolean = true,
    canLoadImage: (() -> Boolean)? = null,
    accentFallback: Color = LocalNovaPalette.current.accent,
    dateLabel: String = "",
    /**
     * Title and year printed over the bottom of the poster (on a dark fade) instead of below it:
     * for rows too short for a caption, and so a missing or still-loading poster still says what
     * the title is.
     */
    titleOnPoster: Boolean = false,
    /** False where the title is already printed next to the poster (the details page). */
    showCaption: Boolean = true,
    /**
     * The title's catalog id. When set, a card with no usable poster (none, on an image server
     * known to be down, or failing to load) asks [LocalPosterRepair] to look one up.
     */
    posterKey: String? = null,
) {
    val colors = LocalNovaPalette.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val repair = LocalPosterRepair.current
    var focused by remember { mutableStateOf(false) }
    val posterWidthPx = remember(posterWidth, density) {
        with(density) { posterWidth.roundToPx() }
    }
    // A poster on a dead image server is not requested at all: it would only fail, slowly.
    val deadPoster = remember(posterUrl) { posterUrl.isNotBlank() && repair.isDead(posterUrl) }
    var failed by remember(posterUrl) { mutableStateOf(false) }
    if (posterKey != null && (posterUrl.isBlank() || deadPoster || failed)) {
        LaunchedEffect(posterKey, posterUrl) {
            // Only cards that stay on screen ask; fast scrolling past them does not queue lookups.
            kotlinx.coroutines.delay(POSTER_REPAIR_DELAY_MS)
            repair.request(posterKey)
        }
    }
    val posterRequest = remember(posterUrl, posterWidthPx, deadPoster) {
        if (posterUrl.isBlank() || deadPoster) null else ImageRequest.Builder(context)
            // TMDB posters at the card's size rather than the catalog's 600 px original.
            .data(com.nova.iptv.core.util.PosterUrls.sized(posterUrl, posterWidthPx))
            .size(posterWidthPx, (posterWidthPx * 1.5f).toInt())
            .precision(Precision.INEXACT)
            .crossfade(false)
            .allowHardware(false)
            .build()
    }
    // Latch: once a poster has started Coil, keep AsyncImage mounted. Tearing
    // it down on hold-Down disposed bitmaps and ANR'd worse than leaving them.
    var showImage by remember { mutableStateOf(false) }
    val allowed = loadImage && (canLoadImage?.invoke() ?: true)
    if (allowed) showImage = true
    Column(
        modifier
            .width(posterWidth)
            .then(
                if (focusable) {
                    Modifier
                        .onFocusChanged { focused = it.isFocused }
                        // No scale on grid posters: growing into neighbours and
                        // clipping at the grid edge read as a lateral wobble.
                        // The accent ring + bold title carry focus instead.
                        .focusHighlight(
                            focusedScale = 1.0f,
                            cornerRadius = 0.dp,
                            tint = null,
                            showBorder = true,
                        )
                        .dpadClickable(onClick = onClick)
                } else Modifier,
            ),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(posterWidth * 1.5f)
                .clip(RoundedCornerShape(0.dp))
                .background(
                    Brush.radialGradient(
                        listOf(accentFallback.copy(0.45f), colors.surface),
                    ),
                ),
        ) {
            if (showImage && posterRequest != null) {
                AsyncImage(
                    model = posterRequest,
                    contentDescription = title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    placeholder = androidx.compose.ui.graphics.painter.ColorPainter(colors.surface2),
                    error = androidx.compose.ui.graphics.painter.ColorPainter(colors.surface2),
                    onError = { failed = true },
                )
            }
            // No image, or it failed: the initial and the title, so the card still says what it is.
            val textCard = !(showImage && posterRequest != null) || failed
            if (textCard) {
                Text(
                    title.trim().firstOrNull()?.uppercase() ?: "?",
                    color = Color.White.copy(alpha = 0.28f),
                    fontSize = 46.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.Center),
                )
                // With a caption under the card the title is already there; printing it twice looked broken.
                if (!titleOnPoster && !showCaption) PosterTitleOverlay(title, dateLabel.ifBlank { if (year > 0) year.toString() else "" })
            }
            if (titleOnPoster) PosterTitleOverlay(title, dateLabel.ifBlank { if (year > 0) year.toString() else "" }, extraBottom = progress > 0f)
            if (progress > 0f) {
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(4.dp)
                        .background(Color.Black.copy(0.4f)),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(progress.coerceIn(0f, 1f))
                            .height(4.dp)
                            .background(colors.accent),
                    )
                }
            }
            val ratingText = com.nova.iptv.core.util.RatingFormat.label(rating)
            if (ratingText.isNotEmpty()) {
                Box(
                    Modifier
                        // A title printed on the card takes the bottom, so the rating moves to the top.
                        .align(if (titleOnPoster || textCard) Alignment.TopStart else Alignment.BottomStart)
                        .padding(
                            start = 6.dp,
                            top = 6.dp,
                            bottom = if (titleOnPoster || textCard) 0.dp else if (progress > 0f) 10.dp else 6.dp,
                        )
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.58f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(stringResource(R.string.rating_badge, ratingText), color = Color(0xFFFFC53D), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        if (!titleOnPoster && showCaption) {
            Spacer(Modifier.height(8.dp))
            Text(
                title,
                color = if (focused) colors.onBackground else colors.onBackground.copy(alpha = 0.85f),
                fontSize = 13.sp,
                fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .then(if (focused) Modifier.basicMarquee() else Modifier),
            )
            if (year > 0) {
                Text(
                    year.toString(),
                    color = colors.muted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            // Room under the caption so the focus ring does not run through the letters.
            Spacer(Modifier.height(6.dp))
        }
    }
}

/** Title (two lines at most) and date on a dark fade at the bottom of a poster. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.PosterTitleOverlay(
    title: String,
    date: String,
    extraBottom: Boolean = false,
) {
    Column(
        Modifier
            .align(Alignment.BottomStart)
            .fillMaxWidth()
            // Dark well before the text starts: a plain transparent-to-black fade left the first
            // line over the poster's own title logo and hard to read.
            .background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.4f to Color.Black.copy(alpha = 0.65f),
                    1f to Color.Black.copy(alpha = 0.9f),
                ),
            )
            .padding(start = 8.dp, end = 8.dp, top = 28.dp, bottom = if (extraBottom) 11.dp else 7.dp),
    ) {
        Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 15.sp)
        if (date.isNotBlank()) Text(date, color = Color.White.copy(0.7f), fontSize = 11.sp)
    }
}

@Composable
fun CategoryIcon(cat: HomeCategory): ImageVector = when (cat) {
    HomeCategory.HOME -> Icons.Outlined.Home
    HomeCategory.LIVE -> Icons.Outlined.LiveTv
    HomeCategory.MOVIES -> Icons.Outlined.Movie
    HomeCategory.SERIES -> Icons.Outlined.VideoLibrary
    HomeCategory.GUIDE -> Icons.Outlined.Tv
    HomeCategory.RECORDINGS -> Icons.Outlined.FiberManualRecord
    HomeCategory.MULTIVIEW -> Icons.Outlined.ViewModule
    HomeCategory.SEARCH -> Icons.Outlined.Search
    HomeCategory.SETTINGS -> Icons.Outlined.Settings
}

@Composable
fun PinDialog(
    title: String,
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit,
    error: Boolean,
    attempts: Int = 0,
    errorKey: Any? = null,
) {
    val colors = LocalNovaPalette.current
    var value by remember { mutableStateOf("") }
    val firstDigitFocus = remember { FocusRequester() }
    LaunchedEffect(error, attempts, errorKey) {
        if (error) value = ""
    }
    fun appendDigit(digit: Int) {
        if (value.length >= 4) {
            value = digit.toString()
            return
        }
        val next = value + digit.toString()
        if (next.length == 4) {
            value = ""
            onSubmit(next)
        } else {
            value = next
        }
    }
    fun deleteDigit() {
        if (value.isNotEmpty()) value = value.dropLast(1)
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { firstDigitFocus.requestFocus() }
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(0.55f))
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val code = event.nativeKeyEvent.keyCode
                    val digit = digitFromKey(code)
                    when {
                        digit != null -> {
                            appendDigit(digit)
                            true
                        }
                        code == KeyEvent.KEYCODE_DEL || code == KeyEvent.KEYCODE_FORWARD_DEL -> {
                            deleteDigit()
                            true
                        }
                        else -> false
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            GlassPanel(Modifier.width(GlassPanelWidthDialog).padding(8.dp)) {
                Column(
                    Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(title, color = colors.onBackground, fontSize = 18.sp)
                    Spacer(Modifier.height(12.dp))
                    val digitsEnteredDesc = stringResource(R.string.pin_digits_entered, value.length, 4)
                    Text(
                        "•".repeat(value.length).padEnd(4, '·'),
                        color = colors.accentText,
                        fontSize = 28.sp,
                        letterSpacing = 8.sp,
                        modifier = Modifier.semantics {
                            contentDescription = digitsEnteredDesc
                        },
                    )
                    if (error) {
                        Text(stringResource(R.string.parental_wrong), color = colors.danger, fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(16.dp))
                    val rows = listOf(
                        listOf("1", "2", "3"),
                        listOf("4", "5", "6"),
                        listOf("7", "8", "9"),
                        listOf("⌫", "0", "C"),
                    )
                    rows.forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { label ->
                                PinKey(
                                    label = label,
                                    onClick = {
                                        when (label) {
                                            "⌫" -> deleteDigit()
                                            "C" -> onDismiss()
                                            else -> appendDigit(label.toInt())
                                        }
                                    },
                                    modifier = if (label == "1") Modifier.focusRequester(firstDigitFocus) else Modifier,
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun PinKey(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalNovaPalette.current
    var focused by remember { mutableStateOf(false) }
    val onTint = inkOn(colors.accent)
    val keyDesc = when (label) {
        "⌫" -> stringResource(R.string.pin_key_backspace)
        "C" -> stringResource(R.string.action_cancel)
        else -> label
    }
    Box(
        modifier
            .size(64.dp)
            .semantics {
                role = Role.Button
                contentDescription = keyDesc
            }
            .onFocusChanged { focused = it.isFocused }
            .focusHighlight(
                focusedScale = 1.04f,
                cornerRadius = 0.dp,
                tint = colors.accent,
                unfocusedTint = colors.surface2,
                showBorder = false,
            )
            .dpadClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (focused) onTint else colors.onBackground,
            fontSize = if (label.length == 1) 22.sp else 18.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun ProgressBar(progress: Float, modifier: Modifier = Modifier) {
    val colors = LocalNovaPalette.current
    Box(
        modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(colors.surface2)
    ) {
        Box(
            Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .fillMaxHeight()
                .background(colors.accent)
        )
    }
}

@Composable
fun CenteredProgressIndicator(modifier: Modifier = Modifier) {
    val colors = LocalNovaPalette.current
    val transition = rememberInfiniteTransition(label = "loading")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation"
    )

    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier
                .sizeIn(maxWidth = 48.dp, maxHeight = 48.dp)
                .fillMaxSize(),
        ) {
            val stroke = (size.minDimension * 0.12f).coerceIn(2.5f, 5f)
            drawArc(
                color = colors.accent.copy(alpha = 0.2f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = stroke)
            )
            drawArc(
                color = colors.accent,
                startAngle = rotation,
                sweepAngle = 90f,
                useCenter = false,
                style = Stroke(width = stroke)
            )
        }
    }
}

@Composable
fun FocusButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
) {
    val colors = LocalNovaPalette.current
    var focused by remember { mutableStateOf(false) }
    val onTint = if (destructive) inkOn(colors.danger) else inkOn(colors.accent)
    val textUnfocusedColor = if (destructive) colors.danger else colors.onBackground
    Row(
        modifier
            .onFocusChanged { focused = it.isFocused }
            .focusHighlight(
                focusedScale = 1.02f,
                cornerRadius = 0.dp,
                tint = if (destructive) colors.danger else colors.accent,
                unfocusedTint = if (destructive) colors.danger.copy(alpha = 0.14f) else colors.surface2,
                showBorder = false,
            )
            .clip(RoundedCornerShape(0.dp))
            .dpadClickable(onClick = onClick)
            .defaultMinSize(minHeight = 48.dp)
            .padding(horizontal = 20.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = if (focused) onTint else textUnfocusedColor,
            fontSize = 14.sp,
            fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun ExitConfirm(onExit: () -> Unit, onStay: () -> Unit) {
    val colors = LocalNovaPalette.current
    val stayFocus = remember { FocusRequester() }
    val exitFocus = remember { FocusRequester() }
    Dialog(
        onDismissRequest = onStay,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BackHandler(onBack = onStay)
        LaunchedEffect(Unit) {
            // Wait until the dialog focus target is attached. A dialog can be
            // dismissed during composition, so a stale requester must be safe.
            withFrameNanos { }
            runCatching { stayFocus.requestFocus() }
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(0.5f)), contentAlignment = Alignment.Center) {
            GlassPanel(Modifier.width(GlassPanelWidthContent)) {
                Column(Modifier.padding(28.dp)) {
                    Text(stringResource(R.string.exit_title), color = colors.onBackground, fontSize = 22.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.exit_body), color = colors.muted, fontSize = 14.sp)
                    Spacer(Modifier.height(20.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FocusButton(
                            stringResource(R.string.exit_stay),
                            onStay,
                            Modifier.focusRequester(stayFocus).focusProperties {
                                left = FocusRequester.Cancel
                                right = exitFocus
                                up = FocusRequester.Cancel
                                down = FocusRequester.Cancel
                            },
                        )
                        FocusButton(
                            stringResource(R.string.exit_confirm),
                            onExit,
                            Modifier.focusRequester(exitFocus).focusProperties {
                                left = stayFocus
                                right = FocusRequester.Cancel
                                up = FocusRequester.Cancel
                                down = FocusRequester.Cancel
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveGuideChannelRow(
    channel: Channel,
    nowNext: NowNext?,
    showNumber: Boolean,
    clock24h: Boolean,
    nowMs: Long,
    recording: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    onProgramClick: (Program) -> Unit,
    modifier: Modifier = Modifier,
    canLoadImage: (() -> Boolean)? = null,
) {
    val colors = LocalNovaPalette.current
    var focused by remember { mutableStateOf(false) }
    var selectedCell by remember { mutableIntStateOf(0) }
    val now = nowNext?.now
    val next = nowNext?.next
    Row(
        Modifier
            .onPreviewKeyEvent { event ->
                if (!focused || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (selectedCell < 2) { selectedCell++; true } else false
                    }
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        if (selectedCell > 0) { selectedCell--; true } else false
                    }
                    else -> false
                }
            }
            // Programme-cell Left/Right must run before the parent list's
            // Left-to-categories handler supplied through [modifier].
            .then(modifier)
            .onFocusChanged {
                focused = it.isFocused
                if (!it.isFocused) selectedCell = 0
            }
            .fillMaxWidth()
            .height(72.dp)
            .focusHighlight(
                focusedScale = 1.0f,
                cornerRadius = 0.dp,
                tint = colors.accent.copy(alpha = 0.14f),
                unfocusedTint = colors.surface2.copy(alpha = 0.22f),
            )
            .clip(RoundedCornerShape(0.dp))
            .dpadClickable(
                onLongPress = onLongPress,
                onClick = {
                    when (selectedCell) {
                        1 -> now?.let(onProgramClick) ?: onClick()
                        2 -> next?.let(onProgramClick) ?: onClick()
                        else -> onClick()
                    }
                },
            )
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(0.42f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(6.dp))
                .background(if (focused && selectedCell == 0) colors.accent.copy(alpha = 0.18f) else Color.Transparent)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showNumber) {
                Text(channel.number.toString(), color = colors.muted, fontSize = 12.sp, modifier = Modifier.width(34.dp))
            }
            LogoTile(channel.name, channel.logoUrl, channel.logoText, channel.logoColor, 40.dp, canLoadImage = canLoadImage)
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    channel.name,
                    color = colors.onBackground,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = if (recording) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (focused && selectedCell == 0) Modifier.basicMarquee() else Modifier,
                )
                if (recording) {
                    Text(stringResource(R.string.player_recording_badge), color = colors.live, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        GuideCell(
            title = now?.title ?: stringResource(R.string.guide_no_information),
            time = now?.let { TimeFmt.range(it.startMs, it.endMs, clock24h) }.orEmpty(),
            progress = now?.progress(nowMs),
            active = focused && selectedCell == 1,
            modifier = Modifier.weight(0.34f).fillMaxHeight(),
        )
        Spacer(Modifier.width(3.dp))
        GuideCell(
            title = next?.title ?: stringResource(R.string.guide_no_information),
            time = next?.let { TimeFmt.range(it.startMs, it.endMs, clock24h) }.orEmpty(),
            progress = null,
            active = focused && selectedCell == 2,
            modifier = Modifier.weight(0.24f).fillMaxHeight(),
        )
    }
}

@Composable
private fun GuideCell(
    title: String,
    time: String,
    progress: Float?,
    active: Boolean,
    modifier: Modifier,
) {
    val colors = LocalNovaPalette.current
    Box(
        modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (active) colors.accent.copy(alpha = 0.24f) else colors.surface2.copy(alpha = 0.55f))
            .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
        Column {
            Text(title, color = colors.onBackground, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (time.isNotBlank()) Text(time, color = colors.muted, fontSize = 10.sp, maxLines = 1)
        }
        if (progress != null) {
            Box(
                Modifier.align(Alignment.BottomStart).fillMaxWidth(progress).height(3.dp).background(colors.accent),
            )
        }
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    dismissLabel: String? = null,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    val cancelFocus = remember { FocusRequester() }
    val confirmFocus = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { cancelFocus.requestFocus() }
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(0.55f)), contentAlignment = Alignment.Center) {
            GlassPanel(Modifier.width(GlassPanelWidthContent)) {
                Column(Modifier.padding(28.dp)) {
                    Text(title, color = colors.onBackground, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(10.dp))
                    Text(body, color = colors.muted, fontSize = 14.sp)
                    Spacer(Modifier.height(20.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FocusButton(
                            dismissLabel ?: stringResource(R.string.action_cancel),
                            onDismiss,
                            Modifier.focusRequester(cancelFocus).focusProperties {
                                left = FocusRequester.Cancel
                                right = confirmFocus
                                up = FocusRequester.Cancel
                                down = FocusRequester.Cancel
                            },
                        )
                        FocusButton(
                            confirmLabel,
                            onConfirm,
                            Modifier.focusRequester(confirmFocus).focusProperties {
                                left = cancelFocus
                                right = FocusRequester.Cancel
                                up = FocusRequester.Cancel
                                down = FocusRequester.Cancel
                            },
                        )
                    }
                }
            }
        }
    }
}

/** D-pad star picker for the TV detail screen. [current] 0 means not rated; choosing Clear sends 0. */
@Composable
fun RatingDialog(
    current: Float,
    onRate: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    val selected = current.toInt().coerceIn(0, 5)
    val starFocus = remember { List(5) { FocusRequester() } }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { starFocus[(if (selected > 0) selected else 3) - 1].requestFocus() }
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(0.55f)), contentAlignment = Alignment.Center) {
            GlassPanel(Modifier.width(GlassPanelWidthContent)) {
                Column(Modifier.padding(28.dp)) {
                    Text(stringResource(R.string.rate), color = colors.onBackground, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(R.string.rating_dialog_body), color = colors.muted, fontSize = 14.sp)
                    Spacer(Modifier.height(20.dp))
                    // "4 ★" rather than "★★★★": five stars did not fit the panel and were cut to "…".
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (stars in 1..5) {
                            FocusButton(
                                label = "$stars ★",
                                onClick = { onRate(stars.toFloat()) },
                                modifier = Modifier.weight(1f).focusRequester(starFocus[stars - 1]).focusProperties {
                                    up = FocusRequester.Cancel
                                    if (stars == 1) left = FocusRequester.Cancel
                                },
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FocusButton(stringResource(R.string.action_cancel), onDismiss)
                        if (selected > 0) {
                            FocusButton(stringResource(R.string.rating_clear), { onRate(0f) })
                        }
                    }
                }
            }
        }
    }
}

fun categoryLabel(cat: HomeCategory): Int = when (cat) {
    HomeCategory.HOME -> R.string.cat_home
    HomeCategory.LIVE -> R.string.cat_live
    HomeCategory.MOVIES -> R.string.cat_movies
    HomeCategory.SERIES -> R.string.cat_series
    HomeCategory.GUIDE -> R.string.cat_guide
    HomeCategory.RECORDINGS -> R.string.cat_recordings
    HomeCategory.MULTIVIEW -> R.string.cat_multiview
    HomeCategory.SEARCH -> R.string.cat_search
    HomeCategory.SETTINGS -> R.string.cat_settings
}
