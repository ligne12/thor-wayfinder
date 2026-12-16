package app.wayfinder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ComboSectionsTest {
    private fun b(a: ThorAction, key: ThorButton, held: ThorButton? = null, press: Press = Press.TAP) = Binding(Trigger(key, press, held), a)

    @Test fun combosStandUnderTheButtonTheyStartWith_heldOnesFirst() {
        val s = ComboSections.of(listOf(b(ThorAction.BACK, ThorButton.BACK), b(ThorAction.SCREENSHOT, ThorButton.R1, ThorButton.HOME),
            b(ThorAction.RECENTS, ThorButton.BACK, press = Press.DOUBLE_TAP), b(ThorAction.KEYBOARD, ThorButton.Y, ThorButton.HOME), b(ThorAction.DIMMER, ThorButton.L2, ThorButton.BACK)))
        assertEquals(listOf(ThorButton.HOME to true, ThorButton.BACK to true, ThorButton.BACK to false), s.map { it.button to it.chord })
        assertEquals(listOf(ThorAction.SCREENSHOT, ThorAction.KEYBOARD), s[0].combos.map { it.action })
        assertEquals(listOf(ThorAction.BACK, ThorAction.RECENTS), s[2].combos.map { it.action })
    }

    @Test fun theDefaultCombosAreTwoSections() =
        assertEquals(listOf(8, 4), ComboSections.of(ControlsStore.defaults()).map { it.combos.size })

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
