package app.plainwright.photo.model

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class ShapeTest {
    private fun near(a: Box, b: Box) = assertTrue("$a is not $b", listOf(a.left - b.left, a.top - b.top, a.right - b.right, a.bottom - b.bottom).all { abs(it) < 1e-4 })

    @Test fun fourTurnsAreNone() {
        val s = Shape(tilt = 3f, crop = Box(0.1f, 0.2f, 0.7f, 0.9f), ratio = 1.5f)
        val back = s.turned().turned().turned().turned()
        near(s.crop, back.crop)
        assertEquals(s.turns, back.turns)
        assertEquals(s.ratio!!, back.ratio!!, 1e-5f)
    }

    @Test fun twoFlipsAreNone() {
        val s = Shape(turns = 1, tilt = 3f, crop = Box(0.1f, 0.2f, 0.7f, 0.9f))
        listOf(s.flippedAcross().flippedAcross(), s.flippedDown().flippedDown()).forEach {
            near(s.crop, it.crop)
            assertEquals(s.copy(crop = it.crop), it)
        }
    }

    @Test fun bothFlipsAreHalfATurn() {
        val s = Shape(turns = 1, tilt = 3f, crop = Box(0.1f, 0.2f, 0.7f, 0.9f))
        val both = s.flippedAcross().flippedDown()
        val half = s.turned().turned()
        near(half.crop, both.crop)
        assertEquals(half.copy(crop = both.crop), both)
    }

    @Test fun aTurnSwapsTheSides() {
        assertArrayEquals(intArrayOf(0, 0, 3000, 4000), Shape(turns = 1).pixels(4000, 3000))
        assertArrayEquals(intArrayOf(1000, 750, 2000, 1500), Shape(crop = Box(0.25f, 0.25f, 0.75f, 0.75f)).pixels(4000, 3000))
    }

    /** Every corner of the frame lies inside the tilted photo, and at least one touches its edge. */
    @Test fun tiltingLeavesNoEmptyCorners() {
        for ((w, h) in listOf(4000 to 3000, 3000 to 4000, 1000 to 1000, 5000 to 800)) for (tilt in listOf(0.5f, -7f, 20f, 45f, -45f)) {
            val f = Shape(tilt = tilt).frame(w, h)
            val a = -tilt * PI / 180
            var closest = Double.MAX_VALUE
            for (sx in listOf(-1, 1)) for (sy in listOf(-1, 1)) {
                val x = sx * f.width / 2
                val y = sy * f.height / 2
                val px = abs(x * cos(a) - y * sin(a))
                val py = abs(x * sin(a) + y * cos(a))
                assertTrue("$w x $h at $tilt", px <= w / 2.0 + 1e-6 && py <= h / 2.0 + 1e-6)
                closest = minOf(closest, w / 2.0 - px, h / 2.0 - py)
            }
            assertEquals(0.0, closest, 1e-6)
            assertEquals(w.toDouble() / h, f.width / f.height, 1e-9)
        }
    }

    @Test fun aHeldRatioGivesThatShape() {
        val square = Shape().held(1f, 4000, 3000)
        assertArrayEquals(intArrayOf(500, 0, 3000, 3000), square.pixels(4000, 3000))
        val story = Shape(turns = 1).held(9 / 16f, 4000, 3000)
        val (_, _, w, h) = story.pixels(4000, 3000)
        assertEquals(9.0 / 16, w.toDouble() / h, 0.001)
        near(Box.FULL, Shape().held(Shape.ORIGINAL, 4000, 3000).crop)
        near(square.crop, square.held(null, 4000, 3000).crop)
    }

    @Test fun aSideMovesAlone() {
        near(Box(0f, 0f, 0.6f, 1f), dragged(Box.FULL, Grip(1, 0), -0.4f, 0.3f, null))
        near(Box(0f, 0f, 1f, 1f), dragged(Box.FULL, Grip(1, 1), 0.4f, 0.3f, null))
    }

    @Test fun theBoxStopsAtTheEdge() {
        near(Box(0.5f, 0.5f, 1f, 1f), dragged(Box(0.2f, 0.2f, 0.7f, 0.7f), Grip(0, 0), 3f, 3f, null))
    }

    /** However it is dragged, the box stays inside the picture, never turns inside out, and keeps its shape. */
    @Test fun anyDragLeavesAGoodBox() {
        val random = Random(7)
        repeat(20_000) {
            val share = listOf(null, 1f, 0.42f, 2.4f, 0.05f, 18f).random(random)
            var box = if (share == null) Box(0.1f, 0.2f, 0.8f, 0.9f) else Shape().copy(ratio = share).held(share, 100, 100).crop
            repeat(5) {
                val grip = Grip(random.nextInt(-1, 2), random.nextInt(-1, 2))
                box = dragged(box, grip, random.nextFloat() * 3 - 1.5f, random.nextFloat() * 3 - 1.5f, share)
                assertTrue("$box", box.left >= 0 && box.top >= 0 && box.right <= 1 && box.bottom <= 1 && box.width > 0 && box.height > 0)
                if (share != null) assertEquals(1f, box.width / box.height / share, 0.02f)
            }
        }
    }
}
