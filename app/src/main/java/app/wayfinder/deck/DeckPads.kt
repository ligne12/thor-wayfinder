package app.wayfinder.deck

import android.view.KeyEvent as K

/**
 * Input deck — the built-in pads. A pad is rows of [DeckKey]s; a key sends a key
 * code to the game (held while the finger is down, so movement keys work), types a
 * snippet, or runs a deck action. Pads and ideas inspired by what dual-screen
 * players use; RetroArch's pad uses its DEFAULT hotkeys, so it works with zero setup.
 */
enum class DeckAction { NONE, VOLUME_DOWN, VOLUME_UP, MUTE, BRIGHT_TOP_DOWN, BRIGHT_TOP_UP, BRIGHT_BOTTOM_DOWN, BRIGHT_BOTTOM_UP,
    /** iiSU fork: a PC key that changes the keys themselves (a page, the language): [DeckState.turn]. */
    BOARD }

enum class Modifier(val metaOn: Int, val keyCode: Int, val label: String) {
    SHIFT(K.META_SHIFT_ON or K.META_SHIFT_LEFT_ON, K.KEYCODE_SHIFT_LEFT, "Shift"),
    CTRL(K.META_CTRL_ON or K.META_CTRL_LEFT_ON, K.KEYCODE_CTRL_LEFT, "Ctrl"),
    ALT(K.META_ALT_ON or K.META_ALT_LEFT_ON, K.KEYCODE_ALT_LEFT, "Alt"),
    META(K.META_META_ON or K.META_META_LEFT_ON, K.KEYCODE_META_LEFT, "Win"),
    /** iiSU fork: the deck's own: it changes the PC keys ([pcPad]), nothing is sent for it. */
    FN(0, 0, "Fn"),
}

data class DeckKey(
    val label: String,
    val code: Int = 0,
    val weight: Float = 1f,
    /** Small caption under the label (what it does in the target app). */
    val caption: String? = null,
    val modifier: Modifier? = null,
    val text: String? = null,
    val action: DeckAction = DeckAction.NONE,
    /** Shifted label shown on the PC pad while Shift is latched. */
    val shifted: String? = null,
    /** Modifiers baked into this key (custom combos like Ctrl+S). */
    val meta: Int = 0,
    /** b3zc (O-Y2-4): one stray press of it writes over the game's saved states (RetroArch's save / load state): the light
     *  never lands on it by itself, only when the user moves it there ([DeckNav.onTab]). */
    val careful: Boolean = false,
    /** iiSU fork: the key of Wayfinder Keyboard's board it is on the PC keys, drawn as there; null: a key of the deck's own. */
    val key: app.wayfinder.keyboard.KeySpec? = null,
)

/** 1.5-beta4 (D#128 P4, H6 a): its label is the key's own name as printed ("Esc", "Tab", "Del", a modifier's "Ctrl"),
 *  kept in every language; a label for what it does in an app ("Menu" on F1, "Pause" on P, "Save") is a word, translated. */
val DeckKey.labelIsKeyName: Boolean get() = modifier != null || (action == DeckAction.NONE && text == null && meta == 0 && code != 0 &&
    app.wayfinder.RemapTarget.keyName(code).let { n -> label == n || label in n.split(' ') || (label.length >= 3 && n.startsWith(label)) })

data class DeckPad(val id: String, val name: String, val rows: List<List<DeckKey>>) {
    val isTrackpad get() = id == PAD_TRACKPAD
}

const val PAD_PC = "pc"
const val PAD_TRACKPAD = "trackpad"
const val PAD_NUMPAD = "numpad"
const val PAD_EMU = "retroarch"
const val PAD_MEDIA = "media"
const val PAD_VIDEO = "video"
const val PAD_CUSTOM = "custom"

private fun k(label: String, code: Int, weight: Float = 1f, caption: String? = null, shifted: String? = null) =
    DeckKey(label, code, weight, caption, shifted = shifted)
private fun act(label: String, a: DeckAction, caption: String? = null) = DeckKey(label, weight = 1f, caption = caption, action = a)

val NUMPAD = DeckPad(
    PAD_NUMPAD, "Numpad",
    listOf(
        listOf(k("Num", K.KEYCODE_NUM_LOCK), k("/", K.KEYCODE_NUMPAD_DIVIDE), k("*", K.KEYCODE_NUMPAD_MULTIPLY), k("−", K.KEYCODE_NUMPAD_SUBTRACT)),
        listOf(k("7", K.KEYCODE_NUMPAD_7, caption = "Home"), k("8", K.KEYCODE_NUMPAD_8, caption = "↑"), k("9", K.KEYCODE_NUMPAD_9, caption = "PgUp"), k("+", K.KEYCODE_NUMPAD_ADD)),
        listOf(k("4", K.KEYCODE_NUMPAD_4, caption = "←"), k("5", K.KEYCODE_NUMPAD_5), k("6", K.KEYCODE_NUMPAD_6, caption = "→"), k("⌫", K.KEYCODE_DEL)),
        listOf(k("1", K.KEYCODE_NUMPAD_1, caption = "End"), k("2", K.KEYCODE_NUMPAD_2, caption = "↓"), k("3", K.KEYCODE_NUMPAD_3, caption = "PgDn"), k("Enter", K.KEYCODE_NUMPAD_ENTER)),
        listOf(k("0", K.KEYCODE_NUMPAD_0, 2f, caption = "Ins"), k(".", K.KEYCODE_NUMPAD_DOT, caption = "Del"), k("Tab", K.KEYCODE_TAB)),
    ),
)

