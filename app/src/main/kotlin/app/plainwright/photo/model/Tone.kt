package app.plainwright.photo.model

import kotlin.math.max

/** One slider for how the whole photo looks, from [least] to 100. */
enum class Knob(val least: Int = -100) { BRIGHTNESS, CONTRAST, COLOUR, WARMTH, FADE(0), VIGNETTE(0) }

/** A ready-made look. Each is a table like the ones below, so it costs nothing to draw. */
enum class Filter(internal val table: FloatArray?) {
    NONE(null),
    VIVID(colour(1.35f) then contrast(1.1f)),
    BRIGHT(contrast(0.95f) then lift(14f) then colour(1.12f)),
    WARM(gains(1.08f, 1.01f, 0.88f) then colour(1.08f)),
    COOL(gains(0.92f, 1f, 1.1f) then colour(0.95f)),
    FILM(colour(0.85f) then contrast(1.12f) then gains(1.04f, 1f, 0.94f) then fade(0.12f)),
    FADED(colour(0.7f) then fade(0.28f)),
    ROSE(gains(1.07f, 0.97f, 1.02f) then lift(6f) then colour(0.95f)),
    GREY(colour(0f)),
    NOIR(colour(0f) then contrast(1.4f) then lift(-8f)),
    SEPIA(colour(0f) then gains(1.08f, 0.96f, 0.78f) then contrast(0.95f)),
}

/** The filter, how strong it is from 0 to 100, and where the sliders stand. */
@ConsistentCopyVisibility
data class Tone private constructor(val filter: Filter, val strength: Int, private val values: Map<Knob, Int>) {
    constructor() : this(Filter.NONE, 100, emptyMap())

    operator fun get(knob: Knob): Int = values[knob] ?: 0

    fun with(knob: Knob, value: Int): Tone = value.coerceIn(knob.least, 100).let { copy(values = if (it == 0) values - knob else values + (knob to it)) }

    /** Another filter starts at full strength. */
    fun with(filter: Filter): Tone = if (filter == this.filter) this else copy(filter = filter, strength = 100)

    fun strong(strength: Int): Tone = copy(strength = strength.coerceIn(0, 100))

    val plain: Tone get() = Tone(filter, strength, emptyMap())
    val untouched: Boolean get() = filter == Filter.NONE && values.isEmpty()
    val vignette: Float get() = this[Knob.VIGNETTE] / 100f

    /**
     * Everything but the vignette as one table: four rows, for red, green, blue and what shows through, each with how much of the
     * old red, green, blue and see-through goes in and what is added, on a scale to 255. Null when there is nothing to do.
     */
    fun table(): FloatArray? {
        val f = filter.table?.let { mix(SAME, it, strength / 100f) }
        if (f == null && Knob.entries.all { it == Knob.VIGNETTE || this[it] == 0 }) return null
        val warm = this[Knob.WARMTH] / 100f
        val c = this[Knob.CONTRAST] / 100f
        val s = this[Knob.COLOUR] / 100f
        return (f ?: SAME) then
            gains(1 + warm * 0.18f, 1f, 1 - warm * 0.22f) then
            colour(max(1 + if (s > 0) s * 0.9f else s, 0f)) then
            contrast(if (c > 0) 1 + c * 0.8f else 1 + c * 0.6f) then
            lift(this[Knob.BRIGHTNESS] * 0.7f) then
            fade(this[Knob.FADE] / 100f * 0.35f)
    }

    fun pack(): IntArray = intArrayOf(filter.ordinal, strength) + IntArray(Knob.entries.size) { this[Knob.entries[it]] }

    companion object {
        fun unpack(a: IntArray): Tone {
            val start = Tone().with(Filter.entries.getOrElse(a.getOrElse(0) { 0 }) { Filter.NONE }).strong(a.getOrElse(1) { 100 })
            return Knob.entries.foldIndexed(start) { i, t, knob -> t.with(knob, a.getOrElse(i + 2) { 0 }) }
        }
    }
}

/** Everything done to a photo. */
data class Edit(val shape: Shape = Shape(), val tone: Tone = Tone()) {
    val untouched: Boolean get() = shape.untouched && tone.untouched
}

/** What a table makes of one colour, for the tests: red, green and blue from 0 to 255. */
internal fun FloatArray.on(r: Float, g: Float, b: Float): List<Float> = (0..2).map { (this[it * 5] * r + this[it * 5 + 1] * g + this[it * 5 + 2] * b + this[it * 5 + 4]).coerceIn(0f, 255f) }

private val SAME = floatArrayOf(1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)

private fun gains(r: Float, g: Float, b: Float) = floatArrayOf(r, 0f, 0f, 0f, 0f, 0f, g, 0f, 0f, 0f, 0f, 0f, b, 0f, 0f, 0f, 0f, 0f, 1f, 0f)

private fun lift(by: Float) = SAME.copyOf().also { it[4] = by; it[9] = by; it[14] = by }

/** Around middle grey, which stays. */
private fun contrast(by: Float) = gains(by, by, by).also { it[4] = 127.5f * (1 - by); it[9] = it[4]; it[14] = it[4] }

/** 0 is grey, 1 as it was. How light a colour is stays. */
private fun colour(by: Float): FloatArray {
    val r = 0.2126f * (1 - by)
    val g = 0.7152f * (1 - by)
    val b = 0.0722f * (1 - by)
    return floatArrayOf(r + by, g, b, 0f, 0f, r, g + by, b, 0f, 0f, r, g, b + by, 0f, 0f, 0f, 0f, 0f, 1f, 0f)
}

/** Black turns grey and white a little less white, as on an old print. */
private fun fade(by: Float) = gains(1 - by, 1 - by, 1 - by).also { it[4] = by * 170; it[9] = by * 165; it[14] = by * 160 }

private fun mix(a: FloatArray, b: FloatArray, share: Float) = FloatArray(20) { a[it] + (b[it] - a[it]) * share }

/** This table first, and [next] on what comes out. */
internal infix fun FloatArray.then(next: FloatArray) = FloatArray(20) { i ->
    val row = i / 5 * 5
    val column = i % 5
    (0..3).sumOf { (next[row + it] * this[it * 5 + column]).toDouble() }.toFloat() + if (column == 4) next[row + 4] else 0f
}
