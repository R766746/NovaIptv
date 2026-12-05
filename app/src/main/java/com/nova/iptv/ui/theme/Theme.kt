package com.nova.iptv.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontWeight
import com.nova.iptv.R
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme
import androidx.tv.material3.lightColorScheme
import com.nova.iptv.core.perf.LowRam
import com.nova.iptv.domain.model.AnimSpeed
import com.nova.iptv.domain.model.AppSettings
import com.nova.iptv.domain.model.ThemeName

val NovaBg = Color(0xFF08070C)
val NovaAccent = Color(0xFFC9A36A)
val NovaAccentDim = Color(0x33C9A36A)
val NovaOnBg = Color(0xFFF4F0E8)
val NovaMuted = Color(0xFF9A9286)
val NovaSurface = Color(0xFF110F18)
val NovaSurface2 = Color(0xFF1C1826)
val NovaDanger = Color(0xFFFF5C7A)
val NovaLive = Color(0xFFE24B5A)
val NovaGlass = Color(0xC7121018)

@Immutable
data class NovaPalette(
    val background: Color,
    val surface: Color,
    val surface2: Color,
    val accent: Color,
    val accentDim: Color,
    val onBackground: Color,
    val muted: Color,
    val glass: Color,
    val live: Color,
    val danger: Color,
    val panelOpacity: Float,
    val useBlur: Boolean,
) {
    val isLight: Boolean get() = background.luminance() > 0.4f

    /**
     * The accent as a text colour. Accent text sits on the background, surfaces and accent-tinted
     * chips; light gold on the Light theme's near-white surfaces measured about 2:1. This keeps the
     * accent's hue but darkens (or, on a dark theme, lightens) it until it reaches 4.5:1 against
     * the least favourable surface. Fills, borders and icons keep [accent].
     */
    val accentText: Color = readableOn(
        accent,
        // Light: the darkest surface is an accent-tinted chip on surface2. Dark: surface2 is lightest.
        if (background.luminance() > 0.4f) accent.copy(alpha = 0.12f).compositeOver(surface2) else surface2,
        4.5f,
    )
}

private fun contrast(a: Color, b: Color): Float {
    val la = a.luminance()
    val lb = b.luminance()
    return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
}

/** [fg] moved toward black (light [bg]) or white (dark [bg]) until it reaches [min] contrast. */
internal fun readableOn(fg: Color, bg: Color, min: Float): Color {
    if (contrast(fg, bg) >= min) return fg
    val target = if (bg.luminance() > 0.4f) Color.Black else Color.White
    var step = 0.05f
    while (step <= 1f) {
        val c = androidx.compose.ui.graphics.lerp(fg, target, step)
        if (contrast(c, bg) >= min) return c
        step += 0.05f
    }
    return target
}

val LocalNovaPalette = staticCompositionLocalOf {
    NovaPalette(
        background = NovaBg,
        surface = NovaSurface,
        surface2 = NovaSurface2,
        accent = NovaAccent,
        accentDim = NovaAccentDim,
        onBackground = NovaOnBg,
        muted = NovaMuted,
        glass = NovaGlass,
        live = NovaLive,
        danger = NovaDanger,
        panelOpacity = 0.78f,
        useBlur = true,
    )
}

val LocalAnimMs = staticCompositionLocalOf { 220 }
val LocalFontScale = staticCompositionLocalOf { 1f }

/**
 * Ink colour for content drawn on top of an accent fill (focused buttons, tabs, chips).
 * Picks whichever of near-black / white has the higher contrast against [accent].
 * Threshold 0.19 is the luminance crossover where white stops beating #14110C;
 * with it every accent in AccentSwatches reaches at least 4.5:1 (WCAG AA).
 */
fun inkOn(accent: Color): Color =
    if (accent.luminance() > 0.19f) Color(0xFF14110C) else Color.White

val NovaEmphasized = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)

/**
 * Snappier curve + shorter duration dedicated to D-pad focus effects.
 * The long-tail 220 ms "emphasized" spec reads as input lag while holding a
 * D-pad; focus feedback must land almost immediately.
 */
