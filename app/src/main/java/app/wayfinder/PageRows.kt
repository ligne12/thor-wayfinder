package app.wayfinder

import app.wayfinder.ui.RowGroups

/*
 * iiSU fork: a page of the panel as iiSU lays a page out. Arranging, every cell is the same size (the grid of 4 x 5); else each row
 * is as high as what it holds (a line of readouts isn't a row of tiles), an empty row takes nothing, and shortcuts side by side
 * are one card. Pure (PageRowsTest).
 */
internal object PageRows {
    /** A section's title over its block, and the room between them (dp). */
    const val TITLE = 23f
    /** What stays free under the rows for iiSU's legend (the window's own margin comes on top). */
    const val LEGEND = 35f

    /** A row's height in dp: [pref]erred, no less than [min] when the page is full, up to [max] when it is nearly empty. */
    data class Want(val min: Float, val pref: Float, val max: Float = pref)

    /** Each row's top and height (an empty one: 0 high), and the room left under the last (dp). */
    class Plan(val tops: List<Float>, val heights: List<Float>, val left: Float)

    /** [equal]: a row of the regular grid; [perfRows]: how many lines Performance has; [bigDetails]: its Big numbers look. */
    fun want(cell: PanelCell, equal: Float, perfRows: Int, bigDetails: Boolean): Want {
        val full = cell.size.w == PanelGridRules.COLS
        return when {
            cell.isShortcut -> Want(58f, 72f, 88f)
            cell.size.h > 1 -> Want(60f, equal)
            cell.name == "details" && full -> if (bigDetails) Want(48f, 58f) else Want(22f, 22f)
            cell.name == "screens" -> Want(TITLE + 38f, TITLE + 44f)
            cell.name == "levels" -> Want(TITLE + 42f, TITLE + 54f)
            cell.name == "brightness" || cell.name == "volume" -> Want(42f, 54f)
            cell.name == "perf" -> Want(TITLE + perfRows * 32f, TITLE + perfRows * 39f)
            else -> Want(60f, equal)
        }
    }

    fun plan(cells: List<PanelCell>, area: Float, gap: Float, want: (PanelCell) -> Want): Plan {
        val rows = (0 until PanelGridRules.ROWS).map { r ->
            cells.filter { r >= it.row && r < it.row + it.size.h }.map(want).takeIf { it.isNotEmpty() }
                ?.let { w -> Want(w.maxOf { it.min }, w.maxOf { it.pref }, w.maxOf { it.max }) }
        }
        val used = rows.filterNotNull()
        val room = area - gap * (used.size - 1).coerceAtLeast(0)
        val pref = used.sumOf { it.pref.toDouble() }.toFloat(); val min = used.sumOf { it.min.toDouble() }.toFloat()
        val spare = used.sumOf { (it.max - it.pref).toDouble() }.toFloat()
        val grow = if (spare > 0f) ((room - LEGEND - pref) / spare).coerceIn(0f, 1f) else 0f
        val heights = rows.map { w ->
            when {
                w == null -> 0f
                pref <= room -> w.pref + (w.max - w.pref) * grow
                min <= room && pref > min -> w.min + (w.pref - w.min) * (room - min) / (pref - min)
                else -> w.min * room / min
            }
        }
        var y = 0f
        val tops = heights.mapIndexed { r, h -> y.also { if (rows[r] != null) y += h + gap } }
        return Plan(tops, heights, area - (y - gap).coerceAtLeast(0f))
    }

    /** Shortcuts side by side in [row], from [col] on: one card. */
    data class Run(val row: Int, val col: Int, val size: Int) {
        fun place(col: Int) = RowGroups.Place(first = col == this.col, last = col == this.col + size - 1)
    }

    fun runs(cells: List<PanelCell>): List<Run> = cells.filter { it.isShortcut }.groupBy { it.row }.flatMap { (row, tiles) ->
        tiles.map { it.col }.sorted().fold(emptyList<Run>()) { runs, c ->
            val last = runs.lastOrNull()
            if (last != null && last.col + last.size == c) runs.dropLast(1) + last.copy(size = last.size + 1) else runs + Run(row, c, 1)
        }
    }
}
