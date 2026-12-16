package app.wayfinder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageRowsTest {
    private val gap = 8f
    private val area = 409.6f                              // the bottom screen's page
    private val equal = (area - 4 * gap) / 5
    private fun w(name: String, row: Int, size: CellSize = CellSize.S4x1, col: Int = 0) = PanelCell.widget(name, col, row, size)
    private fun s(col: Int, row: Int) = PanelCell.shortcut("t$col$row", col, row)
    private fun plan(cells: List<PanelCell>, perfRows: Int = 2) =
        PageRows.plan(cells, area, gap) { PageRows.want(it, equal, perfRows, bigDetails = false) }
    private val widgets = listOf(w("details", 0)) + (0..3).map { s(it, 1) } + listOf(w("screens", 2), w("levels", 3), w("perf", 4))

    @Test fun eachRowIsAsHighAsWhatItHolds_andTheLegendFits() {
        val p = plan(widgets)
        assertEquals(22f, p.heights[0], 0.1f)
        assertTrue(p.heights[1] > 3 * p.heights[0])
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

    @Test fun neighboursShareACard_aHoleOrAWidgetEndsIt() {
        assertEquals(listOf(PageRows.Run(0, 0, 4)), PageRows.runs((0..3).map { s(it, 0) }))
        assertEquals(listOf(PageRows.Run(0, 0, 1), PageRows.Run(0, 2, 2)), PageRows.runs(listOf(s(3, 0), s(0, 0), s(2, 0))))
        assertEquals(listOf(PageRows.Run(1, 2, 2)), PageRows.runs(listOf(w("volume", 1, CellSize.S2x1), s(2, 1), s(3, 1))))
        val run = PageRows.Run(0, 1, 3)
        assertTrue(run.place(1).first && !run.place(1).last && run.place(3).last && !run.place(2).first)
    }
}
