package app.wayfinder

import android.app.Presentation
import android.content.Context
import android.os.Bundle
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import app.wayfinder.ui.GlassPanel
import app.wayfinder.ui.ChoiceList
import app.wayfinder.ui.FocusRole
import app.wayfinder.ui.FocusTruth
import app.wayfinder.ui.FocusableGlass
import app.wayfinder.ui.GlassScreen
import app.wayfinder.ui.GlassSheet
import app.wayfinder.ui.Icon
import app.wayfinder.ui.IisuLegend
import app.wayfinder.ui.LocalFocusFoot
import app.wayfinder.ui.LocalFocusMemory
import app.wayfinder.ui.LocalFocusRole
import app.wayfinder.ui.LocalGlass
import app.wayfinder.ui.SectionHeader
import app.wayfinder.ui.OfferEntry
import app.wayfinder.ui.Radii
import app.wayfinder.ui.fillSubtle
import app.wayfinder.ui.ReleaseGate
import app.wayfinder.ui.Text
import app.wayfinder.ui.ThorGlassTheme
import app.wayfinder.ui.ButtonGlyph
import app.wayfinder.ui.TriggerGlyphs
import app.wayfinder.ui.WordTag
import app.wayfinder.ui.focusIndicator
import app.wayfinder.ui.focusRole
import app.wayfinder.ui.glassSurface
import app.wayfinder.ui.glyphChip
import app.wayfinder.ui.glyphRim
import app.wayfinder.ui.rememberConfirmState
import app.wayfinder.ui.scrollFade
import kotlinx.coroutines.delay

/**
 * The Control Deck: a glass companion on the SECOND screen while the Hub is open.
 * It's a live cheat sheet of the user's controls (every combo + gesture), what's on
 * each screen, and the controller-focus state — so you tweak settings on top and see
 * the result below. Uses Android's Presentation API; Compose is hosted by giving the
 * ComposeView the host activity's lifecycle/VM/saved-state owners.
 */
