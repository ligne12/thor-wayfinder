package app.wayfinder.keyboard

import org.junit.Assert.assertEquals
import org.junit.Test

/** iiSU fork: two quick taps of Shift lock the capitals, whatever Shift was before. */
class ShiftTest {
    private var sentence = false
    private val kb = KeyboardController { object : KeySink {
        override fun commit(text: String) { sentence = false }
        override fun deleteBackward() {}
        override fun enter() {}
        override fun moveCursor(delta: Int) {}
        override fun autoCapitalize() = sentence
        override fun textBeforeCursor(n: Int) = ""
    } }
    private fun shift() = kb.press(KeySpec(KeyKind.SHIFT))
    private fun letter() = kb.press(KeySpec(KeyKind.CHAR, "a"))
    private fun field(startsSentence: Boolean) { sentence = startsSentence; kb.reset() }

    @Test fun twiceLocks() {
        field(false); shift(); assertEquals(Shift.ONCE, kb.shift)
        shift(); assertEquals(Shift.LOCKED, kb.shift)
        letter(); letter(); assertEquals(Shift.LOCKED, kb.shift)
        shift(); assertEquals(Shift.OFF, kb.shift)
    }

    @Test fun twiceLocksWhereASentenceStarts() {
        field(true); assertEquals(Shift.ONCE, kb.shift)
        shift(); assertEquals(Shift.OFF, kb.shift)
        shift(); assertEquals(Shift.LOCKED, kb.shift)
    }

    @Test fun aLetterBetweenTheTapsOrASlowSecondOneDoesNot() {
        field(false); shift(); letter(); shift(); assertEquals(Shift.ONCE, kb.shift)
        field(false); shift(); Thread.sleep(450); shift(); assertEquals(Shift.OFF, kb.shift)
    }
}
