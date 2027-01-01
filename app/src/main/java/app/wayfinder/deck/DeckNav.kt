package app.wayfinder.deck

import app.wayfinder.keyboard.WeightedRows

/**
 * b19 (H1a): Keyboard & mouse driven by the controller — the cells it draws, as rows, and the lit cell's moves (pure:
 * DeckNavTest). The rows are what [DeckPanel] draws, top to bottom: the header (iiSU fork: the keyboard's bar, or the copied
 * texts in its place while they are open; on Pads the pads' tabs and the Guide under it), on the PC keys the two mouse
 * buttons, the pad's keys (blank cells left out: My pad's), the trackpad's buttons one under the other and its settings, My pad's "Make them" button when it has none,
 * on Pads the footer's switch. Left / Right move along a row
 * and round it; Up / Down go to the cell nearest by position (the rows' weights: [WeightedRows], as on Wayfinder Keyboard)
 * and stop at the top and the bottom row.
 */
internal object DeckNav {
    /** A cell the controller can light: its [id] (what the deck runs: [InputDeckOverlay.runCell]) and its width. */
    /** b3zc (O-Y2-4): [careful], a key a stray A must not meet by chance ([DeckKey.careful]). */
    data class Cell(val id: String, val weight: Float = 1f, val careful: Boolean = false)
    /** Where the light is: cell [col] of row [row]. */
    data class Lit(val row: Int, val col: Int)

    const val CLOSE = "close"
    const val GYRO = "gyro"
    const val MAKE = "make"
    /** iiSU fork: the bar's modes ([app.wayfinder.keyboard.ModeCapsule]). */
    const val TEXT = "mode:text"
    const val PC = "mode:pc"
    const val PADS = "mode:pads"
    const val CLIPBOARD = "clipboard"
    /** b2 (switch): the footer's "Use the controller here" switch (it replaced "Give the controller to the game": the deck
     *  opens on the screen the controller isn't on, so the game has it already; A on it gives it back, as B does). */
    const val USE = "use"
    /** b3za (Z5-S3): the Guide tab's "Retry" while its page could not load (its body: the light lands on it). */
    const val RETRY = "guide:retry"
    private const val TP_MODE = "tp:mode:"
    const val TP_LEFT = "tp:left"
    const val TP_MIDDLE = "tp:middle"
    const val TP_RIGHT = "tp:right"
    const val TP_POINTER = "tp:pointer"
    const val TP_SLOWER = "tp:slower"
    const val TP_FASTER = "tp:faster"
    private const val TAB = "tab:"
    private const val KEY = "key:"
    private const val CLIP = "clip:"

    fun tab(padId: String) = "$TAB$padId"
    fun key(row: Int, col: Int) = "$KEY$row:$col"
    fun clip(i: Int) = "$CLIP$i"
    fun mode(m: DeckShown.Mode) = "$TP_MODE${m.id}"
    /** The trackpad mode a cell of its capsule picks; null for another cell. */
    fun modeOf(id: String): DeckShown.Mode? = DeckShown.Mode.values().firstOrNull { mode(it) == id }
    /** The pad a tab's cell opens; null for another cell. */
    fun tabOf(id: String): String? = id.takeIf { it.startsWith(TAB) }?.removePrefix(TAB)
    /** A key cell's place in its pad's rows (blank cells counted, as the pad has them); null for another cell. */
    fun keyOf(id: String): Pair<Int, Int>? = id.takeIf { it.startsWith(KEY) }?.removePrefix(KEY)?.split(':')
        ?.takeIf { it.size == 2 }?.let { (r, c) -> r.toIntOrNull()?.let { rr -> c.toIntOrNull()?.let { rr to it } } }
    /** A clipboard text's place in the row; null for another cell. */
    fun clipOf(id: String): Int? = id.takeIf { it.startsWith(CLIP) }?.removePrefix(CLIP)?.toIntOrNull()

    /** The trackpad's mode: Mouse, Touch or Direct ([DeckSettings.touchMode], [DeckSettings.directTouch]). */
    enum class Trackpad { MOUSE, TOUCH, DIRECT }