val NovaFocusEasing = CubicBezierEasing(0.3f, 0.0f, 0.1f, 1.0f)
const val FocusAnimMs = 130

fun novaTween(duration: Int = 220) = tween<Float>(
    durationMillis = duration,
    easing = NovaEmphasized,
)

fun novaIntTween(duration: Int = 220) = tween<Int>(
    durationMillis = duration,
    easing = FastOutSlowInEasing,
)

/**
 * Geometric sans close to Outfit. A bundled Outfit.ttf can be dropped into
 * res/font/outfit.ttf; until then we use the device geometric sans.
 */
val NovaFontFamily: FontFamily = FontFamily(
    // One entry only: listing the same TTF twice (Normal + Medium) crashed
    // some Android TV devices during splash, before Add Playlist.
    Font(R.font.outfit_variable, FontWeight.Normal),
)

fun novaTypography(scale: Float) = androidx.tv.material3.Typography(
    displayLarge = TextStyle(
        fontFamily = NovaFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = (30 * scale).sp,
        letterSpacing = (-0.4).sp,
        color = NovaOnBg,
    ),
    headlineMedium = TextStyle(
        fontFamily = NovaFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = (24 * scale).sp,
        letterSpacing = (-0.2).sp,
        color = NovaOnBg,
    ),
    titleLarge = TextStyle(
        fontFamily = NovaFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = (22 * scale).sp,
        color = NovaOnBg,
    ),
    titleMedium = TextStyle(
        fontFamily = NovaFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = (16 * scale).sp,
        color = NovaOnBg,
    ),
    bodyLarge = TextStyle(
        fontFamily = NovaFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = (14 * scale).sp,
        lineHeight = (20 * scale).sp,
        color = NovaOnBg,
    ),
    bodyMedium = TextStyle(
        fontFamily = NovaFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = (13 * scale).sp,
        color = NovaOnBg,
    ),
    labelSmall = TextStyle(
        fontFamily = NovaFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = (11 * scale).sp,
        letterSpacing = 1.4.sp,
        color = NovaMuted,
    ),
    labelMedium = TextStyle(
        fontFamily = NovaFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = (12 * scale).sp,
        letterSpacing = 0.8.sp,
        color = NovaMuted,
    ),
)

fun paletteFor(settings: AppSettings, lowRam: Boolean): NovaPalette {
    val accent = Color(settings.accentArgb)
    val (bg, surface, surface2, on, muted) = when (settings.theme) {
        ThemeName.MIDNIGHT -> listOf(NovaBg, NovaSurface, NovaSurface2, NovaOnBg, NovaMuted)
        ThemeName.DARK -> listOf(
            Color(0xFF121212), Color(0xFF1C1C1E), Color(0xFF26262A), NovaOnBg, Color(0xFF9AA0AE),
        )
        ThemeName.CINEMA -> listOf(
            Color(0xFF000000), Color(0xFF0A0A0A), Color(0xFF161616), Color(0xFFF5F5F5), Color(0xFF8A8A8A),
        )
        ThemeName.LIGHT -> listOf(
            Color(0xFFF4F6FA), Color(0xFFFFFFFF), Color(0xFFE8ECF4), Color(0xFF12141A), Color(0xFF5C6474),
        )
    }
    val glass = if (settings.theme == ThemeName.LIGHT) {
        Color.White.copy(alpha = settings.panelOpacity)
    } else {
        Color(0xFF121018).copy(alpha = settings.panelOpacity)
    }
    return NovaPalette(
        background = bg,
        surface = surface,
        surface2 = surface2,
        accent = accent,
        accentDim = accent.copy(alpha = 0.22f),
        onBackground = on,
        muted = muted,
        glass = glass,
        live = NovaLive,
        danger = NovaDanger,
        panelOpacity = settings.panelOpacity,
        useBlur = !lowRam,
    )
}

