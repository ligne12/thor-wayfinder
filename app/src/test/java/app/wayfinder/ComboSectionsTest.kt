package app.wayfinder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ComboSectionsTest {
    private fun b(a: ThorAction, key: ThorButton, held: ThorButton? = null, press: Press = Press.TAP) = Binding(Trigger(key, press, held), a)

    @Test fun combosStandUnderTheButtonTheyStartWith_heldOnesFirst() {
        val s = ComboSections.of(listOf(b(ThorAction.BACK, ThorButton.BACK), b(ThorAction.SCREENSHOT, ThorButton.R1, ThorButton.HOME),
            b(ThorAction.RECENTS, ThorButton.BACK, press = Press.DOUBLE_TAP), b(ThorAction.KEYBOARD, ThorButton.Y, ThorButton.HOME), b(ThorAction.DIMMER, ThorButton.L2, ThorButton.BACK)))
        assertEquals(listOf(ThorButton.BACK, ThorButton.HOME), s.map { it.button })
        assertEquals(listOf(ThorAction.SCREENSHOT, ThorAction.KEYBOARD), s[1].chords.map { it.action })
        assertEquals(listOf(ThorAction.DIMMER), s[0].chords.map { it.action })
        assertEquals(listOf(ThorAction.BACK, ThorAction.RECENTS), s[0].presses.map { it.action })
    }

    @Test fun theDefaultCombosAreTwoSections() =
        assertEquals(listOf(8, 4), ComboSections.of(ControlsStore.defaults()).map { it.combos.size })
            .also { assertEquals(ThorButton.HOME, ComboSections.of(ControlsStore.defaults())[0].button) }

    @Test fun afterAnEditor_theNewRow_elseItsOwn_elseItsNeighbour() {
        val was = listOf("a", "b", "c")
        assertEquals("d", ComboSections.after(null, was, listOf("a", "d", "b", "c")))
        assertEquals("b", ComboSections.after("b", was, was))
        assertEquals("c", ComboSections.after("b", was, listOf("a", "c")))
        assertEquals("b", ComboSections.after("c", was, listOf("a", "b")))
        assertNull(ComboSections.after(null, was, was))
        assertNull(ComboSections.after("a", listOf("a"), emptyList()))
    }
}
