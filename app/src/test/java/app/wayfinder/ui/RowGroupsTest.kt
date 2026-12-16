package app.wayfinder.ui

import app.wayfinder.ui.RowGroups.Card
import app.wayfinder.ui.RowGroups.Place
import org.junit.Assert.assertEquals
import org.junit.Test

class RowGroupsTest {
    @Test fun rowsThatFollow_shareOneCard_theRestKeepsItsGap() {
        // a title, three rows, a chart, a row
        val p = RowGroups.plan(listOf(20, 50, 60, 50, 100, 50), listOf(false, true, true, true, false, true), gap = 10)
        assertEquals(listOf(0, 30, 80, 140, 200, 310), p.tops)
        assertEquals(listOf(Card(30, 190), Card(310, 360)), p.cards)
        assertEquals(listOf(null, Place(true, false), Place(false, false), Place(false, true), null, Place(true, true)), p.places)
        assertEquals(360, p.height)
    }

    @Test fun aPartWithNoHeight_takesNoGap_andEndsNoCard() {
        val p = RowGroups.plan(listOf(0, 50, 0, 50, 0), listOf(false, true, false, true, true), gap = 10)
        assertEquals(listOf(Card(0, 100)), p.cards); assertEquals(100, p.height)
        assertEquals(Place(false, true), p.places[3]); assertEquals(null, p.places[4])
    }

    @Test fun nothing_isNothing() = assertEquals(RowGroups.Plan(emptyList(), emptyList(), emptyList(), 0), RowGroups.plan(emptyList(), emptyList(), 10))
}
