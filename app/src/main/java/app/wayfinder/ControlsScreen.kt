package app.wayfinder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import app.wayfinder.ui.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.RestartAlt
import app.wayfinder.ui.FocusableGlass
import app.wayfinder.ui.GlassSheet
import app.wayfinder.ui.Icon
import app.wayfinder.ui.IisuRoundButton
import app.wayfinder.ui.optionsKey
import app.wayfinder.ui.GlassSegmentedControl
import app.wayfinder.ui.LocalGlass
import app.wayfinder.ui.requestAfterLayout
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import kotlinx.coroutines.launch
import app.wayfinder.ui.VSpace
import app.wayfinder.ui.ButtonKind
import app.wayfinder.ui.Caption
import app.wayfinder.ui.ConfirmButton
import app.wayfinder.ui.EmptyState
import app.wayfinder.ui.FieldLabel
import app.wayfinder.ui.GlassButton
import app.wayfinder.ui.GlassNotice
import app.wayfinder.ui.ModalHeader
import app.wayfinder.ui.NoticeKind
import app.wayfinder.ui.Radii
import app.wayfinder.ui.RowSlot
import app.wayfinder.ui.SectionHeader
import app.wayfinder.ui.scrollFade
import androidx.compose.material.icons.rounded.Check
import kotlinx.coroutines.delay
import app.wayfinder.ui.helpScope

/**
 * Controls: every action and the button trigger bound to it. Pick an action,
 * press the combination, save. Controller-navigable; while capturing, every press
 * goes to the capture (so the combination can include B, D-pad…), and capture
 * stops as soon as one combination is complete so the controller works again.
 */
/** D-21: why combo [t] can't fire now, in [look]'s names (null: it can) — [ComboIdle]. */
internal fun idleLine(t: Trigger, look: PadLook): String? = ComboIdle.of(t, AppSettings.aynButtonOurs, AppSettings.aynGate)?.let {
    ComboIdle.words(it, Say.btn(ThorButton.AYN, look), Say.path(NavCards.PANEL_AYN), Say.btn(ThorButton.HOME, look), Say.btn(ThorButton.BACK, look),
        Say.path(NavCards.AYN_GATE))
}

