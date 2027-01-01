package app.wayfinder.deck

import android.view.KeyEvent
import app.wayfinder.keyboard.ALL_LAYOUTS
import app.wayfinder.keyboard.KbLayout
import app.wayfinder.keyboard.Page
import app.wayfinder.keyboard.layoutById
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PcPadTest {
    private val fr = layoutById("fr_FR")!!
    private fun rows(l: KbLayout = fr, page: Page = Page.LETTERS, fn: Boolean = false) = pcPad(l, page, 0, fn).rows
    private fun List<List<DeckKey>>.key(label: String) = flatten().first { it.label == label }

    @Test fun theKeysFollowTheLanguage() {
        assertEquals("azertyuiop", rows()[2].joinToString("") { it.label })
        assertEquals("qwertyuiop", rows(layoutById("en_US")!!)[2].joinToString("") { it.label })
        assertEquals(KeyEvent.KEYCODE_A, rows().key("a").code)
        assertEquals("!", rows().key("1").shifted)
    }

    @Test fun aCharacterWithNoPcKeyIsTyped() {
        val n = rows(layoutById("es")!!).key("ñ")
        assertEquals(0, n.code); assertEquals("ñ", n.text); assertEquals("Ñ", n.shifted)
        assertNull(rows().key(",").text)
    }

    @Test fun aLanguageWithoutLatinLettersKeepsAPcsKeys() {
        for (l in ALL_LAYOUTS) assertEquals(l.id, KeyEvent.KEYCODE_W, rows(l).key("w").code)
    }

    @Test fun fnSwapsTheRowsAndNothingElse() {
        val f = rows(fn = true)
        assertEquals((1..12).map { "F$it" }, f[1].map { it.label })
        assertEquals(KeyEvent.KEYCODE_F12, f[1].last().code)
        assertEquals(listOf("Home", "PgDn", "PgUp", "End"), f[0].takeLast(4).map { it.label })
        assertEquals(KeyEvent.KEYCODE_FORWARD_DEL, f.key("Del").code)
        assertEquals(KeyEvent.KEYCODE_CAPS_LOCK, f.key("Caps").code)
        assertEquals(rows()[2], f[2])
    }

    @Test fun everyPageOfEveryLanguageHasSixRows_andTheControllersKeys() {
        for (l in ALL_LAYOUTS) for (p in Page.values()) if (p != Page.CLIPBOARD) {   // Text only: PC has no clipboard page
            val r = rows(l, p)
            assertEquals("${l.id} $p", 6, r.size)
            assertTrue(r.flatten().none { it.label.isEmpty() })
            for (job in listOf(DeckHoldRules.Job.DELETE, DeckHoldRules.Job.SPACE, DeckHoldRules.Job.ENTER, DeckHoldRules.Job.ESCAPE))
                assertNotNull("${l.id} $p $job", DeckHoldRules.jobKey(r, job))
        }
    }
}
