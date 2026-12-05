package com.nova.iptv.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.nova.iptv.domain.model.AccentSwatches
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AccentTextContrastTest {
    private fun contrast(a: Color, b: Color): Float {
        val la = a.luminance()
        val lb = b.luminance()
        return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
    }

    private fun palette(accent: Color, light: Boolean) = NovaPalette(
        background = if (light) Color(0xFFF4F6FA) else Color(0xFF0B0A12),
        surface = if (light) Color(0xFFFFFFFF) else Color(0xFF14121C),
        surface2 = if (light) Color(0xFFE8ECF4) else Color(0xFF1E1B29),
        accent = accent,
        accentDim = accent.copy(alpha = 0.22f),
        onBackground = if (light) Color(0xFF12141A) else Color.White,
        muted = Color.Gray,
        glass = Color.Transparent,
        live = Color.Red,
        danger = Color.Red,
        panelOpacity = 1f,
        useBlur = false,
    )

    @Test
    fun accentTextIsReadableOnTheLightThemeIncludingAccentTintedChips() {
        AccentSwatches.forEach { argb ->
            val p = palette(Color(argb), light = true)
            listOf(p.background, p.surface, p.surface2, p.accent.copy(alpha = 0.12f).compositeOver(p.surface2)).forEach { bg ->
                assertTrue("#%08X on $bg".format(argb), contrast(p.accentText, bg) >= 4.5f)
            }
        }
    }

    @Test
    fun theDefaultGoldIsUnchangedOnDarkThemes() {
        val gold = Color(0xFFC9A36A)
        assertEquals(gold, palette(gold, light = false).accentText)
    }
}
