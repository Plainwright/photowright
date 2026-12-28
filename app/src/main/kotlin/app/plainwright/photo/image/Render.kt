package app.plainwright.photo.image

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import app.plainwright.photo.model.Edit
import app.plainwright.photo.model.Shape
import app.plainwright.photo.model.Tone
import kotlin.math.hypot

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

/** The finished picture, at the photo's own size: cropping and turning don't move a single pixel, only tilting blends them. */
fun render(photo: Bitmap, edit: Edit): Bitmap {
    if (edit.untouched) return photo
    val shape = edit.shape
    val (left, top, width, height) = shape.pixels(photo.width, photo.height)
    val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888, photo.hasAlpha())
    val matrix = shape.matrix(photo.width, photo.height).apply { postTranslate(-left.toFloat(), -top.toFloat()) }
    val canvas = Canvas(out)
    canvas.drawBitmap(photo, matrix, paint(edit.tone, smooth = shape.tilt != 0f))
    vignette(canvas, RectF(0f, 0f, width.toFloat(), height.toFloat()), edit.tone.vignette)
    return out
}

/** Draws a photo with [tone] on it, all but the vignette. */
fun paint(tone: Tone, smooth: Boolean = true) = Paint().apply {
    isFilterBitmap = smooth
    isAntiAlias = smooth
    tone.table()?.let { colorFilter = ColorMatrixColorFilter(it) }
}

/** Darkens the corners of [box], and only what is drawn there already. */
fun vignette(canvas: Canvas, box: RectF, strength: Float) {
    if (strength <= 0f) return
    val reach = hypot(box.width(), box.height()) / 2
    // Made round, and then stretched to the picture's shape.
    val shader = RadialGradient(0f, 0f, 1f, intArrayOf(0, 0, ((strength * 215).toInt() shl 24)), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
    shader.setLocalMatrix(
        Matrix().apply {
            val long = maxOf(box.width(), box.height())
            setScale(reach * box.width() / long * 1.15f, reach * box.height() / long * 1.15f)
            postTranslate(box.centerX(), box.centerY())
        },
    )
    canvas.drawRect(box, Paint().apply { this.shader = shader; xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP); isDither = true })
}
