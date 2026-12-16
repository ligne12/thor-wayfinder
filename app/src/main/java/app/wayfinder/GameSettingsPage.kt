package app.wayfinder

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import app.wayfinder.ui.Caption
import app.wayfinder.ui.GlassListRow
import app.wayfinder.ui.GlassSegmentedControl
import app.wayfinder.ui.LocalEntryFocus
import app.wayfinder.ui.LocalPageEdgeScroll
import app.wayfinder.ui.RowEnd
import app.wayfinder.ui.RowsColumn
import app.wayfinder.ui.SectionHeader
import app.wayfinder.ui.focusId
import app.wayfinder.ui.rememberEntryFocus
import app.wayfinder.ui.reportingFocusRequester
import app.wayfinder.ui.scrollFade
import kotlinx.coroutines.launch

/** What the page edits: an app ([appPkg]) or one game of it ([baseKey]), on [tab]'s controller ([padTab]: null = the built-in one). */
internal class MoreCtx(val baseKey: String, val appPkg: String, val appLabel: String, val label: String, val everyEditor: Boolean,
                       val tab: TabPad, val padTab: PadTab?)

/** The rows of [GameSettings] by name: the one the page opens on, and the ones a panel gives the focus back to. */
internal object GameSettingsRows {
    const val LAYER = "layer"
    const val PERF = "perf"
    const val LIGHTS = "lights"
    const val PRESETS = "presets"
    const val SHIFT = "shift"
    fun first(everyEditor: Boolean, game: Boolean): String = if (everyEditor) SHIFT else if (game) PERF else LAYER
}

/**
 * iiSU fork: the Settings page of a game or an app, one list as iiSU's: what Game controls kept behind "Game settings" and the app's own
 * settings that were a screen below. A game's own come first, then its app's. [row]: each row's requester (kept by the page: a panel
 * covers the list). [first], [returnKey]: the row it lands on, the one to come back to; [skip]: the focus is not this list's to take. In a game ([inGame]) nothing
 * leaves the page: the rows that would say where they are.
 */
