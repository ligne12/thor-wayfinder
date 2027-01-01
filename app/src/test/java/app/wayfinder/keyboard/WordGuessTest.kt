package app.wayfinder.keyboard

import java.io.File
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The words that finish the one being typed, on the French list the app ships. */
class WordGuessTest {
    private val fr = WordList.read(File("src/main/assets/ime/wl_fr.txt.gz").inputStream())
    private fun words(typed: String) = WordGuess.words(typed, listOf(fr), Locale.FRENCH)

    @Test fun theMostUsedWordsFirst() = assertEquals(listOf("demain", "demande", "demandé"), words("dem"))

    @Test fun accentsArePutBackAndMistakesLeftOut() {
        for ((typed, word) in listOf("deja" to "déjà", "ete" to "été", "tres" to "très", "voila" to "voilà", "l'ecol" to "l'école", "aujourd" to "aujourd'hui"))
            assertEquals(word, words(typed).first())
        assertTrue("déja" !in words("deja") && "trés" !in words("tres"))
        assertTrue(words("c").none { it.endsWith("'") })
    }

    @Test fun capitalsAsTyped() {
        assertEquals("Demain", words("Dem").first())
        assertEquals("DEMAIN", words("DEM").first())
        assertEquals("L'école", words("L'ecol").first())
        assertTrue("demain" !in words("demain"))
    }

    @Test fun theWordAtTheEndOfTheText() {
        assertEquals("dem", WordGuess.typed("on se voit dem"))
        assertEquals("l'eco", WordGuess.typed("(l'eco"))
        assertEquals("", WordGuess.typed("demain "))
    }

    // ── on the keyboard ──
    private val text = StringBuilder()
    private val kb = KeyboardController { object : KeySink {
        override fun commit(text: String) { this@WordGuessTest.text.append(text) }
        override fun deleteBackward() { if (text.isNotEmpty()) text.setLength(text.length - 1) }
        override fun enter() {}
        override fun moveCursor(delta: Int) {}
        override fun autoCapitalize() = false
        override fun textBeforeCursor(n: Int) = text.takeLast(n).toString()
    } }
    private fun key(t: String) = kb.press(KeySpec(KeyKind.CHAR, t))
    private fun seen(after: String = "") = kb.textNow(Preview(text.toString(), after))

    @Before fun french() { GlideData.setForTest(mapOf("fr" to fr)); kb.setLayouts(listOf("fr_FR"), "fr_FR"); kb.guessAllowed = true }
    @After fun drop() = GlideData.setForTest(emptyMap())

    @Test fun aWordTakesThePlaceOfItsLettersAndTheNextOneItsSpace() {
        "on se voit dem".forEach { key(it.toString()) }; seen()
        kb.tapGuess(0); seen()
        assertEquals("on se voit demain", text.toString())
        assertEquals(emptyList<String>(), kb.guesses)
        key("."); assertEquals("on se voit demain.", text.toString())
        text.setLength(0); key("d"); key("e"); key("m"); seen(); kb.tapGuess(0); key("m")
        assertEquals("demain m", text.toString())
    }

    @Test fun aTapBeforeTheNewWordsComeDoesNothing() {
        key("d"); key("e"); key("m"); seen(); key("a")
        kb.tapGuess(0)
        assertEquals("dema", text.toString())
    }

    @Test fun theControllerGoesThroughTheRow() {
        key("d"); key("e"); key("m"); seen()
        kb.moveFocus(0, 1, 1); while (kb.focus!!.first > 0) kb.moveFocus(0, -1, 1)
        kb.moveFocus(0, -1, 1); assertEquals(KeyboardController.CANDS, kb.focus!!.first)
        kb.moveFocus(1, 0, 1); kb.controllerPress()
        assertEquals("demande", text.toString())
        assertEquals(0, kb.focus!!.first)
    }

    @Test fun noneInAPasswordNorInsideAWord() {
        key("d"); key("e"); key("m"); seen(after = "ain"); assertEquals(emptyList<String>(), kb.guesses)
        kb.composeAllowed = false; seen(); assertEquals(emptyList<String>(), kb.guesses)
    }
}
