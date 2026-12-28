package app.plainwright.photo.model

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** The part that is kept, as shares of the picture: 0 is its left or top, 1 its right or bottom. */
data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    companion object {
        val FULL = Box(0f, 0f, 1f, 1f)
    }
}

/**
 * What was done to the shape of a photo. The photo is first mirrored if [mirrored], then turned a quarter clockwise [turns] times and
 * tilted by [tilt] degrees; [crop] is what is kept of that. [ratio] is the shape the crop is held to, width over height: null for any,
 * and [ORIGINAL] for the photo's own.
 */
data class Shape(
    val turns: Int = 0,
    val mirrored: Boolean = false,
    val tilt: Float = 0f,
    val crop: Box = Box.FULL,
    val ratio: Float? = null,
) {
    /** A quarter turn clockwise. The crop turns with the picture. */
    fun turned() = copy(
        turns = (turns + 1) % 4,
        crop = Box(1 - crop.bottom, crop.left, 1 - crop.top, crop.right),
        ratio = ratio?.let { if (it == ORIGINAL) it else 1 / it },
    )

    /** Left and right change places, as they are on the screen now. */
    fun flippedAcross() = copy(
        turns = (4 - turns) % 4, mirrored = !mirrored, tilt = 0f - tilt,
        crop = Box(1 - crop.right, crop.top, 1 - crop.left, crop.bottom),
    )

    /** Top and bottom change places: the same as left and right, and then half a turn. */
    fun flippedDown() = flippedAcross().let { it.copy(turns = (it.turns + 2) % 4, crop = Box(crop.left, 1 - crop.bottom, crop.right, 1 - crop.top)) }

    /** The size of the picture a [width] by [height] photo becomes, before the crop, in the photo's own pixels. */
    fun frame(width: Int, height: Int): Frame {
        val w = (if (turns % 2 == 0) width else height).toDouble()
        val h = (if (turns % 2 == 0) height else width).toDouble()
        if (tilt == 0f) return Frame(w, h)
        // The biggest upright rectangle of the same shape that has no empty corners once the photo is tilted.
        val angle = abs(tilt) * PI / 180
        val shrink = max(cos(angle) + h / w * sin(angle), cos(angle) + w / h * sin(angle))
        return Frame(w / shrink, h / shrink)
    }

    /** The ratio of the crop box's sides, as shares of the frame, that [ratio] comes to for this photo; null when it may be any. */
    fun share(width: Int, height: Int): Float? {
        val f = frame(width, height)
        val own = (f.width / f.height).toFloat()
        return ratio?.let { if (it == ORIGINAL) 1f else it / own }
    }

    /** Held to [ratio] from now on, with the biggest such crop in the middle. */
    fun held(ratio: Float?, width: Int, height: Int): Shape {
        val next = copy(ratio = ratio)
        val share = next.share(width, height) ?: return next
        val w = min(1f, share)
        val h = min(1f, 1 / share)
        return next.copy(crop = Box((1 - w) / 2, (1 - h) / 2, (1 + w) / 2, (1 + h) / 2))
    }

    /** The kept part in whole pixels: left, top, width and height in the frame. */
    fun pixels(width: Int, height: Int): IntArray {
        val f = frame(width, height)
        val fw = f.width.roundToInt().coerceAtLeast(1)
        val fh = f.height.roundToInt().coerceAtLeast(1)
        val left = (crop.left * fw).roundToInt().coerceIn(0, fw - 1)
        val top = (crop.top * fh).roundToInt().coerceIn(0, fh - 1)
        val right = (crop.right * fw).roundToInt().coerceIn(left + 1, fw)
        val bottom = (crop.bottom * fh).roundToInt().coerceIn(top + 1, fh)
        return intArrayOf(left, top, right - left, bottom - top)
    }

    val untouched: Boolean get() = turns == 0 && !mirrored && tilt == 0f && crop == Box.FULL

    companion object {
        const val ORIGINAL = 0f
        const val MAX_TILT = 45f
    }
}

class Frame(val width: Double, val height: Double)

/** A place on the crop box that can be dragged: a corner, a side, or (0, 0) for the whole box. */
data class Grip(val x: Int, val y: Int)

/** The smallest a crop may get, as a share of the picture. */
const val MIN_CROP = 0.04f

/** [box] after [grip] was dragged by [dx] and [dy], shares of the picture. [share] is what width over height must stay, null for free. */
fun dragged(box: Box, grip: Grip, dx: Float, dy: Float, share: Float?): Box {
    if (grip.x == 0 && grip.y == 0) {
        val x = dx.coerceIn(-box.left, 1 - box.right)
        val y = dy.coerceIn(-box.top, 1 - box.bottom)
        return Box(box.left + x, box.top + y, box.right + x, box.bottom + y)
    }
    if (share == null) return Box(
        left = if (grip.x < 0) (box.left + dx).coerceIn(0f, max(0f, box.right - MIN_CROP)) else box.left,
        top = if (grip.y < 0) (box.top + dy).coerceIn(0f, max(0f, box.bottom - MIN_CROP)) else box.top,
        right = if (grip.x > 0) (box.right + dx).coerceIn(min(1f, box.left + MIN_CROP), 1f) else box.right,
        bottom = if (grip.y > 0) (box.bottom + dy).coerceIn(min(1f, box.top + MIN_CROP), 1f) else box.bottom,
    )
    // Held to a shape: the finger sets the width, the height follows, and the opposite corner or the middle of the opposite side stays.
    val byX = box.width + grip.x * dx
    val byY = (box.height + grip.y * dy) * share
    val wanted = when {
        grip.y == 0 -> byX
        grip.x == 0 -> byY
        abs(byX - box.width) >= abs(byY - box.width) -> byX
        else -> byY
    }
    val midX = (box.left + box.right) / 2
    val midY = (box.top + box.bottom) / 2
    val roomX = when { grip.x > 0 -> 1 - box.left; grip.x < 0 -> box.right; else -> 2 * min(midX, 1 - midX) }
    val roomY = when { grip.y > 0 -> 1 - box.top; grip.y < 0 -> box.bottom; else -> 2 * min(midY, 1 - midY) }
    val most = min(roomX, roomY * share)
    val w = wanted.coerceIn(min(most, max(MIN_CROP, MIN_CROP * share)), most)
    val h = w / share
    val left = when { grip.x > 0 -> box.left; grip.x < 0 -> box.right - w; else -> midX - w / 2 }
    val top = when { grip.y > 0 -> box.top; grip.y < 0 -> box.bottom - h; else -> midY - h / 2 }
    return Box(left.coerceAtLeast(0f), top.coerceAtLeast(0f), (left + w).coerceAtMost(1f), (top + h).coerceAtMost(1f))
}
