package app.wayfinder.deck

import android.view.KeyEvent as K
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/** Android's key map gives a numpad key its digit only with Num Lock in its meta state; else 5 is OK, 1 is End. */
class NumLockTest {
    private fun meta(code: Int, meta: Int = 0) = VirtualInput.keyLine(code, true, meta, 0, true).split(" ")[3].toInt()

    @After fun numLockBackOn() { if (!VirtualInput.numLock) VirtualInput.numLockKey(K.KEYCODE_NUM_LOCK, true) }

    @Test fun theNumpadTypesItsDigits() {
        for (c in K.KEYCODE_NUMPAD_0..K.KEYCODE_NUMPAD_9) assertEquals(K.META_NUM_LOCK_ON, meta(c))
        assertEquals(K.META_NUM_LOCK_ON, meta(K.KEYCODE_NUMPAD_DOT))
        assertEquals(K.META_NUM_LOCK_ON or K.META_CTRL_ON, meta(K.KEYCODE_NUMPAD_5, K.META_CTRL_ON))
    }

    @Test fun theOtherKeysAreAsBefore() {
        for (c in listOf(K.KEYCODE_5, K.KEYCODE_A, K.KEYCODE_ENTER, K.KEYCODE_NUMPAD_ENTER, K.KEYCODE_NUMPAD_ADD)) assertEquals(0, meta(c))
    }

    @Test fun theNumKeyTurnsThemIntoArrowsAndBack() {
        VirtualInput.numLockKey(K.KEYCODE_NUM_LOCK, true); VirtualInput.numLockKey(K.KEYCODE_NUM_LOCK, false)
        assertEquals(0, meta(K.KEYCODE_NUMPAD_5))
        VirtualInput.numLockKey(K.KEYCODE_NUMPAD_5, true)
        assertEquals(0, meta(K.KEYCODE_NUMPAD_5))
        VirtualInput.numLockKey(K.KEYCODE_NUM_LOCK, true)
        assertEquals(K.META_NUM_LOCK_ON, meta(K.KEYCODE_NUMPAD_5))
    }
}
