package app.wayfinder

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SectionTitlesTest {
    @Test fun fullWidth_hasATitle() {
        assertTrue(SectionTitles.shown("perf", CellSize.S4x1))
        assertTrue(SectionTitles.shown("media", CellSize.S4x2))
    }

    @Test fun narrow_hasNone() = assertFalse(SectionTitles.shown("media", CellSize.S2x1))

    @Test fun screens_carriesItsOwn() = assertFalse(SectionTitles.shown("screens", CellSize.S4x1))

    @Test fun crowded_haveNone() {
        assertFalse(SectionTitles.shown("temps", CellSize.S4x1))
        assertFalse(SectionTitles.shown("fps", CellSize.S4x1))
        assertFalse(SectionTitles.shown("details", CellSize.S4x1))   // its readouts name themselves
    }
}
