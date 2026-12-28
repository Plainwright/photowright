package app.plainwright.photo.model

import kotlin.math.max

/** How the photos of a collage share the page: rows, or columns if [across] is off, each with its number of photos and its weight. */
data class Grid(val across: Boolean, val lines: List<Pair<Int, Float>>) {
    /** Where each photo goes, as shares of the page. */
    fun cells(): List<Box> {
        val whole = lines.sumOf { it.second.toDouble() }.toFloat()
        var from = 0f
        return lines.flatMap { (n, weight) ->
            val to = from + weight / whole
            val line = (0 until n).map { i -> if (across) Box(i / n.toFloat(), from, (i + 1) / n.toFloat(), to) else Box(from, i / n.toFloat(), to, (i + 1) / n.toFloat()) }
            from = to
            line
        }
    }
}

const val MOST_PHOTOS = 9

private fun rows(vararg n: Int) = Grid(true, n.map { it to 1f })
private fun columns(vararg n: Int) = Grid(false, n.map { it to 1f })

/** The grids for [n] photos, the plainest first. */
fun grids(n: Int): List<Grid> = when (n) {
    2 -> listOf(columns(1, 1), rows(1, 1), Grid(false, listOf(1 to 2f, 1 to 1f)), Grid(true, listOf(1 to 1f, 1 to 2f)))
    3 -> listOf(Grid(true, listOf(1 to 1.4f, 2 to 1f)), Grid(false, listOf(1 to 1.4f, 2 to 1f)), columns(1, 1, 1), rows(1, 1, 1), Grid(true, listOf(2 to 1f, 1 to 1.4f)))
    4 -> listOf(rows(2, 2), Grid(true, listOf(1 to 2f, 3 to 1f)), Grid(false, listOf(1 to 2f, 3 to 1f)), columns(1, 2, 1), rows(1, 1, 1, 1))
    5 -> listOf(Grid(true, listOf(2 to 1.4f, 3 to 1f)), Grid(true, listOf(3 to 1f, 2 to 1.4f)), columns(2, 3), Grid(false, listOf(1 to 1.5f, 2 to 1f, 2 to 1f)), rows(2, 1, 2))
    6 -> listOf(rows(2, 2, 2), rows(3, 3), Grid(true, listOf(1 to 2f, 2 to 1f, 3 to 1f)), columns(1, 2, 3))
    7 -> listOf(rows(2, 3, 2), rows(3, 1, 3), columns(2, 3, 2), rows(1, 3, 3))
    8 -> listOf(rows(3, 2, 3), rows(2, 2, 2, 2), rows(4, 4), columns(3, 2, 3))
    else -> listOf(rows(3, 3, 3), rows(2, 3, 4), rows(4, 1, 4), columns(3, 3, 3))
}

/** How a photo lies in its cell: always filling it, [zoom] times as large as it must be, and moved by [x] and [y] from -1 to 1 of what sticks out. */
data class Fit(val zoom: Float = 1f, val x: Float = 0f, val y: Float = 0f) {
    /** Where a photo of [ratio], width over height, goes when its cell is [w] by [h]: left, top, width and height, seen from the cell's corner. */
    fun place(ratio: Float, w: Float, h: Float): FloatArray {
        val scale = max(w / ratio, h) * zoom
        val pw = scale * ratio
        return floatArrayOf((w - pw) / 2 * (1 - x), (h - scale) / 2 * (1 - y), pw, scale)
    }

    /** After a finger moved the photo by [dx] and [dy], and two of them made it [by] times larger. */
    fun moved(ratio: Float, w: Float, h: Float, dx: Float, dy: Float, by: Float): Fit {
        val z = (zoom * by).coerceIn(1f, 5f)
        val (_, _, pw, ph) = Fit(z).place(ratio, w, h)
        fun shift(now: Float, d: Float, out: Float) = if (out < 0.5f) 0f else (now + 2 * d / out).coerceIn(-1f, 1f)
        return Fit(z, shift(x, dx, pw - w), shift(y, dy, ph - h))
    }
}

/** The page of a collage: its [ratio], the space between the photos and how round they are, from 0 to 100, and what shows between them. */
data class Page(val ratio: Float = 1f, val grid: Int = 0, val gap: Int = 20, val round: Int = 0, val colour: Int = -1)

/** A whole collage: its page, and in the order of its cells which photo is there and how it lies. */
data class Layout(val page: Page, val photos: List<Pair<Int, Fit>>)

fun writeLayout(layout: Layout): String = with(layout.page) { "page " + listOf(ratio, grid, gap, round, colour).joinToString(",") } +
    layout.photos.joinToString("") { (i, f) -> "\n" + listOf(i, f.zoom, f.x, f.y).joinToString(",") }

/** Null when it isn't one. */
fun readLayout(text: String): Layout? = runCatching {
    val lines = text.trim().lines()
    val p = lines[0].removePrefix("page ").split(',')
    val photos = lines.drop(1).map { line -> line.split(',').let { it[0].toInt() to Fit(it[1].toFloat(), it[2].toFloat(), it[3].toFloat()) } }
    if (photos.size !in 2..MOST_PHOTOS || photos.map { it.first }.sorted() != photos.indices.toList()) null
    else Layout(Page(p[0].toFloat(), p[1].toInt().coerceIn(grids(photos.size).indices), p[2].toInt(), p[3].toInt(), p[4].toInt()), photos)
}.getOrNull()
