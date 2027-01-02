package app.plainwright.photo.model

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtrasTest {
    @Test fun borders() {
        assertArrayEquals(intArrayOf(400, 300, 0, 0), Border().around(400, 300))
        assertArrayEquals(intArrayOf(400, 400, 0, 50), Border(square = true).around(400, 300))
        assertArrayEquals(intArrayOf(496, 396, 48, 48), Border(width = 100).around(400, 300))
        assertTrue(Edit().untouched && !Edit(border = Border(round = 3)).untouched)
    }

    @Test fun comesBackAfterAndroidClosedTheApp() {
        val edit = Edit(
            heals = listOf(Heal(listOf(Spot(0.25f, 0.5f), Spot(0.75f, 0.125f)), 0.02f, -0.1f, 0.05f)),
            words = listOf(Words(1, "Hello, you!\nሰላም  %20", 0.25f, 0.75f, 0.2f, -45f, 0xFF102030.toInt(), Face.SCRIPT, bold = false, plate = true)), border = Border(30, 0xFF000000.toInt(), 5, true),
            cut = Cut(listOf(Sweep(listOf(Spot(0.25f, 0.5f), Spot(0.75f, 0.125f)), 0.02f, true), Sweep(listOf(Spot(0f, 1f)), 0.5f, false)), Behind.BLUR, 70, 0xFF102030.toInt()),
        )
        assertEquals(Edit(cut = Cut(behind = Behind.GREY)), readExtras(writeExtras(Edit(cut = Cut(behind = Behind.GREY))), Edit()))
        assertEquals(edit, readExtras(writeExtras(edit), Edit()))
        assertEquals(Edit(), readExtras("", Edit()))
        assertEquals(Edit(), readExtras("h x\nw 1\nnonsense", Edit()))
    }

    @Test fun allOfAnEditComesBack() {
        val edit = Edit(Shape(3, true, -12.3f, Box(0.1f, 0.2f, 0.75f, 1f), 0.8f), Tone().with(Knob.WARMTH, -30).with(Filter.FILM).strong(70), border = Border(10))
        assertEquals(edit, readEdit(writeEdit(edit)))
        assertEquals(Edit(), readEdit(writeEdit(Edit())))
        assertEquals(Edit(), readEdit("nonsense\ns 1,2"))
    }

    @Test fun aCollageComesBack() {
        val layout = Layout(Page(0.8f, 2, 35, 10, 0xFF102030.toInt()), listOf(2 to Fit(1.5f, -0.25f, 1f), 0 to Fit(), 1 to Fit(3f)))
        assertEquals(layout, readLayout(writeLayout(layout)))
        assertEquals(null, readLayout("page 1,0,0,0,0\n0,1,0,0\n0,1,0,0"))
        assertEquals(null, readLayout("s 1,2"))
    }

    @Test fun gridsCoverThePageOnce() {
        for (n in 2..MOST_PHOTOS) {
            assertTrue(grids(n).size >= 3)
            for (g in grids(n)) {
                val cells = g.cells()
                assertEquals("$n $g", n, cells.size)
                assertEquals(1f, cells.map { it.width * it.height }.sum(), 1e-4f)
                for (a in cells.indices) for (b in 0 until a) {
                    val x = minOf(cells[a].right, cells[b].right) - maxOf(cells[a].left, cells[b].left)
                    val y = minOf(cells[a].bottom, cells[b].bottom) - maxOf(cells[a].top, cells[b].top)
                    assertTrue(x < 1e-4f || y < 1e-4f)
                }
            }
        }
    }

    @Test fun aPhotoAlwaysFillsItsCell() {
        for (ratio in listOf(0.5f, 1f, 1.8f)) for (fit in listOf(Fit(), Fit(1.5f, 1f, -1f), Fit(1f, -1f, 1f), Fit().moved(ratio, 100f, 80f, 900f, -900f, 1.3f))) {
            val (x, y, w, h) = fit.place(ratio, 100f, 80f)
            assertTrue("$ratio $fit", x <= 0.01f && y <= 0.01f && x + w >= 99.99f && y + h >= 79.99f)
        }
        // The photo goes where the finger goes.
        val a = Fit(2f).place(1f, 100f, 100f)[0]
        assertEquals(a + 10, Fit(2f).moved(1f, 100f, 100f, 10f, 0f, 1f).place(1f, 100f, 100f)[0], 0.01f)
    }
}