/** RetroArch's DEFAULT keyboard hotkeys — nothing to configure. */
val EMU_PAD = DeckPad(
    PAD_EMU, "Emulator",
    listOf(
        listOf(k("Menu", K.KEYCODE_F1, caption = "F1"), k("Save", K.KEYCODE_F2, caption = "F2 · state").copy(careful = true),
            k("Load", K.KEYCODE_F4, caption = "F4 · state").copy(careful = true),
            k("Slot −", K.KEYCODE_F6, caption = "F6"), k("Slot +", K.KEYCODE_F7, caption = "F7")),
        listOf(k("Fast ⏩", K.KEYCODE_SPACE, caption = "toggle"), k("Hold ⏩", K.KEYCODE_L, caption = "hold L"), k("Rewind ⏪", K.KEYCODE_R, caption = "hold R"),
            k("Slow", K.KEYCODE_E, caption = "hold E"), k("Pause", K.KEYCODE_P, caption = "P")),
        listOf(k("Frame ▸", K.KEYCODE_K, caption = "advance"), k("Reset", K.KEYCODE_H, caption = "H"), k("Screenshot", K.KEYCODE_F8, caption = "F8"),
            k("Shader ◂", K.KEYCODE_N, caption = "N"), k("Shader ▸", K.KEYCODE_M, caption = "M")),
        listOf(k("Mute", K.KEYCODE_F9, caption = "F9"), k("Fullscreen", K.KEYCODE_F, caption = "F"),
            k("Game focus", K.KEYCODE_SCROLL_LOCK, caption = "Scroll Lock"), k("Quit", K.KEYCODE_ESCAPE, caption = "Esc ×2")),
    ),
)

val MEDIA_PAD = DeckPad(
    PAD_MEDIA, "Media",
    listOf(
        listOf(k("⏮", K.KEYCODE_MEDIA_PREVIOUS, caption = "Previous"), k("⏯", K.KEYCODE_MEDIA_PLAY_PAUSE, 1.4f, caption = "Play / pause"),
            k("⏭", K.KEYCODE_MEDIA_NEXT, caption = "Next"), k("⏹", K.KEYCODE_MEDIA_STOP, caption = "Stop")),
        listOf(act("🔉", DeckAction.VOLUME_DOWN, "Volume −"), act("🔇", DeckAction.MUTE, "Mute"), act("🔊", DeckAction.VOLUME_UP, "Volume +")),
        listOf(act("☀ −", DeckAction.BRIGHT_TOP_DOWN, "Top screen"), act("☀ +", DeckAction.BRIGHT_TOP_UP, "Top screen"),
            act("☀ −", DeckAction.BRIGHT_BOTTOM_DOWN, "Bottom screen"), act("☀ +", DeckAction.BRIGHT_BOTTOM_UP, "Bottom screen")),
    ),
)

val VIDEO_PAD = DeckPad(
    PAD_VIDEO, "Video",
    listOf(
        listOf(k("⏪", K.KEYCODE_DPAD_LEFT, caption = "Back"), k("⏯", K.KEYCODE_MEDIA_PLAY_PAUSE, 1.4f, caption = "Play / pause"), k("⏩", K.KEYCODE_DPAD_RIGHT, caption = "Forward")),
        listOf(k("⏮ 10s", K.KEYCODE_J, caption = "J"), k("Space", K.KEYCODE_SPACE, caption = "Pause"), k("10s ⏭", K.KEYCODE_L, caption = "L")),
        listOf(k("Fullscreen", K.KEYCODE_F, caption = "F"), k("Subtitles", K.KEYCODE_C, caption = "C"), k("Speed −", K.KEYCODE_COMMA, caption = "<"), k("Speed +", K.KEYCODE_PERIOD, caption = ">")),
        listOf(act("🔉", DeckAction.VOLUME_DOWN, "Volume −"), act("🔇", DeckAction.MUTE, "Mute"), act("🔊", DeckAction.VOLUME_UP, "Volume +")),
    ),
)

val TRACKPAD = DeckPad(PAD_TRACKPAD, "Trackpad", emptyList())

/** Its keys follow the language in use: [pcPad]. */
private val PC_PAD = DeckPad(PAD_PC, "PC keys", emptyList())

val BUILT_IN_PADS = listOf(PC_PAD, TRACKPAD, NUMPAD, EMU_PAD, MEDIA_PAD, VIDEO_PAD)

/**
 * Plug and play: the pad that fits the app in front, by package (known apps) or by
 * the category the app declares. The user can pick any pad anywhere; that choice is
 * remembered per app and wins over this guess.
 */
fun recommendedPad(pkg: String?, category: Int?): String {
    val p = pkg?.lowercase() ?: return PAD_PC
    return when {
        "retroarch" in p || "lemuroid" in p -> PAD_EMU
        "limelight" in p || "moonlight" in p || "steamlink" in p || "chiaki" in p || "parsec" in p -> PAD_TRACKPAD
        "dosbox" in p || "magicbox" in p || "winlator" in p || "gamenative" in p || "gamehub" in p ||
            "exagear" in p || "mobox" in p || "termux" in p -> PAD_PC
        "vlc" in p || "mxtech" in p || "youtube" in p || "netflix" in p || "kodi" in p || "plex" in p || "jellyfin" in p -> PAD_VIDEO
        "spotify" in p || "music" in p || "musicolet" in p || "podcast" in p || "poweramp" in p -> PAD_MEDIA
        category == android.content.pm.ApplicationInfo.CATEGORY_VIDEO -> PAD_VIDEO
        category == android.content.pm.ApplicationInfo.CATEGORY_AUDIO -> PAD_MEDIA
        else -> PAD_PC
    }
}
