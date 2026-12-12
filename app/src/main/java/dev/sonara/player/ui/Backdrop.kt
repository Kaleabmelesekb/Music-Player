package dev.sonara.player.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import dev.sonara.player.player.ArtLoader

/** The two colours of the cover that is playing, or null when there is none or the setting is off. */
@Composable
fun rememberArtPalette(songId: Long, albumId: Long, enabled: Boolean): Pair<Int, Int>? {
    val ctx = LocalContext.current
    val palette by produceState<Pair<Int, Int>?>(null, songId, albumId, enabled) {
        // The previous song's colours stay until the new ones are ready, so the background glides instead of flashing.
        if (!enabled || songId < 0) { value = null; return@produceState }
        // Sizes tried in turn; 900 is the one the big cover itself loads, so it is known to work on this phone.
        val bmp = ArtLoader.cached(songId, albumId, 900) ?: ArtLoader.cached(songId, albumId, 256)
            ?: ArtLoader.load(ctx, songId, albumId, 900) ?: ArtLoader.load(ctx, songId, albumId, 256)
        val got = bmp?.let { ArtLoader.colors(it) }
        if (got != null) value = got
    }
    return palette
}

private fun tint(argb: Int, dark: Boolean, amoled: Boolean): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(argb, hsv)
    return if (!dark) {
        // Light: a pale wash of the cover's colour.
        Color.hsv(hsv[0], (hsv[1] * 0.55f).coerceIn(0.2f, 0.45f), 0.95f)
    } else {
        // Dark: the same hue, very deep, so the app stays dark but is not grey.
        Color.hsv(hsv[0], (hsv[1] * 0.8f).coerceIn(0.3f, 0.65f), if (amoled) 0.13f else 0.2f)
    }
}

/** The soft, cover-tinted background used by the player and the rest of the app. It fades when the song changes. */
@Composable
fun SoftBackdrop(palette: Pair<Int, Int>?, accent: Color, dark: Boolean, amoled: Boolean, modifier: Modifier = Modifier) {
    val first = palette?.first ?: accent.toArgb()
    val second = palette?.second ?: run {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(first, hsv)
        android.graphics.Color.HSVToColor(floatArrayOf((hsv[0] + 28f) % 360f, hsv[1], hsv[2]))
    }
    val c1 by animateColorAsState(tint(first, dark, amoled), tween(800), label = "bg1")
    val c2 by animateColorAsState(tint(second, dark, amoled), tween(800), label = "bg2")
    Box(
        modifier
            .background(Brush.verticalGradient(listOf(c1, c2, c1)))
            .background(Brush.radialGradient(listOf(c2.copy(alpha = 0.55f), Color.Transparent), radius = 1100f)),
    )
}
