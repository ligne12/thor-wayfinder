package app.wayfinder

import app.wayfinder.DirectAtFull.Act
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Thomas: Direct power once the battery is full on the charger. */
class DirectAtFullTest {
    @Test fun fullOnTheCharger_turnsDirectPowerOn() {
        val r = DirectAtFull()
        assertEquals(Act.NONE, r.update(plugged = true, level = 99, direct = false, settling = false))
        assertEquals(Act.ON, r.update(plugged = true, level = 100, direct = false, settling = false))
        assertTrue(r.ours)
    }

    @Test fun unplugged_turnsOursOff_andTheNextPlugChargesThenRestsAgain() {
        val r = DirectAtFull(ours = true)
        assertEquals(Act.OFF, r.update(plugged = false, level = 100, direct = true, settling = false))
        assertFalse(r.ours)
        assertEquals(Act.NONE, r.update(plugged = true, level = 97, direct = false, settling = false))
        assertEquals(Act.ON, r.update(plugged = true, level = 100, direct = false, settling = false))
    }

    @Test fun turnedOffByHand_staysOffUntilUnplugged() {
        val r = DirectAtFull(ours = true)
        assertEquals(Act.NONE, r.update(plugged = true, level = 100, direct = false, settling = false))
        assertEquals(Act.NONE, r.update(plugged = true, level = 100, direct = false, settling = false))
        r.update(plugged = false, level = 100, direct = false, settling = false)
        assertEquals(Act.ON, r.update(plugged = true, level = 100, direct = false, settling = false))
    }

    @Test fun directPowerTurnedOnByHand_isLeftAlone() {
        val r = DirectAtFull()
        assertEquals(Act.NONE, r.update(plugged = true, level = 100, direct = true, settling = false))
        assertEquals(Act.NONE, r.update(plugged = false, level = 100, direct = true, settling = false))
    }

    @Test fun droppedTo90OnTheCharger_rechargesThenRestsAgain() {
        val r = DirectAtFull(ours = true)
        assertEquals(Act.NONE, r.update(plugged = true, level = 91, direct = true, settling = false))
        assertEquals(Act.OFF, r.update(plugged = true, level = 90, direct = true, settling = false))
        assertEquals(Act.NONE, r.update(plugged = true, level = 95, direct = false, settling = false))
        assertEquals(Act.ON, r.update(plugged = true, level = 100, direct = false, settling = false))
    }

    @Test fun whileOurSwitchSettles_nothingIsReadAsAHandChange() {
        val r = DirectAtFull(ours = true)
        assertEquals(Act.NONE, r.update(plugged = true, level = 100, direct = false, settling = true))
        assertTrue(r.ours)
    }

    @Test fun unknownLevel_doesNothing() {
        val r = DirectAtFull()
        assertEquals(Act.NONE, r.update(plugged = true, level = null, direct = false, settling = false))
    }
}
