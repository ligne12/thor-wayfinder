package app.wayfinder

import app.wayfinder.PowerMenuRules.Act
import app.wayfinder.PowerMenuRules.Hold
import org.junit.Assert.assertEquals
import org.junit.Test

class PowerMenuRulesTest {
    private val POWER = ThorInput.KEY_POWER; private val UP = ThorInput.KEY_VOL_UP; private val DOWN = ThorInput.KEY_VOL_DOWN

    @Test fun hold_startsOnAPress_endsOnItsRelease() {
        val k = PowerMenuRules.Keys()
        assertEquals(Hold.START, k.on(POWER, 1, screenOn = true))
        assertEquals(Hold.CANCEL, k.on(POWER, 0, screenOn = true))
        assertEquals(Hold.NONE, k.on(POWER, 0, screenOn = true))
    }

    @Test fun hold_thatWakesTheScreen_opensNothing() {
        val k = PowerMenuRules.Keys()
        assertEquals(Hold.NONE, k.on(POWER, 1, screenOn = false))
        assertEquals(Hold.NONE, k.on(POWER, 0, screenOn = true))
    }

    @Test fun hold_withAVolumeKey_isAndroidsScreenshot_inEitherOrder() {
        val k = PowerMenuRules.Keys()
        assertEquals(Hold.START, k.on(POWER, 1, screenOn = true))
        assertEquals(Hold.CANCEL, k.on(DOWN, 1, screenOn = true))
        k.on(POWER, 0, screenOn = true)
        assertEquals(Hold.NONE, k.on(POWER, 1, screenOn = true))     // the volume key is still down
        k.on(POWER, 0, screenOn = true); k.on(DOWN, 0, screenOn = true)
        assertEquals(Hold.START, k.on(POWER, 1, screenOn = true))
    }

    @Test fun hold_otherKeysChangeNothing() {
        val k = PowerMenuRules.Keys()
        assertEquals(Hold.NONE, k.on(UP, 1, screenOn = true)); assertEquals(Hold.NONE, k.on(UP, 0, screenOn = true))
        k.on(POWER, 1, screenOn = true)
        assertEquals(Hold.NONE, k.on(ThorInput.KEY_AYN, 1, screenOn = true))
    }

    @Test fun acts_askTwiceOnlyWithAGameOpen_neverForSleep() {
        assertEquals(true, PowerMenuRules.acts(Act.SLEEP, asked = null, game = "Sable"))
        assertEquals(true, PowerMenuRules.acts(Act.RESTART, asked = null, game = null))
        assertEquals(false, PowerMenuRules.acts(Act.RESTART, asked = null, game = "Sable"))
        assertEquals(true, PowerMenuRules.acts(Act.RESTART, asked = Act.RESTART, game = "Sable"))
        assertEquals(false, PowerMenuRules.acts(Act.SHUT_DOWN, asked = Act.RESTART, game = "Sable"))   // asked for the other one
    }
}
