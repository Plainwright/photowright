package app.plainwright.photo.image

import android.graphics.Bitmap
import app.plainwright.photo.model.Behind
import app.plainwright.photo.model.Cut
import app.plainwright.photo.model.Heal
import app.plainwright.photo.model.Sweep
import java.io.IOException
import kotlin.math.min

/**
 * The part written in Rust: see rust/src/android.rs. Numbers of type Long stand for something it holds; 0 means it couldn't be made. [Pixels]
 * and [Matte] look after them, so nothing else should call this.
 */
internal object Engine {
    init {
        System.loadLibrary("photowright")
    }

    @JvmStatic external fun blank(width: Int, height: Int): Long
    @JvmStatic external fun fill(photo: Long, from: IntArray, top: Int, rows: Int): Boolean
    @JvmStatic external fun read(photo: Long, to: IntArray, top: Int, rows: Int): Boolean

    /** Fills in what lies within [radius] of a line, in [screen] and in the same way in [whole], unless that is 0. */
    @JvmStatic external fun remove(screen: Long, whole: Long, spots: FloatArray, radius: Float): Boolean
    @JvmStatic external fun cut(photo: Long, strokes: FloatArray): Long
    @JvmStatic external fun put(photo: Long, matte: Long, kind: Int, much: Float, colour: Int): Boolean
    @JvmStatic external fun freePhoto(photo: Long)
    @JvmStatic external fun freeMatte(matte: Long)
}

/** Something the engine holds. It is let go of by [close], or when nothing leads here any more, but never while it is being used. */
internal abstract class Native(private var at: Long, private val free: (Long) -> Unit) : AutoCloseable {
    init {
        if (at == 0L) throw IOException("Not enough memory for this photo")
    }

    @Synchronized fun <T> hold(block: (Long) -> T): T {
        check(at != 0L) { "Already let go of" }
        return block(at)
    }

    @Synchronized override fun close() {
        if (at != 0L) free(at)
        at = 0
    }

    protected fun finalize() = close()
}

/** What was cut out of a photo, and how much of each pixel belongs to it. */
internal class Matte(at: Long) : Native(at, Engine::freeMatte)

/** A photo's pixels, where the engine can change them. */
internal class Pixels(private val width: Int, private val height: Int) : Native(Engine.blank(width, height), Engine::freePhoto) {
    fun fill(from: IntArray, top: Int = 0, rows: Int = height) = hold { Engine.fill(it, from, top, rows) }

    fun read(to: IntArray, top: Int = 0, rows: Int = height) = hold { Engine.read(it, to, top, rows) }

    /** Takes [heal] away here and in [whole], the same photo at its own size. False when nothing fits in its place. */
    fun remove(heal: Heal, whole: Pixels?): Boolean {
        val spots = heal.spots.flatMap { listOf(it.x, it.y) }.toFloatArray()
        return hold { screen -> if (whole == null) Engine.remove(screen, 0, spots, heal.radius) else whole.hold { Engine.remove(screen, it, spots, heal.radius) } }
    }

    /** Null when the strokes don't say what stays. */
    fun cut(strokes: List<Sweep>): Matte? {
        val numbers = strokes.flatMap { s -> listOf(if (s.keep) 1f else 0f, s.radius, s.spots.size.toFloat()) + s.spots.flatMap { listOf(it.x, it.y) } }.toFloatArray()
        return hold { Engine.cut(it, numbers) }.takeIf { it != 0L }?.let(::Matte)
    }

    /** Puts what [cut] says behind [matte], or with [dim] only darkens it, to show what is out. */
    fun put(matte: Matte, cut: Cut, dim: Boolean = false) {
        hold { p -> matte.hold { m -> Engine.put(p, m, if (dim) Behind.entries.size else cut.behind.ordinal, cut.much / 100f, cut.colour) } }
    }

    /** Writes all of it into [picture], which is as large. */
    fun into(picture: Bitmap) = strips(picture) { rows, top, n -> read(rows, top, n); picture.setPixels(rows, 0, width, 0, top, width, n) }

    companion object {
        fun of(picture: Bitmap) = Pixels(picture.width, picture.height).also { to -> strips(picture) { rows, top, n -> picture.getPixels(rows, 0, picture.width, 0, top, picture.width, n); to.fill(rows, top, n) } }

        /** Some rows at a time, so a big photo isn't in memory once more. */
        private fun strips(picture: Bitmap, each: (rows: IntArray, top: Int, n: Int) -> Unit) {
            val rows = IntArray(picture.width * min(picture.height, STRIP))
            for (top in 0 until picture.height step STRIP) each(rows, top, min(STRIP, picture.height - top))
        }

        private const val STRIP = 512
    }
}

/** Finds what the strokes of [cut] lie on in [screen], and puts something behind it there or in [on], the same photo at another size. */
internal fun cutOut(matte: Matte, cut: Cut, on: Bitmap, dim: Boolean = false) {
    Pixels.of(on).use { p ->
        p.put(matte, cut, dim)
        if (cut.behind == Behind.NOTHING && !dim) on.setHasAlpha(true)
        p.into(on)
    }
}
