package dev.sonara.player.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp

/** MX Player's progress bar: a flat outlined rectangle filled from the left, with a thin tick where you are. */
@Composable
fun FlatSeekBar(
    fraction: Float,
    onChange: (Float) -> Unit,
    onDone: () -> Unit,
    color: Color,
    modifier: Modifier = Modifier,
) {
    var width by remember { mutableIntStateOf(1) }
    Box(
        modifier
            .height(40.dp)
            .onSizeChanged { width = it.width.coerceAtLeast(1) }
            .pointerInput(Unit) {
                detectTapGestures { o ->
                    onChange((o.x / width).coerceIn(0f, 1f))
                    onDone()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { o -> onChange((o.x / width).coerceIn(0f, 1f)) },
                    onDragEnd = onDone,
                    onDragCancel = onDone,
                ) { change, _ ->
                    onChange((change.position.x / width).coerceIn(0f, 1f))
                    change.consume()
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val h = 8.dp.toPx()
            val top = (size.height - h) / 2f
            val x = size.width * fraction.coerceIn(0f, 1f)
            drawRect(Color.White.copy(alpha = 0.10f), Offset(0f, top), Size(size.width, h))
            drawRect(color, Offset(0f, top), Size(x, h))
            drawRect(Color.White.copy(alpha = 0.45f), Offset(0f, top), Size(size.width, h), style = Stroke(1.dp.toPx()))
            val tick = 3.dp.toPx()
            drawRect(color, Offset((x - tick / 2f).coerceIn(0f, size.width - tick), top - 5.dp.toPx()), Size(tick, h + 10.dp.toPx()))
        }
    }
}