@Composable
fun ControlsScreen(myDisplayId: Int, pkg: String? = null, onBack: () -> Unit, go: ((String) -> Unit)? = null) {
    val g = LocalGlass.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    @Suppress("UNUSED_VARIABLE") val v = ControlsStore.version.intValue + AppConfigStore.version.intValue   // recompose on change
    val look = app.wayfinder.ui.currentLook()      // dev build 16 (theme F): combos in the names of the controller in hand
    val appLabel = remember(pkg) {
        pkg?.let { runCatching { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(it, 0)).toString() }.getOrDefault(it) }
    }
    val actions = ThorAction.values().filter { ActionRegistry.isImplemented(it) && it != ThorAction.OPEN }
    // the combos in force (in one app: its own, else the usual ones; what opens an app is for every app)
    val combos = ControlsStore.listed(if (pkg == null) ControlsStore.active() else ControlsStore.effective(pkg).filter { it.action != ThorAction.OPEN })
    val sections = ComboSections.of(combos)
    val ids = sections.flatMap { s -> s.combos.map(ComboSections::id) }

    // build 18 (C3, B3): the row it is sent to (a Search result for an action, a link's way back). Round 2 (B3): an action with
    // no row lands on the AYN row that does it, else the list of actions opens on it ([comboLanding])
    val landing = remember {
        val ayn = pkg == null && AppSettings.aynButtonOurs
        comboLanding(app.wayfinder.ui.ReturnFocus.take(), drawn = { a -> combos.any { it.action == a } }, offered = { it in actions && Features.allows(it) },
            aynTap = AppSettings.aynTap.takeIf { ayn }, aynHold = AppSettings.aynHold?.takeIf { ayn }, aynDouble = AppSettings.aynDouble?.takeIf { ayn })
    }
    var editing by remember { mutableStateOf<ComboEdit?>(null) }
    var adding by remember { mutableStateOf(landing.addOn != null) }
    var picking by remember { mutableStateOf<String?>(null) }      // what to open: "app" / "pair" / "page"
    var arranging by remember { mutableStateOf(false) }
    val entry = app.wayfinder.ui.rememberEntryFocus(returnKey = landing.focus, skip = { adding })

    // an editor or a list closed: the controller lands on the combo it made or changed, else where it was ([ComboSections.after])
    val addFocus = remember { FocusRequester() }
    val arrangeFocus = remember { FocusRequester() }
    val before = remember { ArrayList<String>() }
    var from by remember { mutableStateOf<String?>(null) }
    val busy = editing != null || adding || picking != null
    LaunchedEffect(busy) {
        if (busy) { before.clear(); before += ids; from = editing?.let { ComboSections.id(it.asBinding()) }; return@LaunchedEffect }
        if (before.isEmpty()) return@LaunchedEffect
        val to = ComboSections.after(from, before, ids)
        if (to != null) entry.request(to) else addFocus.requestAfterLayout()
    }
    var arranged by remember { mutableStateOf(false) }
    LaunchedEffect(arranging) { if (arranging) arranged = true else if (arranged) { arranged = false; arrangeFocus.requestAfterLayout() } }

    val title = NavPages.title(HubPage.CONTROLS) + (appLabel?.let { " · $it" } ?: "")
    if (arranging) {
        var lifted by remember { mutableStateOf(false) }
        SettingsFrame({ arranging = false }, bareX = false, keys = if (lifted) "▲▼ Move" to listOf(ThorButton.A to "Drop", ThorButton.B to "Cancel")
            else null to listOf(ThorButton.A to "Pick up", ThorButton.B to "Done")) {
            Column(Modifier.fillMaxSize().padding(SettingsDims.page(foot = 0.dp, top = SettingsDims.TOOLS_TOP))) {
                ToolsHeader("Change the order", { arranging = false })
                ComboArrange(combos, { lifted = it }, onDone = { arranging = false }, Modifier.weight(1f))
            }
        }
        return
    }
    SubPage(myDisplayId, title, null, onBack, entry = false, x = "Remove", tools = {
        IisuRoundButton(Icons.Rounded.Add, "Add a combo", { adding = true }, addFocus)
        // 1.5-beta3 step M (F4, GitHub D#123): the order of the rows, the list while you hold a button and Your combos
        if (pkg == null && combos.size >= 2) IisuRoundButton(Icons.Rounded.Edit, "Change the order", { arranging = true }, arrangeFocus)
    }) {
        androidx.compose.runtime.CompositionLocalProvider(app.wayfinder.ui.LocalEntryFocus provides entry) {
            val ayn = Say.btn(ThorButton.AYN)
            if (pkg == null) {
                SectionHeader("$ayn button", help = "combos:ayn")
                if (AppSettings.aynButtonOurs) AynButtonChoices()
                else {
                    Caption("The AYN button opens AYN's own drawer. Turn on ${Say.path(NavCards.PANEL_AYN)} (or ${Nav.place(HubPage.FEATURES)}) to give it a tap and a hold.")
                    if (go != null) NavLink(NavCards.PANEL_AYN, go)
                }
            }
            for (s in sections) {
                SectionHeader(s.title(look), help = if (pkg == null) "combos:homeback" else "combos:app")
                for (b in s.combos) androidx.compose.runtime.key(ComboSections.id(b)) {
                    val sure = app.wayfinder.ui.rememberConfirmState(b)
                    val own = pkg != null && AppConfigStore.get(pkg).buttons.any { it.action == b.action }
                    FocusableGlass({ editing = ComboEdit(b.action, b.arg, b.trigger) }, Modifier.fillMaxWidth()
                        .helpScope(if (pkg != null) "combos:app" else if (b.action == ThorAction.OPEN) "combos:open" else "combos:homeback", comboName(b))
                        .onFocusChanged { if (!it.isFocused) sure.cancel() }
                        .optionsKey { sure.press { if (b.action == ThorAction.OPEN) ControlsStore.unbindOpen(b.trigger) else removeBinding(pkg, b.action)
                            before.clear(); before += ids; entryAfter(entry, ComboSections.id(b), ids) } },
                        radius = Radii.Card, slot = remember { RowSlot() }, focusId = ComboSections.id(b), role = app.wayfinder.ui.FocusRole.VALUE) {
                        ComboFace(b, rest = true, note = if (sure.asked) "Press again to remove it" else idleLine(b.trigger, look) ?: if (own) "Only in this app" else null,
                            ink = if (sure.asked) g.danger else if (own) g.accent else g.warn)
                    }
                }
            }
            SectionHeader("More")
            // 1.5-beta3 step M (F5, GitHub D#114 / #76): AYN held holds the game back (off by default)
            if (pkg == null && AppSettings.aynButtonOurs) app.wayfinder.ui.GlassSwitchRow(NavCards.AYN_GATE.title, AppSettings.aynGate, { AppSettings.setAynGateOn(it) },
                Modifier.fillMaxWidth(), help = NavCards.AYN_GATE.id, explanation = AynGateRules.line(AppSettings.aynGate), focusId = NavCards.AYN_GATE.id)
            ResetCombos(if (pkg == null) "Back to the default combos" else "Use my usual combos") {
                if (pkg == null) ControlsStore.resetDefaults() else AppConfigStore.update(pkg) { it.copy(buttons = emptyList(), freed = emptyList()) }
                Overlays.pill(if (pkg == null) "Back to the default combos" else "Using your usual combos", CueOrigin.Window(myDisplayId), done = true)
            }
        }
    }

    editing?.let { e -> ComboEditSheet(e, pkg) { editing = null } }
    if (adding) {
        val first = remember { FocusRequester() }
        GlassSheet({ adding = false }, Modifier.fillMaxWidth(0.7f).fillMaxHeight(0.9f), first = first, contentPadding = 0.dp, giveBack = false) {
            // build 18 (C4): the one action picker (C10, VD-17: its title and line)
            ActionPicker("What should it do?", actions, current = landing.addOn, onCancel = { adding = false }, subtitle = "Then press its buttons", focus = first,
                opens = if (pkg != null) null else { kind -> adding = false; picking = kind }) { a -> if (a != null) { adding = false; editing = ComboEdit(a) } }
        }
    }
    picking?.let { kind ->
        GlassSheet({ picking = null }, Modifier.fillMaxWidth(if (kind == "app") 0.9f else 0.6f).fillMaxHeight(0.86f), contentPadding = 0.dp, giveBack = false) {
            OpenPicker(kind, onCancel = { picking = null }) { arg -> picking = null; editing = ComboEdit(ThorAction.OPEN, arg) }
        }
    }
}

/** A combo being made or changed: [action] (with what it opens, [arg]) and the buttons it has ([old]; null: none yet). */
internal class ComboEdit(val action: ThorAction, val arg: String? = null, val old: Trigger? = null) {
    fun asBinding() = Binding(old ?: Trigger(ThorButton.HOME), action, arg)
}

/** The editor of [e], over either screen (Combos; "Your combos", where a press on a combo opens it). */
@Composable
internal fun ComboEditSheet(e: ComboEdit, pkg: String?, onDone: () -> Unit) =
    GlassSheet(onDone, Modifier.widthIn(max = 520.dp).padding(20.dp), contentPadding = 0.dp, giveBack = false) {
        CaptureCard(e.action, pkg, onDone, openArg = e.arg, openOld = e.old.takeIf { e.action == ThorAction.OPEN })
    }

