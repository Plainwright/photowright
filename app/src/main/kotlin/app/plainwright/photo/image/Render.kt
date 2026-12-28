package app.plainwright.photo.image

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import app.plainwright.photo.model.Box
import app.plainwright.photo.model.Cut
import app.plainwright.photo.model.Edit
import app.plainwright.photo.model.Face
import app.plainwright.photo.model.Fit
import app.plainwright.photo.model.Heal
import app.plainwright.photo.model.Page
import app.plainwright.photo.model.Shape
import app.plainwright.photo.model.Tone
import app.plainwright.photo.model.Words
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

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

/**
 * Takes [heals] away from [screen], and in the same way from [whole], the same photo at its own size: in place, the first one first. False when
 * there was nothing to fill one of them with.
 */
fun heal(screen: Bitmap, whole: Bitmap?, heals: List<Heal>): Boolean {
    var all = true
    var at = 0
    while (at < heals.size) {
        val end = (at until heals.size).firstOrNull { heals[it].moved != heals[at].moved } ?: heals.size
        val some = heals.subList(at, end)
        if (some[0].moved) for (photo in listOfNotNull(screen, whole)) patch(photo, some)
        else Pixels.of(screen).use { small ->
            val big = whole?.let(Pixels::of)
            some.forEach { all = small.remove(it, big) && all }
            small.into(screen)
            big?.use { it.into(whole) }
        }
        at = end
    }
    return all
}

private fun patch(photo: Bitmap, heals: List<Heal>) {
    val long = max(photo.width, photo.height).toFloat()
    for (h in heals) {
        val xs = FloatArray(h.spots.size) { h.spots[it].x * long }
        val ys = FloatArray(h.spots.size) { h.spots[it].y * long }
        val r = max(h.radius * long, 1.5f)
        val out = r * 1.4f + 3
        val left = max((xs.min() - out).toInt(), 0)
        val top = max((ys.min() - out).toInt(), 0)
        val w = min((xs.max() + out).toInt() + 1, photo.width) - left
        val high = min((ys.max() + out).toInt() + 1, photo.height) - top
        if (w <= 0 || high <= 0) continue
        val target = Piece(left, top, w, high, IntArray(w * high).also { photo.getPixels(it, 0, w, left, top, w, high) })
        val dx = (h.dx * long).roundToInt()
        val dy = (h.dy * long).roundToInt()
        // Past the edge of the photo, its last row or column goes on.
        val row = IntArray(photo.width)
        val from = IntArray(w * high)
        for (y in 0 until high) {
            photo.getPixels(row, 0, photo.width, 0, (top + y + dy).coerceIn(0, photo.height - 1), photo.width, 1)
            for (x in 0 until w) from[y * w + x] = row[(left + x + dx).coerceIn(0, photo.width - 1)]
        }
        patch(target, Piece(left + dx, top + dy, w, high, from), xs, ys, r)
        photo.setPixels(target.pixels, 0, w, left, top, w, high)
    }
}

/** The finished picture, at the photo's own size: cropping and turning don't move a single pixel, only tilting blends them. [photo] has its heals and its background already. */
fun render(photo: Bitmap, edit: Edit): Bitmap {
    if (edit.copy(heals = emptyList(), cut = Cut()).untouched) return photo
    val (width, height) = edit.size(photo.width, photo.height)
    val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888, photo.hasAlpha() && edit.border.none)
    draw(Canvas(out), photo, edit, RectF(0f, 0f, width.toFloat(), height.toFloat()), exact = true)
    return out
}

/**
 * Draws the finished picture into [area], border and text included. The screen and the saved copy both come from here. With [exact], [area] is
 * as large as the picture itself, and its pixels are kept as they are.
 */
fun draw(canvas: Canvas, photo: Bitmap, edit: Edit, area: RectF, exact: Boolean = false) {
    val (left, top, w, h) = edit.shape.pixels(photo.width, photo.height)
    val (wide, _, x, y) = edit.border.around(w, h)
    val scale = area.width() / wide
    val box = RectF(area.left + x * scale, area.top + y * scale, area.left + (x + w) * scale, area.top + (y + h) * scale)
    if (!edit.border.none) canvas.drawRect(area, Paint().apply { color = edit.border.colour })
    // A layer of its own, so that the vignette darkens the photo and nothing behind it.
    val layer = !exact || !edit.border.none
    if (layer) canvas.saveLayer(box, null)
    val matrix = edit.shape.matrix(photo.width, photo.height).apply {
        postTranslate(-left.toFloat(), -top.toFloat())
        if (scale != 1f) postScale(scale, scale)
        postTranslate(box.left, box.top)
    }
    canvas.drawBitmap(photo, matrix, paint(edit.tone, smooth = edit.shape.tilt != 0f || !exact))
    vignette(canvas, box, edit.tone.vignette)
    if (edit.border.round > 0) {
        val radius = edit.border.radius(box.width(), box.height())
        val corners = Path().apply { addRect(box, Path.Direction.CW); addRoundRect(box, radius, radius, Path.Direction.CW); fillType = Path.FillType.EVEN_ODD }
        canvas.drawPath(corners, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = edit.border.colour })
    }
    if (layer) canvas.restore()
    edit.words.forEach { words(canvas, it, box) }
}

