package app.wayfinder.deck

import android.content.Context
import android.view.KeyCharacterMap
import android.view.KeyEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.wayfinder.InputMonitor
import app.wayfinder.PServiceBridge

/**
 * App side of "send keys to the game": every call becomes one command line for the
 * root input helper ([app.wayfinder.RootInjector]), which injects it. Keys go
 * to [targetDisplay] — the screen the game is on, i.e. the one the deck is NOT on.
 */
object VirtualInput {
    /** The game's screen (the other one from the deck). */
    @Volatile var targetDisplay: Int = android.view.Display.DEFAULT_DISPLAY

    /** iiSU fork: Num Lock, on at the start as on a PC. An injected key has only the meta state it carries, and without this
     *  one Android's key map (Virtual.kcm) reads the numpad as arrows, OK, Home, End: no digit was ever typed. */
    var numLock by mutableStateOf(true)
        private set
    /** [code] goes down or up: the Num key turns [numLock] over as it goes down. */
    fun numLockKey(code: Int, down: Boolean) { if (down && code == KeyEvent.KEYCODE_NUM_LOCK) numLock = !numLock }
    /** The meta state of key [code]: [meta], with Num Lock on a numpad key it changes. */
    fun numLockMeta(code: Int, meta: Int): Int =
        if (numLock && (code in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 || code == KeyEvent.KEYCODE_NUMPAD_DOT)) meta or KeyEvent.META_NUM_LOCK_ON
        else meta

    /** A key of the deck. 1.5-beta3 (KBD-147): from Wayfinder Keys, the deck's keyboard device, when the helper can
     *  ([KeysDevice.viaDevice]), else injected. [onDevice] false: always injected (typed text and pastes: a burst of keys
     *  must keep its order, and two ways could swap two keys). */
    fun key(code: Int, down: Boolean, meta: Int = 0, onDevice: Boolean = true) {
        numLockKey(code, down)
        InputMonitor.send(keyLine(code, down, meta, targetDisplay, onDevice))
    }

    /** The helper's command for one key ([app.wayfinder.RootInjector] "K"). */
    internal fun keyLine(code: Int, down: Boolean, meta: Int, display: Int, onDevice: Boolean): String =
        "K $code ${if (down) 1 else 0} ${numLockMeta(code, meta)} $display" + if (onDevice) " 1" else ""

    /** Keyboard & mouse opened: the helper makes Wayfinder Keys now if it isn't there yet, so its first key can use it. */
    fun keysReady() = InputMonitor.send("KS")

    fun tap(code: Int, meta: Int = 0) { key(code, true, meta, onDevice = false); key(code, false, meta, onDevice = false) }

    /** Type [text] as key presses (whatever the virtual keyboard map can express). */
    fun type(text: String) {
        // char by char: one character the map can't express (é, an emoji) made the WHOLE text
        // type nothing (review 2026-09-25) — now only that character is skipped
        val map = KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD)
        for (c in text) {
            val events = map.getEvents(charArrayOf(c)) ?: continue
            for (e in events) key(e.keyCode, e.action == KeyEvent.ACTION_DOWN, e.metaState, onDevice = false)
        }
    }

    /** 1.3.2: [text] pasted whole — on the clipboard, then Ctrl+V (any character: é, emoji…). Key-by-key
     *  [type] when the clipboard can't be set. */
    fun paste(ctx: Context, text: String) {
        // typed key by key when it can be (works in games that ignore Ctrl+V, leaves the clipboard alone)
        val map = KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD)
        if (text.all { map.getEvents(charArrayOf(it)) != null }) { type(text); return }
        val cm = ctx.getSystemService(android.content.ClipboardManager::class.java)
        val before = if (giveBack != null) ownClip else runCatching { cm.primaryClip }.getOrNull()
        val ok = runCatching { cm.setPrimaryClip(android.content.ClipData.newPlainText(CLIP, text)) }.isSuccess
        if (!ok) { type(text); return }
        val ctrl = KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON
        key(KeyEvent.KEYCODE_CTRL_LEFT, true, ctrl, onDevice = false)
        tap(KeyEvent.KEYCODE_V, ctrl)
        key(KeyEvent.KEYCODE_CTRL_LEFT, false, 0, onDevice = false)
        // the user's own clip back once the paste went through: once, after the last of several letters typed in a row
        giveBack?.let(main::removeCallbacks)
        ownClip = before
        giveBack = Runnable {
            giveBack = null; ownClip = null
            if (before != null) runCatching { cm.setPrimaryClip(before) }
        }.also { main.postDelayed(it, 800) }
    }

    /** The label of what [paste] puts on the clipboard: not a copy of the user's ([app.wayfinder.keyboard.ClipHistory]). */
    const val CLIP = "Wayfinder"
    private val main by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }
    private var giveBack: Runnable? = null
    private var ownClip: android.content.ClipData? = null

    fun mouseMove(dx: Int, dy: Int) { if (dx != 0 || dy != 0) InputMonitor.send("M $dx $dy") }
    fun mouseButton(button: Int, down: Boolean) = InputMonitor.send("B $button ${if (down) 1 else 0}")
    fun scroll(vertical: Int, horizontal: Int = 0) = InputMonitor.send("W $vertical $horizontal")
    /** The virtual mouse goes away (and with it the cursor). */
    fun releaseMouse() = InputMonitor.send("R")

    // ── volume / brightness (no key injection needed) ─────────────────────
    /** iiSU fork: Wayfinder's volume bar, on the game's screen: the controller's is the deck's own once a finger is on it. */
    fun volume(ctx: Context, direction: Int) = app.wayfinder.VolumeBar.adjust(ctx, direction, targetDisplay)

    /**
     * Per-screen brightness, one eye-scale step — the same per-display control as the
     * Hub sliders and Home + R2 / L2. (It used to write AYN's
     * `dual_screen_brightness_level`, which is AYN's "both screens" slider.)
     */
    fun brightness(ctx: Context, top: Boolean, dir: Int) = Thread {
        val d = if (top) 0 else app.wayfinder.ForegroundAppService.bottomDisplayId ?: return@Thread   // D-18: never a TV
        val cur = app.wayfinder.ScreenLevels.get(ctx, d) ?: return@Thread
        app.wayfinder.ScreenLevels.set(ctx, d, app.wayfinder.ScreenLevels.step(cur, dir))
    }.apply { isDaemon = true }.start()
}
