package app.wayfinder.deck

import androidx.compose.ui.layout.onSizeChanged
import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Build
import android.util.Log
import android.view.HapticFeedbackConstants
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardHide
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.ScreenRotation
import app.wayfinder.ui.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import app.wayfinder.ui.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier as UiModifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wayfinder.MainActivity
import app.wayfinder.ScreenSize
import app.wayfinder.keyboard.BarIcon
import app.wayfinder.keyboard.BarKey
import app.wayfinder.ui.CapsuleShape
import app.wayfinder.keyboard.Mode
import app.wayfinder.keyboard.Board
import app.wayfinder.keyboard.ComposeOwner
import app.wayfinder.keyboard.KeyKind
import app.wayfinder.keyboard.KeyMark
import app.wayfinder.keyboard.KeySpec
import app.wayfinder.keyboard.KeyboardSettings
import app.wayfinder.keyboard.KeyboardWords
import app.wayfinder.keyboard.ModeCapsule
import app.wayfinder.keyboard.Page
import app.wayfinder.keyboard.RoundKey
import app.wayfinder.keyboard.functional
import app.wayfinder.keyboard.keyDrop
import app.wayfinder.keyboard.opens
import app.wayfinder.ui.DISABLED_ALPHA
import app.wayfinder.ui.LocalGlass
import app.wayfinder.ui.ThorGlassTheme
import app.wayfinder.ui.accentFill
import app.wayfinder.ui.enterFill
import app.wayfinder.ui.onEnter
import app.wayfinder.ui.glassBevel
import app.wayfinder.ui.glassRim
import app.wayfinder.ui.litRing
import app.wayfinder.ui.appBoard
import app.wayfinder.ui.boardWords
import app.wayfinder.ui.Radii
import app.wayfinder.ui.fillChip
import app.wayfinder.ui.fillSubtle
import app.wayfinder.ui.fillWell
import app.wayfinder.ui.keyFill
import app.wayfinder.ui.keyPressed
import app.wayfinder.ui.surfaceOverlay
import kotlin.math.abs
import kotlin.math.roundToInt

/** A sticky modifier: one tap = the next key only, two quick taps = locked. */
enum class Latch { OFF, ONCE, LOCKED }

/**
 * The input deck's state: which pad, the sticky modifiers, and the app it serves.
 * Keys go to the game's screen through [VirtualInput] (root injection).
 */
class DeckState(pkg: String?, appLabel: String?, initialPad: String, val guideOnly: Boolean = false, padKey: String? = pkg) {
    var padId by mutableStateOf(initialPad)
    /** Build 18 (E5, pF04): the app the keys go to — it follows the app on the game's screen ([InputDeck.retarget]). */
    var pkg by mutableStateOf(pkg)
        private set
    var appLabel by mutableStateOf(appLabel)
        private set
    fun retarget(pkg: String?, appLabel: String?) { this.pkg = pkg; this.appLabel = appLabel }
    /** b2 (review F3): the app a picked pad is remembered for ([choosePad]): [pkg], or the launcher in front where [pkg] is
     *  null (DeckHoldRules.front: a front-end set as the home app keeps its own pad). */
    var padKey: String? = padKey
    /** b2 (review F1): a Wayfinder window is in front on the game's screen (Game controls, the Guide page): the deck can't
     *  take the controller (DeckHoldRules.ownInFront), its switch greyed. Set by the open and the follow. */
    var ownInFront by mutableStateOf(false)
    private val latches = mutableStateMapOf<Modifier, Latch>()
    private val latchTime = HashMap<Modifier, Long>()

    fun latch(m: Modifier): Latch = latches[m] ?: Latch.OFF
    /** 1.5-beta2 (Q2): [m] is down for the game now: latched, or Shift held by L2 ([shiftHeld]). Drawn on. */
    fun isDown(m: Modifier): Boolean = latch(m) != Latch.OFF || (m == Modifier.SHIFT && shiftHeld)
    private fun meta(): Int = Modifier.values().filter { isDown(it) }.fold(0) { acc, m -> acc or m.metaOn }

    /** [Modifier.FN] has no key of its own: nothing is sent for it. */
    private fun send(m: Modifier, down: Boolean, meta: Int) { if (m != Modifier.FN) VirtualInput.key(m.keyCode, down, meta) }

    fun modifierTap(m: Modifier) {
        val now = System.currentTimeMillis()
        when (latch(m)) {
            Latch.OFF -> { latches[m] = Latch.ONCE; send(m, true, meta()) }
            Latch.ONCE -> if (now - (latchTime[m] ?: 0) < 450) latches[m] = Latch.LOCKED
                else { latches[m] = Latch.OFF; send(m, false, meta()) }
            Latch.LOCKED -> { latches[m] = Latch.OFF; send(m, false, meta()) }
        }
        latchTime[m] = now
    }

    /** Modifiers baked into a custom combo key, pressed for real around it (PC games watch them). */
    private fun comboMods(k: DeckKey) = Modifier.values().filter { k.meta and it.metaOn != 0 && !isDown(it) }

    /** 1.5-beta3 dfix3 review: a combo's own modifiers take its base key's way ([KeysDevice.comboModsOnDevice]), so a base
     *  key Wayfinder Keys lacks (Q, the numpad) never reaches the app before its modifier (the device path is the slower one). */
    private fun comboModsOnDevice(k: DeckKey) = KeysDevice.comboModsOnDevice(k.code)

    /** Keys held down right now (a finger on them): released if the deck closes mid-press —
     *  the character kept walking forever (review 2026-09-25). */
    private val held = LinkedHashSet<DeckKey>()

    fun keyDown(k: DeckKey) {
        held += k
        val m = meta() or k.meta
        comboMods(k).forEach { VirtualInput.key(it.keyCode, true, m, onDevice = comboModsOnDevice(k)) }
        VirtualInput.key(k.code, true, m)
    }

    fun keyUp(k: DeckKey) {
        if (!held.remove(k)) return          // already released (the deck closed meanwhile)
        val m = meta() or k.meta
        VirtualInput.key(k.code, false, m)
        comboMods(k).reversed().forEach { VirtualInput.key(it.keyCode, false, meta(), onDevice = comboModsOnDevice(k)) }
        endOnce()
    }

    private fun endOnce() {
        // One-shot modifiers end with the key they modified. 1.5-beta2 (Q2): a Shift L2 still holds stays down (it comes up
        // with L2, [shiftLet])
        Modifier.values().filter { latch(it) == Latch.ONCE }.forEach { m ->
            latches[m] = Latch.OFF
            if (!(m == Modifier.SHIFT && shiftHeld)) send(m, false, meta())
        }
    }

    fun releaseAll() {
        held.toList().forEach { keyUp(it) }
        val l2Only = shiftHeld && latch(Modifier.SHIFT) == Latch.OFF          // Q2: down for L2 alone
        shiftHeld = false
        Modifier.values().filter { latch(it) != Latch.OFF }.forEach { m ->
            latches[m] = Latch.OFF; send(m, false, 0)
        }
        if (l2Only) VirtualInput.key(Modifier.SHIFT.keyCode, false, 0)
        VirtualInput.releaseMouse()
    }

    val shiftOn get() = isDown(Modifier.SHIFT)

    // ── 1.5-beta2 (Q2, GitHub D#127): L2 held = Shift held, while the deck holds the controller ([DeckHold]) ──
    /** L2 is down: Shift is down for the game until L2 comes up ([shiftLet]), the Shift key drawn on ([isDown]). */
    var shiftHeld by mutableStateOf(false)
        private set
    private var shiftAt = 0L
    /** A key pressed while L2 is down: its release is a hold's, however short. */
    private var shiftUsed = false

    /** L2 pressed at [at] (uptime ms): Shift goes down at once (a game that reads Shift held, to run, gets it); a latched
     *  Shift is down already. */
    fun shiftHold(at: Long) {
        if (shiftHeld) return
        shiftHeld = true; shiftAt = at; shiftUsed = false
        if (latch(Modifier.SHIFT) == Latch.OFF) VirtualInput.key(Modifier.SHIFT.keyCode, true, meta())
    }

    /** L2 let go at [at] (null: the deck's hold ended, a hold's release). A tap (Wayfinder Keyboard's rule,
     *  [app.wayfinder.keyboard.KeyboardRules.shiftTap]) is a tap of the Shift key: for the next key, twice quickly locked,
     *  again off. A hold lets go of the Shift it pressed ([DeckHoldRules.shiftUp]). */
    fun shiftLet(at: Long?) {
        if (!shiftHeld) return
        shiftHeld = false
        val tap = at != null && app.wayfinder.keyboard.KeyboardRules.shiftTap(at - shiftAt, shiftUsed)
        when (DeckHoldRules.shiftUp(latch(Modifier.SHIFT), tap)) {
            DeckHoldRules.ShiftUp.LATCH -> { latches[Modifier.SHIFT] = Latch.ONCE; latchTime[Modifier.SHIFT] = System.currentTimeMillis() }
            DeckHoldRules.ShiftUp.TAP -> modifierTap(Modifier.SHIFT)
            DeckHoldRules.ShiftUp.LET_GO -> VirtualInput.key(Modifier.SHIFT.keyCode, false, meta())
            DeckHoldRules.ShiftUp.KEEP -> {}
        }
    }

    /** b19 (H1a): the clipboard row is open, and the gyro's tab is on — state here, not in the drawing: the controller walks
     *  and changes them too ([DeckNav], [InputDeckOverlay.runCell]). */
    var clipOpen by mutableStateOf(false)
    var gyroOn by mutableStateOf(!app.wayfinder.GyroEngine.pausedByUser)

