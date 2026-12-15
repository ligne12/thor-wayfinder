package app.wayfinder

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** Thomas wants 60 / 120 Hz from the panel with Pulse installed: Pulse only sets a frame-rate target per game (ARMSX2),
 *  so the panel's manual switches (the Refresh rate tile, the Performance widget's) act; per-game Hz still stands down. */
class PanelHzTest {
    private val src = File("src/main/java/app/wayfinder")

    @Test fun panelHzSwitchesNeverDeferToPulse() {
        val bad = listOf("PanelShortcuts.kt", "PanelWidgetsMore.kt").flatMap { name ->
            File(src, name).readLines().mapIndexedNotNull { i, l ->
                if ("leftToPulse(\"the refresh rate\")" in l) "$name:${i + 1}" else null
            }
        }
        assertEquals(emptyList<String>(), bad)
    }

    @Test fun perGameHzStillStandsDownForPulse() {
        val fas = File(src, "ForegroundAppService.kt").readText()
        assertEquals(true, "if (pulse) null else cfgs.mapNotNull { it.hz }" in fas)
    }
}
