package app.plainwright.photo.model

import org.junit.Assert.assertEquals
import org.junit.Test

class SizesTest {
    @Test fun keepsTheShapeAndNeverGrows() {
        assertEquals(4000 to 3000, sized(4000, 3000, null))
        assertEquals(1600 to 1200, sized(4000, 3000, 1600))
        assertEquals(1200 to 1600, sized(3000, 4000, 1600))
        assertEquals(800 to 600, sized(800, 600, 1600))
        assertEquals(1080 to 1, sized(9000, 2, 1080))
    }

    @Test fun aWidthOfOnesOwn() {
        for ((w, h) in listOf(4000 to 3000, 3000 to 4000, 1333 to 2001, 500 to 500)) for (wide in listOf(NARROWEST, 101, 333, w)) assertEquals(wide.toFloat(), sized(w, h, longer(w, h, wide)).first.toFloat(), 1f)
    }
}
