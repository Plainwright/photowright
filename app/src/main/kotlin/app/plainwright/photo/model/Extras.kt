package app.plainwright.photo.model

import java.net.URLDecoder
import java.net.URLEncoder
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Something painted over, as wide as twice [radius]. What was behind it is filled in. Up to version 0.1.0 a piece of the photo covered it instead,
 * and [dx] and [dy] are how far away that lies.
 */
data class Heal(val spots: List<Spot>, val radius: Float, val dx: Float = 0f, val dy: Float = 0f) {
    val moved: Boolean get() = dx != 0f || dy != 0f
}

/** A stroke over what is cut out, or over what doesn't belong to it. */
data class Sweep(val spots: List<Spot>, val radius: Float, val keep: Boolean)

/** What is behind what was cut out. */
enum class Behind { NOTHING, BLUR, COLOUR, GREY }

/** A person or thing cut out by [strokes], none when nothing is, and what is [behind]: blurred by [much], or all of one [colour]. */
data class Cut(val strokes: List<Sweep> = emptyList(), val behind: Behind = Behind.NOTHING, val much: Int = 50, val colour: Int = -1) {
    val none: Boolean get() = strokes.none { it.keep }
}

/** The kinds of letters every phone has. */
enum class Face { PLAIN, SERIF, NARROW, MONO, CASUAL, SCRIPT }

/**
 * Text on the picture. [x] and [y] are where its middle is, as shares of the picture, and [size] is the height of its letters as a share of
 * the shorter side. With [plate], it stands on a box of its colour and the letters turn black or white.
 */
data class Words(
    val id: Int, val text: String, val x: Float = 0.5f, val y: Float = 0.5f, val size: Float = 0.1f, val angle: Float = 0f,
    val colour: Int = -1, val face: Face = Face.PLAIN, val bold: Boolean = true, val plate: Boolean = false,
)

/** What goes around the picture: [width] and [round] from 0 to 100. [square] fills it up to a square, for places that cut everything else. */
data class Border(val width: Int = 0, val colour: Int = -1, val round: Int = 0, val square: Boolean = false) {
    val none: Boolean get() = width == 0 && round == 0 && !square

    /** How large a [w] by [h] picture gets with it, and where the picture lies on that: width, height, left, top. */
    fun around(w: Int, h: Int): IntArray {
        val edge = (min(w, h) * width / 100f * 0.16f).roundToInt()
        val wide = w + 2 * edge
        val high = h + 2 * edge
        val long = max(wide, high)
        return if (square) intArrayOf(long, long, (long - w) / 2, (long - h) / 2) else intArrayOf(wide, high, edge, edge)
    }

    /** How round the corners are, for a [w] by [h] picture. */
    fun radius(w: Float, h: Float): Float = min(w, h) * round / 100f * 0.25f
}

/** Everything done to a photo. */
data class Edit(
    val shape: Shape = Shape(), val tone: Tone = Tone(), val heals: List<Heal> = emptyList(), val words: List<Words> = emptyList(), val border: Border = Border(),
    val cut: Cut = Cut(),
) {
    val untouched: Boolean get() = shape.untouched && tone.untouched && heals.isEmpty() && words.isEmpty() && border.none && cut == Cut()

    /** How large the finished picture is: width, height, and where the photo lies on it. */
    fun size(width: Int, height: Int): IntArray = shape.pixels(width, height).let { (_, _, w, h) -> border.around(w, h) }
}

private fun num(v: Float) = (v * 10000).roundToInt().toString()

/** All of an edit as text: its shape, its tone and the rest, a line for each. */
fun writeEdit(edit: Edit): String = with(edit.shape) {
    "s " + listOf(turns, if (mirrored) 1 else 0, tilt, crop.left, crop.top, crop.right, crop.bottom, ratio ?: "-").joinToString(",") + "\n"
} + "t " + edit.tone.pack().joinToString(",") + "\n" + writeExtras(edit)

/** Leaves out what it can't read, so that a photo always opens. */
fun readEdit(text: String): Edit {
    val start = text.lines().fold(Edit()) { e, line ->
        runCatching {
            val v = line.drop(2).split(',')
            when (line.take(2)) {
                "s " -> e.copy(shape = Shape(v[0].toInt(), v[1] == "1", v[2].toFloat(), Box(v[3].toFloat(), v[4].toFloat(), v[5].toFloat(), v[6].toFloat()), v[7].toFloatOrNull()))
                "t " -> e.copy(tone = Tone.unpack(v.map(String::toInt).toIntArray()))
                else -> e
            }
        }.getOrDefault(e)
    }
    return readExtras(text, start)
}

/** The parts of an edit that aren't its shape or tone as text. */
fun writeExtras(edit: Edit): String = buildString {
    edit.heals.forEach { h -> append("h ").append(listOf(h.radius, h.dx, h.dy).plus(h.spots.flatMap { listOf(it.x, it.y) }).joinToString(",", transform = ::num)).append('\n') }
    edit.words.forEach { w ->
        append("w ").append(listOf(w.id, w.colour, w.face.ordinal, if (w.bold) 1 else 0, if (w.plate) 1 else 0).joinToString(",")).append(' ')
        append(listOf(w.x, w.y, w.size, w.angle / 100).joinToString(",", transform = ::num)).append(' ').append(URLEncoder.encode(w.text, "UTF-8")).append('\n')
    }
    edit.cut.let { c ->
        if (c != Cut()) append("c ").append(listOf(c.behind.ordinal, c.much, c.colour).joinToString(",")).append(' ')
            .append(c.strokes.joinToString("/") { s -> (if (s.keep) "+" else "-") + (listOf(s.radius) + s.spots.flatMap { listOf(it.x, it.y) }).joinToString(",", transform = ::num) }).append('\n')
    }
    edit.border.let { b -> if (!b.none) append("b ").append(listOf(b.width, b.colour, b.round, if (b.square) 1 else 0).joinToString(",")).append('\n') }
}

/** Puts them on [edit] again, and leaves out what it can't read. */
fun readExtras(text: String, edit: Edit): Edit = text.lines().fold(edit) { e, line ->
    runCatching {
        val p = line.split(' ')
        val v = p[1].split(',').map(String::toInt)
        when (p[0]) {
            "h" -> v.map { it / 10000f }.let { n -> e.copy(heals = e.heals + Heal(n.drop(3).chunked(2).map { Spot(it[0], it[1]) }, n[0], n[1], n[2])) }
            "w" -> p[2].split(',').map { it.toInt() / 10000f }.let { n ->
                e.copy(words = e.words + Words(v[0], URLDecoder.decode(p[3], "UTF-8"), n[0], n[1], n[2], n[3] * 100, v[1], Face.entries[v[2]], v[3] == 1, v[4] == 1))
            }
            "c" -> e.copy(
                cut = Cut(
                    p[2].split('/').filter(String::isNotEmpty).map { s -> s.drop(1).split(',').map { it.toInt() / 10000f }.let { n -> Sweep(n.drop(1).chunked(2).map { Spot(it[0], it[1]) }, n[0], s[0] == '+') } },
                    Behind.entries[v[0]], v[1], v[2],
                ),
            )
            "b" -> e.copy(border = Border(v[0], v[1], v[2], v[3] == 1))
            else -> e
        }
    }.getOrDefault(e)
}