    /** A pad's tab (or the Guide's) picked — by a finger or the controller. */
    fun choosePad(id: String) {
        letGo(id)
        padId = id; DeckSettings.choose(padKey, id)   // b2 (review F3): a launcher's own too
    }

    /** 1.5-beta3 (F14): the open pad was hidden on the Keyboard page while the deck is up: [id] opens instead, NOT
     *  remembered (the app keeps its own pad for when it shows again). */
    fun leaveHidden(id: String) {
        letGo(id)
        padId = id
    }

    /** Another pad, [id], opens: the PC keys take their locked Ctrl or Alt with them (no pad shows it, nor lets it go). */
    private fun letGo(id: String) {
        if (id != padId) { if (padId == PAD_PC) releaseAll() else VirtualInput.releaseMouse() }
    }

    /** iiSU fork: the keyboard's mode, [PC][BarKey.PC] or [PADS][BarKey.PADS] (the last pad used there). */
    val mode: BarKey get() = if (padId == PAD_PC) BarKey.PC else BarKey.PADS
    fun chooseMode(m: BarKey) { if (m != mode) choosePad(if (m == BarKey.PC) PAD_PC else DeckSettings.padsPad()) }

    /** The PC keys' page, and the emoji's group on it. */
    var page by mutableStateOf(Page.LETTERS)
        private set
    var emojiGroup by mutableStateOf(0)
        private set
    private fun turn(k: KeySpec) {
        when (k.kind) {
            KeyKind.GLOBE -> KeyboardSettings.nextLayout()
            KeyKind.TO_LETTERS -> page = Page.LETTERS
            KeyKind.TO_SYMBOLS -> page = Page.SYMBOLS
            KeyKind.TO_SYMBOLS_2 -> page = Page.SYMBOLS_2
            KeyKind.TO_EMOJI -> page = Page.EMOJI
            KeyKind.EMOJI_TAB -> emojiGroup = app.wayfinder.keyboard.EMOJI_GROUPS.indexOfFirst { it.first == k.text }.coerceAtLeast(0)
            else -> {}
        }
    }

    /** A PC key with no key code (é, €, an emoji) is typed, Shift let go meanwhile: it is in the character already. */
    private fun typeKey(ctx: android.content.Context, k: DeckKey) {
        val up = shiftOn
        if (up) send(Modifier.SHIFT, false, 0)
        VirtualInput.paste(ctx, (if (up) k.shifted else k.text) ?: return)
        if (up) send(Modifier.SHIFT, true, meta())
        endOnce()
    }

    /** b19 (H1a): key [k] pressed — a finger on it or the controller's A, one path: a modifier latches (twice = locked), a
     *  snippet types, an action runs, a key goes down until [release] (movement keys work, like a finger held). */
    fun press(ctx: android.content.Context, k: DeckKey) {
        if (shiftHeld && k.modifier != Modifier.SHIFT) shiftUsed = true     // 1.5-beta2 (Q2): L2's release is a hold's then
        when {
            k.modifier != null -> modifierTap(k.modifier)
            k.text != null -> if (k.key != null) typeKey(ctx, k) else VirtualInput.type(k.text)
            k.action == DeckAction.BOARD -> k.key?.let { turn(it) }
            k.action != DeckAction.NONE -> runAction(ctx, k.action)
            k.code != 0 -> keyDown(k)
        }
    }

    /** [k] let go ([press]): only a key that went down comes up. */
    fun release(k: DeckKey) { if (k.modifier == null && k.text == null && k.action == DeckAction.NONE && k.code != 0) keyUp(k) }
}

/** The pad [st] draws: its keys (the PC keys in the language in use), the trackpad, My pad (empty: no buttons yet). */
internal fun shownPad(st: DeckState): DeckPad {
    if (st.padId == PAD_PC) return pcPad(KeyboardSettings.layout, st.page, st.emojiGroup, st.isDown(Modifier.FN))
    val pads = BUILT_IN_PADS + DeckSettings.customPad()
    return pads.firstOrNull { it.id == st.padId } ?: TRACKPAD
}

/**
 * Build 18 (E5): Keyboard & mouse as the rest of the app sees it — whether it is up, and the app its keys go to. The Hub's
 * Back layer closes it when it serves Wayfinder itself (pF04: B left the app with the deck still up); the service follows
 * the app on its game's screen ([InputDeckOverlay.retarget]). Main thread (the service's handler).
 */
object InputDeck {
    private val shownState = mutableStateOf(false)
    val shown: androidx.compose.runtime.State<Boolean> get() = shownState
    /** The package the keys go to now — null: not known ("the other screen"). */
    var targetPkg by mutableStateOf<String?>(null)
        private set
    @Volatile internal var live: InputDeckOverlay? = null
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    internal fun set(shown: Boolean, pkg: String?) { shownState.value = shown; targetPkg = pkg }
    /** Close it (any thread). */
    fun hide() { main.post { live?.hide() } }
}

/**
 * The input deck window on the screen the game is NOT on: an accessibility overlay
 * that never takes focus (the game keeps the controller and the keyboard focus), so
 * everything it sends lands in the game. Touch-only: the pad stays the game's.
 */
class InputDeckOverlay(private val service: AccessibilityService) {
    companion object {
        @Volatile var stickMouseByDeck = false
            private set
        /** 1.4 (GitHub #53): remembered on disk — a crash, an update or a reboot with it on left AYN's mouse on
         *  for good (the pointer stuck on a screen); the service undoes it when it starts ([undoLeftover]). */
        fun markStickMouse(ctx: android.content.Context, on: Boolean) {
            stickMouseByDeck = on
            runCatching { ctx.getSharedPreferences("thor_settings", android.content.Context.MODE_PRIVATE).edit().putBoolean("deck_stick_mouse", on).apply() }
        }
        fun undoLeftover(ctx: android.content.Context) {
            val p = ctx.getSharedPreferences("thor_settings", android.content.Context.MODE_PRIVATE)
            if (!p.getBoolean("deck_stick_mouse", false)) return
            p.edit().putBoolean("deck_stick_mouse", false).apply()
            Thread { app.wayfinder.PServiceBridge.exec("settings put system global_gamepad_to_mouse_mode 0") }.apply { isDaemon = true }.start()
        }
    }
    init { deckService = service }

    private var view: ComposeView? = null
    private var wm: WindowManager? = null
    private var owner: ComposeOwner? = null
    private var state: DeckState? = null
    private var lp: WindowManager.LayoutParams? = null
    private val mainH = android.os.Handler(android.os.Looper.getMainLooper())

    /** Review fix (step L): "How the keys look" changed while the deck is open: the system blur behind it follows ([blur]: the
     *  look wants it; Glass yes, Plain and Black keys no, the Guide window the app's Style). The same view is added again with
     *  the new flag: its state stays ([DeckState] lives here), its composition is made again on attach. Not updateViewLayout():
     *  an in-place update re-laid the keyboard overlay out at the other screen's width ([app.wayfinder.keyboard.KeyboardOverlay.setSecure]). */
    private fun reblur(blur: Boolean) {
        val v = view ?: return; val w = wm ?: return; val p = lp ?: return
        if (beside || Build.VERSION.SDK_INT < 31) return
        val want = blur && w.isCrossWindowBlurEnabled
        if (((p.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND) != 0) == want) return
        if (want) { p.flags = p.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND; p.blurBehindRadius = MainActivity.BLUR_RADIUS_PX }
        else p.flags = p.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
        runCatching { w.removeViewImmediate(v); w.addView(v, p) }.onFailure { Log.w("ThorDeck", "deck blur: ${it.message}"); hide() }
    }
    /** b19 (H1a): what a cell runs with the controller ([runCell]): the deck's context and its Make button's job. b2 (switch):
     *  the Give button and its job are gone (the switch is [DeckHold.toggle]). */
    private var ctx: android.content.Context? = null
    private var openHub: () -> Unit = {}
    var displayId: Int? = null
        private set
    /** Build 18 (E5): the screen its keys go to, and whether it sits beside the game on that screen (the guide alone). */
    var gameDisplay: Int? = null
        private set
    var beside = false
        private set
    var guideOnly = false
        private set
    val isShowing get() = view != null
    /** iiSU fork: Wayfinder Keyboard's keys came up on screen [keys] (null: they went): on this one, the deck steps aside
     *  for as long as they are there. */
    val steppedAside get() = view?.visibility == android.view.View.GONE
    fun under(keys: Int?) { view?.visibility = if (keys != null && keys == displayId) android.view.View.GONE else android.view.View.VISIBLE }

    /** The bar's mode pressed. Text: the deck closes and Wayfinder Keyboard's keys come back for the box that has the focus. */
    private fun chooseMode(m: BarKey) {
        if (m != BarKey.TEXT) { state?.chooseMode(m); return }
        val ime = app.wayfinder.keyboard.ThorKeyboardService.instance
        if (ime?.canType != true) { DeckHold.say(KeyboardWords.cantType(ours = ime != null), displayId); return }
        hide(); ime.askBack()
    }

    /** b19 fix (H1a, review): it covers [screen] now ([DeckHoldRules.covers]). */
    fun covers(screen: Int?): Boolean = DeckHoldRules.covers(isShowing, beside, displayId, screen)

