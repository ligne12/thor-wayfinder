package app.wayfinder.ui

import android.os.VibrationEffect.EFFECT_CLICK
import android.os.VibrationEffect.EFFECT_HEAVY_CLICK
import android.os.VibrationEffect.EFFECT_TICK
import app.wayfinder.ui.Haptics.Feel
import org.junit.Assert.assertEquals
import org.junit.Test

class HapticsTest {
    // iiSU's own recipe (its code, 0.0.7.5)
    @Test fun effect_followsIisusLevel() {
        for (weak in listOf("weak", null, "something new")) {   // not read: iiSU's default
            assertEquals(EFFECT_TICK, Haptics.effect(weak, Feel.LIGHT))
            assertEquals(EFFECT_CLICK, Haptics.effect(weak, Feel.MEDIUM))
            assertEquals(EFFECT_CLICK, Haptics.effect(weak, Feel.HEAVY))
        }
        assertEquals(EFFECT_CLICK, Haptics.effect("strong", Feel.LIGHT))
        assertEquals(EFFECT_HEAVY_CLICK, Haptics.effect("strong", Feel.MEDIUM))
        assertEquals(EFFECT_HEAVY_CLICK, Haptics.effect("strong", Feel.HEAVY))
    }

    @Test fun effect_offIsSilentForEverything() {
        for (f in Feel.values()) assertEquals(null, Haptics.effect("off", f))
    }

    @Test fun effect_confirmIsFeltOverAGame() {
        for (l in listOf("weak", "strong", null)) assertEquals(EFFECT_HEAVY_CLICK, Haptics.effect(l, Feel.CONFIRM))
    }
}
