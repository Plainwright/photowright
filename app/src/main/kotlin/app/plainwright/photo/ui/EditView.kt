package app.plainwright.photo.ui

import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.plainwright.photo.data.Opened
import app.plainwright.photo.image.draw
import app.plainwright.photo.image.paint
import app.plainwright.photo.image.reach
import app.plainwright.photo.model.Edit
import app.plainwright.photo.model.Heal
import app.plainwright.photo.model.Spot
import app.plainwright.photo.model.Words
import app.plainwright.photo.model.way
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The finished picture, with its border and text. Two fingers zoom, a double tap zooms in and out, and a finger held still shows the photo
 * as it was: [onOriginal] says when.
 */
@Composable
fun ResultView(photo: Opened, edit: Edit, zoom: Zoom, description: String, onOriginal: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val now by rememberUpdatedState(photo to edit)
    val compare by rememberUpdatedState(onOriginal)
    Canvas(
        modifier.fillMaxSize().clipToBounds().semantics { contentDescription = description }.pointerInput(photo.uri) {
            val screen = Size(size.width.toFloat(), size.height.toFloat())
            var lastTap = 0L
            awaitEachGesture {
                val down = awaitFirstDown()
                val base = place(now.first, now.second, screen, 8.dp.toPx())
                var moved = false
                var held = false
                while (true) {
                    // Held still for a moment: the original, until the finger lets go.
                    val event = if (moved || held) awaitPointerEvent() else withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis / 2) { awaitPointerEvent() }
                    if (event == null) { held = true; compare(true); continue }
                    val pressed = event.changes.filter { it.pressed }
                    if (pressed.isEmpty()) {
                        if (!moved && !held) {
                            val at = event.changes[0]
                            if (at.uptimeMillis - lastTap < viewConfiguration.doubleTapTimeoutMillis) {
                                if (zoom.on) zoom.reset() else zoom.pinch(at.position, 2.5f, Offset.Zero, base, screen)
                                lastTap = 0
                            } else lastTap = at.uptimeMillis
                        }
                        break
                    }
                    if (pressed.size > 1) {
                        moved = true
                        if (held) { held = false; compare(false) }
                        zoom.pinch(event.calculateCentroid(useCurrent = false), event.calculateZoom(), event.calculatePan(), base, screen)
                    } else if (!held && (moved || (pressed[0].position - down.position).getDistance() > viewConfiguration.touchSlop)) {
                        moved = true
                        if (zoom.on) zoom.pinch(pressed[0].position, 1f, event.calculatePan(), base, screen)
                    }
                    event.changes.forEach { it.consume() }
                }
                if (held) compare(false)
            }
        },
    ) {
        val area = zoom.area(place(photo, edit, size, 8.dp.toPx()), size)
        if (photo.preview.hasAlpha() && edit.border.none) squares(area)
        drawIntoCanvas { draw(it.nativeCanvas, photo.preview, edit, area) }
    }
}

/** Grey squares, which show through where there is no picture. */
private fun DrawScope.squares(area: RectF) = clipRect(area.left, area.top, area.right, area.bottom) {
    val side = 10.dp.toPx()
    drawRect(Color(0xFFE8E6E1))
    var y = max(area.top, -side)
    var row = 0
    while (y < min(area.bottom, size.height)) {
        var x = area.left + if (row % 2 == 0) 0f else side
        while (x < min(area.right, size.width)) { if (x > -side) drawRect(Color(0xFFBDBAB3), Offset(x, y), Size(side, side)); x += 2 * side }
        y += side
        row++
    }
}

/** Where the finished picture lies on the screen: as big as fits, in the middle. */
private fun place(photo: Opened, edit: Edit, screen: Size, pad: Float): RectF {
    val (w, h) = edit.size(photo.preview.width, photo.preview.height)
    val scale = min((screen.width - 2 * pad) / w, (screen.height - 2 * pad) / h).coerceAtLeast(1e-6f)
    return RectF((screen.width - w * scale) / 2, (screen.height - h * scale) / 2, (screen.width + w * scale) / 2, (screen.height + h * scale) / 2)
}

