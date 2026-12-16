package app.wayfinder

/**
 * 1.5-beta3 step G, phase 4 (mockup 7b "Game settings"): the rules and words of
 * Game settings regrouped, Changes with Put all back, and Which game?'s scope. Pure (no Android): the page reads them, the
 * tests pin them. Nothing here stores anything: every choice writes what it wrote before (same fields, same values).
 */
object GameSettingsRules {
    // ── W9: Game settings in three groups ──

    fun allOf(appLabel: String): String = "All of $appLabel"

    /** Player 1 (mockup 7b's words): the usual one, a connected controller, the Thor. Same stored values (null, true, false). */
    fun playerOne(usualConnected: Boolean): List<String> =
        listOf(Say.usual(if (usualConnected) CONNECTED_ONE.lowercase() else "built-in"), CONNECTED_ONE, "Built-in")
    const val CONNECTED_ONE = "A connected one"
    fun playerOneIndex(own: Boolean?): Int = when (own) { null -> 0; true -> 1; false -> 2 }
    fun playerOneOf(i: Int): Boolean? = when (i) { 1 -> true; 2 -> false; else -> null }

    // ── W12: Changes, and Put all back first ──

    const val PUT_ALL_BACK = "Reset all"
    fun changesTitle(n: Int): String = when (n) { 0 -> "Changes"; 1 -> "1 change"; else -> "$n changes" }
    /** Put all back is offered with something to put back, on a tab that has controls of its own (a controller's tab without
     *  any says so instead, as Reset all did). */
    fun canPutAllBack(empty: Boolean, nothingOwn: Boolean): Boolean = !empty && !nothingOwn

    // ── the Reset words (one family: the panels' "Reset", the D-pad's, Reset all). 2026-11-25: Reset, not "put back" ──

    fun nothingToPutBack(part: String): String = "$part: nothing to reset"
    /** 1.5-beta3 b3zb (2026-11-29): reset is held, not pressed twice ([GameKeys.RESET_HOLD_MS]): the line while it fills. */
    fun askPutBack(x: String, part: String): String = GameKeys.keepHolding(x, part)
    const val LEGEND_PUT_BACK = " reset"
    /** The legend's word before the X badge: "Hold X reset". */
    const val LEGEND_HOLD = "Hold "

    // ── W11: Which game?'s scope ──

    /** The scope as one choice of two pictures: all of the app, or just one game of it. [game] = the game the choice offers
     *  (the one shown now, else the one playing now if it has controls of its own); [current] 0 = all of the app, 1 = the game. */
    data class Scope(val app: String, val game: String, val gameTitle: String, val current: Int)

    /** [current] the controls shown (an app or `<app>#<game>`); [games] this app's game profiles (key, title); [playing] the
     *  game playing now's key. Null: no game to offer (the list's "+ Controls just for" and the app's row as before). */
    fun scope(current: String, appPkg: String, games: List<Pair<String, String>>, playing: String?): Scope? {
        val shown = games.firstOrNull { it.first == current }
        val g = shown ?: playing?.let { p -> games.firstOrNull { it.first == p } } ?: return null
        return Scope(appPkg, g.first, g.second, if (shown != null) 1 else 0)
    }
    fun scopeWords(appLabel: String, gameTitle: String): List<String> = listOf(allOf(appLabel), "Just $gameTitle")
    /** What a pick of the scope opens: the app's controls, or the game's. */
    fun scopePick(s: Scope, i: Int): String = if (i == 1) s.game else s.app
    const val SCOPE_LABEL = "These controls are for"
}
