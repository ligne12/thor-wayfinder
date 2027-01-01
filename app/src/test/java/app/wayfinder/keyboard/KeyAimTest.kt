package app.wayfinder.keyboard

import java.io.File
import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The letter a finger meant near the edge of a key, on the AZERTY board and the French list the app ships. */
class KeyAimTest {
    private val fr = WordList.read(File("src/main/assets/ime/wl_fr.txt.gz").inputStream())
    private val azerty = layoutById("fr_FR")!!
    private val board = KeyGeometry.glideBoard(boardRows(Page.LETTERS, azerty, 0, numbers = true), true, azerty.rows.flatten(), 538f, 240f)
    private fun i(letter: String) = board.keys.indexOf(letter)
    private fun x(letter: String) = board.cx(i(letter)) * board.keyW
    private fun y(letter: String) = board.cy(i(letter)) * board.keyH
    private fun aim(typed: String, x: Float, y: Float) = board.keys[KeyAim.key(board, x, y, KeyAim.next(typed, azerty, listOf(fr)))]

    @Test fun theLikelyLetterReachesFurther() {
        // on p, close to o: after "bonj" only o; after "cou", p more than o
        val edge = x("p") - board.keyW * 0.45f
        assertEquals("p", board.keys[board.keyAt(edge, y("p"))])
        assertEquals("o", aim("bonj", edge, y("p")))
        assertEquals("p", aim("cou", edge, y("p")))
    }

    @Test fun theMiddleOfAKeyIsAlwaysItsLetter() {
        for (typed in listOf("", "bonj", "aujourd'hu", "zzz")) for (k in board.keys) for (dx in listOf(-0.2f, 0f, 0.2f))
            assertEquals(k, aim(typed, x(k) + dx * board.keyW, y(k)))
    }

    /** 1,500 French words typed by a finger that spreads 1.6 mm around the keys, always the same draw. */
    @Test fun fewerWrongLetters() {
        val rnd = Random(7)
        val words = (0 until fr.size).filter { r -> fr.word(r).all { KeyAim.keys(azerty)[it] != null && it != '-' } }.take(1500)
        val memo = HashMap<String, FloatArray?>()
        var letters = 0; var before = 0; var now = 0
        for (r in words) {
            var typed = ""
            for (c in fr.word(r)) {
                val k = KeyAim.keys(azerty)[c]!!
                val px = (board.cx(k) + rnd.nextGaussian().toFloat() * KeyAim.SPREAD) * board.keyW
                val py = (board.cy(k) + rnd.nextGaussian().toFloat() * KeyAim.SPREAD) * board.keyH
                letters++
                if (board.keyAt(px, py) != k) before++
                if (KeyAim.key(board, px, py, memo.getOrPut(typed) { KeyAim.next(typed, azerty, listOf(fr)) }) != k) now++
                typed += c
            }
        }
        println("wrong letters: $before -> $now of $letters")
        assertTrue("$before -> $now", now * 2 < before)
    }
}
