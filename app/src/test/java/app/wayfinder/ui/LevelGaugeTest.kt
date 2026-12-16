package app.wayfinder.ui

import app.wayfinder.GaugeWords
import org.junit.Assert.assertEquals
import org.junit.Test

class LevelGaugeTest {
    @Test fun dragged_movesByAsMuchAsTheFinger_neverToTheFinger() {
        // put down anywhere, a finger that doesn't move changes nothing (a volume never jumps to 100 %)
        assertEquals(0.4f, GaugeRules.dragged(0.4f, 0f, 500f), 1e-6f)
        assertEquals(0.5f, GaugeRules.dragged(0.4f, 50f, 500f), 1e-6f)
        assertEquals(0.3f, GaugeRules.dragged(0.4f, -50f, 500f), 1e-6f)
    }

    @Test fun dragged_staysInTheGauge() {
        assertEquals(1f, GaugeRules.dragged(0.9f, 400f, 500f), 0f)
        assertEquals(0f, GaugeRules.dragged(0.1f, -400f, 500f), 0f)
        assertEquals(1f, GaugeRules.dragged(0.5f, 10f, 0f), 0f)   // not measured yet: no division by zero
    }

    @Test fun stepped_oneStepEitherWay_withinTheEnds() {
        assertEquals(0.55f, GaugeRules.stepped(0.5f, 0.05f, +1), 1e-6f)
        assertEquals(0.45f, GaugeRules.stepped(0.5f, 0.05f, -1), 1e-6f)
        assertEquals(1f, GaugeRules.stepped(0.98f, 0.05f, +1), 0f)
        assertEquals(0f, GaugeRules.stepped(0.02f, 0.05f, -1), 0f)
    }

    @Test fun apart_saysBothScreensOnlyWhenTheyDiffer() {
        assertEquals(null, GaugeWords.apart("60 %", "60 %"))
        assertEquals("Top 80 · Bottom 40", GaugeWords.apart("80 %", "40 %"))
        assertEquals("Top 80 · Bottom muted", GaugeWords.apart("80 %", "Muted"))
        assertEquals(null, GaugeWords.apart("60 %", null))   // one screen, or not read yet
    }
}
