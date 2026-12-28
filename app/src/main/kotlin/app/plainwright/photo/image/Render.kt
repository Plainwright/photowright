package app.plainwright.photo.image

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import app.plainwright.photo.model.Shape

/** Places a [width] by [height] photo in its frame, whose top left corner is (0, 0), in the photo's own pixels. */
fun Shape.matrix(width: Int, height: Int): Matrix {
    val f = frame(width, height)
    return Matrix().apply {
        postTranslate(-width / 2f, -height / 2f)
        if (mirrored) postScale(-1f, 1f)
        postRotate(turns * 90f + tilt)
        postTranslate((f.width / 2).toFloat(), (f.height / 2).toFloat())
    }
}

/** The finished picture, at the photo's own size: cropping and turning don't change a single pixel, only tilting blends them. */
fun render(photo: Bitmap, shape: Shape): Bitmap {
    if (shape.untouched) return photo
    val (left, top, width, height) = shape.pixels(photo.width, photo.height)
    val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888, photo.hasAlpha())
    val matrix = shape.matrix(photo.width, photo.height).apply { postTranslate(-left.toFloat(), -top.toFloat()) }
    Canvas(out).drawBitmap(photo, matrix, Paint().apply { isFilterBitmap = shape.tilt != 0f; isAntiAlias = shape.tilt != 0f })
    return out
}
