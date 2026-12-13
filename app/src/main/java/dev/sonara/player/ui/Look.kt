package dev.sonara.player.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.palette.graphics.Palette
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The looks the person chooses on top of the theme: a picture of their own behind the whole app, and a few finer
 * touches (text size, font, corner roundness, the shape of the cover). All of it is remembered between launches.
 */
object Look {
    /** 0 when there is no picture; goes up by one each time a new picture is chosen, so screens reload it. */
    val pictureVersion = IntPref("look_bg_ver", 0)
    val blur = IntPref("look_bg_blur", 12)
    val dim = IntPref("look_bg_dim", 45)
    val accentFromPicture = BoolPref("look_bg_accent", false)
    private val pictureAccent = IntPref("look_bg_accent_color", 0)

    /** Text size in percent of the normal size. */
    val textScale = IntPref("look_text", 100)
    val font = IntPref("look_font", 0)
    val corners = IntPref("look_corners", 1)
    val coverShape = IntPref("look_cover", 0)

    val hasPicture: Boolean get() = pictureVersion.v > 0

    /** The accent taken from the picture, or null when that is off or there is none. */
    val accentOverride: Int? get() = if (hasPicture && accentFromPicture.v && pictureAccent.v != 0) pictureAccent.v else null

    fun file(ctx: Context) = File(ctx.filesDir, "theme_bg.jpg")

    /** Copies the picture into the app at a sensible size, so it keeps working if the original is moved or deleted. */
    suspend fun setPicture(ctx: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val bmp = decode(ctx, uri) ?: return@withContext false
            file(ctx).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            val swatch = Palette.from(bmp).maximumColorCount(24).generate().let { p ->
                p.vibrantSwatch ?: p.lightVibrantSwatch ?: p.mutedSwatch ?: p.dominantSwatch
            }
            pictureAccent.v = swatch?.rgb?.let { it or (0xFF shl 24) } ?: 0
            pictureVersion.v = pictureVersion.v + 1
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun clearPicture(ctx: Context) {
        try {
            file(ctx).delete()
        } catch (_: Throwable) {
        }
        pictureVersion.v = 0
    }

    private fun decode(ctx: Context, uri: Uri): Bitmap? {
        val maxSide = 1800
        if (Build.VERSION.SDK_INT >= 28) {
            return android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(ctx.contentResolver, uri)) { dec, info, _ ->
                val longest = maxOf(info.size.width, info.size.height)
                if (longest > maxSide) {
                    val f = maxSide.toFloat() / longest
                    dec.setTargetSize((info.size.width * f).toInt().coerceAtLeast(1), (info.size.height * f).toInt().coerceAtLeast(1))
                }
                dec.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide * 2) sample *= 2
        return ctx.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        }
    }
}

/** The person's own picture across the whole screen, softened and dimmed so the text on top stays readable. */
@Composable
fun PictureBackdrop(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val version = Look.pictureVersion.v
    val image by produceState<ImageBitmap?>(null, version) {
        value = withContext(Dispatchers.IO) {
            try {
                BitmapFactory.decodeFile(Look.file(ctx).path)?.asImageBitmap()
            } catch (_: Throwable) {
                null
            }
        }
    }
    val darkTheme = MaterialTheme.colorScheme.onBackground.luminance() > 0.5f
    val picture = image ?: return
    Box(modifier.clipToBounds()) {
        Image(
            picture, null,
            Modifier.fillMaxSize().then(
                if (Look.blur.v > 0 && Build.VERSION.SDK_INT >= 31) Modifier.blur(Look.blur.v.dp, BlurredEdgeTreatment.Unbounded) else Modifier,
            ),
            contentScale = ContentScale.Crop,
        )
        Box(Modifier.fillMaxSize().background((if (darkTheme) Color.Black else Color.White).copy(alpha = Look.dim.v / 100f)))
    }
}
