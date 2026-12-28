package app.plainwright.photo.model

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** A place on the photo as it was taken, before any crop: 1 is its longer side, so a circle stays round. */
data class Spot(val x: Float, val y: Float)

/** Straight-line maths between a cut picture's pixels and the photo's [Spot]s: x = a[0] + a[1] * px + a[2] * py, and y with the next three. */
class Way(private val a: FloatArray) {
    fun x(px: Float, py: Float) = a[0] + a[1] * px + a[2] * py

    fun y(px: Float, py: Float) = a[3] + a[4] * px + a[5] * py

    /** How much x and y change from one pixel to the next one on its right. */
    val stepX: Float get() = a[1]
    val stepY: Float get() = a[4]

    /** The way back. */
    fun back(): Way {
        val d = a[1] * a[5] - a[2] * a[4]
        val b1 = a[5] / d
        val b2 = -a[2] / d
        val b4 = -a[4] / d
        val b5 = a[1] / d
        return Way(floatArrayOf(-(b1 * a[0] + b2 * a[3]), b1, b2, -(b4 * a[0] + b5 * a[3]), b4, b5))
    }
}

/** From the pixels of the picture that [this] cuts out of a [width] by [height] photo to the photo's spots. */
fun Shape.way(width: Int, height: Int): Way {
    val f = frame(width, height)
    val (left, top) = pixels(width, height)
    val angle = -(turns * 90 + tilt) * PI / 180
    val c = cos(angle)
    val s = sin(angle)
    val flip = if (mirrored) -1 else 1
    val long = max(width, height).toDouble()
    // Seen from the middle of the frame, turned back, mirrored back, and from the photo's corner again.
    val ox = left - f.width / 2
    val oy = top - f.height / 2
    return Way(
        doubleArrayOf(
            (flip * (c * ox - s * oy) + width / 2.0) / long, flip * c / long, -flip * s / long,
            (s * ox + c * oy + height / 2.0) / long, s / long, c / long,
        ).map(Double::toFloat).toFloatArray(),
    )
}
