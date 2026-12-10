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
    0xFFFF4D6D.toInt(), // coral
    0xFFFF8A3D.toInt(), // tangerine
    0xFFFFC53D.toInt(), // sun
    0xFF3DDC97.toInt(), // mint
    0xFF22D3EE.toInt(), // cyan
    0xFF5B8CFF.toInt(), // blue
    0xFF8B5CF6.toInt(), // violet
    0xFFEC4899.toInt(), // pink
)

private val SonaraTypography = Typography(
    headlineLarge = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 32.sp, lineHeight = 38.sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 32.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp),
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
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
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
        val bg = if (amoled) Color.Black else Color(0xFF0B0B12)
        darkColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = accent.copy(alpha = 0.22f),
            onPrimaryContainer = Color.White,
            secondary = accent,
            tertiary = accent,
            background = bg,
            onBackground = Color(0xFFF2F1F7),
            surface = bg,
            onSurface = Color(0xFFF2F1F7),
            surfaceVariant = Color(0xFF1B1B26),
            onSurfaceVariant = Color(0xFFA9A8B8),
            surfaceContainerLowest = bg,
            surfaceContainerLow = if (amoled) Color(0xFF0A0A0A) else Color(0xFF111119),
            surfaceContainer = if (amoled) Color(0xFF111111) else Color(0xFF161620),
            surfaceContainerHigh = if (amoled) Color(0xFF181818) else Color(0xFF1D1D29),
            surfaceContainerHighest = if (amoled) Color(0xFF202020) else Color(0xFF252533),
            outline = Color(0xFF3A3A4B),
            outlineVariant = Color(0xFF2A2A38),
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = accent.copy(alpha = 0.18f),
            onPrimaryContainer = Color(0xFF1A1020),
            secondary = accent,
            tertiary = accent,
            background = Color(0xFFFAF9FD),
            onBackground = Color(0xFF15131C),
            surface = Color(0xFFFAF9FD),
            onSurface = Color(0xFF15131C),
            surfaceVariant = Color(0xFFEDEBF4),
            onSurfaceVariant = Color(0xFF5E5C6B),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = Color(0xFFF4F2F9),
            surfaceContainer = Color(0xFFEFEDF5),
            surfaceContainerHigh = Color(0xFFE9E6F1),
            surfaceContainerHighest = Color(0xFFE2DFEC),
            outline = Color(0xFFB9B6C6),
            outlineVariant = Color(0xFFD9D6E4),
        )
    }
    MaterialTheme(colorScheme = scheme, typography = SonaraTypography, shapes = SonaraShapes, content = content)
}
