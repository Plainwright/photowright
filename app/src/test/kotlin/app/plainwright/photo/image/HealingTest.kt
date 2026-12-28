package app.plainwright.photo.image

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.random.Random

class HealingTest {
    private val w = 200
    private val h = 160
    private fun rgb(r: Int, g: Int, b: Int) = 0xFF shl 24 or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

    private fun read(p: IntArray): (Int, Int, Int, Int) -> IntArray = { l, t, ww, hh -> IntArray(ww * hh) { p[(t + it / ww) * w + l + it % ww] } }

    private fun healed(p: IntArray, xs: FloatArray, ys: FloatArray, r: Float): IntArray {
        val by = match(w, h, xs, ys, r, read(p))
        assertNotNull(by)
        val out = p.copyOf()
        val from = IntArray(w * h) { p[(it / w + by!!.second.roundToInt()).coerceIn(0, h - 1) * w + (it % w + by.first.roundToInt()).coerceIn(0, w - 1)] }
        patch(Piece(0, 0, w, h, out), Piece(0, 0, w, h, from), xs, ys, r)
        return out
    }

    /** A sky that gets lighter downwards, with a black spot on it: afterwards the spot is gone, and everything else is as it was. */
    @Test fun aSpotOnASkyGoesAway() {
        val sky = IntArray(w * h) { rgb(60 + it / w / 2, 110 + it / w / 2, 200) }
        val spotted = sky.copyOf()
        for (y in 0 until h) for (x in 0 until w) if (hypot(x - 90f, y - 70f) < 6) spotted[y * w + x] = rgb(10, 10, 10)
        val out = healed(spotted, floatArrayOf(90.5f), floatArrayOf(70.5f), 9f)
        assertTrue(same(sky, out, 3))
        for (i in out.indices) if (hypot(i % w - 90f, i / w - 70f) > 10) assertEquals(sky[i], out[i])
    }

    /** A wire across a noisy wall: the noise goes on where the wire was. */
    @Test fun aWireKeepsTheGrain() {
        val random = Random(4)
        val wall = IntArray(w * h) { val n = random.nextInt(-14, 15); rgb(150 + n, 140 + n, 120 + n) }
        val wired = wall.copyOf()
        for (x in 0 until w) for (y in 78..81) wired[y * w + x] = rgb(20, 20, 20)
        val out = healed(wired, floatArrayOf(20f, 100f, 180f), floatArrayOf(80f, 80f, 80f), 5f)
        val line = (30 until 170).map { out[80 * w + it] shr 8 and 255 }
        assertEquals(140.0, line.average(), 6.0)
        assertTrue(line.max() - line.min() > 12)
    }

    @Test fun doesNotCopyAnotherSpot() {
        val p = IntArray(w * h) { rgb(180, 170, 160) }
        for ((cx, cy) in listOf(100 to 80, 125 to 80, 75 to 80, 100 to 55)) for (y in 0 until h) for (x in 0 until w) if (hypot((x - cx).toFloat(), (y - cy).toFloat()) < 5) p[y * w + x] = rgb(60, 40, 30)
        val out = healed(p, floatArrayOf(100.5f), floatArrayOf(80.5f), 8f)
        for (y in 74..86) for (x in 94..106) assertTrue((out[y * w + x] shr 16 and 255) > 170)
    }

    /** A spot on the grass with a dark door just above it: the grass stays as green as it was right up to the door. */
    @Test fun doesNotSmearWhatIsNextToIt() {
        val lawn = IntArray(w * h) { if (it / w < 70 && it % w in 90..104) rgb(30, 20, 16) else rgb(50, 66, 50) }
        val spotted = lawn.copyOf()
        for (y in 0 until h) for (x in 0 until w) if (hypot(x - 97f, y - 84f) < 5) spotted[y * w + x] = rgb(200, 190, 60)
        val out = healed(spotted, floatArrayOf(97.5f), floatArrayOf(84.5f), 13f)
        for (y in 72..97) for (x in 84..110) if (hypot(x - 97f, y - 84f) < 12) assertTrue("$x $y ${out[y * w + x] shr 8 and 255}", kotlin.math.abs((out[y * w + x] shr 8 and 255) - 66) <= 6)
    }

    @Test fun nothingFitsWhenAllIsPainted() {
        assertNull(match(w, h, floatArrayOf(100f), floatArrayOf(80f), 150f, read(IntArray(w * h))))
    }
}