class CompanionPresentation(
    private val host: ComponentActivity,
    display: Display,
    private val close: () -> Unit,
) : Presentation(host, display) {

    private val padFallback = app.wayfinder.ui.PadFallbackFilter()
    // dev build 16 (WP7): the Hub's stick / D-pad adapter (latched per controller, touch mode left first), as in every
    // Wayfinder window — the dialog had Android's own one-latch adapter
    private val nav = app.wayfinder.ui.PadNav(
        focusView = { window?.decorView?.findViewById<android.view.ViewGroup>(android.R.id.content)?.getChildAt(0) },
        send = { dispatchKeyEvent(it) },
        touchMode = { window?.decorView?.isInTouchMode == true },
    )
    // dev build 16 (WP7): a Back dispatcher of its own — B never dismisses the sheet (Dialog's Back cancelled it while the
    // Hub still pointed at it), and a list's layer can't land in the Hub's window through the context
    private val back = androidx.activity.OnBackPressedDispatcher()
    private val backOwner = object : androidx.activity.OnBackPressedDispatcherOwner {
        override val lifecycle: androidx.lifecycle.Lifecycle get() = host.lifecycle
        override val onBackPressedDispatcher: androidx.activity.OnBackPressedDispatcher get() = back
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        // dev build 14 (critic 2): a connected controller's MODE (its Home is the game's) — unhandled, Android makes it Home
        if (event.keyCode == android.view.KeyEvent.KEYCODE_BUTTON_MODE) return true
        if (padFallback.shouldDrop(event)) return true   // R3/L3/Start must not "click" a tile
        nav.focusForKey(event)   // b19 fix: the sheet's view has the focus before a key reaches it (ui.PadNav.focusForKey)
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(ev: android.view.MotionEvent): Boolean = nav.onMotion(ev) || super.dispatchGenericMotionEvent(ev)

    /** b3zf (LOCK): a touch here moved Android's focus to this screen: the service hears it, whatever made the touch (the
     *  line under the title kept "Top screen" after one). */
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN) ForegroundAppService.windowTouched(display.displayId)
        return super.dispatchTouchEvent(ev)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) { super.onWindowFocusChanged(hasFocus); if (!hasFocus) nav.stop() }

    override fun onStop() { nav.stop(); super.onStop() }

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onBackPressed() { if (back.hasEnabledCallbacks()) back.onBackPressed() }

    companion object {
        /** dfix4 (F-Q1): this sheet's place in the Hub window's saved state, apart from the Hub's own ([onCreate]). */
        const val SAVED_STATE_KEY = "wf_companion"
        /** 1.5.1 (review): this sheet's window title (also its accessibility title): the service's look for an app's own
         *  screen on the bottom (presentationWindows) leaves it out by it, with no call into an app. */
        const val WINDOW_TITLE = "Wayfinder"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // build 18 (E1, pF07): the Hub's screen — its chip reads "Wayfinder" (the sheet only shows while the Hub is open there)
        @Suppress("DEPRECATION") val hubDisplay = host.windowManager.defaultDisplay.displayId
        val view = ComposeView(context).apply {
            setViewTreeLifecycleOwner(host)
            setViewTreeViewModelStoreOwner(host)
            setViewTreeSavedStateRegistryOwner(host)
            // dfix4 (F-Q1): its own place in the Hub window's saved state. Compose names a view's place by its id, and neither
            // this view nor the Hub's has one: both asked for the same place. This sheet, shown in onResume, asked first, so the
            // Hub's page was never saved, and a Hub on top recreated by the Dark theme came back on its first intent's page
            setTag(androidx.compose.ui.R.id.compose_view_saveable_id_tag, SAVED_STATE_KEY)
            setContent {
                val dark = when (AppSettings.themeMode) {
                    ThemeMode.DARK, ThemeMode.BLACK -> true
                    ThemeMode.LIGHT -> false
                    ThemeMode.SYSTEM -> androidx.compose.foundation.isSystemInDarkTheme()
                }
                // dev build 15 (WP2): buttons named as on the controller in hand — dev build 16 (WP7): through WindowRoot, with
                // the window's own Back path and sheets
                androidx.compose.runtime.CompositionLocalProvider(androidx.activity.compose.LocalOnBackPressedDispatcherOwner provides backOwner) {
                    ThorGlassTheme(dark = dark) {
                        // build 18 (E6, D1): this screen's status-bar icons follow the theme's colours (dark icons on a light one)
                        val lightBars = !LocalGlass.current.dark
                        androidx.compose.runtime.SideEffect {
                            window?.let { w -> androidx.core.view.WindowInsetsControllerCompat(w, w.decorView).run {
                                isAppearanceLightStatusBars = lightBars
                                // iiSU fork: the whole screen, as the Hub beside it
                                systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                                hide(androidx.core.view.WindowInsetsCompat.Type.statusBars())
                            } }
                        }
                        app.wayfinder.ui.CappedFontScale { app.wayfinder.ui.WindowRoot { CompanionScreen(hubDisplay, close) } }
                    }
                }
            }
        }
        setContentView(view)
        // Let the aurora run edge-to-edge under the second screen's nav/gesture bar.
        window?.let { w ->
            // Transparent window so the system blur (real glass) can show through.
            w.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(w, false)
            @Suppress("DEPRECATION")
            w.navigationBarColor = android.graphics.Color.TRANSPARENT
            @Suppress("DEPRECATION")
            w.statusBarColor = android.graphics.Color.TRANSPARENT
            w.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
            w.setTitle(WINDOW_TITLE)   // 1.5.1 (review): see WINDOW_TITLE (a Presentation's theme has no title bar)
        }
    }
}

/** A row of two keys (96 px), a row of one and how it is pressed (104 px). */
private val CHORD_ROW = 42.dp
private val PRESS_ROW = 45.dp
/** The keys' column, so the names stand in line. */
private val KEYS_W = 84.dp

/**
 * iiSU fork: the combos, beside the Hub: a card for each button they start with ([ComboSections]), every key drawn, so no title
 * over it; a press on one changes it, here ([ComboEditSheet]). [hubDisplay]: the Hub's screen, where B sends the controller back; [close]: the X.
 */
