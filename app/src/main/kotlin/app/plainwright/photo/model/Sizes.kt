package app.plainwright.photo.model

import kotlin.math.roundToInt

/** The sizes to pick from, by their longer side. */
enum class Side(val most: Int) { LARGE(2560), MEDIUM(1600), SMALL(1080) }

/** The narrowest a copy can be made. */
const val NARROWEST = 16

/** A [width] by [height] picture with its longer side at most [side]: never larger than it is, and never without a pixel. */
fun sized(width: Int, height: Int, side: Int?): Pair<Int, Int> {
    val scale = if (side == null) 1f else side.toFloat() / maxOf(width, height)
    return if (scale >= 1) width to height else (width * scale).roundToInt().coerceAtLeast(1) to (height * scale).roundToInt().coerceAtLeast(1)
}

/** The longer side of a [width] by [height] picture that is made [wide] pixels wide. */
fun longer(width: Int, height: Int, wide: Int): Int = if (width >= height) wide else (wide.toFloat() * height / width).roundToInt()
