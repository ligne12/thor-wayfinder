package app.wayfinder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class CalmTest {
    private val sticks = listOf(ThorInput.ABS_LX to ThorInput.ABS_LY, ThorInput.ABS_RX to ThorInput.ABS_RY)

    /** Ten minutes of sticks pushed, held, turned and let go at random: the same flicks with and without the filter. */
    @Test fun theFlicksAreTheSame_forATenthOfTheReports() {
        val rnd = java.util.Random(16)
        var now = 1_000L
        val raw = ArrayList<Pair<Long, ThorButton>>(); val kept = ArrayList<Pair<Long, ThorButton>>()
        val direct = FlickDetector({ now }) { raw += now to it }
        val behind = FlickDetector({ now }) { kept += now to it }
        var sent = 0; var reports = 0
        val filter = StickFilter { c, v -> sent++; behind.onAbs(c, v) }
        val angle = DoubleArray(2); val push = DoubleArray(2); val goal = DoubleArray(2)
        repeat(75_000) {
            now += 8
            for (s in 0..1) {
                if (rnd.nextInt(60) == 0) goal[s] = if (rnd.nextBoolean()) 0.0 else rnd.nextDouble()
                push[s] += (goal[s] - push[s]) * 0.35
                angle[s] += (rnd.nextDouble() - 0.5) * 0.4
                val (cx, cy) = sticks[s]
                for ((c, v) in listOf(cx to cos(angle[s]), cy to sin(angle[s]))) {
                    val value = (v * push[s] * ThorInput.STICK_MAX).toInt()
                    reports++; direct.onAbs(c, value); filter.onAbs(c, value, now)
                }
            }
        }
        assertTrue("${raw.size} flicks", raw.size > 300)
        assertEquals(raw, kept)
        assertTrue("$sent of $reports", sent * 10 < reports)
    }

    @Test fun aStickInMotionIsASignOfLife_otherAxesAreNotItsOwn() {
        var sent = 0
        val f = StickFilter { _, _ -> sent++ }
        for (t in 0..1000 step 8) assertTrue(f.onAbs(ThorInput.ABS_LX, 3000 + t, 10_000L + t))
        assertTrue("$sent", sent in 8..10)
        assertFalse(f.onAbs(ThorInput.ABS_HAT_X, 1, 12_000L))
    }

    @Test fun whoIsInFront_isAskedAgainOnlyAfterAWindowMoved() {
        val calm = CalmRead<String?>(); var asked = 0
        fun at(t: Long) = calm.get(0, t) { asked++; "game" }
        calm.moved(10_000)
        for (t in 10_000L..11_000L step 500) at(t)
        assertEquals("while it settles", 3, asked)
        for (t in 11_500L..14_500L step 500) at(t)
        assertEquals("then one read stands", 3, asked)
        at(15_000L); assertEquals("an event can be lost", 4, asked)
        calm.moved(15_200); at(15_500L); assertEquals(5, asked)
        calm.get(1, 15_500L) { asked++; null }; assertEquals("each screen its own", 6, asked)
    }
}
