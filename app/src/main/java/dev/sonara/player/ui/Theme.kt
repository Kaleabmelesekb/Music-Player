package dev.sonara.player.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sonara.player.data.Settings

val Accents = listOf(
    0xFFE5484D.toInt(), // red
    0xFFF76B15.toInt(), // orange
    0xFFE5A50A.toInt(), // amber
    0xFF46A758.toInt(), // green
    0xFF12A594.toInt(), // teal
    0xFF3E8BFF.toInt(), // blue
    0xFF8E6FD8.toInt(), // violet
    0xFFD6409F.toInt(), // magenta
)

private val SonaraTypography = Typography(
    headlineLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.4).sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 0.6.sp),
)

private fun shapesFor(corners: Int): Shapes {
    val m = listOf(0.2f, 1f, 1.7f, 2.6f).getOrElse(corners) { 1f }
    return Shapes(
        extraSmall = RoundedCornerShape((4 * m).dp),
        small = RoundedCornerShape((6 * m).dp),
        medium = RoundedCornerShape((8 * m).dp),
        large = RoundedCornerShape((12 * m).dp),
        extraLarge = RoundedCornerShape((16 * m).dp),
    )
}

private fun Typography.withFamily(f: androidx.compose.ui.text.font.FontFamily) = copy(
    displayLarge = displayLarge.copy(fontFamily = f), displayMedium = displayMedium.copy(fontFamily = f), displaySmall = displaySmall.copy(fontFamily = f),
    headlineLarge = headlineLarge.copy(fontFamily = f), headlineMedium = headlineMedium.copy(fontFamily = f), headlineSmall = headlineSmall.copy(fontFamily = f),
    titleLarge = titleLarge.copy(fontFamily = f), titleMedium = titleMedium.copy(fontFamily = f), titleSmall = titleSmall.copy(fontFamily = f),
    bodyLarge = bodyLarge.copy(fontFamily = f), bodyMedium = bodyMedium.copy(fontFamily = f), bodySmall = bodySmall.copy(fontFamily = f),
    labelLarge = labelLarge.copy(fontFamily = f), labelMedium = labelMedium.copy(fontFamily = f), labelSmall = labelSmall.copy(fontFamily = f),
)

@Composable
fun SonaraTheme(settings: Settings, content: @Composable () -> Unit) {
    val dark = when (settings.themeMode) {
        0 -> isSystemInDarkTheme()
        2 -> false
        else -> true
    }
    val accent = Color(Look.accentOverride ?: settings.accent)
    val onAccent = if (accent.luminance() > 0.5f) Color(0xFF14101A) else Color.White
    val ctx = LocalContext.current
    val scheme = if (settings.dynamicColor && Build.VERSION.SDK_INT >= 31) {
        val base = if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        if (dark && settings.themeMode == 3) base.copy(background = Color.Black, surface = Color.Black) else base
    } else if (dark) {
        val amoled = settings.themeMode == 3
        val bg = if (amoled) Color.Black else Color(0xFF0F0F0F)
        darkColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = accent.copy(alpha = 0.22f),
            onPrimaryContainer = Color.White,
            secondary = accent,
            tertiary = accent,
            background = bg,
            onBackground = Color(0xFFEDEDED),
            surface = bg,
            onSurface = Color(0xFFEDEDED),
            surfaceVariant = Color(0xFF1F1F1F),
            onSurfaceVariant = Color(0xFF9E9E9E),
            surfaceContainerLowest = bg,
            surfaceContainerLow = if (amoled) Color(0xFF0A0A0A) else Color(0xFF141414),
            surfaceContainer = if (amoled) Color(0xFF111111) else Color(0xFF191919),
            surfaceContainerHigh = if (amoled) Color(0xFF181818) else Color(0xFF202020),
            surfaceContainerHighest = if (amoled) Color(0xFF202020) else Color(0xFF2A2A2A),
            outline = Color(0xFF3D3D3D),
            outlineVariant = Color(0xFF2B2B2B),
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = accent.copy(alpha = 0.18f),
            onPrimaryContainer = Color(0xFF1A1020),
            secondary = accent,
            tertiary = accent,
            background = Color(0xFFF7F6F3),
            onBackground = Color(0xFF161616),
            surface = Color(0xFFF7F6F3),
            onSurface = Color(0xFF161616),
            surfaceVariant = Color(0xFFECEAE6),
            onSurfaceVariant = Color(0xFF5F5E5A),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = Color(0xFFF1F0EC),
            surfaceContainer = Color(0xFFEBE9E5),
            surfaceContainerHigh = Color(0xFFE5E3DF),
            surfaceContainerHighest = Color(0xFFDEDBD6),
            outline = Color(0xFFB8B5AF),
            outlineVariant = Color(0xFFD8D5CF),
        )
    }
    // With a picture behind the app the plain page colour steps aside; cards, sheets and bars keep theirs.
    val finalScheme = if (Look.hasPicture) scheme.copy(background = Color.Transparent) else scheme
    val typography = if (Look.font.v == 0) SonaraTypography else SonaraTypography.withFamily(SubFonts.family(Look.font.v))
    val density = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density.density, density.fontScale * Look.textScale.v / 100f),
    ) {
        MaterialTheme(colorScheme = finalScheme, typography = typography, shapes = shapesFor(Look.corners.v), content = content)
    }
}
