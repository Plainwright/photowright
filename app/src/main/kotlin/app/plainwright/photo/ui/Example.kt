package app.plainwright.photo.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp
import kotlin.math.sin

/** What the app does, in one drawing: the same picture before and after, with the line between them. */
@Composable
fun Example(modifier: Modifier = Modifier) {
    val line = MaterialTheme.colorScheme.primary
    Canvas(modifier.fillMaxWidth().aspectRatio(4 / 3f).clip(MaterialTheme.shapes.extraLarge)) {
        val middle = size.width * 0.46f
        clipRect(right = middle) { hills(DULL) }
        clipRect(left = middle) { hills(VIVID) }
        // On the left still with a wire through the sky.
        drawPath(Path().apply { moveTo(0f, size.height * 0.2f); quadraticTo(middle * 0.6f, size.height * 0.27f, middle, size.height * 0.24f) }, Color(0xFF3A3A3A), style = Stroke(size.width * 0.006f))
        drawLine(Color.White, Offset(middle, 0f), Offset(middle, size.height), 3.dp.toPx())
        drawCircle(Color.White, 15.dp.toPx(), Offset(middle, size.height / 2))
        drawCircle(line, 12.dp.toPx(), Offset(middle, size.height / 2))
    }
}

private val DULL = listOf(0xFF8C97A3, 0xFFB9B4AC, 0xFFD8D2C4, 0xFF7E8689, 0xFF66716B, 0xFF515A50, 0xFF8E6C62, 0xFF544B46).map { Color(it) }
private val VIVID = listOf(0xFF3F7DE8, 0xFFFFCB9A, 0xFFFFF0A8, 0xFF5D7FA6, 0xFF2F7D66, 0xFF1F5C2C, 0xFFE0432F, 0xFF4A2B22).map { Color(it) }

/** Hills, a low sun and a house, drawn in [colours]: sky, sky above the hills, sun, three hills, wall and roof. */
private fun DrawScope.hills(colours: List<Color>) {
    val w = size.width
    val h = size.height
    drawRect(Brush.verticalGradient(listOf(colours[0], colours[1]), 0f, h * 0.65f))
    drawCircle(Brush.radialGradient(listOf(colours[2].copy(alpha = 0.7f), Color.Transparent), Offset(w * 0.72f, h * 0.34f), w * 0.2f), w * 0.2f, Offset(w * 0.72f, h * 0.34f))
    drawCircle(colours[2], w * 0.055f, Offset(w * 0.72f, h * 0.34f))
    for (k in 0..2) {
        val path = Path()
        path.moveTo(0f, h)
        for (i in 0..60) {
            val x = w * i / 60
            val a = i / 60f * (9f - 1.6f * k) + k * 1.3f
            path.lineTo(x, h * (0.5f + 0.13f * k) - h * (0.1f - 0.02f * k) * sin(a) - h * 0.04f * sin(a * 2.6f))
        }
        path.lineTo(w, h)
        path.close()
        drawPath(path, colours[3 + k])
    }
    val x = w * 0.22f
    val y = h * 0.84f
    val s = w * 0.1f
    drawRect(colours[6], Offset(x, y - s * 0.8f), Size(s, s * 0.8f))
    drawPath(Path().apply { moveTo(x - s * 0.15f, y - s * 0.8f); lineTo(x + s / 2, y - s * 1.4f); lineTo(x + s * 1.15f, y - s * 0.8f); close() }, colours[7])
}