@Composable
private fun CompanionScreen(hubDisplay: Int, close: () -> Unit) {
    val g = LocalGlass.current
    val look = app.wayfinder.ui.currentLook()
    // build 18 (E11, FTU-08): the tour on the top screen — the sheet stays calm: dimmed, nothing to press. Not State, so read every
    // 500 ms: in front, or the Hub's page (the controller sent down here takes the tour's window focus, not its page)
    var tour by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { while (true) { tour = TourPractice.inFront || app.wayfinder.ui.ReturnFocus.shown == HubPage.TOUR; delay(500) } }
    // build 18 (E1, pF05): B gives the controller back to the Hub's screen, as the Hub took it (no lock written)
    app.wayfinder.ui.BackLayer(onBack = { ForegroundAppService.controllerToHub(hubDisplay) })
    @Suppress("UNUSED_VARIABLE") val v = ControlsStore.version.intValue
    // build 18 (E1): no row for "Close background apps": the tile below is it
    val sections = ComboSections.of(ControlsStore.listed(ControlsStore.active()).filter { it.action != ThorAction.CLEAR_BACKGROUND })
    var editing by remember { mutableStateOf<ComboEdit?>(null) }
    var ayn by remember { mutableStateOf<AynPress?>(null) }
    var fingers by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    CompositionLocalProvider(LocalFocusFoot provides SettingsDims.LEGEND) { GlassScreen { Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp).padding(top = SettingsDims.TOOLS_TOP)) {
            ToolsHeader(NavPages.title(HubPage.CONTROLS), close)
            if (tour) Text("The tour is on the top screen", Modifier.padding(start = 6.dp, top = 6.dp), color = g.textSecondary, style = MaterialTheme.typography.bodyMedium)
            Column(Modifier.weight(1f).alpha(if (tour) 0.5f else 1f).focusProperties { canFocus = !tour }
                .scrollFade(top = scroll.canScrollBackward, bottom = scroll.canScrollForward, size = 24.dp).verticalScroll(scroll).padding(top = 17.dp, bottom = SettingsDims.FOOT),
                verticalArrangement = Arrangement.spacedBy(11.dp)) {
                for (s in sections) {
                    if (s.chords.isNotEmpty()) Parts(s.chords, 2, CHORD_ROW) { b, place ->
                        Part(place, comboName(b), { if (!tour) editing = ComboEdit(b.action, b.arg, b.trigger) }) { Box(Modifier.widthIn(min = KEYS_W)) { TriggerGlyphs(b.trigger, 26.dp) } }
                    }
                    if (s.presses.isNotEmpty()) Parts(s.presses, minOf(3, s.presses.size), PRESS_ROW) { b, place ->
                        Part(place, comboName(b), { if (!tour) editing = ComboEdit(b.action, b.arg, b.trigger) }) { TriggerGlyphs(b.trigger, 26.dp, tap = true) }
                    }
                }
                // the AYN button's presses that do something, and the 3 fingers in the Screens page's words
                val mode = AppSettings.gestureBlankMode
                val more: List<AynPress?> = buildList {
                    if (AppSettings.aynButtonOurs) addAll(AynPress.entries.filter { it.action() != null })
                    if (mode != BlankGesture.OFF) add(null)          // the 3 fingers
                }
                if (more.isNotEmpty()) Parts(more, if (more.size == 3) 3 else minOf(2, more.size), PRESS_ROW) { x, place ->
                    if (x != null) Part(place, x.says(), { if (!tour) ayn = x }) { ButtonGlyph(ThorButton.AYN, 26.dp, look = look); Spacer(Modifier.width(6.dp)); WordTag(x.tag) }
                    else Part(place, "Screen off", { if (!tour) fingers = true }) {
                        Box(Modifier.size(26.dp).background(g.glyphChip, CircleShape).border(1.3.dp, g.glyphRim, CircleShape), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.TouchApp, null, tint = g.textPrimary, modifier = Modifier.size(17.dp)) }
                        Spacer(Modifier.width(6.dp)); WordTag(if (mode == BlankGesture.TAP) "3 fingers" else "3 fingers ↓")
                    }
                }
                // build 18 (E1, pF05): two presses: one A closed every background app
                val sure = rememberConfirmState()
                if (!tour) FocusableGlass({ sure.press { ActionRegistry.perform(ThorAction.CLEAR_BACKGROUND) } }, Modifier.width(243.dp).height(36.dp)
                    .onFocusChanged { if (!it.isFocused) sure.cancel() }, radius = Radii.Card, contentAlignment = Alignment.Center) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.DeleteSweep, null, tint = g.danger, modifier = Modifier.size(20.dp))
                        Text(if (sure.asked) "Press again to close them" else ThorAction.CLEAR_BACKGROUND.title, color = g.danger, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
            }
        }
        if (!tour) IisuLegend(listOf(ThorButton.A to legendWord(LocalFocusRole.current?.role ?: FocusRole.VALUE), ThorButton.B to "Back"),
            Modifier.align(Alignment.BottomEnd).padding(bottom = 8.dp), height = 34.dp)
    } } }
    editing?.let { e -> ComboEditSheet(e, null) { editing = null } }
    ayn?.let { p -> AynPicker(p) { ayn = null } }
    if (fingers) {
        val first = remember { FocusRequester() }
        GlassSheet({ fingers = false }, Modifier.width(320.dp), first = first, contentPadding = 10.dp) {
            app.wayfinder.ui.IisuSectionTitle(NavCards.GESTURE.title, above = 6.dp, below = 0.dp)
            ChoiceList(listOf("Never", "Tap", "Swipe down"), AppSettings.gestureBlankMode.ordinal, first) { AppSettings.setGestureBlank(BlankGesture.values()[it]); fingers = false }
        }
    }
}

