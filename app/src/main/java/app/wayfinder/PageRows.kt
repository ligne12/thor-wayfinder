package app.wayfinder

/*
 * iiSU fork: a page of the panel as iiSU lays a page out. Arranging, every cell is the same size (the grid of 4 x 5); else each row
 * is as high as what it holds (a line of readouts isn't a row of tiles), an empty row takes nothing, and a row of shortcuts about
 * the same thing says it over them ([ShortcutTheme]). Pure (PageRowsTest).
 */
internal object PageRows {
    /** A section's title over its block, and the room between them (dp). */
    const val TITLE = 25f
    /** The same over a row of shortcuts of one theme. */
    const val THEME = 21f
    /** What stays free under the rows for iiSU's legend (the window's own margin comes on top). */
    const val LEGEND = 41f

    /** A row's height in dp: [pref]erred, no less than [min] when the page is full, up to [max] when it is nearly empty. */
    data class Want(val min: Float, val pref: Float, val max: Float = pref)

    /** Each row's top and height (an empty one: 0 high), the title over its shortcuts, and the room left under the last (dp). */
    class Plan(val tops: List<Float>, val heights: List<Float>, val titles: List<String?>, val left: Float) {
        /** Where a row's cells start: under its title. */
        fun inset(row: Int): Float = if (titles[row] == null) 0f else THEME
    }

    /** The titles of a page's rows: where every cell is a shortcut of one theme. */
    fun titles(cells: List<PanelCell>): List<String?> = (0 until PanelGridRules.ROWS).map { r ->
        cells.filter { r >= it.row && r < it.row + it.size.h }.let { row ->
            if (row.any { !it.isShortcut }) null else row.map { ShortcutTheme.of(it.name) }.distinct().singleOrNull()?.title
        }
    }

    /** [equal]: a row of the regular grid; [perfRows]: how many lines Performance has; [bigDetails]: its Big numbers look. */
    fun want(cell: PanelCell, equal: Float, perfRows: Int, bigDetails: Boolean): Want {
        val full = cell.size.w == PanelGridRules.COLS
        return when {
            cell.isShortcut -> Want(52f, 68f, 88f)
            cell.size.h > 1 -> Want(60f, equal)
            cell.name == "details" && full -> if (bigDetails) Want(48f, 58f) else Want(24f, 24f)
            cell.name == "screens" -> Want(TITLE + 36f, TITLE + 40f)
            cell.name == "levels" -> Want(TITLE + 42f, TITLE + 50f)
            cell.name == "brightness" || cell.name == "volume" -> Want(42f, 54f)
            cell.name == "perf" -> Want(TITLE + perfRows * 32f, TITLE + perfRows * 41f)
            else -> Want(60f, equal)
        }
    }

    fun plan(cells: List<PanelCell>, area: Float, gap: Float, want: (PanelCell) -> Want): Plan {
        val titles = titles(cells)
        val rows = (0 until PanelGridRules.ROWS).map { r ->
            val top = if (titles[r] == null) 0f else THEME
            cells.filter { r >= it.row && r < it.row + it.size.h }.map(want).takeIf { it.isNotEmpty() }
                ?.let { w -> Want(top + w.maxOf { it.min }, top + w.maxOf { it.pref }, top + w.maxOf { it.max }) }
        }
        val used = rows.filterNotNull()
        val pref = used.sumOf { it.pref.toDouble() }.toFloat(); val min = used.sumOf { it.min.toDouble() }.toFloat()
        // the legend keeps its place as long as the rows can still be read
        val room = (area - gap * (used.size - 1).coerceAtLeast(0)).let { if (min <= it - LEGEND) it - LEGEND else it }
        val spare = used.sumOf { (it.max - it.pref).toDouble() }.toFloat()
        // only a page of nothing but tiles has them grow: beside widgets they keep their size
        val grow = if (spare > 0f && cells.all { it.isShortcut }) ((room - pref) / spare).coerceIn(0f, 1f) else 0f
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
        return Plan(tops, heights, titles, area - (y - gap).coerceAtLeast(0f))
    }
}

/** iiSU fork: what a shortcut is about; a row of one theme is titled by it. An app, a pair or a page of the user's: Apps. */
internal enum class ShortcutTheme(val title: String, vararg val ids: String) {
    CAPTURE("Capture", "fps", "shot", "record"),
    CONTROLS("Controls", "controls", "deck", "lock", "gyro", "aynmouse", "aynvmouse", "style", "trigger", "vibration", "lights", "lightsonoff"),
    APPS("Apps", "swap", "recents", "clear", "closeapp", "pairs", "guide", "hub"),
    SOUND("Sound", "speaker", "boost", "speakereq"),
    SYSTEM("System", "wifi", "bt", "airplane", "dnd", "rotate", "location", "saver", "dark", "night", "dim", "invert", "hotspot", "cast", "perf",
        "clustertune", "fan", "fancurve", "hz", "landscape", "bypass", "limit80", "sleep", "keepon", "bottomoff", "wfoff", "poweroff");

    companion object {
        private val byId = entries.flatMap { t -> t.ids.map { it to t } }.toMap()
        fun of(id: String): ShortcutTheme = byId[id] ?: APPS
    }
}
