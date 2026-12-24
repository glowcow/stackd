package dev.glowcow.stackd.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.glowcow.stackd.R
import dev.glowcow.stackd.data.Palette
import dev.glowcow.stackd.data.ThemeMode

@Immutable
data class StackdColors(
    val bg: Color,
    val text: Color,
    val muted: Color,
    val line: Color,
    val chip: Color,
    /** The ground of every page and sheet, and the blocks that lie on it. */
    val groupBg: Color,
    val group: Color,
    val accent: Color = Color(0xFFD97757),
    val onAccent: Color = Color.White,
    /** What cannot be taken back: deleting for good. */
    val danger: Color = Color(0xFFFF3B30),
    val isDark: Boolean,
    /** The screen shows Display P3, and the bright colours are in it. */
    val wide: Boolean = false,
) {
    /** A bright colour of the content, in Display P3 where the screen shows it. */
    fun bright(color: Color): Color = if (wide) color.p3() else color

    // Only the bright colours leave sRGB; grounds, text and lines lie inside it anyway.
    internal fun widened() = copy(accent = accent.p3(), danger = danger.p3(), wide = true)
}

// The same channel numbers in Display P3: the more saturated colour.
private fun Color.p3() = Color(red, green, blue, alpha, ColorSpaces.DisplayP3)

/**
 * Draws a text or an icon in [color] as it is: a text colour and an icon's tint are cut down to
 * sRGB on their way to the paint, a rectangle laid over them is not.
 */
fun Modifier.inked(color: Color): Modifier =
    if (color.colorSpace == ColorSpaces.Srgb) {
        this
    } else {
        graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithContent {
            drawContent()
            drawRect(color, blendMode = BlendMode.SrcIn)
        }
    }

val LightColors = StackdColors(
    bg = Color(0xFFFAF9F5),
    text = Color(0xFF141413),
    muted = Color(0xFF66655F),
    line = Color(0xFFE6E3DA),
    chip = Color(0xFFEDEBE3),
    groupBg = Color(0xFFF0EEE6),
    group = Color(0xFFFFFFFF),
    isDark = false,
)

val DarkColors = StackdColors(
    bg = Color(0xFF1A1A18),
    text = Color(0xFFF5F4ED),
    muted = Color(0xFFA3A198),
    line = Color(0xFF33332F),
    chip = Color(0xFF2B2B28),
    groupBg = Color(0xFF141413),
    group = Color(0xFF242422),
    isDark = true,
)

/** Neutral greys with a blue accent, light. */
val ClassicLightColors = StackdColors(
    bg = Color(0xFFFAFAFA),
    text = Color(0xFF111111),
    muted = Color(0xFF666666),
    line = Color(0xFFE2E2E2),
    chip = Color(0xFFEBEBEB),
    groupBg = Color(0xFFF1F1F1),
    group = Color(0xFFFFFFFF),
    accent = Color(0xFF1F6FEB),
    isDark = false,
)

val ClassicDarkColors = StackdColors(
    bg = Color(0xFF161616),
    text = Color(0xFFF2F2F2),
    muted = Color(0xFF9E9E9E),
    line = Color(0xFF303030),
    chip = Color(0xFF282828),
    groupBg = Color(0xFF101010),
    group = Color(0xFF202020),
    accent = Color(0xFF4C8DF6),
    isDark = true,
)

val LocalStackdColors = staticCompositionLocalOf { ClassicLightColors }

/** The dark colours of the scheme in use, for a page that is dark in any theme. */
val LocalDarkColors = staticCompositionLocalOf { ClassicDarkColors }

object StackdTheme {
    val colors: StackdColors
        @Composable get() = LocalStackdColors.current
}

val AppFont = FontFamily(
    listOf(400, 500, 600, 700).map { weight ->
        Font(R.font.arimo, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))
    },
)

/**
 * Cormorant Garamond, the face of page titles, at its medium weight: a phone draws its hairlines
 * thinner than a page of samples does. It has no Hebrew: a title in Hebrew stays in [AppFont].
 */
val TitleFont = FontFamily(
    Font(R.font.cormorant_garamond, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
)

private val base = TextStyle(fontFamily = AppFont, fontSize = 15.sp)

private val typography = Typography().let { material ->
    Typography(
        displayLarge = material.displayLarge.copy(fontFamily = AppFont),
        displayMedium = material.displayMedium.copy(fontFamily = AppFont),
        displaySmall = material.displaySmall.copy(fontFamily = AppFont),
        headlineLarge = material.headlineLarge.copy(fontFamily = AppFont),
        headlineMedium = material.headlineMedium.copy(fontFamily = AppFont),
        headlineSmall = material.headlineSmall.copy(fontFamily = AppFont),
        titleLarge = material.titleLarge.copy(fontFamily = AppFont, fontWeight = FontWeight.Bold),
        titleMedium = material.titleMedium.copy(fontFamily = AppFont, fontWeight = FontWeight.Bold),
        titleSmall = material.titleSmall.copy(fontFamily = AppFont),
        bodyLarge = base,
        bodyMedium = base.copy(fontSize = 14.sp),
        bodySmall = base.copy(fontSize = 12.sp),
        labelLarge = material.labelLarge.copy(fontFamily = AppFont, fontWeight = FontWeight.SemiBold),
        labelMedium = material.labelMedium.copy(fontFamily = AppFont),
        labelSmall = material.labelSmall.copy(fontFamily = AppFont),
    )
}

@Composable
fun StackdTheme(mode: ThemeMode = ThemeMode.SYSTEM, palette: Palette = Palette.CLASSIC, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val wide = LocalConfiguration.current.isScreenWideColorGamut
    val (light, night) = when (palette) {
        Palette.WARM -> LightColors to DarkColors
        Palette.CLASSIC -> ClassicLightColors to ClassicDarkColors
    }.let { (light, night) -> if (wide) light.widened() to night.widened() else light to night }
    CompositionLocalProvider(LocalDarkColors provides night) {
        StackdColorsProvider(if (dark) night else light, content)
    }
}

@Composable
fun StackdColorsProvider(colors: StackdColors, content: @Composable () -> Unit) {
    val scheme = (if (colors.isDark) darkColorScheme() else lightColorScheme()).copy(
        primary = colors.accent,
        onPrimary = colors.onAccent,
        background = colors.bg,
        onBackground = colors.text,
        surface = colors.bg,
        onSurface = colors.text,
        surfaceVariant = colors.chip,
        onSurfaceVariant = colors.muted,
        surfaceContainer = colors.bg,
        surfaceContainerHigh = colors.chip,
        surfaceContainerHighest = colors.chip,
        outline = colors.line,
        outlineVariant = colors.line,
    )
    CompositionLocalProvider(LocalStackdColors provides colors) {
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}
