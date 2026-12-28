package app.plainwright.photo.ui

import android.graphics.RectF
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size

/** How far the photo is zoomed in, and what part of it is on the screen. It stays the same from one tool to the next. */
class Zoom {
    var by by mutableFloatStateOf(1f)
        private set
    private var shift by mutableStateOf(Offset.Zero)
    val on: Boolean get() = by > 1.01f

    fun reset() {
        by = 1f
        shift = Offset.Zero
    }

    /** Where the picture lies, when it lies at [base] in the middle of the [screen] without any zoom. */
    fun area(base: RectF, screen: Size): RectF {
        val x = screen.width / 2 + shift.x
        val y = screen.height / 2 + shift.y
        return RectF(x - base.width() * by / 2, y - base.height() * by / 2, x + base.width() * by / 2, y + base.height() * by / 2)
    }

    /** What was at [middle] stays there, [times] as large, and then moves by [pan]. No empty space opens beside a picture larger than the screen. */
    fun pinch(middle: Offset, times: Float, pan: Offset, base: RectF, screen: Size) {
        val next = (by * times).coerceIn(1f, MOST)
        if (middle != Offset.Unspecified) shift = (middle - Offset(screen.width / 2, screen.height / 2)) * (1 - next / by) + shift * (next / by) + pan
        by = next
        val x = ((base.width() * by - screen.width) / 2).coerceAtLeast(0f)
        val y = ((base.height() * by - screen.height) / 2).coerceAtLeast(0f)
        shift = Offset(shift.x.coerceIn(-x, x), shift.y.coerceIn(-y, y))
    }

    private companion object {
        const val MOST = 8f
    }
}
