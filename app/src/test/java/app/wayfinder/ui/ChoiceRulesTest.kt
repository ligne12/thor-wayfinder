package app.wayfinder.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChoiceRulesTest {
    @Test fun aFewShortValuesAreAPill_moreOrLongOnesAField() {
        assertTrue(ChoiceRules.pill(listOf("Never", "Tap", "Swipe down")))
        assertTrue(ChoiceRules.pill(listOf("Top screen", "Bottom screen")))
        assertFalse(ChoiceRules.pill(listOf("Top", "Top left", "Top right", "Bottom left")))
        assertFalse(ChoiceRules.pill(listOf("Movies", "With my screenshots")))
    }

    @Test fun aPressGoesRound_anArrowStopsAtTheEnds() {
        assertEquals(1, ChoiceRules.next(0, 3, 1, round = true)); assertEquals(0, ChoiceRules.next(2, 3, 1, round = true))
        assertEquals(1, ChoiceRules.next(2, 3, -1, round = false))
        assertNull("Left goes on to the rail", ChoiceRules.next(0, 3, -1, round = false))
        assertNull(ChoiceRules.next(2, 3, 1, round = false))
        assertEquals("not set yet: the first", 0, ChoiceRules.next(-1, 3, 1, round = true))
        assertNull(ChoiceRules.next(0, 1, 1, round = true))
    }
}
