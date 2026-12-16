package app.wayfinder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageRowsTest {
    private val gap = 6f
    private val area = 411.6f                              // the bottom screen's page
    private val equal = (area - 4 * gap) / 5
    private fun w(name: String, row: Int, size: CellSize = CellSize.S4x1, col: Int = 0) = PanelCell.widget(name, col, row, size)
    private fun s(col: Int, row: Int) = PanelCell.shortcut(listOf("fps", "lock", "swap", "wifi")[col], col, row)   // a row of four themes
    private fun plan(cells: List<PanelCell>, perfRows: Int = 2) =
        PageRows.plan(cells, area, gap) { PageRows.want(it, equal, perfRows, bigDetails = false) }
    private val widgets = listOf(w("details", 0)) + (0..3).map { s(it, 1) } + listOf(w("screens", 2), w("levels", 3), w("perf", 4))

    @Test fun eachRowIsAsHighAsWhatItHolds_andTheLegendFits() {
        val p = plan(widgets)
        assertEquals(24f, p.heights[0], 0.1f)
        assertTrue(p.heights[1] > 2.5f * p.heights[0])
        assertTrue("left ${p.left}", p.left >= PageRows.LEGEND)
        for (r in 0..3) assertEquals(p.tops[r] + p.heights[r] + gap, p.tops[r + 1], 0.1f)
    }

    @Test fun tooMuch_shrinksAndNeverSpills() {
        val full = (0..4).flatMap { r -> (0..3).map { s(it, r) } }
        assertTrue(plan(full).left >= -0.1f)
        assertTrue(plan(widgets, perfRows = 3).left >= -0.1f)
    }

    @Test fun anEmptyRowTakesNothing() {
        val p = plan(listOf(s(0, 0), s(0, 3)))
        assertEquals(0f, p.heights[1], 0f)
        assertEquals(p.heights[0] + gap, p.tops[3], 0.1f)
    }

    @Test fun fewTiles_growButKeepTheLegend() {
        val p = plan((0..3).flatMap { r -> (0..3).map { s(it, r) } })
        assertTrue(p.heights[0] > 73f)
        assertTrue(p.left >= PageRows.LEGEND - 0.1f)
    }

    @Test fun aRowOfOneThemeSaysIt_aMixedOneOrAWidgetDoesNot() {
        fun t(id: String, col: Int, row: Int) = PanelCell.shortcut(id, col, row)
        val cells = listOf(t("fps", 0, 0), t("shot", 1, 0), t("lock", 0, 1), t("swap", 1, 1), t("wifi", 0, 2), w("volume", 2, CellSize.S2x1, col = 2))
        assertEquals(listOf("Capture", null, null, null, null), PageRows.titles(cells))
        val p = plan(cells)
        assertEquals(PageRows.THEME, p.inset(0), 0f); assertEquals(0f, p.inset(1), 0f)
        assertTrue(p.heights[0] > p.heights[1] + PageRows.THEME - 1f)
    }

    @Test fun fourThemes_fitWithTheirTitlesAndTheLegend() {
        val ids = listOf(listOf("fps", "shot", "record"), listOf("controls", "aynmouse", "lights", "lightsonoff"), listOf("recents", "pairs", "clear", "guide"), listOf("wifi", "bt", "dnd", "keepon"))
        val p = plan(ids.flatMapIndexed { r, row -> row.mapIndexed { c, id -> PanelCell.shortcut(id, c, r) } })
        assertEquals(listOf("Capture", "Controls", "Apps", "System", null), p.titles)
        assertTrue("left ${p.left}", p.left >= PageRows.LEGEND - 0.1f)
        assertTrue(p.heights[0] - PageRows.THEME >= 60f)
    }

    @Test fun everyShortcutHasItsTheme() {
        val themed = ShortcutTheme.entries.flatMap { it.ids.toList() }
        assertEquals(themed.size, themed.toSet().size)
        assertEquals(emptyList<String>(), PanelShortcuts.CATALOG.keys.filter { it !in themed })
    }
}
