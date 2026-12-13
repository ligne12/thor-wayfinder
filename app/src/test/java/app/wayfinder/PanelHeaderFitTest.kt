package app.wayfinder

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelHeaderFitTest {
    @Test fun readouts_onlyWithRoomLeft() {
        assertTrue(PanelHeaderFit.readouts(600f, 200f, 250f))
        assertFalse(PanelHeaderFit.readouts(400f, 200f, 250f))
    }

    @Test fun keyLine_yieldsToTabs() {
        assertFalse(PanelHeaderFit.keyLine(300f, 200f, 180f))
        assertTrue(PanelHeaderFit.keyLine(500f, 200f, 180f))
    }

    @Test fun sideSheet_fourTabsScroll() = assertTrue(PanelHeaderFit.tabsScroll(275f, 285f))

    @Test fun sideSheet_twoTabsFit() = assertFalse(PanelHeaderFit.tabsScroll(275f, 170f))
}