@Composable
internal fun GameSettings(m: MoreCtx, remap: PadRemap, inGame: Boolean, go: ((String) -> Unit)?, scroll: ScrollState, row: (String) -> FocusRequester,
                          first: FocusRequester, returnKey: String?, skip: () -> Boolean, onPerf: (lights: Boolean) -> Unit, onPresets: () -> Unit, onShare: () -> Unit,
                          onShift: (ThorButton?) -> Unit, onRemove: (String) -> Unit, onBringBack: (String) -> Unit) {
    val ctx = LocalContext.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    @Suppress("UNUSED_VARIABLE") val v = AppConfigStore.version.intValue + PadProfiles.version.intValue + ExtPadsCtl.version.intValue
    val isGame = GameProfiles.isGame(m.baseKey)
    val cfg = AppConfigStore.get(m.appPkg)
    val appShort = GameWords.appShort(m.appLabel)
    fun set(change: (AppConfig) -> AppConfig) = AppConfigStore.update(m.appPkg, change)
    val wide = Modifier.fillMaxWidth()

    val layer: @Composable () -> Unit = {
        // an inherited value is "Usual (<value>)": what the setting for every app gives this one
        val usual = when (PadLayerCtl.mode) {
            PadLayerCtl.Mode.EVERYWHERE -> true; PadLayerCtl.Mode.NOWHERE -> false; PadLayerCtl.Mode.SET_UP -> PadLayerCtl.isSetUp(m.appPkg) }
        val lines = listOf("Usual: " + when (PadLayerCtl.mode) {
            PadLayerCtl.Mode.EVERYWHERE -> "every app"; PadLayerCtl.Mode.NOWHERE -> "no app"; PadLayerCtl.Mode.SET_UP -> "only the games you set up" },
            "Whatever the setting for other apps", "$appShort reads the buttons itself: no change here works")
        val at = when (cfg.layer) { null -> 0; true -> 1; false -> 2 }
        SettingCard(NavCards.GC_APP_LAYER, lines[at]) {
            GlassSegmentedControl(listOf(Say.usual(if (usual) "on" else "off"), "On", "Off"), at, wide, focusRequester = row(GameSettingsRows.LAYER), hints = lines) { i ->
                PadLayerCtl.setForApp(ctx, m.appPkg, when (i) { 1 -> true; 2 -> false; else -> null }) }
        }
    }
    val perf: @Composable () -> Unit = {
        GlassListRow("Performance", Modifier.reportingFocusRequester(row(GameSettingsRows.PERF)), value = perfSummary(Profiles.get(m.baseKey)),
            end = RowEnd.CHEVRON, help = GameKeys.Sheet.PERF) { onPerf(false) }
    }
    val playerOne: @Composable () -> Unit = {
        val own = if (isGame) GameProfiles.get(m.baseKey)?.extFirst else cfg.extFirst
        if (ExtPadsCtl.pads.isNotEmpty() || own != null) SettingCard(NavCards.GC_PLAYER1, "From the next time it starts") {
            GlassSegmentedControl(GameSettingsRules.playerOne(ExtPadsCtl.orderFor(ctx, if (isGame) m.appPkg else null)), GameSettingsRules.playerOneIndex(own), wide) { i ->
                val first = GameSettingsRules.playerOneOf(i)
                if (isGame) GameProfiles.get(m.baseKey)?.let { GameProfiles.set(m.baseKey, it.copy(extFirst = first)) } else set { it.copy(extFirst = first) }
            }
        }
        // a controller without motion of its own, the built-in gyro on for this game: it stays the built-in one's
        if (m.padTab != null && !m.tab.kind.gyro && PadControls.thorConfigFor(m.baseKey).remap?.gyro?.isOn == true) Caption(GameWords.thorMotionStays(m.tab.name))
    }
    val opensOn: @Composable () -> Unit = {
        SettingCard("Opens on", "", help = "game:opens") {
            GlassSegmentedControl(Route.values().map { it.label }, cfg.route.ordinal, wide) { i -> set { it.copy(route = Route.values()[i]) } } }
    }
    val controllerMoves: @Composable () -> Unit = {
        // Always top / bottom: it stays, whatever the (kept, hidden) "Follows a game you move" switch says
        val locked = AppSettings.focusLockEnabled && !AppSettings.focusSticky
        SettingCard(NavCards.GC_MOVE, if (locked) "The controller is set to one screen: it stays" else "") {
            GlassSegmentedControl(listOf(Say.usual(if (!locked && AppSettings.focusFollowsMove) "goes with it" else "stays"), "Goes with it", "Stays"),
                when (cfg.followMove) { null -> 0; true -> 1; false -> 2 }, wide) { i -> set { it.copy(followMove = when (i) { 1 -> true; 2 -> false; else -> null }) } }
        }
    }
    val combos: @Composable () -> Unit = {
        // the card's id on the control Back from its combos lands on: "Edit its combos" where it is drawn, else the choice
        val edits = GamePageRules.combosRowHasId(cfg.buttonsMode == ButtonsMode.CUSTOM, inGame)
        SettingCard(NavCards.APP_COMBOS.title, when {
            cfg.buttonsMode == ButtonsMode.OFF -> "No combo works in $appShort"
            cfg.buttonsMode == ButtonsMode.CUSTOM && inGame -> "Edit them in ${Say.path(NavCards.APP_COMBOS, name = m.appLabel, inWayfinder = true)}"
            else -> ""
        }, help = NavCards.APP_COMBOS.id) {
            GlassSegmentedControl(ButtonsMode.values().map { it.label }, cfg.buttonsMode.ordinal, if (edits) wide else wide.focusId(NavCards.APP_COMBOS.id)) { i ->
                set { it.copy(buttonsMode = ButtonsMode.values()[i]) } }
        }
        if (edits) GlassListRow("Edit its combos", id = NavCards.APP_COMBOS.id, end = RowEnd.CHEVRON) { go?.invoke(HubPage.controlsFor(m.appPkg)) }
    }
    val lights: @Composable () -> Unit = {
        if (GamePageRules.lightsRowShown(Features.lights, inGame, isGame)) {
            // in a game, Performance picks this game's own lights; from the Hub the row opens the app's
            val gameHere = inGame && isGame
            val value = (if (gameHere) Profiles.get(m.baseKey).lights else cfg.lights)?.mode?.label
                ?: Say.usual(((if (gameHere) cfg.lights else null) ?: app.wayfinder.lights.LightSettings.global).mode.label)
            GlassListRow(NavCards.APP_LIGHTS.title, Modifier.reportingFocusRequester(row(GameSettingsRows.LIGHTS)), value = value, help = NavCards.APP_LIGHTS.id,
                id = NavCards.APP_LIGHTS.id, end = RowEnd.CHEVRON) { if (inGame) onPerf(true) else go?.invoke(HubPage.lightsFor(m.appPkg)) }
        }
    }
    val guide: @Composable () -> Unit = {
        SettingCard("Guide & notes", "", cfg.companion, { on -> set { it.copy(companion = on) } }, help = "game:guide")
        // (in a game it would open over this page's screen: from the Hub only)
        if (!inGame) GlassListRow("Open the guide") { ForegroundAppService.openCompanionNow(m.appPkg, takes = true) }
    }
    val controls: @Composable () -> Unit = {
        SectionHeader("Controls")
        val shifts = listOf<ThorButton?>(null) + PadRemap.SHIFTS
        val look = app.wayfinder.ui.currentLook()
        SettingCard("Shift button", if (remap.shift == null) "Hold it: the others do a second job" else ShiftRules.caption(remap.shift, remap, look), help = GameKeys.Sheet.SHIFT) {
            GlassSegmentedControl(shifts.map { it?.spoken(look) ?: "Off" }, shifts.indexOf(remap.shift).coerceAtLeast(0), wide, focusRequester = row(GameSettingsRows.SHIFT)) { onShift(shifts[it]) } }
        GlassListRow("Presets", Modifier.reportingFocusRequester(row(GameSettingsRows.PRESETS)), end = RowEnd.CHEVRON, help = GameKeys.Sheet.PRESETS, onClick = onPresets)
        // a controller's tab with nothing of its own has nothing to share
        if (!m.everyEditor && (m.padTab == null || m.padTab.editKey != null)) GlassListRow("Share these controls", help = GameKeys.Sheet.SHARE, onClick = onShare)
        m.padTab?.let { t ->
            val key = PadProfiles.key(m.baseKey, t.pad)
            if (PadProfiles.has(key)) ConfirmRow("Remove its own controls", Icons.Rounded.DeleteOutline, NavCards.GC_BRING_BACK.id) { onRemove(key) }
            // what a change or Remove replaced here is kept; several kept: each press brings the next earlier one
            val kept = PadControls.keptCount(key)
            if (kept > 0) GlassListRow("${NavCards.GC_BRING_BACK.title} its earlier controls", value = "$kept kept", help = NavCards.GC_BRING_BACK.id) { onBringBack(key) }
        }
    }

    val entry = rememberEntryFocus(first, returnKey, skip)
    val edge: (Boolean) -> Unit = remember(scroll) { { down -> scope.launch { scroll.animateScrollBy(if (down) 360f else -360f) } } }
    CompositionLocalProvider(LocalEntryFocus provides entry, LocalPageEdgeScroll provides edge) {
        SnapToTop(scroll)
        Column(Modifier.fillMaxSize()
            // nothing left to focus below (above): the page scrolls, so the note after the last setting stays readable
            .onKeyEvent { k ->
                val down = k.key == Key.DirectionDown
                if ((!down && k.key != Key.DirectionUp) || k.type != KeyEventType.KeyDown) return@onKeyEvent false
                if (!focus.moveFocus(if (down) FocusDirection.Down else FocusDirection.Up)) edge(down)
                true
            }
            .scrollFade(top = scroll.canScrollBackward, bottom = scroll.canScrollForward, size = 24.dp).verticalScroll(scroll).padding(bottom = SettingsDims.FOOT)) {
            // a full row has nothing at its right (the header's X is not next)
            @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
            RowsColumn(Modifier.fillMaxWidth().focusProperties { exit = { d -> if (d == FocusDirection.Right) FocusRequester.Cancel else FocusRequester.Default } }.focusGroup()) {
                if (m.everyEditor) { controls(); return@RowsColumn }
                SectionHeader(if (isGame) m.label else m.appLabel)
                if (isGame) { perf(); playerOne(); lights(); SectionHeader(GameSettingsRules.allOf(m.appLabel)); layer() } else { layer(); perf() }
                opensOn(); controllerMoves(); combos(); guide()
                if (!isGame) { lights(); playerOne() }
                controls()
                MoreOptions(cards = listOf(NavCards.APP_MOVE, NavCards.APP_BACK)) {
                    val reopens = reopensOnMoveByDefault(m.appPkg)
                    SettingCard(NavCards.APP_MOVE.title, if (reopensOnMove(m.appPkg)) "It reopens there (tabs and state reload)" else "It keeps running", focusId = NavCards.APP_MOVE.id, help = NavCards.APP_MOVE.id) {
                        GlassSegmentedControl(listOf("Automatic (${if (reopens) "reopens" else "keeps running"})", "Keep running", "Reopen"),
                            when (cfg.reopenOnMove) { null -> 0; false -> 1; true -> 2 }, wide) { i -> set { it.copy(reopenOnMove = when (i) { 1 -> false; 2 -> true; else -> null }) } }
                    }
                    // Back as the game's own button (RetroArch's menu and hotkeys): automatic for RetroArch
                    val free = ControlsStore.backToGame(m.appPkg)
                    SettingCard(NavCards.APP_BACK.title, if (free) "Goes to $appShort, held too: no Back combo here" else "Wayfinder's: its taps, hold and combos", focusId = NavCards.APP_BACK.id, help = NavCards.APP_BACK.id) {
                        GlassSegmentedControl(listOf(if (cfg.backToGame == null) "Automatic (${if (free) "the game" else "Wayfinder"})" else "Automatic", "Wayfinder", "The game"),
                            when (cfg.backToGame) { null -> 0; false -> 1; true -> 2 }, wide) { i -> set { it.copy(backToGame = when (i) { 1 -> false; 2 -> true; else -> null }) } }
                    }
                }
                // two apps can be open at once, each with its own settings; a home screen app's count only with none open
                val home = remember(m.appPkg) { m.appPkg in homeApps(ctx) }
                Caption(if (home) HomeScreenWords.PAGE else "Two apps open? The higher performance and fan win. Buttons and lights follow the controller. Bottom screen: the top app.",
                    Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp))
            }
        }
    }
}

/** What an app's Performance holds, in a few words: "Usual" when nothing of its own, else "High · 120 Hz · bottom off". */
private fun perfSummary(c: AppConfig): String = listOfNotNull(
    c.perf?.label,
    c.fan?.let { "fan ${it.label.lowercase()}" },
    c.hz?.let { "$it Hz" },
    when (c.second) { SecondScreenPolicy.KEEP_ON -> "bottom stays on"; SecondScreenPolicy.BLANK -> "bottom off"; else -> null },
    c.fps?.let { if (it) "frame rate shown" else "frame rate hidden" },
).joinToString(" · ").ifEmpty { Say.usual(null) }