/** Where the photo itself lies in the finished picture's [area]. */
private fun inner(photo: Opened, edit: Edit, area: RectF): RectF {
    val (_, _, w, h) = edit.shape.pixels(photo.preview.width, photo.preview.height)
    val (wide, _, x, y) = edit.border.around(w, h)
    val k = area.width() / wide
    return RectF(area.left + x * k, area.top + y * k, area.left + (x + w) * k, area.top + (y + h) * k)
}

/** The picture with its texts to work on: a tap picks one, a finger moves it, and two size and turn it. A tap on the picked one opens it. */
@Composable
fun WordsView(photo: Opened, edit: Edit, picked: Words?, description: String, onPick: (Int?) -> Unit, onLive: (Words) -> Unit, onDone: () -> Unit, onEdit: (Words) -> Unit, modifier: Modifier = Modifier) {
    val now by rememberUpdatedState(edit)
    val chosen by rememberUpdatedState(picked)
    val accent = MaterialTheme.colorScheme.primary
    Canvas(
        modifier.fillMaxSize().semantics { contentDescription = description }.pointerInput(photo) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val box = inner(photo, now, place(photo, now, Size(size.width.toFloat(), size.height.toFloat()), 8.dp.toPx()))
                fun on(w: Words, at: Offset): Boolean {
                    val (rx, ry) = reach(w, box)
                    val x = at.x - box.left - w.x * box.width()
                    val y = at.y - box.top - w.y * box.height()
                    val a = -w.angle * PI / 180
                    val slack = 14.dp.toPx()
                    return abs(x * cos(a) - y * sin(a)) <= rx + slack && abs(x * sin(a) + y * cos(a)) <= ry + slack
                }
                val target = chosen?.takeIf { on(it, down.position) } ?: now.words.lastOrNull { on(it, down.position) }
                // Two fingers may lie beside the text: they always mean the picked one.
                var words = target ?: chosen
                var moved = false
                down.consume()
                while (true) {
                    val event = awaitPointerEvent()
                    val pressed = event.changes.filter { it.pressed }
                    if (pressed.isEmpty()) break
                    val far = (pressed[0].position - down.position).getDistance()
                    if (!moved && pressed.size < 2 && far < viewConfiguration.touchSlop) continue
                    val w = words
                    if (w != null && (target != null || pressed.size > 1)) {
                        if (!moved && w.id != chosen?.id) onPick(w.id)
                        moved = true
                        val pan = event.calculatePan()
                        words = w.copy(
                            x = (w.x + pan.x / box.width()).coerceIn(0f, 1f), y = (w.y + pan.y / box.height()).coerceIn(0f, 1f),
                            size = (w.size * event.calculateZoom()).coerceIn(0.02f, 0.8f), angle = level(w.angle + event.calculateRotation()),
                        )
                        onLive(words)
                    }
                    event.changes.forEach { it.consume() }
                }
                if (moved) onDone() else if (target == null) onPick(null) else if (target.id == chosen?.id) onEdit(target) else onPick(target.id)
            }
        },
    ) {
        val area = place(photo, edit, size, 8.dp.toPx())
        val box = inner(photo, edit, area)
        drawIntoCanvas { draw(it.nativeCanvas, photo.preview, edit, area) }
        picked?.let { w ->
            val (rx, ry) = reach(w, box)
            withTransform({ translate(box.left + w.x * box.width(), box.top + w.y * box.height()); rotate(w.angle, Offset.Zero) }) {
                val pad = 6.dp.toPx()
                drawRoundRect(Color.White, Offset(-rx - pad, -ry - pad), Size(2 * (rx + pad), 2 * (ry + pad)), CornerRadius(6.dp.toPx()), style = Stroke(3.dp.toPx()))
                drawRoundRect(accent, Offset(-rx - pad, -ry - pad), Size(2 * (rx + pad), 2 * (ry + pad)), CornerRadius(6.dp.toPx()), style = Stroke(1.5.dp.toPx()))
            }
        }
    }
}