/** [all] in one card, [columns] a row: a hairline between rows and a short one between columns. */
@Composable
private fun <T> Parts(all: List<T>, columns: Int, row: Dp, part: @Composable RowScope.(T, Shape) -> Unit) {
    val g = LocalGlass.current
    Column(Modifier.fillMaxWidth().glassSurface(g, RoundedCornerShape(Radii.Card))) {
        val rows = all.chunked(columns)
        rows.forEachIndexed { n, r ->
            Row(Modifier.fillMaxWidth().height(row).drawBehind {
                if (n > 0) drawRect(g.line, size = Size(size.width, 1.dp.toPx()))
                val inset = 7.dp.toPx()
                for (i in 1 until r.size) drawRect(g.line, Offset(size.width * i / columns, inset), Size(1.dp.toPx(), size.height - 2 * inset))
            }) {
                // the focus look follows the card's own corners
                fun corner(top: Boolean, left: Boolean, i: Int) = if ((if (top) n == 0 else n == rows.lastIndex) && (if (left) i == 0 else i == columns - 1)) Radii.Card else 0.dp
                r.forEachIndexed { i, x -> part(x, RoundedCornerShape(corner(true, true, i), corner(true, false, i), corner(false, false, i), corner(false, true, i))) }
                repeat(columns - r.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** One combo of a row: its keys, its name; a press changes it. */
@Composable
private fun RowScope.Part(shape: Shape, name: String, onClick: () -> Unit, keys: @Composable () -> Unit) {
    val g = LocalGlass.current
    val gate = remember { ReleaseGate() }
    val req = remember { FocusRequester() }
    val mem = LocalFocusMemory.current
    val press by rememberUpdatedState { mem?.last = req; onClick() }
    OfferEntry(req)
    Row(Modifier.weight(1f).fillMaxHeight().focusRequester(req).focusIndicator(shape)
        .onFocusChanged { FocusTruth.report(req, it.hasFocus); if (it.isFocused) mem?.last = req else gate.armed = false }
        .onKeyEvent { gate.onKey(it) { press() } }.focusRole(FocusRole.VALUE).focusable()
        .pointerInput(Unit) { detectTapGestures { press() } }
        .semantics(mergeDescendants = true) { role = Role.Button; onClick { press(); true } }
        .padding(start = 11.dp, end = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        keys()
        Spacer(Modifier.width(7.dp))
        Text(name, color = g.textPrimary, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
