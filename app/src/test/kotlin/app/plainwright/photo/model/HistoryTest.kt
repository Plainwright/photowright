package app.plainwright.photo.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Test

class HistoryTest {
    @Test fun goesBackAndForth() {
        val h = History(0).then(1).then(2)
        assertEquals(1, h.undo().now)
        assertEquals(0, h.undo().undo().undo().now)
        assertEquals(h, h.undo().undo().redo().redo())
        assertEquals(2, h.redo().now)
    }

    @Test fun aNewEditEndsRedo() {
        val h = History(0).then(1).undo().then(5)
        assertFalse(h.canRedo)
        assertEquals(0, h.undo().now)
    }

    @Test fun nothingNewIsNoStep() {
        val h = History(0).then(1)
        assertSame(h, h.then(1))
    }

    @Test fun staysSmall() {
        val h = (1..500).fold(History(0)) { a, n -> a.then(n) }
        assertEquals(100, h.past.size)
        assertEquals(499, h.undo().now)
    }
}