    /**
     * What the deck draws now — the inputs [DeckPanel] reads. [pads]: the pads' tabs in order (none for the guide alone);
     * [gyro]: the gyro's tab shows; one body: [keys] (the pad's rows) or [trackpad] or [makeOwn] (My pad with no buttons), none
     * for the Guide; [modes]: the trackpad modes its capsule shows; [clips]: the copied texts in the bar's place (null: closed); [pcKeys]: the PC keys (no tabs, no footer);
     * [guideOnly]: the guide alone.
     */
    data class Shown(
        val pads: List<String>,
        val gyro: Boolean = false,
        val keys: List<List<DeckKey>>? = null,
        val trackpad: Trackpad? = null,
        val modes: List<DeckShown.Mode> = DeckShown.Mode.values().toList(),
        val makeOwn: Boolean = false,
        val clips: Int? = null,
        val pcKeys: Boolean = false,
        val guideOnly: Boolean = false,
        /** b3za (Z5-S3): the Guide's page could not load: its Retry is the body. */
        val retry: Boolean = false,
        /** 1.5.1 (panel): GitHub #166, where the trackpad's plus and minus sit ([PointerSpeed.Side]); the light's order
         *  follows the screen. */
        val speedSide: PointerSpeed.Side = PointerSpeed.Side.RIGHT,
    )

    /** The rows the controller walks, top to bottom ([Shown]); a row with no cell is left out. */
    fun rows(s: Shown): List<List<Cell>> {
        val out = ArrayList<List<Cell>>()
        out += when {
            s.guideOnly -> listOf(Cell(CLOSE))
            s.clips != null -> (0 until s.clips).map { Cell(clip(it)) } + Cell(CLIPBOARD)
            else -> listOfNotNull(Cell(TEXT), Cell(PC), Cell(PADS), Cell(GYRO).takeIf { s.gyro }, Cell(CLIPBOARD), Cell(CLOSE))
        }
        if (s.pcKeys) { out += listOf(Cell(TP_LEFT)); out += listOf(Cell(TP_RIGHT)) }
        else if (!s.guideOnly) out += s.pads.map { Cell(tab(it)) } + Cell(tab(PAD_GUIDE))
        s.keys?.forEachIndexed { r, row ->
            val cells = row.withIndex().filter { it.value.label.isNotEmpty() }.map { (c, k) -> Cell(key(r, c), k.weight, k.careful) }
            if (cells.isNotEmpty()) out += cells
        }
        s.trackpad?.let { t ->
            if (t == Trackpad.MOUSE) for (b in listOf(TP_LEFT, TP_MIDDLE, TP_RIGHT)) out += listOf(Cell(b))
            // 1.5.1 (GitHub #166): the speed cells where the line draws them: after the modes (right), before them (left), or none
            val speed = if (s.speedSide == PointerSpeed.Side.OFF) emptyList() else listOf(Cell(TP_SLOWER), Cell(TP_FASTER))
            val modes = s.modes.map { Cell(mode(it)) }
            out += if (t == Trackpad.DIRECT) modes + Cell(TP_POINTER) else if (s.speedSide == PointerSpeed.Side.LEFT) speed + modes else modes + speed
        }
        if (s.makeOwn) out += listOf(Cell(MAKE))
        if (s.retry) out += listOf(Cell(RETRY))
        if (!s.pcKeys && !s.guideOnly) out += listOf(Cell(USE))
        return out
    }

    /** Where cell [id] is in [rows]; null = not there. */
    fun find(rows: List<List<Cell>>, id: String?): Lit? {
        if (id == null) return null
        rows.forEachIndexed { r, row -> row.indexOfFirst { it.id == id }.takeIf { it >= 0 }?.let { return Lit(r, it) } }
        return null
    }

    private fun weights(row: List<Cell>) = row.map { it.weight }
    private fun header(row: List<Cell>) = row.any { it.id == CLOSE || it.id == CLIPBOARD || tabOf(it.id) != null }
    private fun footer(row: List<Cell>) = row.any { it.id == USE }
    private fun body(rows: List<List<Cell>>) = rows.indices.filter { !header(rows[it]) && !footer(rows[it]) }