@Composable
fun NovaTheme(
    settings: AppSettings,
    lowRam: Boolean = LowRam.isLowRam,
    content: @Composable () -> Unit,
) {
    val palette = paletteFor(settings, lowRam)
    val anim = when (settings.animSpeed) {
        AnimSpeed.OFF -> 0
        AnimSpeed.NORMAL -> 220
        AnimSpeed.FAST -> 140
    }
    val scheme = if (palette.isLight) {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = inkOn(palette.accent),
            secondary = palette.accent,
            background = palette.background,
            onBackground = palette.onBackground,
            surface = palette.surface,
            onSurface = palette.onBackground,
            surfaceVariant = palette.surface2,
            border = palette.accent.copy(alpha = 0.4f),
        )
    } else {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = inkOn(palette.accent),
            secondary = palette.accent,
            background = palette.background,
            onBackground = palette.onBackground,
            surface = palette.surface,
            onSurface = palette.onBackground,
            surfaceVariant = palette.surface2,
            border = palette.accent.copy(alpha = 0.45f),
        )
    }
    CompositionLocalProvider(
        LocalNovaPalette provides palette,
        LocalAnimMs provides anim,
        LocalFontScale provides settings.fontScale,
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = novaTypography(settings.fontScale),
            content = content,
        )
    }
}

val PaneCategories = 210.dp
val PaneGroups = 220.dp
val PanePreview = 300.dp
val FocusRing = 2.dp
val FocusGlow = 6.dp
val PosterRadius = 12.dp
val ScreenPad = PaddingValues(horizontal = 28.dp, vertical = 18.dp)

/**
 * Canonical GlassPanel widths. Prefer these for new dialogs and content sheets.
 * Outliers that stay bespoke on purpose: side drawers (~300), wide pickers (480+),
 * live chrome (860), guide dialogs (620/760), and compact toolbar chips (196).
 */
val GlassPanelWidthDialog = 320.dp
val GlassPanelWidthContent = 440.dp

/** Default D-pad focus scale for cards and chrome. Seek/guide may override. */
const val NovaFocusScale = 1.05f

// Mobile UI Tokens
object MobileDimens {
    val ScreenPadX = 16.dp
    val ScreenPadY = 16.dp
    val ScreenPad = PaddingValues(horizontal = ScreenPadX, vertical = ScreenPadY)

    // Corner Radii
    val CardRadius = 8.dp
    val ChipRadius = 16.dp
    val BottomSheetRadius = 24.dp

    // Poster Dimensions (2:3 Aspect Ratio)
    val PosterWidth = 110.dp
    val PosterHeight = 165.dp
    val PosterAspect = 2f / 3f

    // Channel Card Dimensions (16:9 Aspect Ratio)
    val ChannelCardWidth = 160.dp
    val ChannelCardHeight = 90.dp
    val ChannelCardAspect = 16f / 9f

    // Spacing
    val SpacingSm = 4.dp
    val SpacingMd = 8.dp
    val SpacingLg = 16.dp
    val SpacingXl = 24.dp
    
    // Top Bar
    val TopBarHeight = 56.dp
}

@Composable
fun novaColors(): NovaPalette = LocalNovaPalette.current

fun rowHeight(settings: AppSettings): Dp = when (settings.epgRowHeight) {
    com.nova.iptv.domain.model.EpgRowHeight.COMPACT -> 56.dp
    com.nova.iptv.domain.model.EpgRowHeight.NORMAL -> 72.dp
    com.nova.iptv.domain.model.EpgRowHeight.TALL -> 92.dp
}

