package com.rk3326.carlauncher.ui.theme

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Immutable
data class TrackDynamicColors(
    val accent: Color = Color(0xFF56CCF2),
    val onAccent: Color = Color(0xFF00202E),
    val musicCardBg: Color = Color(0xFF141D2A),
    val musicCardElevated: Color = Color(0xFF1E2B3E),
    val secondaryAccent: Color = Color(0xFF64F0C8),
)

val LocalTrackColors = compositionLocalOf { TrackDynamicColors() }

object CarColors {
    val RootBackground = Color(0xFF0B0E14)
    val SurfaceCard = Color(0xFF131822)
    val SurfaceCardAlt = Color(0xFF1B2230)
    val SurfaceBorder = Color(0xFF283244)
    val TextPrimary = Color(0xFFF2F5FA)
    val TextSecondary = Color(0xFFA2AEC2)
    val TextMuted = Color(0xFF66738A)
    val OverspeedRed = Color(0xFFFF4D4F)
    val OverspeedContainer = Color(0xFF47151A)
    val WarningAmber = Color(0xFFFFB020)
    val SuccessGreen = Color(0xFF43D19E)
}

object PaletteColorExtractor {

    fun fromHex(accentHex: Long, secondaryHex: Long): TrackDynamicColors {
        val accent = Color(accentHex.toInt())
        val secondary = Color(secondaryHex.toInt())
        return buildTonalColors(accent.toArgb(), secondary.toArgb())
    }

    suspend fun extractFromBitmap(bitmap: Bitmap): TrackDynamicColors = withContext(Dispatchers.Default) {
        val palette = Palette.from(bitmap)
            .maximumColorCount(12)
            .resizeBitmapArea(64 * 64)
            .generate()

        val dominant = palette.getVibrantColor(
            palette.getLightVibrantColor(
                palette.getMutedColor(
                    palette.getDominantColor(0xFF56CCF2.toInt()),
                ),
            ),
        )
        val secondary = palette.getDarkVibrantColor(
            palette.getDarkMutedColor(0xFF1E3C72.toInt()),
        )
        buildTonalColors(dominant, secondary)
    }

    private fun buildTonalColors(accentArgb: Int, baseArgb: Int): TrackDynamicColors {
        // Ensure accent is bright enough for high-contrast night driving UI
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(accentArgb, hsl)
        hsl[1] = hsl[1].coerceIn(0.45f, 0.88f)
        hsl[2] = hsl[2].coerceIn(0.62f, 0.78f)
        val tunedAccentArgb = ColorUtils.HSLToColor(hsl)

        val bgHsl = FloatArray(3)
        ColorUtils.colorToHSL(baseArgb, bgHsl)
        bgHsl[1] = bgHsl[1].coerceIn(0.22f, 0.48f)
        bgHsl[2] = 0.12f
        val musicBgArgb = ColorUtils.HSLToColor(bgHsl)

        bgHsl[2] = 0.19f
        val musicElevatedArgb = ColorUtils.HSLToColor(bgHsl)

        val secHsl = FloatArray(3)
        ColorUtils.colorToHSL(tunedAccentArgb, secHsl)
        secHsl[0] = (secHsl[0] + 35f) % 360f
        secHsl[2] = 0.70f
        val secondaryArgb = ColorUtils.HSLToColor(secHsl)

        val onAccent = if (ColorUtils.calculateLuminance(tunedAccentArgb) > 0.35) {
            Color(0xFF0A121C)
        } else {
            Color(0xFFF7FAFF)
        }

        return TrackDynamicColors(
            accent = Color(tunedAccentArgb),
            onAccent = onAccent,
            musicCardBg = Color(musicBgArgb),
            musicCardElevated = Color(musicElevatedArgb),
            secondaryAccent = Color(secondaryArgb),
        )
    }
}

private val CarShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

private val CarTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 44.sp,
        lineHeight = 48.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CarLauncherTheme(
    trackColors: TrackDynamicColors,
    content: @Composable () -> Unit,
) {
    val accent by animateColorAsState(trackColors.accent, tween(550), label = "accent")
    val onAccent by animateColorAsState(trackColors.onAccent, tween(550), label = "onAccent")
    val musicBg by animateColorAsState(trackColors.musicCardBg, tween(550), label = "musicBg")
    val musicElevated by animateColorAsState(trackColors.musicCardElevated, tween(550), label = "musicElevated")
    val secondary by animateColorAsState(trackColors.secondaryAccent, tween(550), label = "secondary")

    val animatedTrackColors = TrackDynamicColors(
        accent = accent,
        onAccent = onAccent,
        musicCardBg = musicBg,
        musicCardElevated = musicElevated,
        secondaryAccent = secondary,
    )

    val colorScheme: ColorScheme = darkColorScheme(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = musicElevated,
        onPrimaryContainer = CarColors.TextPrimary,
        secondary = secondary,
        onSecondary = Color(0xFF0A1416),
        secondaryContainer = CarColors.SurfaceCardAlt,
        onSecondaryContainer = CarColors.TextPrimary,
        background = CarColors.RootBackground,
        onBackground = CarColors.TextPrimary,
        surface = CarColors.SurfaceCard,
        onSurface = CarColors.TextPrimary,
        surfaceVariant = CarColors.SurfaceCardAlt,
        onSurfaceVariant = CarColors.TextSecondary,
        surfaceContainerLowest = Color(0xFF070A0F),
        surfaceContainerLow = CarColors.SurfaceCard,
        surfaceContainer = CarColors.SurfaceCardAlt,
        surfaceContainerHigh = Color(0xFF212A3A),
        surfaceContainerHighest = Color(0xFF293448),
        outline = CarColors.SurfaceBorder,
        outlineVariant = Color(0xFF1F2736),
        error = CarColors.OverspeedRed,
        onError = Color.White,
        errorContainer = CarColors.OverspeedContainer,
        onErrorContainer = Color(0xFFFFDAD9),
    )

    CompositionLocalProvider(LocalTrackColors provides animatedTrackColors) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = MotionScheme.expressive(),
            shapes = CarShapes,
            typography = CarTypography,
            content = content,
        )
    }
}
