package app.wayfinder.keyboard

import org.junit.Assert.assertEquals
import org.junit.Test

class BoardRowsTest {
    @Test fun everyPageHasAsManyRowsAsTheLetters() {
        for (numbers in listOf(true, false)) for (l in ALL_LAYOUTS) for (p in Page.values().toList() - Page.CLIPBOARD)   // that one has a row per copied text
            assertEquals("${l.id} $p $numbers", if (numbers) 5 else 4, boardRows(p, l, 0, numbers).size)
    }

    @Test fun theNumberRowHasOneHoldPerKey() {
        for (l in ALL_LAYOUTS) assertEquals(l.id, 10, l.digits.length)
        assertEquals("&é\"'(-è_çà", layoutById("fr_FR")!!.digits)
    }
}
