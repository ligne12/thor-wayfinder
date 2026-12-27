package app.wayfinder.keyboard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TypesAsKeysTest {
    @Test fun onlyDroidDeckOnTheSecondScreen() {
        assertTrue(KeyboardRules.typesAsKeys("com.droiddeck.launcher") { 4 })
        assertFalse(KeyboardRules.typesAsKeys("com.droiddeck.launcher") { 0 })
        assertFalse(KeyboardRules.typesAsKeys("com.discord") { error("no need to look for the screen") })
        assertFalse(KeyboardRules.typesAsKeys(null) { 4 })
    }
}