    /** Build 18 (E5, pF04): the app on its game's screen changed — "Sending to: <it>" (null: "the other screen"). b2 (review
     *  F3): [padKey], the app a pad picked now is remembered for ([DeckState.padKey]). */
    fun retarget(pkg: String?, appLabel: String?, padKey: String? = pkg) {
        val st = state ?: return
        st.padKey = padKey
        if (st.pkg == pkg) return
        st.retarget(pkg, appLabel)
        InputDeck.set(true, pkg)
    }

    /** b2 (review F1): a Wayfinder window is in front on its game's screen, or no longer ([DeckState.ownInFront]). */
    fun ownInFront(on: Boolean) { state?.ownInFront = on }

    /** [guideOnly]: just the Guide & notes (1.3, GitHub #12); [beside]: a panel on the game's own screen
     *  (single-screen devices, or the other screen covered by a dual-screen game). b2 (review): [padKey] the app its pad is
     *  remembered for ([DeckState.padKey]), [ownFront] a Wayfinder window in front there ([DeckState.ownInFront]).
     *  1.5-beta3 (token pass): [dark] is no longer read: the deck asks light or dark in its composition
     *  (GlassTokens.isDark, the same rule the caller used), so Light / Dark chosen while it is open reaches it; the parameter
     *  stays so its callers are unchanged. */
    @Suppress("UNUSED_PARAMETER")
    fun show(displayId: Int, gameDisplay: Int, pkg: String?, appLabel: String?, dark: Boolean, onOpenHub: () -> Unit,
             guideOnly: Boolean = false, beside: Boolean = false, padKey: String? = pkg, ownFront: Boolean = false, mode: BarKey? = null): Boolean {
        hide()
        val display = service.getSystemService(DisplayManager::class.java).getDisplay(displayId) ?: return false
        val ctx = service.createDisplayContext(display)
        val wm = ctx.getSystemService(WindowManager::class.java)
        DeckSettings.init(ctx); KeyboardSettings.init(ctx)
        VirtualInput.targetDisplay = gameDisplay
        // 1.5-beta3 (KBD-147): the deck's keyboard device, made the first time (kept after); the Guide alone sends no key
        if (!guideOnly) VirtualInput.keysReady()
        TouchPointer.hide()
        val st = DeckState(pkg, appLabel, if (guideOnly) PAD_GUIDE else DeckSettings.padFor(ctx, padKey), guideOnly, padKey)
            .also { it.ownInFront = ownFront; if (mode != null) it.chooseMode(mode) }
        val owner = ComposeOwner()
        val v = ComposeView(ctx).apply {
            owner.attach(this)
            setContent {
                // 1.5-beta3 (step L, DECISIONS kbscope = both): the keys' own look, this window only; the Guide window keeps the app's
                ThorGlassTheme(dark = app.wayfinder.ui.GlassTokens.isDark(service)) { app.wayfinder.ui.KeyboardLook(enabled = !guideOnly) { app.wayfinder.ui.CappedFontScale {
                    // review fix (step L): the system blur follows "How the keys look" while it is open ([reblur])
                    androidx.compose.runtime.LaunchedEffect(Unit) {
                        androidx.compose.runtime.snapshotFlow { app.wayfinder.ui.KeyLooks.blurs(service, guideOnly) }
                            .collect { blur -> mainH.post { reblur(blur) } }
                    }
                    // b2 (switch): the footer's switch turns the hold on and off ([DeckHold.toggle])
                    DeckPanel(st, UiModifier.fillMaxSize(), onClose = { hide() }, onOpenHub = onOpenHub,
                        onUse = { DeckHold.toggle(this@InputDeckOverlay) }, onMode = { chooseMode(it) }, ownPkg = service.packageName)
                }}}
            }
        }
        // b18g (GitHub #49): the screen's own width (currentWindowMetrics read the process configuration, any screen's)
        val screenW = ScreenSize.real(service, displayId)?.x ?: 0
        val lp = WindowManager.LayoutParams(
            if (beside && screenW > 0) (screenW * 0.45f).toInt() else WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            // 1.5-beta3 (step L): no system blur behind Plain or Black keys (the Guide window keeps the app's: Glass, or Plain)
            if (!beside && Build.VERSION.SDK_INT >= 31 && wm.isCrossWindowBlurEnabled &&
                (if (guideOnly) !app.wayfinder.AppSettings.plainLook else app.wayfinder.ui.KeyLooks.blurs(service))) {
                flags = flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                blurBehindRadius = MainActivity.BLUR_RADIUS_PX
            }
            dimAmount = 0f
            if (beside) gravity = android.view.Gravity.END or android.view.Gravity.TOP   // beside the game, on the right
            title = "ThorInputDeck"
        }
        return try {
            wm.addView(v, lp)
            view = v; this.wm = wm; this.owner = owner; state = st; this.displayId = displayId; this.lp = lp
            this.ctx = ctx; openHub = onOpenHub
            this.gameDisplay = gameDisplay; this.beside = beside; this.guideOnly = guideOnly
            InputDeck.live = this; InputDeck.set(true, pkg)
            true
        } catch (e: Exception) {
            Log.w("ThorDeck", "deck on display $displayId failed: ${e.message}"); owner.destroy(); false
        }
    }

    fun hide() {
        DeckHold.closing(this)   // b19 (H1a): the controller back to the game first, then what the deck held lets go
        TouchPointer.hide()   // 1.3 (GitHub #36): the touch pointer goes with the deck
        state?.releaseAll()   // never leave a key or modifier held or a mouse behind
        // AYN's stick mouse, turned on from the deck: off again, or every game afterwards had
        // L3 / R3 turning the stick into a cursor and the D-pad into volume (review 2026-09-25)
        if (stickMouseByDeck) {
            markStickMouse(service, false)
            Thread { app.wayfinder.PServiceBridge.exec("settings put system global_gamepad_to_mouse_mode 0") }.apply { isDaemon = true }.start()
        }
        val v = view ?: return
        runCatching { wm?.removeViewImmediate(v) }
        owner?.destroy()
        view = null; wm = null; owner = null; state = null; displayId = null; gameDisplay = null; ctx = null; lp = null
        if (InputDeck.live === this) InputDeck.set(false, null)
    }

    // ── b19 (H1a): the controller's side ([DeckHold]) — what it lights and runs is what the drawing shows and a tap does ──

    /** The open pad's id ([DeckState.padId]). */
    internal val padId: String get() = state?.padId ?: PAD_PC
    /** The app its keys go to, by name (null: not known). */
    internal val appName: String? get() = state?.appLabel
    /** Its keys go to Wayfinder itself (the Hub on the game's screen). */
    internal val servesWayfinder: Boolean get() = state?.pkg == service.packageName
    /** b2 (review F1): a Wayfinder window is in front on its game's screen ([DeckState.ownInFront]). */
    internal val ownInFront: Boolean get() = state?.ownInFront == true

    /** The cells drawn now, as rows ([DeckNav.rows]: the inputs [DeckPanel] reads). */
    internal fun navRows(): List<List<DeckNav.Cell>> {
        val st = state ?: return emptyList()
        val guide = st.padId == PAD_GUIDE
        val pad = shownPad(st)
        val touch = DeckSettings.touchMode && deckService != null
        val clips = app.wayfinder.keyboard.ClipHistory
        return DeckNav.rows(DeckNav.Shown(
            pads = if (st.guideOnly) emptyList() else DeckShown.shownPads(DeckSettings.hiddenPads),   // 1.5-beta3 (F14): the shown ones
            gyro = !st.guideOnly && app.wayfinder.GyroEngine.configuredForCurrent != null,
            keys = pad.rows.takeIf { !guide && !pad.isTrackpad && it.isNotEmpty() },
            trackpad = if (guide || !pad.isTrackpad) null else when {
                touch && DeckSettings.directTouch -> DeckNav.Trackpad.DIRECT
                touch -> DeckNav.Trackpad.TOUCH
                else -> DeckNav.Trackpad.MOUSE
            },
            modes = DeckShown.shownModes(DeckSettings.hiddenModes),
            makeOwn = !guide && pad.id == PAD_CUSTOM && pad.rows.isEmpty(),
            clips = if (st.clipOpen && !st.guideOnly) (if (clips.listening) clips.items.size else 0) else null,
            pcKeys = st.padId == PAD_PC,
            guideOnly = st.guideOnly,
            retry = guide && GuideRetry.shown,   // b3za (Z5-S3)
            speedSide = DeckSettings.speedSide,   // 1.5.1 (panel): GitHub #166
        ))
    }

