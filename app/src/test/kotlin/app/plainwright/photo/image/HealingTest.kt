package app.plainwright.photo.image

import app.plainwright.photo.model.Behind
import app.plainwright.photo.model.Cut
import app.plainwright.photo.model.Heal
import app.plainwright.photo.model.Spot
import app.plainwright.photo.model.Sweep
import kotlin.math.hypot
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HealingTest {
    private val w = 200
    private val h = 160
    private fun rgb(r: Int, g: Int, b: Int) = 0xFF shl 24 or (r shl 16) or (g shl 8) or b
    private fun at(x: Float, y: Float) = Spot(x / w, y / w)

    private fun removed(p: IntArray, radius: Float, vararg spots: Spot): IntArray = Pixels(w, h).use { photo ->
        photo.fill(p)
        assertTrue(photo.remove(Heal(spots.toList(), radius / w), null))
        IntArray(p.size).also { photo.read(it) }
    }

    /** On a sky that changes from top to bottom, a spot is gone and nothing else moved. */
    @Test fun aSpotOnASkyGoesAway() {
        val sky = IntArray(w * h) { rgb(60 + it / w / 2, 110 + it / w / 2, 200) }
        val spotted = sky.copyOf()
        for (y in 0 until h) for (x in 0 until w) if (hypot(x - 90f, y - 70f) < 6) spotted[y * w + x] = rgb(10, 10, 10)
        val out = removed(spotted, 9f, at(90.5f, 70.5f))
        assertTrue(same(sky, out, 4))
        for (i in out.indices) if (hypot(i % w - 90f, i / w - 70f) > 10) assertEquals(sky[i], out[i])
    }

    /** A wire across a noisy wall: the noise goes on where the wire was. */
    @Test fun aWireKeepsTheGrain() {
        val random = Random(4)
        val wall = IntArray(w * h) { val n = random.nextInt(-14, 15); rgb(150 + n, 140 + n, 120 + n) }
        val wired = wall.copyOf()
        for (x in 0 until w) for (y in 78..81) wired[y * w + x] = rgb(20, 20, 20)
        val out = removed(wired, 5f, at(20f, 80f), at(180f, 80f))
        val line = (30 until 170).map { out[80 * w + it] shr 8 and 255 }
        assertEquals(140.0, line.average(), 6.0)
        assertTrue(line.max() - line.min() > 5)
    }

    /** The photo at its own size gets the same as the one on the screen. */
    @Test fun bothSizesGetTheSame() {
        val small = IntArray(w * h) { if (hypot(it % w - 90f, it / w - 70f) < 6) rgb(10, 10, 10) else rgb(120, 60 + it % w / 2, 90) }
        val big = IntArray(w * h * 4) { small[it / (2 * w) / 2 * w + it % (2 * w) / 2] }
        Pixels(w, h).use { screen ->
            Pixels(2 * w, 2 * h).use { whole ->
                screen.fill(small)
                whole.fill(big)
                assertTrue(screen.remove(Heal(listOf(at(90.5f, 70.5f)), 9f / w), whole))
                screen.read(small)
                whole.read(big)
            }
        }
        for (y in 60..80) for (x in 80..100) for (s in listOf(16, 8, 0)) assertEquals((small[y * w + x] shr s and 255).toFloat(), (big[4 * y * w + 2 * x] shr s and 255).toFloat(), 6f)
        assertTrue(small[70 * w + 90] shr 16 and 255 > 100)
    }

    @Test fun nothingFitsWhenAllIsPainted() {
        val p = IntArray(w * h) { rgb(1, 2, 3) }
        Pixels(w, h).use { photo ->
            photo.fill(p)
            assertFalse(photo.remove(Heal(listOf(at(100f, 80f)), 1f), null))
            assertArrayEquals(p, IntArray(p.size).also { photo.read(it) })
        }
    }

    /** What was healed with 0.1.0 still looks as it did: a piece from beside it covers the spot. */
    @Test fun oldHealsStillWork() {
        val wall = IntArray(w * h) { rgb(150, 140, 120) }
        val spotted = wall.copyOf()
        for (y in 0 until h) for (x in 0 until w) if (hypot(x - 90f, y - 70f) < 6) spotted[y * w + x] = rgb(10, 10, 10)
        val from = IntArray(w * h) { spotted[it / w * w + (it % w + 40).coerceAtMost(w - 1)] }
        patch(Piece(0, 0, w, h, spotted), Piece(40, 0, w, h, from), floatArrayOf(90.5f), floatArrayOf(70.5f), 9f)
        assertTrue(same(wall, spotted, 2))
    }

    @Test fun aBallIsCutOut() {
        val p = IntArray(w * h) { if (hypot(it % w - 100f, it / w - 80f) < 30) rgb(200, 40, 40) else rgb(40, 120, 50) }
        fun out(cut: Cut) = Pixels(w, h).use { photo ->
            photo.fill(p)
            photo.cut(cut.strokes)?.use { photo.put(it, cut) }
            IntArray(p.size).also { photo.read(it) }
        }
        val keep = listOf(Sweep(listOf(at(90f, 80f), at(110f, 80f)), 5f / w, keep = true))
        val alone = out(Cut(keep))
        assertEquals(255, alone[80 * w + 100] ushr 24)
        assertEquals(0, alone[10 * w + 10])
        val yellow = out(Cut(keep, Behind.COLOUR, colour = rgb(255, 220, 0)))
        assertEquals(rgb(255, 220, 0), yellow[10 * w + 10])
        assertEquals(p[80 * w + 100], yellow[80 * w + 100])
        assertTrue(out(Cut(keep, Behind.GREY))[10 * w + 10].let { (it shr 16 and 255) == (it and 255) })
        Pixels(w, h).use { photo -> assertNull(photo.cut(listOf(keep[0].copy(keep = false)))) }
    }
}
