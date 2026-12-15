package app.wayfinder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Part 7's final review: each finding pinned. */
class PanelReviewFixesTest {
    /** Important 1: a tuner check by name breaks with "Pulse + ClusterTune"; only Tuners.kt and OtherApps (per tuner) may. */
    @Test fun noPulseNameComparisons() {
        val src = File("src/main/java/app/wayfinder")
        val bad = src.walkTopDown().filter { it.isFile && it.extension == "kt" && it.name !in setOf("Tuners.kt", "OtherApps.kt") }
            .flatMap { f -> f.readLines().mapIndexedNotNull { i, l -> if (Regex("""[!=]= "Pulse"|"Pulse" [!=]=""").containsMatchIn(l)) "${f.name}:${i + 1}" else null } }
            .toList()
        assertEquals(emptyList<String>(), bad)
    }

    /** Important 2: the (+) during a lift puts the lifted widget back first (its working copy would drop the add). */
    @Test fun openAdd_cancelsALift() {
        var cancelled = false
        val ui = PanelUi().apply { addAt = Spot(0, 0) }
        ui.openAddAnywhere { cancelled = true }
        assertTrue(cancelled); assertTrue(ui.addAnywhere); assertNull(ui.addAt)
    }

    /** Important 3: the names scroll by the width their box really has (L1 / R1 take some). */
    @Test fun namesRoom_leavesTheBadgesOut() {
        assertEquals(199f, PanelHeaderFit.namesRoom(275f, pad = true), 0.01f)
        assertEquals(275f, PanelHeaderFit.namesRoom(275f, pad = false), 0.01f)
        assertTrue(PanelHeaderFit.tabsScroll(PanelHeaderFit.namesRoom(275f, pad = true), 250f))
    }

    /** Important 4: "On a new page" is a usable choice, never dimmed; "No room" and a blocked shortcut are. */
    @Test fun dimmed_onlyWhenItCantGo() {
        assertFalse(AddWords.dimmed(AddWhere.NEW_PAGE, blocked = false))
        assertTrue(AddWords.dimmed(AddWhere.NO_ROOM, blocked = false))
        assertTrue(AddWords.dimmed(null, blocked = true))
        assertFalse(AddWords.dimmed(null, blocked = false))
    }

    /** Important 5: closing the (+) list gives the focus back to the header, a spot's list to its cell. */
    @Test fun focusAfterDismiss_neverLost() {
        assertEquals(FOCUS_HEADER, AddWords.focusAfterDismiss(null))
        assertEquals("free:1,2", AddWords.focusAfterDismiss("free:1,2"))
    }
}