    /** Cell [id] pressed ([down]) or let go with the controller's A — what a finger does there: a key held while A is held, a
     *  mouse button too; a tab, a chip or a step at the press. */
    internal fun runCell(id: String, down: Boolean) {
        val st = state ?: return
        val c = ctx ?: return
        DeckNav.keyOf(id)?.let { (r, col) ->
            val k = shownPad(st).rows.getOrNull(r)?.getOrNull(col) ?: return
            if (down) st.press(c, k) else st.release(k)
            return
        }
        when (id) {
            DeckNav.TP_LEFT -> { VirtualInput.mouseButton(0, down); return }
            DeckNav.TP_MIDDLE -> { VirtualInput.mouseButton(2, down); return }
            DeckNav.TP_RIGHT -> { VirtualInput.mouseButton(1, down); return }
        }
        if (!down) return
        DeckNav.tabOf(id)?.let { st.choosePad(it); return }
        DeckNav.modeOf(id)?.let { pickMode(it); return }
        DeckNav.clipOf(id)?.let { i -> app.wayfinder.keyboard.ClipHistory.items.toList().getOrNull(i)?.let { VirtualInput.paste(c, it) }; st.clipOpen = false; return }
        when (id) {
            DeckNav.CLOSE -> hide()
            DeckNav.GYRO -> { st.gyroOn = !st.gyroOn; app.wayfinder.GyroEngine.setPausedByUser(!st.gyroOn) }
            DeckNav.MAKE -> openHub()
            DeckNav.RETRY -> GuideRetry.run?.invoke()   // b3za (Z5-S3)
            DeckNav.TEXT -> chooseMode(BarKey.TEXT)
            DeckNav.PC -> chooseMode(BarKey.PC)
            DeckNav.PADS -> chooseMode(BarKey.PADS)
            DeckNav.CLIPBOARD -> st.clipOpen = !st.clipOpen
            DeckNav.USE -> DeckHold.toggle(this)   // b2 (switch): A on it while held = off, the controller back to the game
            DeckNav.TP_POINTER -> DeckSettings.chooseDirectPointer(!DeckSettings.directPointer)
            DeckNav.TP_SLOWER -> stepSpeed(faster = false)
            DeckNav.TP_FASTER -> stepSpeed(faster = true)
        }
    }

    /** L1 / R1: the previous / next tab (the pads, then the Guide), round the strip. 1.5-beta3 (F14): the shown pads only. */
    internal fun stepTab(dir: Int) {
        val st = state ?: return
        if (st.guideOnly) return
        st.choosePad(DeckShown.step(st.padId, dir, DeckSettings.hiddenPads))
    }

    /** The key a job's button presses on the pad drawn ([DeckHoldRules.jobKey]); null = none there. */
    internal fun jobKey(job: DeckHoldRules.Job): DeckKey? {
        val st = state ?: return null
        if (st.padId == PAD_GUIDE) return null
        val rows = shownPad(st).rows
        return DeckHoldRules.jobKey(rows, job)?.let { (r, c) -> rows[r][c] }
    }

    /** The key cell [id] stands for on the pad drawn now (null: another cell, or gone). */
    internal fun keyAt(id: String): DeckKey? {
        val st = state ?: return null
        return DeckNav.keyOf(id)?.let { (r, c) -> shownPad(st).rows.getOrNull(r)?.getOrNull(c) }?.takeIf { it.label.isNotEmpty() }
    }

    /** A key pressed / let go by the controller ([DeckState.press]): A's, or a job's. */
    internal fun pressKey(k: DeckKey, down: Boolean) {
        val st = state ?: return
        val c = ctx ?: return
        if (down) st.press(c, k) else st.release(k)
    }

    /** 1.5-beta2 (Q2, GitHub D#127): L2 pressed ([down]) or let go at [at] (uptime ms) while the deck holds the controller:
     *  Shift held while it is ([DeckState.shiftHold], [DeckState.shiftLet]). [at] null = the hold ended (a hold's release). */
    internal fun shiftHold(down: Boolean, at: Long?) {
        val st = state ?: return
        if (down) st.shiftHold(at ?: android.os.SystemClock.uptimeMillis()) else st.shiftLet(at)
    }
}

/** iiSU fork: [m] picked in the trackpad's capsule. The mode in use writes nothing: with the others hidden the stored mode
 *  comes back as it was (step M's review fix). */
private fun pickMode(m: DeckShown.Mode) { if (m != trackpadMode()) DeckSettings.chooseMode(m) }
private fun trackpadMode() = DeckShown.modeOf(DeckSettings.touchMode, DeckSettings.directTouch)

/** One step of Pointer speed ([faster] or slower); false at 10 / 1 (nothing changes). */
private fun stepSpeed(faster: Boolean): Boolean {
    val now = DeckSettings.pointerSpeed
    val next = PointerSpeed.step(now, faster)
    if (next == now) return false
    DeckSettings.choosePointerSpeed(next)
    return true
}

/** b19 (H1a): the controller's light on a cell ([DeckHold.lit]): Wayfinder Keyboard's lit key, in the focus ring's colour
 *  (it reads on a selected tab's accent too). Drawn state only: the deck's window never takes the focus.
 *  b19 fix (H1a, F1): the lit cell also comes into view ([inView]). */
internal fun UiModifier.litRim(lit: Boolean, color: Color, shape: Shape): UiModifier =
    inView(lit).then(if (lit) UiModifier.litRing(color, shape) else UiModifier)   // 1.5-beta3 (step L): ui's ring (see-through edge)

/** b19 fix (H1a, F1): the cell comes into view each time [on] turns true. In a strip that scrolls (the
 *  copied texts) the strip scrolls to it; anywhere else nothing moves. After a frame, so a cell is measured as drawn. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun UiModifier.inView(on: Boolean): UiModifier = composed {
    val bring = remember { BringIntoViewRequester() }
    androidx.compose.runtime.LaunchedEffect(on) {
        if (on) { androidx.compose.runtime.withFrameNanos { }; runCatching { bring.bringIntoView() } }
    }
    UiModifier.bringIntoViewRequester(bring)
}

/** The cell [id] is lit now. */
@Composable
internal fun isLit(id: String): Boolean = DeckHold.held && DeckHold.lit == id

// ─────────────────────────────────────────────────────────────────────────────

/** A pad's icon (its tab; 1.5-beta3, F14: its tile on Keyboard › Which pads show). */
internal fun padIcon(id: String): ImageVector = when (id) {
    PAD_PC -> Icons.Rounded.Keyboard
    PAD_TRACKPAD -> Icons.Rounded.Mouse
    PAD_NUMPAD -> Icons.Rounded.Dialpad
    PAD_EMU -> Icons.Rounded.SportsEsports
    PAD_MEDIA -> Icons.Rounded.MusicNote
    PAD_VIDEO -> Icons.Rounded.Movie
    PAD_GUIDE -> Icons.Rounded.MenuBook
    else -> Icons.Rounded.Star
}

@Composable
fun DeckPanel(st: DeckState, modifier: UiModifier, onClose: () -> Unit, onOpenHub: () -> Unit,
              onUse: () -> Unit = {}, onMode: (BarKey) -> Unit = {}, ownPkg: String? = null) {
    val g = LocalGlass.current
    // F14: a pad hidden while the deck is up leaves it: the last pad used, or the first shown (not remembered for the app)
    androidx.compose.runtime.LaunchedEffect(DeckSettings.hiddenPads) {
        DeckShown.away(st.padId, DeckSettings.lastPad, DeckSettings.hiddenPads)?.let { st.leaveHidden(it) }
    }
    // b19 (H1a): the controller's look (the Thor's, or one playing as it: what the hold drives) and whether it holds it
    val look = app.wayfinder.ButtonNames.lookOfSrc(0)
    val held = DeckHold.held
    Column(modifier.background(g.surfaceOverlay).padding(top = Board.TOP)) {
        Box(UiModifier.padding(horizontal = Board.SIDE + 2.dp)) { DeckBar(st, onMode, onClose) }
        val pad = shownPad(st)
        if (pad.id == PAD_PC) PcBody(st, pad, if (held) badgesOf(pad, look) else emptyMap())
        else PadsBody(st, pad, look, held, onClose, onOpenHub, onUse, ownPkg)
    }
}

/** iiSU fork: the bar the three modes share (Wayfinder Keyboard's, without the typed text): the modes, then what stays the same
 *  on each. The copied texts take its place while they are open. */
@Composable
private fun DeckBar(st: DeckState, onMode: (BarKey) -> Unit, onClose: () -> Unit) {
    Row(UiModifier.fillMaxWidth().height(Board.BAR), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (st.guideOnly) Spacer(UiModifier.weight(1f))
        else if (st.clipOpen) { ClipBar(st, UiModifier.weight(1f)); return@Row }
        else {
            val canType = app.wayfinder.keyboard.ThorKeyboardService.instance?.canType == true
            ModeCapsule(st.mode, lit = { DeckHold.held && DeckHold.lit == MODE_CELLS[it] }, canType = canType, onPick = onMode)
            Spacer(UiModifier.weight(1f))
            // the game's gyro (Buttons for <app> → Gyro): off / on for this game, from here
            if (app.wayfinder.GyroEngine.configuredForCurrent != null) RoundKey(if (st.gyroOn) "Gyro on" else "Gyro off",
                { st.gyroOn = !st.gyroOn; app.wayfinder.GyroEngine.setPausedByUser(!st.gyroOn) }, isLit(DeckNav.GYRO), on = st.gyroOn) { BarIcon(Icons.Rounded.ScreenRotation, it) }
            RoundKey("Clipboard", { st.clipOpen = true }, isLit(DeckNav.CLIPBOARD), dim = app.wayfinder.keyboard.ClipHistory.items.isEmpty()) { BarIcon(Icons.Rounded.ContentPaste, it) }
        }
        RoundKey("Close the keyboard", onClose, isLit(DeckNav.CLOSE)) { BarIcon(Icons.Rounded.KeyboardHide, it) }
    }
}
private val MODE_CELLS = mapOf(BarKey.TEXT to DeckNav.TEXT, BarKey.PC to DeckNav.PC, BarKey.PADS to DeckNav.PADS)