/** How large [w] is on a picture that lies in [box]: half its width and half its height. */
fun reach(w: Words, box: RectF): Pair<Float, Float> = layout(w, box).let { l -> (l.wide() / 2 + pad(w, box)) to (l.height / 2f + pad(w, box) / 2) }

private fun pad(w: Words, box: RectF) = w.size * min(box.width(), box.height()) * 0.3f

private fun StaticLayout.wide(): Float = (0 until lineCount).maxOfOrNull { getLineWidth(it) } ?: 0f

private fun layout(w: Words, box: RectF): StaticLayout {
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
        textSize = max(w.size * min(box.width(), box.height()), 1f)
        color = if (w.plate) (if (Color.luminance(w.colour) > 0.4f) 0xFF15130F.toInt() else Color.WHITE) else w.colour
        typeface = Typeface.create(typeface(w.face), if (w.bold) Typeface.BOLD else Typeface.NORMAL)
        // Light letters on a light sky stay readable.
        if (!w.plate) setShadowLayer(textSize * 0.08f, 0f, textSize * 0.03f, if (Color.luminance(w.colour) > 0.4f) 0x80000000.toInt() else 0x59FFFFFF)
    }
    return StaticLayout.Builder.obtain(w.text, 0, w.text.length, paint, max((box.width() * 0.94f).roundToInt(), 1)).setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false).build()
}

/** The phone's own letters. */
fun typeface(face: Face): Typeface = Typeface.create(
    when (face) {
        Face.PLAIN -> "sans-serif"
        Face.SERIF -> "serif"
        Face.NARROW -> "sans-serif-condensed"
        Face.MONO -> "monospace"
        Face.CASUAL -> "casual"
        Face.SCRIPT -> "cursive"
    },
    Typeface.NORMAL,
)

private fun words(canvas: Canvas, w: Words, box: RectF) {
    val layout = layout(w, box)
    canvas.save()
    canvas.translate(box.left + w.x * box.width(), box.top + w.y * box.height())
    canvas.rotate(w.angle)
    if (w.plate) {
        val (x, y) = reach(w, box)
        canvas.drawRoundRect(-x, -y, x, y, pad(w, box) * 0.6f, pad(w, box) * 0.6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = w.colour })
    }
    canvas.translate(-layout.width / 2f, -layout.height / 2f)
    layout.draw(canvas)
    canvas.restore()
}

/** Draws a collage into [area]. [photos] may miss some that are still being read. */
fun collage(canvas: Canvas, page: Page, cells: List<Box>, photos: List<Bitmap?>, fits: List<Fit>, area: RectF) {
    canvas.drawRect(area, Paint().apply { color = page.colour })
    val gap = min(area.width(), area.height()) * page.gap / 100f * 0.06f
    cells.forEachIndexed { i, cell ->
        val box = cell(cell, area, gap)
        val photo = photos.getOrNull(i) ?: return@forEachIndexed canvas.drawRect(box, Paint().apply { color = 0x33808080 })
        val (x, y, w, h) = fits[i].place(photo.width.toFloat() / photo.height, box.width(), box.height())
        val round = min(box.width(), box.height()) * page.round / 100f * 0.5f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply { setScale(w / photo.width, h / photo.height); postTranslate(box.left + x, box.top + y) })
            }
        }
        canvas.drawRoundRect(box, round, round, paint)
    }
}

/** Where a cell lies in [area], with half a [gap] taken off on every side, and a whole one along the edge of the page. */
fun cell(cell: Box, area: RectF, gap: Float): RectF {
    val w = area.width() - gap
    val h = area.height() - gap
    return RectF(area.left + cell.left * w + gap, area.top + cell.top * h + gap, area.left + cell.right * w, area.top + cell.bottom * h)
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
