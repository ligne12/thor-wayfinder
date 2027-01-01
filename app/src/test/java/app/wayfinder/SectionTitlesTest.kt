package app.wayfinder

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SectionTitlesTest {
    @Test fun theForksRows_haveATitle() {
        assertTrue(SectionTitles.shown("perf", CellSize.S4x1))
        assertTrue(SectionTitles.shown("levels", CellSize.S4x1))
    }

    @Test fun narrowOrTall_haveNone() {
        assertFalse(SectionTitles.shown("levels", CellSize.S2x1))
        assertFalse(SectionTitles.shown("perf", CellSize.S4x2))      // 1.5.1's look: its own title row
    }

    /** 1.5.1's widgets name themselves and need the whole cell; Screen modes carries its own title, Details' readouts theirs. */
    @Test fun theOthers_haveNone() {
        for (name in listOf("media", "sound", "battery", "temps", "fps", "details", "screens"))
            assertFalse(name, SectionTitles.shown(name, CellSize.S4x1))
    }
}
