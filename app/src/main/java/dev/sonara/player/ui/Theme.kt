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

private val SonaraShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(16.dp),
)

@Composable
fun SonaraTheme(settings: Settings, content: @Composable () -> Unit) {
    val dark = when (settings.themeMode) {
        0 -> isSystemInDarkTheme()
        2 -> false
        else -> true
    }
    val accent = Color(settings.accent)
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
    MaterialTheme(colorScheme = scheme, typography = SonaraTypography, shapes = SonaraShapes, content = content)
}