/** iiSU fork: PC (DESIGN.md, Keyboard): the keys at their own size, the trackpad takes the room above them. */
@Composable
private fun androidx.compose.foundation.layout.ColumnScope.PcBody(st: DeckState, pad: DeckPad, badges: Map<Pair<Int, Int>, app.wayfinder.ThorButton>) {
    Row(UiModifier.fillMaxWidth().weight(1f).padding(start = Board.SIDE, end = Board.SIDE, top = Board.UNDER_BAR), horizontalArrangement = Arrangement.spacedBy(Board.GAP)) {
        MousePad(UiModifier.weight(1f).fillMaxHeight())
        MouseButtons(middle = false)
    }
    PadGrid(st, pad, UiModifier.fillMaxWidth().height(Board.GAP + Board.keys(pad.rows.size) + Board.SIDE), badges)
}

/** The trackpad above the PC keys: a mouse, whatever the Trackpad pad's mode is. */
@Composable
private fun MousePad(modifier: UiModifier) {
    val g = LocalGlass.current
    val view = LocalView.current
    val shape = RoundedCornerShape(18.dp)
    Box(modifier.clip(shape).background(g.fillWell, shape).glassRim(g, shape, clearAt = 0.5f).pointerInput(Unit) { mouseGestures(this, view) },
        contentAlignment = Alignment.Center) { Text("Trackpad", color = g.textTertiary, fontSize = 14.sp) }
}

/** The pads: their tabs, the open one, and where the keys go with the controller's switch. */
@Composable
private fun androidx.compose.foundation.layout.ColumnScope.PadsBody(st: DeckState, pad: DeckPad, look: app.wayfinder.PadLook, held: Boolean,
        onClose: () -> Unit, onOpenHub: () -> Unit, onUse: () -> Unit, ownPkg: String?) {
    val g = LocalGlass.current
    val side = UiModifier.padding(horizontal = Board.SIDE)
    if (!st.guideOnly) Box(side.padding(top = Board.UNDER_BAR)) { PadTabs(st) }
    val body = UiModifier.fillMaxWidth().weight(1f)
    when {
        // 1.5-beta3 (step L): the Guide tab is a reading surface: the app's colours, not the keys'
        // review fix: on the app's own board (appBoard), not the keys' (black, the user's key colour, see-through)
        st.padId == PAD_GUIDE -> { val gm = body.then(side).padding(top = Board.UNDER_BAR).appBoard(g); app.wayfinder.ui.AppLook { DeckGuidePane(st.pkg, st.appLabel, onClose, gm) } }
        pad.isTrackpad -> Trackpad(body.then(side).padding(vertical = Board.UNDER_BAR), service = deckService)
        pad.id == PAD_CUSTOM && pad.rows.isEmpty() -> Box(body, contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Your own buttons: text snippets and key combos", color = g.textSecondary, fontSize = 18.sp, modifier = UiModifier.boardWords(g))
                Box(UiModifier.height(56.dp)) { Tab("Make them in ${app.wayfinder.Nav.place(app.wayfinder.HubPage.KEYBOARD, inWayfinder = true)}", Icons.Rounded.Star, selected = true, lit = isLit(DeckNav.MAKE), onClick = onOpenHub) }
            }
        }
        else -> PadGrid(st, pad, body, badges = if (held) badgesOf(pad, look) else emptyMap())
    }
    if (!st.guideOnly) DeckFooter(st, look, held, onUse, ownPkg)
}

/** b2 (switch), iiSU fork: how it closes and where the keys go, at the left; the controller's switch at the right. */
@Composable
private fun DeckFooter(st: DeckState, look: app.wayfinder.PadLook, held: Boolean, onUse: () -> Unit, ownPkg: String?) {
    val g = LocalGlass.current
    Row(UiModifier.padding(start = Board.SIDE + 6.dp, end = Board.SIDE, bottom = Board.SIDE).fillMaxWidth().height(Board.BAR),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(UiModifier.weight(1f).boardWords(g)) {
            DeckHint(held, look)
            Text("Sending to: ${st.appLabel ?: "the other screen"}", color = g.textTertiary, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        // b19 (H1a): the controller here (the deck holds it: the game keeps its screen and its focus); dimmed with its
        // reason when it can't (the tap says why). b2 (switch): a switch, on while the deck has the controller (selected):
        // a tap or A on it gives it back, as B. Off each time the deck opens. Drawn in both states, so nothing moves.
        // b2 (review F1): greyed too while a Wayfinder window is in front on the game's screen (Game controls)
        val why = if (held) null else DeckHoldRules.canHold(app.wayfinder.PadLayerCtl.active, 0, st.pkg != null && st.pkg == ownPkg || st.ownInFront, st.guideOnly)
        Tab(app.wayfinder.DeckWords.USE, Icons.Rounded.Gamepad, selected = held, lit = isLit(DeckNav.USE), dim = why != null,
            switch = held, onClick = onUse)
    }
}

/** The pads' tabs, then the Guide's: every one with its name, the whole strip in sight. */
@Composable
private fun PadTabs(st: DeckState) {
    val g = LocalGlass.current
    // 1.5-beta3 (F14, GitHub #65): the shown pads only (Keyboard › Which pads show; all by default)
    val shown = DeckShown.shownPads(DeckSettings.hiddenPads)
    Row(UiModifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(15.dp)).background(g.fillWell).padding(3.dp)) {
        (BUILT_IN_PADS + DeckSettings.customPad()).filter { it.id in shown }.forEach { PadTab(st, it.id, it.name, UiModifier.weight(1f)) }
        // 1.2: the game's Guide & notes, right here (shows even over a dual-screen game)
        PadTab(st, PAD_GUIDE, "Guide", UiModifier.weight(1f))
    }
}

@Composable
private fun PadTab(st: DeckState, id: String, name: String, modifier: UiModifier) {
    val g = LocalGlass.current
    val open = st.padId == id
    val ink = if (open) g.textPrimary else g.textSecondary
    Column(modifier.fillMaxHeight().clip(Board.KEY_SHAPE).background(if (open) g.fillChip else Color.Transparent)
        .litRim(isLit(DeckNav.tab(id)), g.focusRing, Board.KEY_SHAPE)
        .semantics { role = Role.Tab; selected = open }
        .pointerInput(id) { detectTapGestures { st.choosePad(id) } },
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(padIcon(id), null, tint = ink, modifier = UiModifier.size(20.dp))
        Text(name, color = ink, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1)
    }
}

/** build 18 (E5, pF03 minimum): the combo that closes the deck, its keys drawn; b19 (H1a): while it holds the controller, the
 *  button that gives it back. */
@Composable
private fun DeckHint(held: Boolean, look: app.wayfinder.PadLook) {
    val g = LocalGlass.current
    val words = androidx.compose.material3.LocalTextStyle.current.copy(fontSize = 13.sp, lineHeight = 17.sp)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        if (held) app.wayfinder.ui.GlyphText(app.wayfinder.DeckWords.heldHeader(app.wayfinder.Say.keyMenu(app.wayfinder.ThorButton.B, look)),
            color = g.textSecondary, style = words, maxLines = 1)
        else app.wayfinder.Say.trigger(app.wayfinder.ThorAction.KEYBOARD)?.let {
            app.wayfinder.ui.TriggerGlyphs(it, 17.dp)
            Text("closes", color = g.textTertiary, style = words, maxLines = 1)
        }
    }
}

/** 1.3.2 (GitHub #45): the last copied texts, kept by Wayfinder Keyboard (the only one allowed to read them): a tap types one. */
@Composable
private fun ClipBar(st: DeckState, modifier: UiModifier) {
    val g = LocalGlass.current
    val ctx = LocalView.current.context
    val clips = app.wayfinder.keyboard.ClipHistory
    LaunchedEffectRead()
    val why = if (!clips.listening) "The clipboard needs Wayfinder Keyboard as your keyboard" else if (clips.items.isEmpty()) "Nothing copied yet" else null
    if (why != null) Text(why, color = g.textTertiary, fontSize = 14.sp, maxLines = 1, modifier = modifier.padding(start = 10.dp))
    else Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        clips.items.toList().forEachIndexed { i, t ->
            Box(UiModifier.fillMaxHeight().clip(Board.KEY_SHAPE).background(g.fillChip).litRim(isLit(DeckNav.clip(i)), g.focusRing, Board.KEY_SHAPE)
                .pointerInput(t) { detectTapGestures { VirtualInput.paste(ctx, t); st.clipOpen = false } }.padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center) { app.wayfinder.ui.UserText(clips.preview(t), color = g.textPrimary, fontSize = 16.sp, maxLines = 1) }
        }
    }
    RoundKey("Close", { st.clipOpen = false }, isLit(DeckNav.CLIPBOARD)) { BarIcon(Icons.Rounded.Close, it) }
}

/** A copy made while the deck is open shows up when the row opens. */
@Composable
private fun LaunchedEffectRead() = androidx.compose.runtime.LaunchedEffect(Unit) { app.wayfinder.keyboard.ClipHistory.read() }

/** A chip. b19 (H1a): [lit] = the controller's light on it ([DeckHold]); [dim] = it can't act now (its tap says why).
 *  b2 (switch): [switch] non-null = an on/off switch drawn at its right end (the footer's "Use the controller here"): a
 *  screen reader hears a switch with its words and its state, and a double tap does what a tap does. */
