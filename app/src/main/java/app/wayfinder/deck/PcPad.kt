package app.wayfinder.deck

import android.view.KeyEvent as K
import app.wayfinder.keyboard.KbLayout
import app.wayfinder.keyboard.KeyKind
import app.wayfinder.keyboard.KeySpec
import app.wayfinder.keyboard.Page
import app.wayfinder.keyboard.boardRows
import app.wayfinder.keyboard.layoutById

/** iiSU fork: what a PC's US keyboard, the one games expect, types with a key alone and with Shift. */
private val US_KEYS: Map<Char, Pair<Int, String>> = buildMap {
    ('a'..'z').forEach { put(it, K.KEYCODE_A + (it - 'a') to it.uppercase()) }
    ")!@#$%^&*(".forEachIndexed { d, shifted -> put('0' + d, K.KEYCODE_0 + d to "$shifted") }
    put('`', K.KEYCODE_GRAVE to "~"); put('-', K.KEYCODE_MINUS to "_"); put('=', K.KEYCODE_EQUALS to "+")
    put('[', K.KEYCODE_LEFT_BRACKET to "{"); put(']', K.KEYCODE_RIGHT_BRACKET to "}"); put('\\', K.KEYCODE_BACKSLASH to "|")
    put(';', K.KEYCODE_SEMICOLON to ":"); put('\'', K.KEYCODE_APOSTROPHE to "\""); put(',', K.KEYCODE_COMMA to "<")
    put('.', K.KEYCODE_PERIOD to ">"); put('/', K.KEYCODE_SLASH to "?")
}

private val ARROWS = listOf("←" to K.KEYCODE_DPAD_LEFT, "↓" to K.KEYCODE_DPAD_DOWN, "↑" to K.KEYCODE_DPAD_UP, "→" to K.KEYCODE_DPAD_RIGHT)
private val FN_ARROWS = listOf("Home" to K.KEYCODE_MOVE_HOME, "PgDn" to K.KEYCODE_PAGE_DOWN, "PgUp" to K.KEYCODE_PAGE_UP, "End" to K.KEYCODE_MOVE_END)

/**
 * iiSU fork: the PC keys: Wayfinder Keyboard's own board in the language in use ([boardRows]), under the keys a PC has and it
 * has not. A character with a key of its own on a PC is that key, down as long as the finger is (games); any other is typed.
 * [fn]: F1 to F12 in place of the numbers, Home, PgDn, PgUp and End in place of the arrows, Del in place of Backspace, Caps
 * in place of Tab. A language without Latin letters (Russian, Greek, Korean) gets the US letters: a PC has no key for its own.
 */
internal fun pcPad(language: KbLayout, page: Page, emojiGroup: Int, fn: Boolean): DeckPad {
    val l = if (language.rows.flatten().any { it.singleOrNull() in 'a'..'z' }) language else layoutById("en_US")!!
    val top = listOf(DeckKey("Esc", K.KEYCODE_ESCAPE), if (fn) DeckKey("Caps", K.KEYCODE_CAPS_LOCK) else DeckKey("Tab", K.KEYCODE_TAB)) +
        listOf(Modifier.CTRL, Modifier.ALT, Modifier.META, Modifier.FN).map { DeckKey(it.label, it.keyCode, modifier = it) } +
        (if (fn) FN_ARROWS else ARROWS).map { (label, code) -> DeckKey(label, code) }
    val board = boardRows(page, l, emojiGroup, numbers = true).map { row -> row.map { pcKey(it, l, fn) } }
    return DeckPad(PAD_PC, "PC keys", listOf(top) + if (fn) listOf((1..12).map { DeckKey("F$it", K.KEYCODE_F1 + it - 1) }) + board.drop(1) else board)
}

private fun pcKey(s: KeySpec, l: KbLayout, fn: Boolean): DeckKey = when (s.kind) {
    KeyKind.CHAR -> US_KEYS[s.text.singleOrNull()].let { us ->
        if (us == null) DeckKey(s.text, weight = s.weight, text = s.text, shifted = s.text.uppercase(), key = s)
        else DeckKey(s.text, us.first, s.weight, shifted = us.second, key = s)
    }
    KeyKind.SHIFT -> DeckKey(Modifier.SHIFT.label, Modifier.SHIFT.keyCode, s.weight, modifier = Modifier.SHIFT, key = s)
    KeyKind.BACKSPACE -> if (fn) DeckKey("Del", K.KEYCODE_FORWARD_DEL, s.weight) else DeckKey("⌫", K.KEYCODE_DEL, s.weight, key = s)
    KeyKind.SPACE -> DeckKey(l.name, K.KEYCODE_SPACE, s.weight, key = s)
    KeyKind.ENTER -> DeckKey("Enter", K.KEYCODE_ENTER, s.weight, key = s)
    else -> DeckKey(s.kind.name, weight = s.weight, action = DeckAction.BOARD, key = s)
}