    /** Where the light starts: the middle of the pad's middle row (Wayfinder Keyboard's), else [prefer] (the open pad's tab),
     *  else the first cell. */
    fun first(rows: List<List<Cell>>, prefer: String? = null): Lit {
        val b = body(rows)
        if (b.isNotEmpty()) { val r = b[(b.size - 1) / 2]; return Lit(r, rows[r].size / 2) }
        return find(rows, prefer) ?: Lit(0, 0)
    }

    /** Row [r] of [rows] is the pad's: not the header, not the footer. */
    fun inPad(rows: List<List<Cell>>, r: Int): Boolean = rows.getOrNull(r)?.let { !header(it) && !footer(it) } == true

    /** One step from [from]: [dx] along the row and round it, or [dy] to the nearest cell of the row above / below (none past
     *  the top or the bottom: it stays). [left]: the pad's cell the light left for the header or the footer — back into the
     *  pad from there, the light lands on it (Wayfinder Keyboard's bar: "Down back to the key it left"). */
    fun move(rows: List<List<Cell>>, from: Lit, dx: Int, dy: Int, left: String? = null): Lit {
        if (rows.isEmpty()) return from
        val r = from.row.coerceIn(0, rows.lastIndex)
        val c = from.col.coerceIn(0, rows[r].lastIndex)
        if (dy != 0) {
            val to = (r + dy).coerceIn(0, rows.lastIndex)
            if (to == r) return Lit(r, c)
            if (!inPad(rows, r)) find(rows, left)?.takeIf { it.row == to }?.let { return it }
            return Lit(to, WeightedRows.nearest(weights(rows[r]), c, weights(rows[to])))
        }
        if (dx != 0) return Lit(r, (c + dx).mod(rows[r].size))
        return Lit(r, c)
    }

    /** b3za (Z5-S2): the light after a pad change ([now]): the cell that pad had lit ([saved], L1 / R1 back to it), else the
     *  same cell as before ([lit]), else [keep]'s nearest. */
    fun onTab(now: List<List<Cell>>, saved: String?, lit: String?, old: List<List<Cell>>, at: Lit): Lit =
        find(now, saved) ?: notCareful(now, find(now, lit) ?: keep(old, at, now))

    /** b3zc (O-Y2-4): a light that a tab change (not the user) put on a [Cell.careful] key (the Emulator's Load state, where
     *  one stray A loads a state over the game) moves to the nearest other key of its row, right first; a row of them only:
     *  [first]. The user's own light ([onTab]'s saved one) stays where it was. */
    fun notCareful(rows: List<List<Cell>>, at: Lit): Lit {
        val row = rows.getOrNull(at.row) ?: return at
        if (row.getOrNull(at.col)?.careful != true) return at
        for (d in 1..row.size) for (c in listOf(at.col + d, at.col - d)) if (row.getOrNull(c)?.careful == false) return Lit(at.row, c)
        return first(rows).let { f -> if (rows.getOrNull(f.row)?.getOrNull(f.col)?.careful == true) Lit(0, 0) else f }
    }

    /** After the rows changed ([old] → [new]: a pad changed, the clipboard row opened, a mode): the same cell if it is still
     *  there, else the nearest in the same part of the deck — the header, the pad (its row, as far down as the new one
     *  goes) or the footer; a pad with no keys now: the header. */
    fun keep(old: List<List<Cell>>, lit: Lit, new: List<List<Cell>>): Lit {
        if (new.isEmpty()) return Lit(0, 0)
        val was = old.getOrNull(lit.row) ?: return first(new)
        find(new, was.getOrNull(lit.col)?.id)?.let { return it }
        val col = lit.col.coerceIn(0, was.lastIndex)
        val nb = body(new)
        val r = when {
            header(was) -> new.indexOfFirst { header(it) }
            footer(was) -> new.indexOfFirst { footer(it) }
            nb.isEmpty() -> new.indexOfFirst { header(it) }
            else -> nb[body(old).indexOf(lit.row).coerceIn(0, nb.lastIndex)]
        }.takeIf { it >= 0 } ?: return first(new)
        return Lit(r, WeightedRows.nearest(weights(was), col, weights(new[r])))
    }
}