/** [removed] is gone: the row after it, else the one before. */
private fun entryAfter(entry: app.wayfinder.ui.EntryFocus, removed: String, ids: List<String>) {
    ComboSections.after(removed, ids, ids - removed)?.let(entry::request)
}

/** Every combo as it came: a row that asks twice. */
@Composable
private fun ResetCombos(title: String, reset: () -> Unit) {
    val g = LocalGlass.current
    val sure = app.wayfinder.ui.rememberConfirmState()
    FocusableGlass({ sure.press(reset) }, Modifier.fillMaxWidth().onFocusChanged { if (!it.isFocused) sure.cancel() }, radius = Radii.Card, slot = remember { RowSlot() }) {
        Row(Modifier.fillMaxWidth().heightIn(min = app.wayfinder.ui.ROW_MIN).padding(start = 16.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Rounded.RestartAlt, null, tint = g.danger, modifier = Modifier.size(22.dp))
            Text(if (sure.asked) "Press again: your own combos go" else title, color = g.danger, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

/** 1.4 (GitHub #51): the actions in groups — the ones already on a combo say which. */
internal val COMBO_GROUPS: List<Pair<String, List<ThorAction>>> = listOf(
    "Screens & apps" to listOf(ThorAction.SWAP_OR_SEND, ThorAction.RECENTS, ThorAction.NOTIFICATIONS, ThorAction.CLEAR_BACKGROUND, ThorAction.CLOSE_APP,
        ThorAction.CLOSE_OTHER, ThorAction.HOME_HERE, ThorAction.HOME_TOP, ThorAction.HOME_BOTTOM, ThorAction.HOME_BOTH,
        ThorAction.TOGGLE_SECOND_SCREEN, ThorAction.TOGGLE_TOP_SCREEN, ThorAction.BOTH_DARK, ThorAction.BACK, ThorAction.NOTHING),
    "Controller" to listOf(ThorAction.FOCUS_SWITCH_UP, ThorAction.FOCUS_SWITCH_DOWN, ThorAction.FOCUS_LOCK_TOGGLE,
        ThorAction.GAME_CONTROLS, ThorAction.GYRO_TOGGLE, ThorAction.KEYBOARD, ThorAction.MOUSE, ThorAction.AYN_MOUSE,
        ThorAction.GUIDE_BUTTON),   // 1.5-beta2 (Q1, GitHub D#127)
    "Brightness & volume" to listOf(ThorAction.BRIGHTER, ThorAction.DIMMER, ThorAction.TOP_BRIGHTER, ThorAction.TOP_DIMMER,
        ThorAction.BOTTOM_BRIGHTER, ThorAction.BOTTOM_DIMMER, ThorAction.LOUDER, ThorAction.QUIETER, ThorAction.TOP_LOUDER,
        ThorAction.TOP_QUIETER, ThorAction.BOTTOM_LOUDER, ThorAction.BOTTOM_QUIETER),
    // 1.5-beta3 (GitHub D#135)
    "Music & video" to listOf(ThorAction.MEDIA_PLAY_PAUSE, ThorAction.MEDIA_NEXT, ThorAction.MEDIA_PREVIOUS),
    "Wayfinder" to listOf(ThorAction.QUICK_MENU, ThorAction.GUIDE, ThorAction.SCREENSHOT, ThorAction.RECORD_SCREEN, ThorAction.FPS_COUNTER,
        ThorAction.WAYFINDER_OFF),
    "Android & the Thor" to listOf(ThorAction.SLEEP, ThorAction.TOGGLE_KEEP_AWAKE, ThorAction.AYN_DRAWER),
    "Touch" to listOf(ThorAction.SWIPE_UP, ThorAction.SWIPE_DOWN, ThorAction.SWIPE_LEFT, ThorAction.SWIPE_RIGHT),
)

/** 1.5-beta3 step G (phase 2, study W2e / R10): [actions] in Add a combo's groups ([COMBO_GROUPS] in their order, then
 *  "Other" for the rest), each action once, empty groups left out. Game controls' Wayfinder action picker lists them so:
 *  one way to find an action everywhere. Pure (ButtonPanelTest). */
internal fun comboGroupsOf(actions: List<ThorAction>): List<Pair<String, List<ThorAction>>> {
    val listed = COMBO_GROUPS.flatMap { it.second }.toSet()
    return (COMBO_GROUPS.map { (t, l) -> t to l.filter { it in actions } } + listOf("Other" to actions.filter { it !in listed }))
        .filter { it.second.isNotEmpty() }
}

/**
 * Build 18 (C4, CTL-06 / VD-08): the one action picker — Add a combo's, and the AYN button's tap and hold (in a sheet).
 * Its groups ([COMBO_GROUPS], then "Other"); the focus lands on [current] (filled, with its check), else the first.
 * [extraFirst] = (title, line) of a first option that is no action — the hold's "Same as a tap": picked as null, and the
 * current one when [current] is null. [leading]: drawn before the title (the AYN chip). [focus]: the requester of that
 * first focus when the host focuses it (a GlassSheet's `first`); null = the picker focuses it after its first layout.
 */
@Composable
internal fun ActionPicker(
    title: String, actions: List<ThorAction>, current: ThorAction?, onCancel: () -> Unit,
    subtitle: String? = null, extraFirst: Pair<String, String>? = null, leading: (@Composable () -> Unit)? = null,
    focus: FocusRequester? = null,
    /** iiSU fork: a last group, what opens an app, an app pair or a page (its kind); null: not offered. */
    opens: ((String) -> Unit)? = null, onPick: (ThorAction?) -> Unit,
) {
    val own = remember { FocusRequester() }
    val first = focus ?: own
    if (focus == null) LaunchedEffect(Unit) { first.requestAfterLayout() }
    val listed = COMBO_GROUPS.flatMap { it.second }.toSet()
    // a part turned off (Features) hides its actions — never the current one
    fun shown(a: ThorAction) = a in actions && (Features.allows(a) || a == current)
    val groups = (COMBO_GROUPS.map { (t, l) -> t to l.filter { shown(it) } } +
        listOf("Other" to actions.filter { it !in listed && shown(it) })).filter { it.second.isNotEmpty() }
    // the focused row: the current action; else the extra option; else the first action
    val target = current?.takeIf { c -> groups.any { c in it.second } }
        ?: if (extraFirst != null) null else groups.firstOrNull()?.second?.firstOrNull()
    // the list starts on it (a row not laid out can't take the focus), its group's header just above
    val start = remember {
        var i = if (extraFirst != null) 1 else 0
        var at = 0
        if (target != null) for ((_, l) in groups) { val k = l.indexOf(target); if (k >= 0) { at = i + k; break }; i += 1 + l.size }
        (at - 1).coerceAtLeast(0)
    }
    val state = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = start)
    // b3y (T18): L1 / R1 jump to the previous / next section's first row (Frame rate was 41 Downs in): the list scrolls to its
    // header, then the row takes the focus. [heads]: each section's header index in the list; [sectionReqs]: its first row's
    val count = groups.size + (if (opens != null) 1 else 0)
    val heads = remember(groups, extraFirst != null) { PickerSections.heads(groups.map { it.second.size } + OPEN_KINDS.size, extraFirst != null) }
    val sectionReqs = remember(count) { List(count) { FocusRequester() } }
    // b3z (O-Y4): the extra first row ("No double tap", "Same as a tap") is section -1, above the first one: R1 from it lands on
    // the first section (it skipped it), L1 from the first section goes back up to it
    val extraReq = remember { FocusRequester() }
    fun firstReq(gi: Int) = if (gi < 0) (if (target == null) first else extraReq)
        else if (groups.getOrNull(gi)?.second?.first() == target && target != null) first else sectionReqs[gi]
    var section by remember { androidx.compose.runtime.mutableIntStateOf(PickerSections.startAt(groups.indexOfFirst { target in it.second }, extraFirst != null)) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    Column(Modifier.fillMaxSize().padding(20.dp).onPreviewKeyEvent { e ->
        val b = ButtonEngine.menuButton(e.nativeKeyEvent)
        if (b != ThorButton.L1 && b != ThorButton.R1) return@onPreviewKeyEvent false
        if (e.type == KeyEventType.KeyDown) PickerSections.jump(section, count, if (b == ThorButton.R1) 1 else -1, extraFirst != null)?.let { gi ->
            section = gi
            scope.launch { state.scrollToItem(PickerSections.item(heads, gi)); firstReq(gi).requestAfterLayout() }
        }
        true
    }, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // dev build 17 (WP8): Cancel on the left with the hand's Back button. b3y (T18): the section keys named at the right
        ModalHeader(title, onCancel, closeLabel = "Cancel", subtitle = subtitle, leading = leading) {
            if (groups.size > 1 && !app.wayfinder.ui.InputMode.lastWasTouch) Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                app.wayfinder.ui.ButtonGlyph(ThorButton.L1, 20.dp); app.wayfinder.ui.ButtonGlyph(ThorButton.R1, 20.dp)
                Text(PickerSections.WORD, color = LocalGlass.current.textSecondary, style = MaterialTheme.typography.labelMedium)
            }
        }
        LazyColumn(Modifier.scrollFade(top = state.canScrollBackward, bottom = state.canScrollForward), state = state,
            contentPadding = PaddingValues(bottom = 12.dp)) {
            if (extraFirst != null) item(key = "extra") {
                Box(Modifier.onFocusChanged { if (it.hasFocus) section = -1 }) {
                    PickRow(Icons.Rounded.Block, extraFirst.first, extraFirst.second, null, selected = current == null, req = firstReq(-1), at = 0, of = 1) { onPick(null) }
                }
            }
            groups.forEachIndexed { gi, (group, list) ->
                item(key = "g:$group") { GroupTitle(group) }
                itemsIndexed(list, key = { _, a -> a.name }) { i, a ->
                    Box(Modifier.onFocusChanged { if (it.hasFocus) section = gi }) {
                        PickRow(app.wayfinder.ui.actionIcon(a), a.title, a.description, ControlsStore.triggerFor(a), selected = a == current,
                            req = if (a == target) first else if (i == 0) sectionReqs[gi] else null, at = i, of = list.size) { onPick(a) }
                    }
                }
            }
            if (opens != null) {
                item(key = "g:open") { GroupTitle("Open") }
                itemsIndexed(OPEN_KINDS, key = { _, k -> k.first }) { i, (kind, name) ->
                    Box(Modifier.onFocusChanged { if (it.hasFocus) section = groups.size }) {
                        PickRow(comboIcon(Binding(Trigger(ThorButton.HOME), ThorAction.OPEN, "$kind:")), name.first, name.second, null, selected = false, req = if (i == 0) sectionReqs[groups.size] else null, at = i, of = OPEN_KINDS.size) { opens(kind) }
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupTitle(text: String) = app.wayfinder.ui.IisuSectionTitle(text, above = 14.dp, below = 5.dp)

private val OPEN_KINDS = listOf("app" to ("An app" to "On the screen you choose"), "pair" to ("An app pair" to "Both apps, one on each screen"),
    "page" to ("A Wayfinder page" to "One of its settings"))

/** b3y (T18, pure: B3yPassTest): an action picker's sections, for L1 / R1. */
internal object PickerSections {
    /** The words beside L1 R1 in the picker's header. */
    const val WORD = "section"
    /** Each section's header index in the list: [sizes] = each section's rows; [extra]: one row ("Same as a tap") first. */
    fun heads(sizes: List<Int>, extra: Boolean): List<Int> {
        var i = if (extra) 1 else 0
        return sizes.map { n -> i.also { i += 1 + n } }
    }
    /** The section L1 ([dir] -1) / R1 (+1) goes to from [at] among [count]; null at either end (no wrap: an end says so).
     *  b3z (O-Y4): with an [extra] first row, it is section -1 (above the first): R1 from it goes to section 0, L1 from section
     *  0 back to it. */
    fun jump(at: Int, count: Int, dir: Int, extra: Boolean = false): Int? = (at + dir).takeIf { it in (if (extra) -1 else 0) until count }
    /** b3z (O-Y4): the section the picker starts in: the current action's ([found], -1 = none), else the extra row's (-1). */
    fun startAt(found: Int, extra: Boolean): Int = if (found >= 0) found else if (extra) -1 else 0
    /** b3z (O-Y4): the list item a jump scrolls to: the section's header, or the extra row (item 0). */
    fun item(heads: List<Int>, section: Int): Int = if (section < 0) 0 else heads[section]
}

/** One choice of [ActionPicker], row [at] of its group's [of]: its title and line, the combo it has now (C10, VD-17: "now" and its
 *  keys, dimmed), the current one checked, as in a field's list. */
@Composable
private fun PickRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, line: String, now: Trigger?, selected: Boolean, req: FocusRequester?, at: Int, of: Int, onClick: () -> Unit) {
    val g = LocalGlass.current
    FocusableGlass(onClick = onClick, modifier = Modifier.fillMaxWidth().semantics { this.selected = selected }, radius = Radii.Card, focusRequester = req, role = app.wayfinder.ui.FocusRole.PICK,
        slot = remember(at == 0, at == of - 1) { RowSlot(app.wayfinder.ui.RowGroups.Place(first = at == 0, last = at == of - 1)) }) {
        Row(Modifier.fillMaxWidth().heightIn(min = app.wayfinder.ui.SETTING_MIN).padding(start = 16.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, null, tint = g.icon, modifier = Modifier.size(22.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = g.textPrimary, style = MaterialTheme.typography.bodyLarge)
                Caption(line)
            }
            if (now != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("now", color = g.textTertiary, style = MaterialTheme.typography.labelMedium)
                app.wayfinder.ui.TriggerGlyphs(now, 22.dp, dim = true)
            }
            if (selected) Icon(Icons.Rounded.Check, null, tint = g.textPrimary, modifier = Modifier.size(20.dp))
        }
    }
}

/** Save [t] for [action] into [pkg]'s overrides (or globally when pkg is null). */
private fun saveBinding(pkg: String?, action: ThorAction, t: Trigger) {
    if (pkg == null) { ControlsStore.bind(action, t); return }
    AppConfigStore.update(pkg) { c ->
        c.copy(
            buttonsMode = ButtonsMode.CUSTOM,
            // 1.5-beta3 step M (D-21): in place, as the global combos
            buttons = ComboOrder.replace(c.buttons, { it.action == action }, Binding(t, action)),
            freed = c.freed - t,
        )
    }
}

/** No trigger for [action] (globally, or in [pkg] only). */
private fun removeBinding(pkg: String?, action: ThorAction) {
    if (pkg == null) { ControlsStore.unbind(action); return }
    val global = ControlsStore.triggerFor(action)
    AppConfigStore.update(pkg) { c ->
        c.copy(
            buttonsMode = ButtonsMode.CUSTOM,
            buttons = c.buttons.filter { it.action != action },
            freed = if (global != null && global !in c.freed) c.freed + global else c.freed,
        )
    }
}

/** Drop [pkg]'s override for [action]: back to the global combo. */
private fun useGlobal(pkg: String, action: ThorAction) {
    val global = ControlsStore.triggerFor(action)
    AppConfigStore.update(pkg) { c ->
        c.copy(buttons = c.buttons.filter { it.action != action }, freed = c.freed.filter { it != global })
    }
}

/** Inline "press the combination" editor for one action. */
@Composable
private fun CaptureCard(action: ThorAction, pkg: String?, onDone: () -> Unit, openArg: String? = null, openOld: Trigger? = null) {
    val g = LocalGlass.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // 1.3.2 (GitHub #42): an app opens on the controller's screen, the top or the bottom
    var openTarget by remember(openArg) { mutableStateOf(openArg) }
    val title = if (openTarget != null) OpenTargets.label(ctx, openTarget) else action.title
    // 1.4: an existing combo opens on itself (Change / Remove); a new one starts recording at once
    val current = remember(action, openArg) {
        if (openArg != null) openOld else if (pkg == null) ControlsStore.triggerFor(action) else ControlsStore.effectiveTriggerFor(pkg, action) }
    var capturing by remember { mutableStateOf(current == null) }
    val order = remember { mutableStateListOf<ThorButton>() }    // buttons in press order this attempt
    val down = remember { mutableStateListOf<ThorButton>() }
    var result by remember { mutableStateOf<Trigger?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var press by remember { mutableStateOf(Press.TAP) }
    val saveFocus = remember { FocusRequester() }
    var armed by remember { mutableStateOf(false) }
    /** b3zc (O-Y2-1): this card's capture while it listens (the engine's should be it). */
    val ours = remember { arrayOfNulls<(ThorButton, Boolean) -> Unit>(1) }
    val look = app.wayfinder.ui.currentLook()      // dev build 16 (theme F): the buttons as the controller in hand calls them

    // Hook the engine's capture while this card is capturing. Presses are swallowed at
    // once (nothing leaks to the page), but only count once ARMED: ~0.4 s after the card
    // appears, and only buttons pressed after that — the A that opened the card, or a
    // D-pad scroll, can never become the combo.
    LaunchedEffect(capturing) {
        armed = false
        // build 18 (C3, CTL-20): nothing pressed for 10 s — an existing combo goes back to its editor, a new one closes
        // b3zc (O-Y2-1): and every CHECK_MS meanwhile, the presses still come here: the engine's capture taken again if it was
        // cleared under the card, else the listening ends where it shows (it said "Listening" while a late combo ran)
        if (capturing) {
            delay(400); armed = true
            var waited = 0L
            while (capturing && waited < ComboCapture.QUIET_MS) {
                delay(ComboCapture.CHECK_MS); waited += ComboCapture.CHECK_MS
                val cb = ours[0] ?: break
                if (!capturing) break
                when (ComboCapture.check(ForegroundAppService.captureOwner(cb)) { ForegroundAppService.startCapture(cb) }) {
                    ComboCapture.Check.KEEP -> {}
                    ComboCapture.Check.REHOOK -> android.util.Log.w("ThorCombos", "combo capture: cleared under the card, taken again")
                    ComboCapture.Check.STOPPED -> { android.util.Log.w("ThorCombos", "combo capture: ended under the card"); error = ComboCapture.STOPPED_LINE; capturing = false; return@LaunchedEffect }
                }
            }
            if (capturing && order.isEmpty()) { if (current != null) capturing = false else onDone() }
        }
    }
    DisposableEffect(capturing) {
        if (capturing) {
            order.clear(); down.clear(); result = null; error = null
            val cb: (ThorButton, Boolean) -> Unit = capture@{ b, isDown ->
                if (!armed) return@capture
                if (isDown) { if (b !in down) down.add(b); if (b !in order) order.add(b) }
                else if (b in down) {
                    down.remove(b)
                    if (down.isEmpty() && order.isNotEmpty()) {
                        // Combination complete → decide, stop capturing so the controller navigates again.
                        when {
                            // B alone = cancel. dev build 16 (theme F): the back button of the controller that pressed (its
                            // menu B: ○ on a DualSense — the Thor's B position there is ✕, its confirm)
                            // build 18 (C3, CTL-20): changing an existing combo, back to its editor (it closed the whole editor)
                            order.size == 1 && order[0] == ButtonNames.menuPos(ThorButton.B, ButtonNames.handLook) -> {
                                if (current != null) capturing = false else onDone(); return@capture }
                            // 1.3.1 (GitHub #44): the AYN button starts a combo, never ends one; alone = its tap / hold
                            order.size >= 2 && order[1] == ThorButton.AYN -> error = "The AYN button can only start a combo: hold it first, then press another button."
                            order.size == 1 && order[0] == ThorButton.AYN -> error = "The AYN button on its own: set its tap and hold at the top of the Combos page. For a combo, hold it and press another button."
                            order.size >= 2 -> result = Trigger(order[1], modifier = order[0])
                            order[0].isSystem -> result = Trigger(order[0], press)
                            else -> error = "${order[0].spoken(ButtonNames.handLook)} alone would break games: use " +
                                "${Say.btn(ThorButton.HOME, ButtonNames.handLook)} or ${Say.btn(ThorButton.BACK, ButtonNames.handLook)}, " +
                                "or hold a button and press another."
                        }
                        capturing = false
                    }
                }
            }
            ours[0] = cb
            ForegroundAppService.startCapture(cb)
        }
        // 1.5-beta4 (fix round): its own capture only (with nothing captured it ended another page's: Game controls listening)
        onDispose { val mine = ours[0]; ours[0] = null; ForegroundAppService.stopCapture(mine) }
    }
    LaunchedEffect(result) { if (result != null) saveFocus.requestAfterLayout() }

    run {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // build 18 (C3, VD-02): a popup's header like every other — Cancel on the left with the hand's Back button, what
            // the action does under the title (the quiet Cancel buttons are gone)
            ModalHeader(title, onDone, closeLabel = "Cancel", subtitle = if (openTarget != null) null else action.description)
            if (capturing) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ListeningDot(armed)
                    Text(if (armed) "Listening: press its buttons" else "Get ready…",
                        color = g.textPrimary, style = MaterialTheme.typography.titleMedium)
                }
                // build 18 (C3, VD-10 + ps-F7): Home, Back and AYN in the hand's names
                app.wayfinder.ui.GlyphText(
                    // D-21: "(AYN too)" only while the AYN button is Wayfinder's (else it never reaches the capture)
                    if (order.isEmpty()) "${Say.btn(ThorButton.HOME, look)} or ${Say.btn(ThorButton.BACK, look)} on their own, or hold " +
                        "one button${if (AppSettings.aynButtonOurs) " (${Say.btn(ThorButton.AYN, look)} too)" else ""} and press a second. ${Say.menu(ThorButton.B, look)} on its own " +
                        (if (current != null) "goes back." else "cancels.")
                    else order.joinToString(" + ") { it.spoken(look) },
                    color = if (order.isEmpty()) g.textTertiary else g.accent,
                    style = MaterialTheme.typography.bodyLarge,
                )
            } else {
                val r = result
                if (r != null) {
                    val t = r.copy(press = press)   // 1.4 (GitHub #59): combos too
                    app.wayfinder.ui.TriggerGlyphs(t, 34.dp)
                    // 1.4 (GitHub #59): a combo's second button can be tapped once, twice, three times or held too
                    if (r.isChord) app.wayfinder.ui.GlyphText("Keep ${r.modifier!!.spoken(look)} held, and ${r.button.spoken(look)}:", color = g.textSecondary,
                        style = MaterialTheme.typography.bodyMedium)
                    // a stick flick is a press and a release in one: it can't be held
                    val presses = Press.values().filter { it != Press.HOLD || !r.button.isFlick }
                    if (press !in presses) press = Press.TAP
                    GlassSegmentedControl(
                        options = presses.map { it.label.replaceFirstChar { c -> c.uppercase() } },
                        selectedIndex = presses.indexOf(press), modifier = Modifier.fillMaxWidth(), collapse = false,
                    ) { press = presses[it] }
                    val note = when {
                        r.modifier == ThorButton.AYN -> AynGateRules.note(r.button, AppSettings.aynGate)   // 1.5-beta3 step M (F5)
                        r.isChord && r.modifier?.isSystem == false && r.button.isDpad ->
                            "Both ${r.modifier.spoken(look)} and the D-pad still reach the game."
                        // 1.5-beta3 D-10: a pull or a stick is hidden only while Game controls hold it back
                        r.isChord && r.modifier?.isSystem == false -> ChordHoldRules.note(r.modifier.spoken(look), r.button, r.button.spoken(look))
                        r.isChord && r.button.isDpad -> "The D-pad press still reaches the game."
                        else -> null
                    }
                    note?.let { app.wayfinder.ui.GlyphText(it, color = g.textTertiary, style = MaterialTheme.typography.bodySmall) }
                    idleLine(t, look)?.let { app.wayfinder.ui.GlyphText(it, color = g.warn, style = MaterialTheme.typography.bodySmall) }   // D-21
                    openTarget?.takeIf { OpenTargets.isApp(it) }?.let { tgt ->
                        val wheres = listOf(null, "top", "bottom")
                        FieldLabel("Opens on")
                        GlassSegmentedControl(
                            options = listOf("The controller's screen", "Top screen", "Bottom screen"),
                            selectedIndex = wheres.indexOf(OpenTargets.appWhere(tgt)).coerceAtLeast(0), modifier = Modifier.fillMaxWidth(),
                        ) { i -> openTarget = OpenTargets.app(OpenTargets.appPkg(tgt), wheres[i]) }
                        // b18p (GitHub #107): "The controller's screen" gives way to the app's own "Opens on" (OpenTargets.opensOnTop)
                        AppConfigStore.get(OpenTargets.appPkg(tgt)).route.takeIf { OpenTargets.appWhere(tgt) == null && it != Route.ANY }?.let { r ->
                            app.wayfinder.ui.GlyphText("This app is set to open on the ${r.label.lowercase()} screen (its “Opens on”): it opens there.",
                                color = g.textTertiary, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    val usedBy = ControlsStore.effective(pkg).firstOrNull { it.trigger == t }
                        ?.takeIf { if (openArg != null) it.trigger != openOld else it.action != action }
                    usedBy?.let {
                        GlassNotice("Currently used by “${OpenTargets.title(ctx, it)}”: saving moves it here.", NoticeKind.WARN, Modifier.fillMaxWidth())
                    }
                    // b3za (Z3 capD, CMB-073): with that notice, the focus starts on Try again (one A no longer moves a combo
                    // in use); Save is one Right away
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassButton("Save", {
                            if (openTarget != null) ControlsStore.bindOpen(openTarget!!, t, openOld) else saveBinding(pkg, action, t); onDone()
                        }, kind = ButtonKind.PRIMARY, focusRequester = if (usedBy == null) saveFocus else null)
                        GlassButton("Try again", { capturing = true }, kind = ButtonKind.QUIET, focusRequester = if (usedBy != null) saveFocus else null)
                    }
                } else if (error == null && current != null) {
                    // 1.4: the combo as it is. Build 18 (C3, VD-02): change it or remove it, one row
                    app.wayfinder.ui.TriggerGlyphs(current, 34.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassButton("Change the buttons", { capturing = true }, kind = ButtonKind.PRIMARY, focusRequester = saveFocus)
                        // dev build 17 (WP8): it deletes what the user set — two presses
                        ConfirmButton("Remove the combo", "Press again to remove it",
                            { if (openArg != null) ControlsStore.unbindOpen(openOld!!) else removeBinding(pkg, action); onDone() })
                    }
                    LaunchedEffect(Unit) { saveFocus.requestAfterLayout() }
                } else {
                    GlassNotice(error ?: "", NoticeKind.WARN, Modifier.fillMaxWidth())
                    GlassButton("Try again", { capturing = true }, kind = ButtonKind.PRIMARY, focusRequester = saveFocus)
                    LaunchedEffect(Unit) { saveFocus.requestAfterLayout() }
                }
            }
            val overridden = openArg == null && pkg != null && AppConfigStore.get(pkg).let { c ->
                c.buttons.any { it.action == action } || (ControlsStore.triggerFor(action)?.let { it in c.freed } == true)
            }
            if (!capturing && overridden) {
                GlassButton("Use my usual combo (${ControlsStore.triggerFor(action)?.let { Say.of(it, look) } ?: "not set"})",
                    { useGlobal(pkg!!, action); onDone() }, kind = ButtonKind.QUIET)
            }
        }
    }
}

/** Round 8 — pick what an "Open…" combo opens: an app, an app pair or a Wayfinder page. */
@Composable
internal fun OpenPicker(kind: String, onCancel: () -> Unit, onPick: (String) -> Unit) {
    val g = LocalGlass.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val first = remember { FocusRequester() }
    // (label, target) — apps load off the main thread (100+ labels)
    val options by androidx.compose.runtime.produceState<List<Pair<String, String>>?>(null, kind) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            when (kind) {
                "app" -> emptyList()      // AppGridPicker loads them, with icons
                "pair" -> Layouts.pairs.map { p -> OpenTargets.label(ctx, OpenTargets.pair(p.id)).removePrefix("Open the pair ") to OpenTargets.pair(p.id) }
                else -> OpenTargets.PAGES.map { (id, name) -> name to OpenTargets.page(id) }
            }
        }
    }
    // apps: a grid with icons and a search (a list of 100+ names wasted the screen — 2026-09-25)
    if (kind == "app") { AppGridPicker(onCancel, onPick); return }
    LaunchedEffect(options) { if (options != null) first.requestAfterLayout() }
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ModalHeader(when (kind) { "app" -> "Which app?"; "pair" -> "Which app pair?"; else -> "Which Wayfinder page?" }, onCancel,
            closeLabel = "Cancel")
        val list = options
        when {
            list == null -> EmptyState("Loading…")
            list.isEmpty() -> EmptyState(if (kind == "pair") "No app pairs yet: save one from the quick panel's “App pairs” tile, or on the App pairs page."
                else "Nothing to pick.")
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(list.size, key = { list[it].second }) { i ->
                    FocusableGlass(onClick = { onPick(list[i].second) }, radius = Radii.Control, modifier = Modifier.fillMaxWidth(),
                        focusRequester = if (i == 0) first else null) {
                        Text(list[i].first, color = g.textPrimary, style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
                    }
                }
            }
        }
    }
}

/** The app picker: a search box and a grid of icons (the Wayfinder keyboard opens on the other screen). */
@Composable
private fun AppGridPicker(onCancel: () -> Unit, onPick: (String) -> Unit) {
    val g = LocalGlass.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val first = remember { FocusRequester() }
    var query by remember { mutableStateOf("") }
    val apps by androidx.compose.runtime.produceState<List<AppEntry>?>(null) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { loadApps(ctx).sortedBy { it.label.lowercase() } }
    }
    val shown = remember(apps, query) {
        val q = query.trim().lowercase()
        apps?.filter { q.isEmpty() || it.label.lowercase().contains(q) }
    }
    LaunchedEffect(apps) { if (apps != null) first.requestAfterLayout() }
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // dev build 17 (WP8): Cancel on the left; the search field takes the room after the title
        ModalHeader("Which app?", onCancel, closeLabel = "Cancel", fillTitle = false) {
            app.wayfinder.ui.ControllerTextField(query, { query = it.take(30) }, Modifier.weight(1f),
                textStyle = androidx.compose.ui.text.TextStyle(color = g.textPrimary, fontSize = androidx.compose.ui.unit.TextUnit(16f, androidx.compose.ui.unit.TextUnitType.Sp)),
                placeholder = "Find an app…", surface = Modifier.background(g.textPrimary.copy(alpha = 0.08f), RoundedCornerShape(Radii.Control)))
        }
        val list = shown
        when {
            list == null -> EmptyState("Loading…")
            list.isEmpty() -> EmptyState("No app matches “$query”.")
            else -> androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                androidx.compose.foundation.lazy.grid.GridCells.Adaptive(118.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(list.size, key = { list[it].pkg }) { i ->
                    val a = list[i]
                    FocusableGlass(onClick = { onPick(OpenTargets.app(a.pkg)) }, radius = Radii.Row, modifier = Modifier.fillMaxWidth(),
                        focusRequester = if (i == 0) first else null) {
                        Column(Modifier.fillMaxWidth().padding(vertical = 7.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            a.icon?.let { androidx.compose.foundation.Image(it, null, Modifier.size(42.dp)) } ?: Box(Modifier.size(42.dp))
                            Text(a.label, color = g.textPrimary, style = MaterialTheme.typography.labelLarge, maxLines = 2,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

/** Red pulsing dot while listening (grey while getting ready). */
@Composable
private fun ListeningDot(armed: Boolean) {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "dot")
    val a by t.animateFloat(0.35f, 1f, androidx.compose.animation.core.infiniteRepeatable(
        androidx.compose.animation.core.tween(600), androidx.compose.animation.core.RepeatMode.Reverse), label = "a")
    val g = LocalGlass.current
    Box(Modifier.size(14.dp).background(
        if (armed) g.danger.copy(alpha = a) else g.textTertiary.copy(alpha = .5f), androidx.compose.foundation.shape.CircleShape))
}

/** The capture card: nothing pressed this long and it gives up; 1.5-beta3 step H0 (HELP_OVERHAUL_PLAN 2.4): a named constant, so the help text reads it (never typed). */
internal object ComboCapture {
    const val QUIET_MS = 10_000L
    /** b3zc (O-Y2-1): how often a listening card checks that the presses still come to it. */
    const val CHECK_MS = 500L
    enum class Check { KEEP, REHOOK, STOPPED }
    /** b3zc (O-Y2-1): the card listens, and the engine's capture is [owner] (true: the card's own, null: nobody's, false:
     *  another page's): its own goes on; nobody's (cleared under it: the card still said "Listening" while a late combo ran)
     *  is taken again ([hooked]: it took); another page's, or none to take, ends the listening where it shows. */
    fun check(owner: Boolean?, hooked: () -> Boolean): Check = when (owner) {
        true -> Check.KEEP
        null -> if (hooked()) Check.REHOOK else Check.STOPPED
        false -> Check.STOPPED
    }
    /** What the card says when its listening ended under it. */
    const val STOPPED_LINE = "Stopped listening. Try again."
}