@Composable
private fun Tab(label: String, icon: ImageVector, selected: Boolean, lit: Boolean = false, dim: Boolean = false,
                switch: Boolean? = null, onClick: () -> Unit) {
    val g = LocalGlass.current
    Row(
        UiModifier.fillMaxHeight().clip(RoundedCornerShape(Radii.Control))
            .background(
                if (selected) g.accentFill()
                else Brush.linearGradient(listOf(g.fillSubtle, g.fillSubtle))
            )
            .litRim(lit, g.focusRing, RoundedCornerShape(Radii.Control))
            // 1.5-beta2 (b2d pass, FAIL 1): the greyed look in a layer that is always there, only its alpha changes. alpha()
            // adds no layer at 1f, so a tab first drawn greyed lost its layer when it turned normal, and on the Thor its pill
            // (the background above) was gone until a hold on/off. The pill stays full and its content greys, as before
            .graphicsLayer { alpha = if (dim) DISABLED_ALPHA else 1f; clip = true }
            .then(if (switch == null) UiModifier else UiModifier.clearAndSetSemantics {
                role = Role.Switch; toggleableState = ToggleableState(switch); contentDescription = app.wayfinder.ui.tr(label)
                this.onClick(null) { onClick(); true }   // b2 (review): no label, so "double-tap to toggle" (on, it said "double-tap to Use the controller here")
            })
            .pointerInput(onClick) { detectTapGestures { onClick() } }
            .padding(start = 14.dp, end = if (switch != null) 6.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, label, tint = if (selected) g.onAccent else g.textSecondary, modifier = UiModifier.size(22.dp))
        Text(label, color = if (selected) g.onAccent else g.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        // on: the selected look's own colours (a light track, an accent knob); off: GlassSwitchRow's. Not a control of its
        // own: the tab takes the tap (ComponentRulesTest: no Switch without the glass colours). Drawn at 3/4 of Material's
        // 52 x 32 dp (centred in 40 x 24: the name keeps its room beside it)
        if (switch != null) Switch(checked = switch, onCheckedChange = null, modifier = UiModifier.size(40.dp, 24.dp).scale(0.75f),
            colors = SwitchDefaults.colors(checkedThumbColor = g.accent, checkedTrackColor = g.onAccent,
                checkedBorderColor = Color.Transparent, uncheckedThumbColor = g.textTertiary,
                uncheckedTrackColor = g.textTertiary.copy(alpha = 0.18f), uncheckedBorderColor = g.textTertiary.copy(alpha = 0.35f)))
    }
}

/** b19 (H1a): while the deck holds the controller, the keys its X, Y, Start and Select press ([DeckHoldRules.jobKey]) carry
 *  that button's badge, by (row, column): the button doing that job on [look]'s controller. */
private fun badgesOf(pad: DeckPad, look: app.wayfinder.PadLook): Map<Pair<Int, Int>, app.wayfinder.ThorButton> =
    DeckHoldRules.BADGES.mapNotNull { (job, b) -> DeckHoldRules.jobKey(pad.rows, job)?.let { it to app.wayfinder.ButtonNames.menuPos(b, look) } }.toMap()

@Composable
private fun PadGrid(st: DeckState, pad: DeckPad, modifier: UiModifier, badges: Map<Pair<Int, Int>, app.wayfinder.ThorButton> = emptyMap()) {
    // 1.5-beta2 (as Wayfinder Keyboard): no dead strip between keys. Each key's touch area takes half of the gap
    // around it (app.wayfinder.keyboard.KeyGeometry.touch) and its face is drawn inset by that half, so the faces are the
    // size and place they were (rows spaced 6 dp, keys 6 dp apart, shared by weight)
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
        val half = Board.GAP / 2
        val heights = app.wayfinder.keyboard.KeyGeometry.touch(List(pad.rows.size) { 1f }, maxHeight.value, Board.GAP.value, Board.GAP.value, Board.SIDE.value)
        val width = maxWidth.value
        Column(UiModifier.fillMaxSize()) {
            pad.rows.forEachIndexed { r, row ->
                val widths = app.wayfinder.keyboard.KeyGeometry.touch(row.map { it.weight }, width, Board.GAP.value, Board.SIDE.value, Board.SIDE.value)
                Row(UiModifier.fillMaxWidth().weight(heights[r].coerceAtLeast(0.01f))) {
                    row.forEachIndexed { c, k ->
                        val face = androidx.compose.foundation.layout.PaddingValues(start = if (c == 0) Board.SIDE else half,
                            top = if (r == 0) Board.GAP else half, end = if (c == row.lastIndex) Board.SIDE else half,
                            bottom = if (r == pad.rows.lastIndex) Board.SIDE else half)
                        DeckCell(st, k, UiModifier.weight(widths[c].coerceAtLeast(0.01f)).fillMaxHeight(), DeckNav.key(r, c), badges[r to c], face)
                    }
                }
            }
        }
    }
}

/** A key, or an empty cell (blank label) that just holds its place in the grid. [id]: its cell ([DeckNav]); [badge]: the
 *  button that presses it while the deck holds the controller. */
@Composable
private fun DeckCell(st: DeckState, k: DeckKey, modifier: UiModifier, id: String, badge: app.wayfinder.ThorButton?,
                     face: androidx.compose.foundation.layout.PaddingValues = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
    if (k.label.isEmpty()) Box(modifier) else DeckKeyCap(st, k, modifier, isLit(id), badge, face)
}

@Composable
private fun DeckKeyCap(st: DeckState, k: DeckKey, modifier: UiModifier, lit: Boolean = false, badge: app.wayfinder.ThorButton? = null,
                       face: androidx.compose.foundation.layout.PaddingValues = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
    val g = LocalGlass.current
    val view = LocalView.current
    val ctx = view.context
    var pressed by remember { mutableStateOf(false) }
    val latched = k.modifier?.let { st.isDown(it) } == true ||               // 1.5-beta2 (Q2): Shift held by L2 too
        (k.code == android.view.KeyEvent.KEYCODE_NUM_LOCK && VirtualInput.numLock)
    val shape = Board.KEY_SHAPE
    // iiSU fork: the PC keys are Wayfinder Keyboard's: what isn't a character is darker, Enter is blue
    val functional = st.padId == PAD_PC && k.key?.kind?.functional != false
    val enter = k.key?.kind == KeyKind.ENTER
    val ink = if (latched) g.onAccent else if (enter) g.onEnter else if (functional) g.textSecondary else g.textPrimary
    // 1.5-beta2: the touch box is the whole cell (with its share of the gaps); the face inside it, inset by [face]
    Box(modifier.pointerInput(k) {
        // Held like a real key: down on touch, up on release (movement keys work). b19 (H1a): the controller's A
        // takes the same path ([DeckState.press])
        awaitEachGesture {
            awaitFirstDown()
            pressed = true
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            st.press(ctx, k)
            try { waitForUpOrCancellation() }
            finally {
                // also when the gesture is cancelled (window removed, tab switched)
                st.release(k)
                pressed = false
            }
        }
    }) {
    Box(
        UiModifier.fillMaxSize().padding(face).keyDrop(g, shape).clip(shape)
            .background(
                when {
                    latched -> g.accentFill()
                    pressed -> g.keyPressed
                    enter -> g.enterFill
                    k.key?.opens(st.emojiGroup) == true -> SolidColor(g.fillChip)
                    else -> g.keyFill(functional)
                }, shape,
            )
            .glassBevel(g, shape)
            .glassRim(g, shape, clearAt = 0.5f, topAlpha = 0.7f)
            .litRim(lit, g.focusRing, shape),
        contentAlignment = Alignment.Center,
    ) {
        badge?.let { Box(UiModifier.align(Alignment.TopEnd).padding(3.dp)) { app.wayfinder.ui.ButtonGlyph(it, size = 16.dp, look = app.wayfinder.ButtonNames.lookOfSrc(0)) } }
        val label = if (st.shiftOn && k.shifted != null) k.shifted else if (st.shiftOn && k.label.length == 1) k.label.uppercase() else k.label
        if (k.key != null) KeyMark(k.key, label, ink, space = k.label, locked = st.latch(Modifier.SHIFT) == Latch.LOCKED)
        else Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val size = if (functional) (if (label.length == 1) 20.sp else if (label.length > 3 && k.modifier == null) 13.sp else 15.sp) else if (label.length <= 2) 22.sp else 16.sp
            // 1.5-beta4 (D#128 P4, H6 a): a key's own name as printed, in every language; the numpad's captions are keys too
            if (k.labelIsKeyName) app.wayfinder.ui.NameText(label, color = ink, fontSize = size, maxLines = 1)
            else if (PICTURES.keys.any { it in label }) PictureLabel(label, ink, size)
            else Text(label, color = ink, fontSize = size, maxLines = 1)
            k.caption?.let {
                if (st.padId == PAD_NUMPAD) app.wayfinder.ui.NameText(it, color = if (latched) g.onAccent else g.textTertiary, fontSize = 11.sp, maxLines = 1)
                else Text(it, color = if (latched) g.onAccent else g.textTertiary, fontSize = 11.sp, maxLines = 1)
            }
        }
    }
    }
}

/** iiSU fork: the pads' marks as the app's own icons (their emoji came out orange and yellow). */
private val PICTURES: Map<String, ImageVector> = mapOf(
    "⏮" to Icons.Rounded.SkipPrevious, "⏭" to Icons.Rounded.SkipNext, "⏹" to Icons.Rounded.Stop,
    "⏪" to Icons.Rounded.FastRewind, "⏩" to Icons.Rounded.FastForward,
    "🔉" to Icons.AutoMirrored.Rounded.VolumeDown, "🔇" to Icons.AutoMirrored.Rounded.VolumeOff, "🔊" to Icons.AutoMirrored.Rounded.VolumeUp,
    "☀" to Icons.Rounded.LightMode,
)