@Composable
fun NovaMobileTheme(
    settings: AppSettings,
    lowRam: Boolean = LowRam.isLowRam,
    content: @Composable () -> Unit,
) {
    val palette = paletteFor(settings, lowRam)
    val anim = when (settings.animSpeed) {
        AnimSpeed.OFF -> 0
        AnimSpeed.NORMAL -> 220
        AnimSpeed.FAST -> 140
    }
    val scheme = if (palette.isLight) {
        androidx.compose.material3.lightColorScheme(
            primary = palette.accent,
            onPrimary = inkOn(palette.accent),
            secondary = palette.accent,
            background = palette.background,
            onBackground = palette.onBackground,
            surface = palette.surface,
            onSurface = palette.onBackground,
            surfaceVariant = palette.surface2,
            outline = palette.accent.copy(alpha = 0.4f),
        )
    } else {
        androidx.compose.material3.darkColorScheme(
            primary = palette.accent,
            onPrimary = inkOn(palette.accent),
            secondary = palette.accent,
            background = palette.background,
            onBackground = palette.onBackground,
            surface = palette.surface,
            onSurface = palette.onBackground,
            surfaceVariant = palette.surface2,
            outline = palette.accent.copy(alpha = 0.45f),
        )
    }
    // Edge-to-edge leaves the status bar icon colour to the system theme, so a phone in light
    // mode drew dark icons over Vesper's dark background. Follow Vesper's palette instead.
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            WindowInsetsControllerCompat(window, view).apply {
                isAppearanceLightStatusBars = palette.isLight
                isAppearanceLightNavigationBars = palette.isLight
            }
        }
    }
    CompositionLocalProvider(
        LocalNovaPalette provides palette,
        LocalAnimMs provides anim,
        LocalFontScale provides settings.fontScale,
    ) {
        // We use Compose's MaterialTheme instead of TV's MaterialTheme
        androidx.compose.material3.MaterialTheme(
            colorScheme = scheme,
            typography = novaMobileTypography(settings.fontScale),
            content = content,
        )
    }
}

fun novaMobileTypography(scale: Float) = androidx.compose.material3.Typography(
    displayLarge = TextStyle(
        fontFamily = NovaFontFamily,
        fontWeight = FontWeight.Light,
        fontSize = (57 * scale).sp,
        lineHeight = (64 * scale).sp,
        letterSpacing = (-0.4 * scale).sp,
    ),
    displayMedium = TextStyle(
        fontFamily = NovaFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = (45 * scale).sp,
        lineHeight = (52 * scale).sp,
        letterSpacing = 0.sp,
    ),
    displaySmall = TextStyle(
        fontFamily = NovaFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = (36 * scale).sp,
        lineHeight = (44 * scale).sp,
        letterSpacing = 0.sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = NovaFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = (32 * scale).sp,
        lineHeight = (40 * scale).sp,
        letterSpacing = 0.sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = NovaFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = (28 * scale).sp,
        lineHeight = (36 * scale).sp,
        letterSpacing = 0.sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = NovaFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = (24 * scale).sp,
        lineHeight = (32 * scale).sp,
        letterSpacing = 0.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = NovaFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = (22 * scale).sp,
        lineHeight = (28 * scale).sp,
        letterSpacing = 0.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = NovaFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = (16 * scale).sp,
        lineHeight = (24 * scale).sp,
        letterSpacing = (0.15 * scale).sp,
    ),
    titleSmall = TextStyle(
        fontFamily = NovaFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = (14 * scale).sp,
        lineHeight = (20 * scale).sp,
        letterSpacing = (0.1 * scale).sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = NovaFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = (16 * scale).sp,
        lineHeight = (24 * scale).sp,
        letterSpacing = (0.5 * scale).sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = NovaFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = (14 * scale).sp,
        lineHeight = (20 * scale).sp,
        letterSpacing = (0.25 * scale).sp,
    ),
    bodySmall = TextStyle(
        fontFamily = NovaFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = (12 * scale).sp,
        lineHeight = (16 * scale).sp,
        letterSpacing = (0.4 * scale).sp,
    ),
    labelLarge = TextStyle(
        fontFamily = NovaFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = (14 * scale).sp,
        lineHeight = (20 * scale).sp,
        letterSpacing = (0.1 * scale).sp,
    ),
    labelMedium = TextStyle(
        fontFamily = NovaFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = (12 * scale).sp,
        lineHeight = (16 * scale).sp,
        letterSpacing = (0.5 * scale).sp,
    ),
    labelSmall = TextStyle(
        fontFamily = NovaFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = (11 * scale).sp,
        lineHeight = (16 * scale).sp,
        letterSpacing = (0.5 * scale).sp,
    )
)

private tailrec fun android.content.Context.findActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}