/** An angle that clicks onto straight ones. */
private fun level(angle: Float): Float {
    val a = ((angle + 180) % 360 + 360) % 360 - 180
    val near = (a / 90).roundToInt() * 90f
    return if (abs(a - near) < 1.5f) near else a
}

/** The photo to paint on: a finger covers what should go or stay, in the colour [mark], and two fingers zoom and move the photo. [brush] is how large the finger paints, in dp. */
@Composable
fun HealView(
    photo: Opened, edit: Edit, zoom: Zoom, brush: Float, busy: List<Heal>, description: String, onPaint: (List<Spot>, Float) -> Unit, modifier: Modifier = Modifier, mark: Color = Color(0x99FF3B6B),
) {
    // Border and text would only be in the way.
    val plain = Edit(edit.shape, edit.tone)
    val latest by rememberUpdatedState(plain)
    val size by rememberUpdatedState(brush)
    val paint by rememberUpdatedState(onPaint)
    val waiting by rememberUpdatedState(busy.isNotEmpty())
    var line by remember { mutableStateOf(emptyList<Offset>()) }
    val small = photo.preview
    fun area(screen: Size, pad: Float) = zoom.area(place(photo, latest, screen, pad), screen)
    Box(modifier.fillMaxSize()) {
        Canvas(
            Modifier.fillMaxSize().clipToBounds().semantics { contentDescription = description }.pointerInput(photo.uri) {
                val screen = Size(this.size.width.toFloat(), this.size.height.toFloat())
                val pad = 8.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    var many = false
                    line = listOf(down.position)
                    down.consume()
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break
                        if (pressed.size > 1) {
                            many = true
                            line = emptyList()
                            zoom.pinch(event.calculateCentroid(useCurrent = false), event.calculateZoom(), event.calculatePan(), place(photo, latest, screen, pad), screen)
                        } else if (!many) line = line + pressed[0].position
                        event.changes.forEach { it.consume() }
                    }
                    if (!many && line.isNotEmpty() && !waiting) {
                        val a = area(screen, pad)
                        val way = latest.shape.way(photo.preview.width, photo.preview.height)
                        val (_, _, w, _) = latest.shape.pixels(photo.preview.width, photo.preview.height)
                        val k = a.width() / w
                        val radius = size.dp.toPx() / 2 / k / max(photo.preview.width, photo.preview.height)
                        val spots = line.map { p -> Spot(way.x((p.x - a.left) / k, (p.y - a.top) / k), way.y((p.x - a.left) / k, (p.y - a.top) / k)) }
                        val kept = ArrayList<Spot>()
                        spots.forEachIndexed { i, s -> if (kept.isEmpty() || i == spots.lastIndex || hypot(s.x - kept.last().x, s.y - kept.last().y) > radius / 3) kept += s }
                        paint(kept, radius)
                    }
                    line = emptyList()
                }
            },
        ) {
            val a = area(this.size, 8.dp.toPx())
            drawIntoCanvas { draw(it.nativeCanvas, small, plain, a) }
            fun stroke(points: List<Offset>, width: Float) {
                if (points.size == 1) drawCircle(mark, width / 2, points[0])
                else drawPath(Path().apply { moveTo(points[0].x, points[0].y); points.drop(1).forEach { lineTo(it.x, it.y) } }, mark, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            if (line.isNotEmpty()) stroke(line, brush.dp.toPx())
            val back = plain.shape.way(small.width, small.height).back()
            val (_, _, w, _) = plain.shape.pixels(small.width, small.height)
            val k = a.width() / w
            busy.forEach { h -> stroke(h.spots.map { Offset(a.left + back.x(it.x, it.y) * k, a.top + back.y(it.x, it.y) * k) }, 2 * h.radius * max(small.width, small.height) * k) }
        }
    }
}