/** A label with one of [PICTURES] among its words. */
@Composable
private fun PictureLabel(label: String, ink: Color, size: androidx.compose.ui.unit.TextUnit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        for (part in app.wayfinder.ui.tr(label).split(' ')) PICTURES[part]?.let { Icon(it, null, tint = ink, modifier = UiModifier.size(24.dp)) }
            ?: app.wayfinder.ui.UserText(part, color = ink, fontSize = size, maxLines = 1)
    }
}

private fun runAction(ctx: android.content.Context, a: DeckAction) {
    when (a) {
        DeckAction.VOLUME_DOWN -> VirtualInput.volume(ctx, android.media.AudioManager.ADJUST_LOWER)
        DeckAction.VOLUME_UP -> VirtualInput.volume(ctx, android.media.AudioManager.ADJUST_RAISE)
        DeckAction.MUTE -> VirtualInput.volume(ctx, android.media.AudioManager.ADJUST_TOGGLE_MUTE)
        DeckAction.BRIGHT_TOP_DOWN -> VirtualInput.brightness(ctx, true, -1)
        DeckAction.BRIGHT_TOP_UP -> VirtualInput.brightness(ctx, true, 1)
        DeckAction.BRIGHT_BOTTOM_DOWN -> VirtualInput.brightness(ctx, false, -1)
        DeckAction.BRIGHT_BOTTOM_UP -> VirtualInput.brightness(ctx, false, 1)
        DeckAction.NONE, DeckAction.BOARD -> {}
    }
}

/** The deck's service (the touch pointer injects gestures through it). */
@Volatile private var deckService: AccessibilityService? = null

/** 1.3 (GitHub #36): the trackpad in Touch mode — one finger moves the pointer, a quick tap taps there,
 *  hold (0.45 s) then move drags a finger, two fingers swipe from the pointer. */
private suspend fun touchGestures(scope: androidx.compose.ui.input.pointer.PointerInputScope, view: android.view.View) = scope.awaitEachGesture {
    val first = awaitFirstDown(requireUnconsumed = false)
    val start = first.uptimeMillis
    // b18h (GitHub #49, #99): Pointer speed, read as the gesture starts (no restart of the pad); 5 = ×1, as before
    val factor = PointerSpeed.factor(DeckSettings.pointerSpeed)
    var maxFingers = 1; var travel = 0f; var holding = false
    var sx = 0f; var sy = 0f
    while (true) {
        val ev = awaitPointerEvent()
        val down = ev.changes.filter { it.pressed }
        if (down.isEmpty()) break
        maxFingers = maxOf(maxFingers, down.size)
        if (!holding && maxFingers == 1 && travel < 12f && ev.changes.first().uptimeMillis - start > 450) {
            holding = true; TouchPointer.press(); view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        }
        if (ev.type == PointerEventType.Move) {
            val c = down.first()
            val dx = c.position.x - c.previousPosition.x; val dy = c.position.y - c.previousPosition.y
            travel += abs(dx) + abs(dy)
            if (down.size >= 2) { sx += dx * 3f; sy += dy * 3f }
            else {
                // the tap / hold tests above stay on the finger's own travel; two-finger swipes aren't on the speed
                val gain = (1.3f + ((abs(dx) + abs(dy)) / 25f).coerceAtMost(2.5f)) * factor
                TouchPointer.move(dx * gain, dy * gain)
            }
        }
        ev.changes.forEach { it.consume() }
    }
    when {
        holding -> TouchPointer.release()
        maxFingers >= 2 && (abs(sx) + abs(sy)) > 30f -> TouchPointer.swipe(sx, sy)
        travel < 14f && maxFingers == 1 -> TouchPointer.tap()
    }
}

/** 1.4 (GitHub #65): Direct — the pad is the game's screen: a finger down touches the same place there, moves drag it,
 *  lifting lets go — so one-finger swipes, taps and drags work as on the game's own screen. */
private suspend fun directGestures(scope: androidx.compose.ui.input.pointer.PointerInputScope) = scope.awaitEachGesture {
    val w = scope.size.width.toFloat().coerceAtLeast(1f); val h = scope.size.height.toFloat().coerceAtLeast(1f)
    val first = awaitFirstDown(requireUnconsumed = false)
    TouchPointer.jumpTo(first.position.x / w, first.position.y / h)
    TouchPointer.press()
    while (true) {
        val ev = awaitPointerEvent()
        val c = ev.changes.firstOrNull { it.id == first.id } ?: break
        if (!c.pressed) break
        if (ev.type == PointerEventType.Move) TouchPointer.jumpTo(c.position.x / w, c.position.y / h)
        ev.changes.forEach { it.consume() }
    }
    TouchPointer.release()
}

/** The trackpad as a mouse: one finger moves, a tap clicks, two fingers right-click or scroll, hold then move drags. */
private suspend fun mouseGestures(scope: androidx.compose.ui.input.pointer.PointerInputScope, view: android.view.View) = scope.awaitEachGesture {
    val first = awaitFirstDown(requireUnconsumed = false)
    val start = first.uptimeMillis
    // 1.5.1 (disc): GitHub D164, a gesture that starts in the scroll strip scrolls with one finger
    // (read at each start: no restart of the pad); a tap there still clicks, no hold-to-drag there
    val edge = EdgeScroll.starts(first.position.x, size.width.toFloat(), density, DeckSettings.edgeScroll)
    // b18h: Pointer speed, read as the gesture starts (no restart of the pad); 5 = ×1, as before
    val factor = PointerSpeed.factor(DeckSettings.pointerSpeed)
    var maxFingers = 1
    var travel = 0f
    var dragging = false
    var fx = 0f; var fy = 0f; var scrollAcc = 0f
    while (true) {
        val ev = awaitPointerEvent()
        val down = ev.changes.filter { it.pressed }
        if (down.isEmpty()) break
        maxFingers = maxOf(maxFingers, down.size)
        if (!edge && !dragging && maxFingers == 1 && travel < 12f && ev.changes.first().uptimeMillis - start > 450) {
            dragging = true; VirtualInput.mouseButton(0, true)
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        }
        if (ev.type == PointerEventType.Move) {
            val c = down.first()
            val dx = c.position.x - c.previousPosition.x
            val dy = c.position.y - c.previousPosition.y
            travel += abs(dx) + abs(dy)
            // 1.5.1 (disc): D164, the strip and two fingers share EdgeScroll's math (same numbers)
            if (edge || down.size >= 2) {
                val acc = EdgeScroll.steps(scrollAcc, dy)
                if (acc.steps != 0) VirtualInput.scroll(EdgeScroll.wheel(acc.steps))
                scrollAcc = acc.rest
            } else {
                // Gentle acceleration: slow = precise, fast = across the screen. The click and drag
                // tests stay on the finger's own travel; the two-finger scroll isn't on the speed
                val speed = abs(dx) + abs(dy)
                val gain = (1.3f + (speed / 25f).coerceAtMost(2.5f)) * factor
                fx += dx * gain; fy += dy * gain
                val mx = fx.roundToInt(); val my = fy.roundToInt()
                if (mx != 0 || my != 0) { VirtualInput.mouseMove(mx, my); fx -= mx; fy -= my }
            }
        }
        ev.changes.forEach { it.consume() }
    }
    val quick = travel < 14f
    when {
        dragging -> VirtualInput.mouseButton(0, false)
        quick && maxFingers >= 2 && !edge -> { VirtualInput.mouseButton(1, true); VirtualInput.mouseButton(1, false) }
        quick -> { VirtualInput.mouseButton(0, true); VirtualInput.mouseButton(0, false) }
    }
}

/**
 * Laptop-style trackpad driving a real (virtual) mouse, so the game gets the system
 * cursor and true relative motion. One finger moves; tap = click; two-finger tap =
 * right click; two-finger drag = scroll; press-and-hold then move = drag.
 */
