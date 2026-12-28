package app.plainwright.photo.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ToneTest {
    private fun of(vararg knobs: Pair<Knob, Int>) = knobs.fold(Tone()) { t, (k, v) -> t.with(k, v) }

    @Test fun nothingSetIsNoTable() {
        assertNull(Tone().table())
        assertNull(of(Knob.VIGNETTE to 50).table())
        assertTrue(of(Knob.CONTRAST to 10).with(Knob.CONTRAST, 0).untouched)
        assertTrue(!of(Knob.VIGNETTE to 50).untouched)
    }

    /** A filter at no strength, and any slider at one step, leave a colour almost as it was. */
    @Test fun smallIsSmall() {
        for (f in Filter.entries.filter { it != Filter.NONE }) assertEquals(listOf(200f, 100f, 50f), Tone().with(f).strong(0).table()!!.on(200f, 100f, 50f))
        for (k in Knob.entries.filter { it != Knob.VIGNETTE }) of(k to 1).table()!!.on(200f, 100f, 50f).zip(listOf(200f, 100f, 50f)).forEach { (a, b) -> assertTrue("$k", abs(a - b) < 2.5f) }
    }

    @Test fun eachSliderDoesWhatItSays() {
        assertTrue(of(Knob.BRIGHTNESS to 50).table()!!.on(100f, 100f, 100f)[0] > 125)
        val more = of(Knob.CONTRAST to 50).table()!!
        assertTrue(more.on(60f, 60f, 60f)[0] < 60 && more.on(200f, 200f, 200f)[0] > 200)
        val (r, g, b) = of(Knob.COLOUR to -100).table()!!.on(200f, 100f, 50f)
        assertTrue(abs(r - g) < 0.01f && abs(g - b) < 0.01f)
        val warm = of(Knob.WARMTH to 60).table()!!.on(128f, 128f, 128f)
        assertTrue(warm[0] > 135 && warm[2] < 120)
        assertTrue(of(Knob.FADE to 100).table()!!.on(0f, 0f, 0f)[0] > 40)
    }

    @Test fun greyFiltersAreGrey() {
        for (f in listOf(Filter.GREY, Filter.NOIR)) Tone().with(f).table()!!.on(180f, 90f, 30f).let { assertEquals(it.min(), it.max(), 0.01f) }
    }

    @Test fun tablesApplyInOrder() {
        val a = Tone().with(Filter.FADED).table()!!
        val b = of(Knob.BRIGHTNESS to 20).table()!!
        val one = b.on(120f, 80f, 60f).let { (r, g, bl) -> a.on(r, g, bl) }
        (b then a).on(120f, 80f, 60f).zip(one).forEach { (x, y) -> assertEquals(y, x, 0.01f) }
    }

    @Test fun packsAndRemembers() {
        val t = of(Knob.WARMTH to -30, Knob.FADE to 400).with(Filter.FILM).strong(60)
        assertEquals(100, t[Knob.FADE])
        assertEquals(t, Tone.unpack(t.pack()))
        assertEquals(Tone(), Tone.unpack(IntArray(0)))
        assertEquals(100, t.with(Filter.WARM).strength)
        assertEquals(60, t.with(Filter.FILM).strength)
    }
}
