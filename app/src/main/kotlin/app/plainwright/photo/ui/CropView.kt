package app.plainwright.photo.ui

import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.plainwright.photo.data.Opened
import app.plainwright.photo.image.matrix
import app.plainwright.photo.image.paint
import app.plainwright.photo.image.vignette
import app.plainwright.photo.model.Box
import app.plainwright.photo.model.Grip
import app.plainwright.photo.model.Shape
import app.plainwright.photo.model.Tone
import app.plainwright.photo.model.dragged
import kotlin.math.abs
import kotlin.math.min

/**
 * The photo with the crop box on it. The whole photo stays where it is while the box moves, so the finger always has what it grabbed;
 * what is cut away stays visible, darker. [onChange] comes once per drag, when the finger lets go.
 */
@Composable
fun CropView(photo: Opened, shape: Shape, tone: Tone, description: String, onChange: (Shape) -> Unit, modifier: Modifier = Modifier) {
    val latest by rememberUpdatedState(shape)
    val change by rememberUpdatedState(onChange)
    // The box under the finger; null when nobody is dragging.
    var live by remember(photo) { mutableStateOf<Box?>(null) }
    val paint = remember(tone) { paint(tone) }
    Canvas(
        modifier.fillMaxSize().semantics { contentDescription = description }.pointerInput(photo) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val start = latest
                val area = place(start, photo, Size(size.width.toFloat(), size.height.toFloat()), PAD.toPx())
                val grip = grab(start.crop.on(area), down.position, REACH.toPx()) ?: return@awaitEachGesture
                down.consume()
                val share = start.share(photo.width, photo.height)
                var moved = Offset.Zero
                while (true) {
                    val event = awaitPointerEvent()
                    val finger = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!finger.pressed) break
                    moved += finger.positionChange()
                    finger.consume()
                    // Always from where the drag began: past an edge and back, the box follows the finger again at once.
                    live = dragged(start.crop, grip, moved.x / area.width, moved.y / area.height, share)
                }
                live?.let { if (it != start.crop) change(start.copy(crop = it)) }
                live = null
            }
        },
    ) {
        val area = place(shape, photo, size, PAD.toPx())
        val box = (live ?: shape.crop).on(area)
        val small = photo.preview
        // The small copy, placed as the full photo would be and then sized to the screen.
        val matrix = shape.matrix(small.width, small.height)
        val scale = area.width / shape.frame(small.width, small.height).width.toFloat()
        matrix.postScale(scale, scale)
        matrix.postTranslate(area.left, area.top)
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            native.save()
            native.clipRect(area.left, area.top, area.right, area.bottom)
            native.drawBitmap(small, matrix, paint)
            native.restore()
        }
        shade(area, box)
        frame(box, dragging = live != null)
    }
}

/** The photo as it will be saved: cut, turned and with its [tone]. */
@Composable
fun ResultView(photo: Opened, shape: Shape, tone: Tone, description: String, modifier: Modifier = Modifier) {
    val paint = remember(tone) { paint(tone) }
    Canvas(modifier.fillMaxSize().semantics { contentDescription = description }) {
        val small = photo.preview
        val frame = shape.frame(small.width, small.height)
        val w = shape.crop.width * frame.width.toFloat()
        val h = shape.crop.height * frame.height.toFloat()
        val pad = 8.dp.toPx()
        val scale = min((size.width - 2 * pad) / w, (size.height - 2 * pad) / h).coerceAtLeast(1e-6f)
        val box = RectF((size.width - w * scale) / 2, (size.height - h * scale) / 2, (size.width + w * scale) / 2, (size.height + h * scale) / 2)
        val matrix = shape.matrix(small.width, small.height).apply {
            postTranslate(-shape.crop.left * frame.width.toFloat(), -shape.crop.top * frame.height.toFloat())
            postScale(scale, scale)
            postTranslate(box.left, box.top)
        }
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            // A layer of its own, so that the vignette darkens the photo and nothing behind it.
            native.saveLayer(box, null)
            native.drawBitmap(small, matrix, paint)
            vignette(native, box, tone.vignette)
            native.restore()
        }
    }
}