@Composable
private fun Trackpad(modifier: UiModifier, service: AccessibilityService?) {
    val g = LocalGlass.current
    val view = LocalView.current
    // 1.3 (GitHub #36): Touch = a pointer on the game's screen and finger touches there
    val touch = DeckSettings.touchMode && service != null
    androidx.compose.runtime.DisposableEffect(touch) {
        if (touch) TouchPointer.show(service!!, VirtualInput.targetDisplay) else TouchPointer.hide()
        onDispose { TouchPointer.hide() }
    }
    // build 18 (GitHub #65): Direct can go without the pointer; Touch (or leaving Direct) shows it again
    androidx.compose.runtime.LaunchedEffect(touch, DeckSettings.directTouch, DeckSettings.directPointer) {
        TouchPointer.setDotHidden(touch && DeckSettings.directTouch && !DeckSettings.directPointer)
    }
    // 1.4 (GitHub #65): Mouse → Touch → Direct
    val direct = touch && DeckSettings.directTouch
    // 1.5.1 (panel): GitHub #166, the speed after the modes (default), before them, or off
    val side = DeckSettings.speedSide
    val stepper = !direct && side != PointerSpeed.Side.OFF
    // 1.5.1 (disc): GitHub D164, the scroll strip's width follows the pad's
    var padW by remember { mutableStateOf(0) }
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val shape = RoundedCornerShape(18.dp)
        // iiSU fork (DESIGN.md, Trackpad): the mouse's buttons beside the pad as on PC, the settings on one line under it, outside
        // the pad (its awaitFirstDown(requireUnconsumed = false) would also take a press on them and click in the game)
        Row(UiModifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(Board.GAP)) {
            Box(
                UiModifier.weight(1f).fillMaxHeight().clip(shape)
                    .background(g.fillWell, shape)
                    .glassBevel(g, shape)
                    .glassRim(g, shape, clearAt = 0.5f)
                    .onSizeChanged { padW = it.width }                      // 1.5.1 (disc): D164
                    .pointerInput(touch, DeckSettings.directTouch) {
                        if (touch && DeckSettings.directTouch) { directGestures(this); return@pointerInput }
                        if (touch) { touchGestures(this, view); return@pointerInput }
                        mouseGestures(this, view)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Column(UiModifier.padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    for (line in if (direct) listOf("The pad is the game's screen", "Touch, drag and swipe with one finger")
                        else if (touch) listOf("For games that ignore a mouse", "Move = pointer, tap = touch, 2 fingers = swipe")
                        else listOf("Tap = click", "2 fingers = right click, scroll"))
                        Text(line, color = g.textTertiary, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center)
                }
                // 1.5.1 (disc): GitHub D164, the strip drawn faintly (a rim line and arrows); not clickable, so it takes no touch
                if (!touch && DeckSettings.edgeScroll && padW > 0) {
                    val stripDp = with(androidx.compose.ui.platform.LocalDensity.current) { EdgeScroll.stripPx(padW.toFloat(), density).toDp() }
                    Box(UiModifier.align(Alignment.CenterEnd).width(stripDp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        Box(UiModifier.align(Alignment.CenterStart).padding(vertical = 10.dp).width(1.dp).fillMaxHeight().background(g.textTertiary.copy(alpha = 0.35f)))
                        Icon(Icons.Rounded.UnfoldMore, null, tint = g.textTertiary, modifier = UiModifier.size(20.dp))
                    }
                }
            }
            if (!touch) MouseButtons(middle = true)
        }
        Row(UiModifier.fillMaxWidth().height(Board.BAR), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            // F14: the shown modes only
            if (stepper && side == PointerSpeed.Side.LEFT) SpeedStepper()
            Row(UiModifier.fillMaxHeight().clip(CapsuleShape).background(g.fillWell).padding(3.dp)) {
                for (m in DeckShown.shownModes(DeckSettings.hiddenModes)) Mode(m.word, m == trackpadMode(), isLit(DeckNav.mode(m)), dim = false) { pickMode(m) }
            }
            // not in Direct: its pad is the game's screen (1:1)
            if (stepper && side == PointerSpeed.Side.RIGHT) SpeedStepper()
            if (!touch) AynMouseLink(UiModifier.weight(1f))
            // build 18 (GitHub #65): Direct with or without the pointer on the game's screen (the touches are the same)
            else if (direct) Pill("Pointer", if (DeckSettings.directPointer) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                DeckSettings.directPointer, UiModifier.weight(1f), isLit(DeckNav.TP_POINTER)) { DeckSettings.chooseDirectPointer(!DeckSettings.directPointer) }
        }
    }
}

/** The mouse's buttons beside a trackpad, one under the other. */
@Composable
private fun MouseButtons(middle: Boolean) = Column(UiModifier.width(92.dp), verticalArrangement = Arrangement.spacedBy(Board.GAP)) {
    MouseButton("Left", 0, UiModifier.fillMaxWidth().weight(1f), lit = isLit(DeckNav.TP_LEFT))
    if (middle) MouseButton("Middle", 2, UiModifier.fillMaxWidth().weight(0.6f), lit = isLit(DeckNav.TP_MIDDLE))
    MouseButton("Right", 1, UiModifier.fillMaxWidth().weight(1f), lit = isLit(DeckNav.TP_RIGHT))
}

/** A setting of the trackpad that is on or off, in the bar's round shape. */
@Composable
private fun Pill(label: String, icon: ImageVector, on: Boolean, modifier: UiModifier, lit: Boolean = false, onClick: () -> Unit) {
    val g = LocalGlass.current
    val ink = if (on) g.onAccent else g.textSecondary
    Row(modifier.fillMaxHeight().clip(CapsuleShape).background(if (on) g.accentFill() else g.keyFill(functional = true), CapsuleShape)
        .glassRim(g, CapsuleShape, clearAt = 0.5f).litRim(lit, g.focusRing, CapsuleShape)
        .semantics { role = Role.Switch; toggleableState = ToggleableState(on) }
        .pointerInput(onClick) { detectTapGestures { onClick() } }.padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally)) {
        Icon(icon, null, tint = ink, modifier = UiModifier.size(18.dp))
        Text(label, color = ink, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * b18h (GitHub #49, #99): Pointer speed on the deck: slower (−), its number, faster (+); the same setting as Keyboard's
 * Pointer speed card ([DeckSettings.pointerSpeed], 1–10, 5 = as before). b19 (H1a): its steps lit as TP_SLOWER / TP_FASTER.
 */
@Composable
private fun SpeedStepper() {
    val g = LocalGlass.current
    val s = DeckSettings.pointerSpeed
    Row(UiModifier.fillMaxHeight().clip(CapsuleShape).background(g.fillWell).padding(3.dp), verticalAlignment = Alignment.CenterVertically) {
        SpeedStep(faster = false, can = s > PointerSpeed.MIN, UiModifier.width(38.dp).fillMaxHeight(), lit = isLit(DeckNav.TP_SLOWER))
        Row(UiModifier.width(80.dp), Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
            Text("Speed", color = g.textSecondary, fontSize = 14.sp, maxLines = 1)
            Text("$s", color = g.textPrimary, fontSize = 17.sp, maxLines = 1)
        }
        SpeedStep(faster = true, can = s < PointerSpeed.MAX, UiModifier.width(38.dp).fillMaxHeight(), lit = isLit(DeckNav.TP_FASTER))
    }
}

/** One step of [SpeedStepper]: [faster] (+) or slower (−); [can] false at 10 / 1 (dimmed, a tap does nothing). The tap
 *  reads the speed it changes (never a value captured when drawn). */
@Composable
private fun SpeedStep(faster: Boolean, can: Boolean, modifier: UiModifier, lit: Boolean = false) {
    val g = LocalGlass.current
    val view = LocalView.current
    var pressed by remember { mutableStateOf(false) }
    val shape = CapsuleShape
    Box(
        modifier.clip(shape)
            .background(if (pressed) g.keyPressed else g.keyFill(functional = true), shape)
            .glassRim(g, shape, clearAt = 0.5f)
            .litRim(lit, g.focusRing, shape)
            .clearAndSetSemantics { contentDescription = app.wayfinder.ui.tr(if (faster) app.wayfinder.Say.FASTER else app.wayfinder.Say.SLOWER) }
            .pointerInput(faster) {
                detectTapGestures(onPress = { pressed = true; tryAwaitRelease(); pressed = false }) {
                    if (stepSpeed(faster)) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(if (faster) "+" else "−", color = g.textPrimary, fontSize = 20.sp,
            modifier = UiModifier.alpha(if (can) 1f else DISABLED_ALPHA))
    }
}

/**
 * AYN's own stick-as-mouse mode. AYN's switch only writes `global_gamepad_to_mouse_mode`
 * (checked in its code), so we write exactly that — through the root bridge — and read
 * the real value back. Once on, clicking a stick (AYN's L3/R3 keys) turns it into the
 * cursor, and AYN also turns the D-pad into volume/enter until you click the stick again.
 */
@Composable
private fun AynMouseLink(modifier: UiModifier) {
    val ctx = LocalView.current.context
    fun read() = android.provider.Settings.System.getInt(ctx.contentResolver, "global_gamepad_to_mouse_mode", 0) == 1
    var on by remember { mutableStateOf(read()) }
    val keys = remember {
        listOfNotNull(
            android.provider.Settings.System.getString(ctx.contentResolver, "first_gamepad_to_mouse_key"),
            android.provider.Settings.System.getString(ctx.contentResolver, "second_gamepad_to_mouse_key"),
        ).filter { it.isNotBlank() }.joinToString(" / ").ifEmpty { "L3 / R3" }
    }
    // on, it says what turns the stick into the pointer (and back)
    Pill(if (on) "Click $keys" else "Stick mouse", Icons.Rounded.Gamepad, on, modifier) {
        val want = !on
        InputDeckOverlay.markStickMouse(ctx, want)
        Thread {
            app.wayfinder.PServiceBridge.exec("settings put system global_gamepad_to_mouse_mode ${if (want) 1 else 0}")
            Thread.sleep(250)
            val real = read()
            android.os.Handler(android.os.Looper.getMainLooper()).post { on = real }
        }.apply { isDaemon = true }.start()
    }
}

@Composable
private fun MouseButton(name: String, button: Int, modifier: UiModifier, lit: Boolean = false) {
    val g = LocalGlass.current
    var pressed by remember { mutableStateOf(false) }
    val shape = Board.KEY_SHAPE
    Box(
        modifier.keyDrop(g, shape).clip(shape)
            .background(if (pressed) g.keyPressed else g.keyFill(functional = true), shape)
            .glassRim(g, shape, clearAt = 0.5f)
            .litRim(lit, g.focusRing, shape)
            .pointerInput(button) {
                awaitEachGesture {
                    awaitFirstDown(); pressed = true; VirtualInput.mouseButton(button, true)
                    waitForUpOrCancellation(); VirtualInput.mouseButton(button, false); pressed = false
                }
            },
        contentAlignment = Alignment.Center,
    ) { Text(name, color = g.textSecondary, fontSize = 15.sp) }
}

