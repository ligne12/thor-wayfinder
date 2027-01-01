package app.wayfinder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ManagerRulesTest {
    private val both = listOf("ClusterTune", "Pulse")

    @Test fun noTunerInstalledMeansNoRow() = assertNull(ManagerRules.current(emptyList(), emptyList()))

    @Test fun everyTunerPausedMeansWayfinder() = assertEquals("Wayfinder", ManagerRules.current(emptyList(), both))

    @Test fun oneRunningManages() = assertEquals("ClusterTune", ManagerRules.current(listOf("ClusterTune"), both))

    @Test fun bothRunningIsAState() {
        val c = ManagerRules.current(both, both)
        assertEquals("Pulse + ClusterTune", c)
        assertEquals(listOf("Pulse", "ClusterTune"), ManagerRules.members(c!!))
        assertEquals("Wayfinder", ManagerRules.onTap(c, null, both))
        assertEquals(c, ManagerRules.onTap("Wayfinder", c, both))
    }

    @Test fun statesAreTheSinglesBothThenWayfinder() {
        assertEquals(listOf("Pulse", "ClusterTune", "Pulse + ClusterTune", "Wayfinder"), ManagerRules.states(both))
        assertEquals(listOf("ClusterTune", "Wayfinder"), ManagerRules.states(listOf("ClusterTune")))
    }

    /** A tuner's tile switches it alone; Wayfinder's pauses both. */
    @Test fun tilesToggle() {
        assertEquals(listOf("Pulse", "ClusterTune"), ManagerRules.toggle(listOf("ClusterTune"), "Pulse"))
        assertEquals(listOf("ClusterTune"), ManagerRules.toggle(both, "Pulse"))
        assertEquals(emptyList<String>(), ManagerRules.toggle(both, "Wayfinder"))
        assertEquals(listOf("Pulse"), ManagerRules.toggle(emptyList(), "Pulse"))
    }

    @Test fun tapGoesBackToThePrevious() = assertEquals("Pulse", ManagerRules.onTap("ClusterTune", "Pulse", both))

    @Test fun tapWithoutPreviousTakesTheNextInOrder() {
        assertEquals("ClusterTune", ManagerRules.onTap("Pulse", null, both))
        assertEquals("Pulse + ClusterTune", ManagerRules.onTap("ClusterTune", null, both))
        assertEquals("Pulse", ManagerRules.onTap("Wayfinder", null, both))
    }

    @Test fun aPreviousNoLongerInstalledIsSkipped() = assertEquals("Wayfinder", ManagerRules.onTap("ClusterTune", "Pulse", listOf("ClusterTune")))

    @Test fun choicesFollowTheOrderAndOnlyInstalledTuners() =
        assertEquals(listOf("ClusterTune", "Wayfinder"), ManagerRules.choices(listOf("ClusterTune")))

    @Test fun stepCyclesTheChoices() {
        assertEquals("Wayfinder", ManagerRules.step("Pulse", both, -1))
        assertEquals("ClusterTune", ManagerRules.step("Pulse", both, 1))
        assertEquals("Wayfinder", ManagerRules.step("Pulse + ClusterTune", both, 1))
        assertEquals("ClusterTune", ManagerRules.step("Pulse + ClusterTune", both, -1))
    }

    @Test fun tapLineSaysWhatTheNextTapDoes() {
        assertEquals("Tap: back to Pulse · hold: options", ManagerRules.tapLine("ClusterTune", "Pulse", both))
        assertEquals("Tap: ClusterTune · hold: options", ManagerRules.tapLine("Pulse", null, both))
        assertEquals("Tap: Wayfinder · hold: options", ManagerRules.tapLine("Pulse + ClusterTune", null, both))
    }

    @Test fun membersOfAState() {
        assertEquals(listOf("ClusterTune"), ManagerRules.members("ClusterTune"))
        assertEquals(emptyList<String>(), ManagerRules.members("Wayfinder"))
    }

    @Test fun pillNamesWhoManagesAndWhoPaused() {
        assertEquals("ClusterTune manages performance · Pulse paused", ManagerRules.pill("ClusterTune", listOf("Pulse")))
        assertEquals("Wayfinder manages performance · ClusterTune and Pulse paused", ManagerRules.pill("Wayfinder", both))
        assertEquals("Pulse manages performance", ManagerRules.pill("Pulse", emptyList()))
        assertEquals("Pulse and ClusterTune manage performance", ManagerRules.pill("Pulse + ClusterTune", emptyList()))
    }

    @Test fun tileLines() {
        assertEquals("Active · Stock", ManagerRules.tileLine(active = true, answering = true, detail = "Stock"))
        assertEquals("Active", ManagerRules.tileLine(active = true, answering = true, detail = null))
        assertEquals("No answer", ManagerRules.tileLine(active = true, answering = false, detail = "Stock"))
        assertEquals("Paused", ManagerRules.tileLine(active = false, answering = true, detail = "Stock"))
    }

    @Test fun aLowerTopSpeedIsALimitLeft() {
        val hw = listOf(2016000, 2803200, 3187200)
        assertFalse(ManagerRules.capLeft(hw, hw))
        assertTrue(ManagerRules.capLeft(listOf(2016000, 2803200, 2400000), hw))
        assertFalse(ManagerRules.capLeft(null, hw))
        assertEquals("Pulse left a CPU limit: open Pulse to clear it", ManagerRules.capWords("Pulse"))
    }

    /** pservice hands back only the first line of a command's output: the count has to be that line. */
    @Test fun aRunningServiceIsReadFromTheFirstLine() {
        assertTrue(ManagerRules.serviceCheck("com.kei.pulse").endsWith("| grep -c ServiceRecord"))
        assertFalse(ManagerRules.serviceRuns("ACTIVITY MANAGER SERVICES (dumpsys activity services)"))
        assertFalse(ManagerRules.serviceRuns("0"))
        assertFalse(ManagerRules.serviceRuns(null))
        assertTrue(ManagerRules.serviceRuns("1\n"))
    }

    /** The new manager applies its own limits: a limit is blamed on a paused tuner only when Wayfinder takes over. */
    @Test fun limitsAreCheckedOnlyWhenWayfinderTakesOver() {
        assertTrue(ManagerRules.checkLimitsAfter("Wayfinder"))
        assertFalse(ManagerRules.checkLimitsAfter("ClusterTune"))
        assertFalse(ManagerRules.checkLimitsAfter("Pulse"))
    }

    /** ClusterTune's profile kept for its return: an unread state keeps it, Stock clears it, a profile replaces it. */
    @Test fun theKeptProfileFollowsWhatWasRead() {
        assertEquals("gaming", ManagerRules.keptProfile(old = "gaming", read = null, stock = "virtual_stock"))
        assertNull(ManagerRules.keptProfile(old = "gaming", read = "virtual_stock", stock = "virtual_stock"))
        assertEquals("quiet", ManagerRules.keptProfile(old = "gaming", read = "quiet", stock = "virtual_stock"))
    }

    @Test fun aPauseThatFailedIsSaid() =
        assertEquals("Couldn't pause ClusterTune: Wayfinder's system service didn't answer", ManagerRules.notPausedWords(listOf("ClusterTune")))

    @Test fun aRunningSwitchSaysWhichTilesChange() {
        val pulse = listOf("Pulse")
        assertEquals(listOf(null, null, null), ManagerRules.ORDER.map { ManagerRules.goingLine(pulse, null, it) })
        assertEquals(listOf(null, "Starting…", null), ManagerRules.ORDER.map { ManagerRules.goingLine(pulse, "Pulse + ClusterTune", it) })
        assertEquals(listOf("Pausing…", null, "Starting…"), ManagerRules.ORDER.map { ManagerRules.goingLine(pulse, "Wayfinder", it) })
        assertEquals(listOf("Starting…", null, "Pausing…"), ManagerRules.ORDER.map { ManagerRules.goingLine(emptyList(), "Pulse", it) })
    }

    @Test fun resumeCommandsAreExplicitAndSafe() {
        for ((name, cmds) in ManagerRules.RESUME) {
            val pkg = ManagerRules.PKG.getValue(name)
            assertTrue(cmds.isNotEmpty())
            assertTrue(cmds.all { it.contains(" -n $pkg/") })
        }
        assertEquals("am force-stop com.kei.pulse", ManagerRules.pauseCommand("Pulse"))
    }
}
