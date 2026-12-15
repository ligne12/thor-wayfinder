package app.wayfinder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelAddAnywhereTest {
    private fun shortcuts(n: Int, skip: Set<Pair<Int, Int>> = emptySet(), prefix: String = "s"): List<PanelCell> =
        (0 until PanelGridRules.ROWS).flatMap { r -> (0 until PanelGridRules.COLS).map { c -> c to r } }
            .filter { it !in skip }.take(n).mapIndexed { i, (c, r) -> PanelCell.shortcut("$prefix$i", c, r) }

    private fun choiceFor(choices: List<AddChoice>, id: String) = choices.first { it.cell.id == id }

    @Test fun freeCell_shortcutHereAtFirstFree() {
        val layout = PanelLayout(listOf(PanelPage(PageNames.PAGE, listOf(PanelCell.shortcut("perf", 0, 0)))))
        val choices = PanelGridRules.addableAnywhere(layout, 0, listOf("perf", "lock"))
        assertEquals(AddChoice(PanelCell.shortcut("lock", 1, 0), AddWhere.HERE), choiceFor(choices, PanelCell.SHORTCUT + "lock"))
        assertTrue(choices.none { it.cell.id == PanelCell.SHORTCUT + "perf" })
    }

    @Test fun onPanel_notListed() {
        val layout = PanelLayout(listOf(PanelPage(PageNames.PAGE, emptyList()),
            PanelPage(PageNames.PAGE, listOf(PanelCell.widget("media", 0, 0, CellSize.S4x1)))))
        assertTrue(PanelGridRules.addableAnywhere(layout, 0, emptyList()).none { it.cell.id == PanelCell.WIDGET + "media" })
    }

    @Test fun widgetTooBig_newPage() {
        val full = PanelPage(PageNames.PAGE, shortcuts(PanelGridRules.CELLS - 1))
        val layout = PanelLayout(listOf(full, PanelPage(PageNames.PAGE, emptyList())))
        val levels = choiceFor(PanelGridRules.addableAnywhere(layout, 0, emptyList()), PanelCell.WIDGET + "levels")
        assertEquals(AddWhere.NEW_PAGE, levels.where)
        assertEquals(CellSize.S4x1, levels.cell.size)
    }

    @Test fun fourPages_noRoom() {
        val layout = PanelLayout(List(PanelGridRules.MAX_PAGES) { p -> PanelPage(PageNames.PAGE, shortcuts(PanelGridRules.CELLS, prefix = "p$p-")) })
        val choices = PanelGridRules.addableAnywhere(layout, 0, listOf("lock"))
        assertEquals(AddWhere.NO_ROOM, choiceFor(choices, PanelCell.WIDGET + "levels").where)
        assertEquals(AddWhere.NO_ROOM, choiceFor(choices, PanelCell.SHORTCUT + "lock").where)
    }

    @Test fun newPage_respectsPinnedDetails() {
        val topRow = (0 until PanelGridRules.COLS).map { it to 0 }.toSet()
        val layout = PanelLayout(listOf(PanelPage(PageNames.PAGE, shortcuts(PanelGridRules.CELLS - PanelGridRules.COLS, skip = topRow))),
            pinned = PanelCell.widget("details", 0, 0, CellSize.S4x1))
        val levels = choiceFor(PanelGridRules.addableAnywhere(layout, 0, emptyList()), PanelCell.WIDGET + "levels")
        assertEquals(AddWhere.NEW_PAGE, levels.where)
        val (next, at) = PanelGridRules.placeChoice(layout, 0, levels)!!
        assertEquals(1, at)
        assertEquals(listOf(PanelCell.widget("levels", 0, 1, CellSize.S4x1)), next.pages[1].cells)
    }

    @Test fun placeHere_returnsSamePage() {
        val layout = PanelLayout(listOf(PanelPage(PageNames.PAGE, emptyList())))
        val lock = choiceFor(PanelGridRules.addableAnywhere(layout, 0, listOf("lock")), PanelCell.SHORTCUT + "lock")
        val (next, at) = PanelGridRules.placeChoice(layout, 0, lock)!!
        assertEquals(0, at)
        assertEquals(listOf(PanelCell.shortcut("lock", 0, 0)), next.pages[0].cells)
    }

    @Test fun noRoom_placesNothing() {
        val layout = PanelLayout(List(PanelGridRules.MAX_PAGES) { p -> PanelPage(PageNames.PAGE, shortcuts(PanelGridRules.CELLS, prefix = "p$p-")) })
        assertNull(PanelGridRules.placeChoice(layout, 0, AddChoice(PanelCell.shortcut("lock", 0, 0), AddWhere.NO_ROOM)))
    }
}
