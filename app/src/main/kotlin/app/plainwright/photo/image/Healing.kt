package app.plainwright.photo.image

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlinx.coroutines.flow.map

/** A piece of a picture as plain numbers: [width] by [height] pixels whose top left one is at [left], [top] of the whole. */
internal class Piece(val left: Int, val top: Int, val width: Int, val height: Int, val pixels: IntArray)

/**
 * How far each pixel of a piece is from a line through [xs] and [ys], given in pixels of the whole picture. Further than [reach] isn't
 * worked out and counts as very far.
 */
internal fun distances(left: Int, top: Int, width: Int, height: Int, xs: FloatArray, ys: FloatArray, reach: Float): FloatArray {
    val out = FloatArray(width * height) { Float.MAX_VALUE }
    for (i in 0..max(xs.size - 2, 0)) {
        val ax = xs[i] - left - 0.5f
        val ay = ys[i] - top - 0.5f
        val j = min(i + 1, xs.size - 1)
        val dx = xs[j] - xs[i]
        val dy = ys[j] - ys[i]
        val long = dx * dx + dy * dy
        for (y in max((min(ay, ay + dy) - reach).toInt(), 0)..min(ceil(max(ay, ay + dy) + reach).toInt(), height - 1)) {
            for (x in max((min(ax, ax + dx) - reach).toInt(), 0)..min(ceil(max(ax, ax + dx) + reach).toInt(), width - 1)) {
                val t = if (long == 0f) 0f else (((x - ax) * dx + (y - ay) * dy) / long).coerceIn(0f, 1f)
                val d = hypot(x - ax - t * dx, y - ay - t * dy)
                if (d < out[y * width + x]) out[y * width + x] = d
            }
        }
    }
    return out
}

/**
 * How Heal worked up to version 0.1.0, for photos that were worked on with it. New ones are filled in by the engine.
 *
 * Covers a painted line in [target] with [source], a piece of the same size from somewhere else. The colours of the piece are shifted so
 * that they meet the photo all around the line, and what is in between shifts with them; the texture stays as it is.
 */
internal fun patch(target: Piece, source: Piece, xs: FloatArray, ys: FloatArray, radius: Float) {
    val w = target.width
    val h = target.height
    val outer = radius * 1.18f + 2
    val d = distances(target.left, target.top, w, h, xs, ys, outer + 1)
    // The light just outside, a little of it at a time, so that a single grain doesn't decide.
    val cell = max((radius / 5).toInt(), 1)
    val places = ArrayList<FloatArray>()
    for (cy in 0..(h - 1) / cell) for (cx in 0..(w - 1) / cell) {
        var n = 0
        val sum = FloatArray(3)
        for (y in cy * cell until min((cy + 1) * cell, h)) for (x in cx * cell until min((cx + 1) * cell, w)) {
            val i = y * w + x
            if (d[i] <= radius || d[i] > outer) continue
            val a = target.pixels[i]
            val b = source.pixels[i]
            sum[0] += ((a shr 16 and 255) - (b shr 16 and 255)).toFloat(); sum[1] += ((a shr 8 and 255) - (b shr 8 and 255)).toFloat(); sum[2] += ((a and 255) - (b and 255)).toFloat()
            n++
        }
        if (n > 0) places += floatArrayOf((cx + 0.5f) * cell, (cy + 0.5f) * cell, sum[0] / n, sum[1] / n, sum[2] / n)
    }
    // Where something else begins just outside, such as a door next to the grass, its colour has no business inside: a place that differs much
    // from most of the others counts for almost nothing.
    val trust = FloatArray(places.size) { 1f }
    for (c in 2..4) if (places.isNotEmpty()) {
        val middle = places.map { it[c] }.sorted()[places.size / 2]
        val spread = max(places.map { abs(it[c] - middle) }.sorted()[places.size / 2] * 2.5f, 7f)
        places.forEachIndexed { i, p -> val off = (p[c] - middle) / spread; trust[i] /= (1 + off * off) * (1 + off * off) }
    }
    val gw = (w - 1) / cell + 2
    val gh = (h - 1) / cell + 2
    val shift = Array(3) { FloatArray(gw * gh) }
    if (places.isNotEmpty()) for (gy in 0 until gh) for (gx in 0 until gw) {
        // Only where it will be read.
        val near = d[min(gy * cell, h - 1) * w + min(gx * cell, w - 1)]
        if (near > radius + 2 * cell && near != Float.MAX_VALUE) continue
        var all = 0f
        val sum = FloatArray(3)
        for ((n, p) in places.withIndex()) {
            val x = p[0] - gx * cell
            val y = p[1] - gy * cell
            val q = x * x + y * y + 0.25f * cell * cell
            val weight = trust[n] / (q * sqrt(q))
            all += weight
            for (c in 0..2) sum[c] += p[c + 2] * weight
        }
        for (c in 0..2) shift[c][gy * gw + gx] = sum[c] / all
    }
    for (y in 0 until h) for (x in 0 until w) {
        val i = y * w + x
        if (d[i] >= radius) continue
        val t = ((radius - d[i]) / (radius * 0.25f + 0.5f)).coerceIn(0f, 1f)
        val on = t * t * (3 - 2 * t)
        val gx = x / cell; val gy = y / cell
        val tx = x % cell / cell.toFloat(); val ty = y % cell / cell.toFloat()
        val k = gy * gw + gx
        val a = target.pixels[i]
        val b = source.pixels[i]
        var out = a and (0xFF shl 24)
        for (c in 0..2) {
            val bits = 16 - 8 * c
            val s = shift[c]
            val high = s[k] + (s[k + 1] - s[k]) * tx
            val low = s[k + gw] + (s[k + gw + 1] - s[k + gw]) * tx
            val old = a shr bits and 255
            val new = ((b shr bits and 255) + high + (low - high) * ty).coerceIn(0f, 255f)
            out = out or ((old + (new - old) * on + 0.5f).toInt() shl bits)
        }
        target.pixels[i] = out
    }
}

/** Whether two pieces hold the same, give or take [by]. For the tests. */
internal fun same(a: IntArray, b: IntArray, by: Int): Boolean = a.indices.all { i -> listOf(16, 8, 0).all { abs((a[i] shr it and 255) - (b[i] shr it and 255)) <= by } }
