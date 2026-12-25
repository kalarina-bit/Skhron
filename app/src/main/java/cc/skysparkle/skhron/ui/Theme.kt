package cc.skysparkle.skhron.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import cc.skysparkle.skhron.R
import cc.skysparkle.skhron.ThemeMode
import java.util.Locale

class Palette(val bg: Color, val soft: Color, val line: Color, val text: Color, val sub: Color, val accent: Color, val onAccent: Color, val warn: Color, val dark: Boolean)

private val Light = Palette(Color.White, Color(0xFFF5F5F5), Color(0xFFE7E7E7), Color(0xFF0A0A0A), Color(0xFF6F6F6F), Color(0xFF0A0A0A), Color.White, Color(0xFFC2410C), false)
private val Dark = Palette(Color(0xFF0A0A0A), Color(0xFF1A1A1A), Color(0xFF2A2A2A), Color(0xFFF5F5F5), Color(0xFF9A9A9A), Color.White, Color(0xFF0A0A0A), Color(0xFFFB923C), true)

private val LocalPalette = staticCompositionLocalOf { Light }
val c: Palette @Composable get() = LocalPalette.current

@OptIn(ExperimentalTextApi::class)
private fun variable(res: Int, vararg weights: Int) = FontFamily(weights.map {
    Font(res, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
})
private val Inter = variable(R.font.inter, 400, 500, 600)
private val Cormorant = variable(R.font.cormorant, 500)

object T {
    /** Tight spacing suits letters but squashes CJK characters. */
    private fun tight(v: Double) = if (Locale.getDefault().language in setOf("zh", "ja")) 0.0 else v

    private fun inter(size: Int, line: Int, weight: Int, spacing: Double) =
        TextStyle(fontFamily = Inter, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(weight), letterSpacing = tight(spacing).em)

    val hero = inter(38, 40, 500, -0.05)
    val h1 = inter(30, 33, 500, -0.045)
    val h2 = inter(22, 27, 500, -0.035)
    val title = inter(17, 22, 600, -0.02)
    val body = inter(15, 21, 400, -0.01)
    val button = inter(15, 20, 600, -0.01)
    val small = inter(13, 18, 400, 0.0)
    val label = inter(11, 15, 500, 0.05)
    val serif = TextStyle(fontFamily = Cormorant, fontSize = 50.sp, lineHeight = 46.sp, fontWeight = FontWeight(500), letterSpacing = tight(-0.03).em)
}

@Composable
fun SkhronTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) { ThemeMode.System -> isSystemInDarkTheme(); ThemeMode.Light -> false; ThemeMode.Dark -> true }
    val p = if (dark) Dark else Light
    val base = if (dark) darkColorScheme() else lightColorScheme()
    MaterialTheme(
        colorScheme = base.copy(
            primary = p.accent, onPrimary = p.onAccent, background = p.bg, surface = p.bg, onSurface = p.text, onBackground = p.text,
            onSurfaceVariant = p.sub, surfaceContainerLow = p.bg, surfaceContainerHigh = p.bg, surfaceContainerHighest = p.line, outline = p.line,
            secondaryContainer = p.line,
        ),
    ) { CompositionLocalProvider(LocalPalette provides p, content = content) }
}
