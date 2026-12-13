package app.wayfinder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TunerRulesTest {
    @Test fun none_isNull() = assertNull(TunerRules.label(emptyList()))

    @Test fun one_isItsName() {
        assertEquals("Pulse", TunerRules.label(listOf("Pulse")))
        assertEquals("ClusterTune", TunerRules.label(listOf("ClusterTune")))
    }

    @Test fun both_pulseFirst() = assertEquals("Pulse + ClusterTune", TunerRules.label(listOf("ClusterTune", "Pulse")))

    @Test fun pulse_ownsFanAndHz_whateverElse() {
        assertTrue(TunerRules.pulse(listOf("ClusterTune", "Pulse")))
        assertFalse(TunerRules.pulse(listOf("ClusterTune")))
    }

    @Test fun clusterTune_withPulseToo() {
        assertTrue(TunerRules.clusterTune(listOf("ClusterTune", "Pulse")))
        assertFalse(TunerRules.clusterTune(listOf("Pulse")))
    }

    @Test fun manages_agreesWithTheLabel() {
        assertEquals("Pulse manages the CPU: Wayfinder leaves performance to it", TunerRules.manages("Pulse"))
        assertEquals("Pulse + ClusterTune manage the CPU: Wayfinder leaves performance to them", TunerRules.manages("Pulse + ClusterTune"))
    }

    @Test fun line_agreesWithTheLabel() {
        assertEquals("Pulse manages the CPU", TunerRules.line("Pulse"))
        assertEquals("Pulse + ClusterTune manage the CPU", TunerRules.line("Pulse + ClusterTune"))
    }
}
