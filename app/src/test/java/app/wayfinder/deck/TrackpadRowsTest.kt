package app.wayfinder.deck

import app.wayfinder.deck.DeckNav.Trackpad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The controller walks the trackpad as it is drawn: its buttons one under the other, then the line of its settings. */
class TrackpadRowsTest {
    private val M = DeckShown.Mode.values().toList()
    private fun ids(t: Trackpad, modes: List<DeckShown.Mode> = M) =
        DeckNav.rows(DeckNav.Shown(pads = listOf(PAD_TRACKPAD), trackpad = t, modes = modes)).map { r -> r.map { it.id } }.drop(2).dropLast(1)

    @Test fun theMouseHasItsButtonsThenItsSettings() = assertEquals(
        listOf(listOf(DeckNav.TP_LEFT), listOf(DeckNav.TP_MIDDLE), listOf(DeckNav.TP_RIGHT), M.map { DeckNav.mode(it) } + DeckNav.TP_SLOWER + DeckNav.TP_FASTER),
        ids(Trackpad.MOUSE))

    @Test fun touchHasNoButtonAndDirectNoSpeed() {
        assertEquals(listOf(M.map { DeckNav.mode(it) } + DeckNav.TP_SLOWER + DeckNav.TP_FASTER), ids(Trackpad.TOUCH))
        assertEquals(listOf(M.map { DeckNav.mode(it) } + DeckNav.TP_POINTER), ids(Trackpad.DIRECT))
    }

    @Test fun aHiddenModeHasNoCell() = assertEquals(
        listOf(DeckNav.mode(DeckShown.Mode.TOUCH), DeckNav.TP_SLOWER, DeckNav.TP_FASTER), ids(Trackpad.TOUCH, listOf(DeckShown.Mode.TOUCH)).single())

    @Test fun aCellPicksItsMode() {
        for (m in M) assertEquals(m, DeckNav.modeOf(DeckNav.mode(m)))
        assertNull(DeckNav.modeOf(DeckNav.TP_LEFT))
    }
}