private val PAD = 20.dp
private val REACH = 28.dp

private fun Box.on(area: Rect) = Rect(area.left + left * area.width, area.top + top * area.height, area.left + right * area.width, area.top + bottom * area.height)

/** Where the uncropped picture lies on the screen: as big as fits, in the middle. */
private fun place(shape: Shape, photo: Opened, screen: Size, pad: Float): Rect {
    val f = shape.frame(photo.width, photo.height)
    val scale = min((screen.width - 2 * pad) / f.width, (screen.height - 2 * pad) / f.height).coerceAtLeast(1e-6)
    val w = (f.width * scale).toFloat()
    val h = (f.height * scale).toFloat()
    return Rect(Offset((screen.width - w) / 2, (screen.height - h) / 2), Size(w, h))
}

/** What the finger is on: the nearest corner or side within reach, else the inside of the box. */
private fun grab(box: Rect, at: Offset, reach: Float): Grip? {
    // On a small box the middle must stay free for moving it.
    val near = min(reach, min(box.width, box.height) / 3).coerceAtLeast(reach / 2)
    fun side(value: Float, low: Float, high: Float) = when {
        abs(value - low) <= if (value < low) reach else near -> -1
        abs(value - high) <= if (value > high) reach else near -> 1
        else -> 0
    }
    if (at.x < box.left - reach || at.x > box.right + reach || at.y < box.top - reach || at.y > box.bottom + reach) return null
    return Grip(side(at.x, box.left, box.right), side(at.y, box.top, box.bottom))
}

private fun DrawScope.shade(area: Rect, box: Rect) {
    val dark = Color.Black.copy(alpha = 0.6f)
    drawRect(dark, area.topLeft, Size(area.width, box.top - area.top))
    drawRect(dark, Offset(area.left, box.bottom), Size(area.width, area.bottom - box.bottom))
    drawRect(dark, Offset(area.left, box.top), Size(box.left - area.left, box.height))
    drawRect(dark, Offset(box.right, box.top), Size(area.right - box.right, box.height))
}

private fun DrawScope.frame(box: Rect, dragging: Boolean) {
    val line = 1.dp.toPx()
    val thin = Color.White.copy(alpha = if (dragging) 0.7f else 0.35f)
    for (i in 1..2) {
        val x = box.left + box.width * i / 3
        val y = box.top + box.height * i / 3
        drawLine(thin, Offset(x, box.top), Offset(x, box.bottom), line)
        drawLine(thin, Offset(box.left, y), Offset(box.right, y), line)
    }
    drawRect(Color.White, box.topLeft, box.size, style = Stroke(line * 1.5f))
    val thick = 4.dp.toPx()
    val arm = min(22.dp.toPx(), min(box.width, box.height) / 3)
    val out = thick / 2
    for (sx in listOf(-1, 1)) for (sy in listOf(-1, 1)) {
        val x = if (sx < 0) box.left - out else box.right + out
        val y = if (sy < 0) box.top - out else box.bottom + out
        drawLine(Color.White, Offset(x + sx * out, y), Offset(x - sx * arm, y), thick)
        drawLine(Color.White, Offset(x, y + sy * out), Offset(x, y - sy * arm), thick)
    }
    drawLine(Color.White, Offset(box.center.x - arm / 2, box.top - out), Offset(box.center.x + arm / 2, box.top - out), thick)
    drawLine(Color.White, Offset(box.center.x - arm / 2, box.bottom + out), Offset(box.center.x + arm / 2, box.bottom + out), thick)
    drawLine(Color.White, Offset(box.left - out, box.center.y - arm / 2), Offset(box.left - out, box.center.y + arm / 2), thick)
    drawLine(Color.White, Offset(box.right + out, box.center.y - arm / 2), Offset(box.right + out, box.center.y + arm / 2), thick)
}
