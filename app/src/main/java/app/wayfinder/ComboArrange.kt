package app.wayfinder

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import app.wayfinder.ui.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.wayfinder.ui.ButtonKind
import app.wayfinder.ui.ButtonSize
import app.wayfinder.ui.GlassButton
import app.wayfinder.ui.GlassPanel
import app.wayfinder.ui.LocalGlass
import app.wayfinder.ui.Radii
import app.wayfinder.ui.ReleaseGate
import app.wayfinder.ui.SectionHeader
import app.wayfinder.ui.accentFill
import app.wayfinder.ui.focusIndicator
import app.wayfinder.ui.reportingFocusRequester
import app.wayfinder.ui.requestAfterLayout
import kotlinx.coroutines.delay

/**
 * 1.5-beta3 step M (F4, GitHub D#123 / #104): the Combos page's "Change the order", the quick panel's Arrange pattern
 * ([ArrangeCards]) on a list of rows. Each combo drawn as its row, in the page's own sections ([ComboSections]).
 *
 * - **Touch:** hold a combo (a long press) to lift it, drag it, the others make room; let go to drop it (saved).
 * - **Controller:** A picks up the focused combo, the D-pad (up / down) moves it, A drops it (saved), B puts it back where
 *   it was. B with nothing picked up (or Done) leaves.
 * - **TalkBack:** each combo's actions Move up and Move down (saved at once).
 *
 * The order is [ControlsStore.arrange]'s ([ComboOrder]): the list while you hold Home and Your combos follow it.
 */
@Composable
internal fun ComboArrange(combos: List<Binding>, onLifted: (Boolean) -> Unit, onDone: () -> Unit, modifier: Modifier) {
    val look = app.wayfinder.ui.currentLook()
    // the sections with a combo picked up with the controller (the legend's words)
    val up = remember { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }
    val doneReq = remember { FocusRequester() }
    var refocus by remember { mutableIntStateOf(0) }
    val tell by rememberUpdatedState(onLifted)
    LaunchedEffect(up.values.any { it }) { tell(up.values.any { it }) }
    LaunchedEffect(refocus) { if (refocus > 0) doneReq.requestAfterLayout() }
    // B with nothing picked up leaves (a list's own layer, nested, puts a lifted combo back first)
    app.wayfinder.ui.BackLayer(onBack = onDone) {
        Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(PaddingValues(start = 4.dp, end = 4.dp, top = 8.dp, bottom = SettingsDims.FOOT)),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            app.wayfinder.ui.Caption((if (app.wayfinder.ui.InputMode.lastWasTouch) "Hold a combo and drag it up or down. " else "") +
                "The list while you hold a button and Your combos follow this order.", Modifier.padding(horizontal = 6.dp))
            // what opens an app stays after the actions in its section ([ComboOrder.full])
            val groups = ComboSections.of(combos).flatMap { s -> s.combos.partition { it.action != ThorAction.OPEN }.toList().filter { it.isNotEmpty() }
                .mapIndexed { i, l -> (if (i == 0) s.title(look) else null) to l } }
            groups.forEachIndexed { n, (title, list) ->
                if (title != null) SectionHeader(title)
                val byId = list.associateBy { ComboOrder.id(it) }
                val names = list.associate { ComboOrder.id(it) to comboName(it) }
                key(title ?: "$n") {
                    ArrangeRows(list.map { ComboOrder.id(it) }, name = { names[it] ?: it }, first = n == 0, onLifted = { up["$n"] = it }) { id ->
                        // review fix: a combo gone meanwhile draws nothing (its row goes at the next layout)
                        byId[id]?.let { b -> GlassPanel(Modifier.fillMaxWidth(), radius = Radii.Card) { ComboFace(b, rest = true, note = idleLine(b.trigger, look)) } }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                GlassButton("Done", onDone, kind = ButtonKind.PRIMARY, size = ButtonSize.COMPACT, focusRequester = doneReq)
                // two presses: the order you made goes (today's: by their first button). Review fix: the button then goes, so the
                // focus moves to Done (never nowhere)
                if (ControlsStore.arranged()) app.wayfinder.ui.ConfirmButton("Back to the usual order", "Press again to sort them again",
                    { ControlsStore.usualOrder(); refocus++ }, size = ButtonSize.COMPACT)
            }
        }
    }
}

/**
 * One section's rows, arranged by drag and drop ([ArrangeCards]' pattern without its tray). [ids] in their order; [name] for
 * TalkBack; [first]: the first row takes the focus as the editor opens; [onLifted]: a row picked up with the controller or not
 * (the banner's words). Saved on each drop ([ControlsStore.arrange]: this section's new order in its places).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ArrangeRows(ids: List<String>, name: (String) -> String, first: Boolean, onLifted: (Boolean) -> Unit,
                        face: @Composable (String) -> Unit) {
    val density = LocalDensity.current
    val gapPx = with(density) { 8.dp.toPx() }
    var working by remember { mutableStateOf<List<String>?>(null) }
    var lifted by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<List<String>?>(null) }
    var dragId by remember { mutableStateOf<String?>(null) }
    // review fix: a held order counts only while it has these combos ([ComboOrder.held]: a Reset, a part hidden meanwhile)
    val order = ComboOrder.held(working, ids) ?: ComboOrder.held(preview, ids) ?: ids
    val latestOrder by rememberUpdatedState(order)
    val liftedNow by rememberUpdatedState(onLifted)
    SideEffect { liftedNow(lifted != null) }
    // review fix: a section that goes (its last Open combo deleted) leaves nothing picked up in the banner's words
    DisposableEffect(Unit) { onDispose { liftedNow(false) } }

    val cells = remember { HashMap<String, LayoutCoordinates>() }
    val reqs = remember { HashMap<String, FocusRequester>() }
    val brings = remember { HashMap<String, BringIntoViewRequester>() }
    var box by remember { mutableStateOf<LayoutCoordinates?>(null) }
    fun topOf(id: String): Float? {
        val e = box ?: return null
        val c = cells[id]?.takeIf { it.isAttached && e.isAttached } ?: return null
        return e.localPositionOf(c, Offset.Zero).y
    }
    fun boxRoot(): Float = box?.takeIf { it.isAttached }?.positionInRoot()?.y ?: 0f
    val fingerRoot = remember { mutableFloatStateOf(0f) }
    val grab = remember { mutableFloatStateOf(0f) }
    var start by remember { mutableStateOf<RowsDragStart?>(null) }
    LaunchedEffect(ids) {
        if (ComboOrder.held(working, ids) == null) { working = null; lifted = null }
        if (ComboOrder.held(preview, ids) == null) { preview = null; dragId = null; start = null }
    }
    fun fingerInBox() = fingerRoot.floatValue - boxRoot()
    fun retarget() {
        val s = start ?: return
        val id = dragId ?: return
        val next = ComboOrder.moveTo(s.base, id, ComboOrder.target(fingerInBox(), id, s.base, s.tops, s.heights, gapPx))
        if (next != preview) preview = next
    }
    fun save(list: List<String>) = ControlsStore.arrange(list)
    val latestIds by rememberUpdatedState(ids)
    fun dropLifted() { ComboOrder.held(working, latestIds)?.let { save(it) }; working = null; lifted = null }

    // B with a combo picked up puts it back (a layer deeper than the editor's: B leaves only with nothing lifted)
    app.wayfinder.ui.BackLayer(enabled = lifted != null, onBack = { working = null; lifted = null })
    if (first) LaunchedEffect(Unit) { ids.firstOrNull()?.let { reqs[it] }?.requestAfterLayout() }
    // the lifted row stays in view and keeps the focus as it moves
    LaunchedEffect(working, lifted) {
        val id = lifted ?: return@LaunchedEffect
        reqs[id]?.requestAfterLayout()
        brings[id]?.bringIntoView()
    }
    // touch: while a row is dragged the page follows it near an edge
    LaunchedEffect(dragId) {
        val id = dragId ?: return@LaunchedEffect
        while (dragId == id) {
            val top = topOf(id); val c = cells[id]
            if (top != null && c != null && c.isAttached) {
                val dy = fingerInBox() - grab.floatValue - top
                brings[id]?.bringIntoView(Rect(0f, dy, c.size.width.toFloat(), dy + c.size.height))
                retarget()
            }
            delay(60)
        }
    }

    Column(Modifier.fillMaxWidth().onGloballyPositioned { box = it }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val g = LocalGlass.current
        val n = order.size
        order.forEachIndexed { i, id ->
            key(id) {
                val req = reqs.getOrPut(id) { FocusRequester() }
                val bring = brings.getOrPut(id) { BringIntoViewRequester() }
                val dragging = dragId == id
                val up = lifted == id || dragging
                val gate = remember { ReleaseGate() }
                val shape = RoundedCornerShape(Radii.Card)
                Box(Modifier.fillMaxWidth()
                    .onGloballyPositioned { cells[id] = it }
                    .bringIntoViewRequester(bring)
                    // the gap it lands in, while a finger holds it (dashed, in the accent: the panel's Arrange)
                    .drawBehind {
                        if (dragging) {
                            val r = androidx.compose.ui.geometry.CornerRadius(Radii.Card.toPx())
                            drawRoundRect(g.accent.copy(alpha = 0.10f), cornerRadius = r)
                            drawRoundRect(g.accent, cornerRadius = r, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx(),
                                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 6.dp.toPx()))))
                        }
                    }
                    .zIndex(if (up) 1f else 0f)
                    .graphicsLayer {
                        if (dragging) { val t = topOf(id); if (t != null) translationY = fingerInBox() - grab.floatValue - t }
                        val s = if (up) 1.03f else 1f; scaleX = s; scaleY = s
                        if (up) { shadowElevation = 14.dp.toPx(); this.shape = shape; clip = false }
                    }
                    .reportingFocusRequester(req)
                    .focusIndicator(shape)
                    .onFocusChanged { if (!it.isFocused) gate.armed = false }
                    .onKeyEvent { k ->
                        when {
                            ReleaseGate.isSelect(k) -> gate.onKey(k) {
                                if (lifted == id) dropLifted() else { working = latestOrder; lifted = id }
                            }
                            lifted == id && k.type == KeyEventType.KeyDown && (k.key == Key.DirectionUp || k.key == Key.DirectionDown) -> {
                                working = ComboOrder.step(working ?: latestOrder, id, if (k.key == Key.DirectionUp) -1 else 1); true
                            }
                            // picked up: the D-pad moves it only (never out of the list)
                            lifted == id && (k.key == Key.DirectionUp || k.key == Key.DirectionDown ||
                                k.key == Key.DirectionLeft || k.key == Key.DirectionRight) -> true
                            else -> false
                        }
                    }
                    .semantics {
                        contentDescription = app.wayfinder.ui.tr(name(id)) + ", " + app.wayfinder.ui.tr(if (up) "picked up" else "${i + 1} of $n")
                        customActions = listOfNotNull(
                            CustomAccessibilityAction("Move up") { save(ComboOrder.step(latestOrder, id, -1)); true }.takeIf { i > 0 },
                            CustomAccessibilityAction("Move down") { save(ComboOrder.step(latestOrder, id, 1)); true }.takeIf { i < n - 1 },
                        )
                    }
                    .focusable()
                    // the faint dashed outline: "this one moves" (the panel's Arrange)
                    .drawWithContent {
                        drawContent()
                        if (!up && dragId == null && lifted == null) drawRoundRect(g.accent.copy(alpha = 0.45f),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(Radii.Card.toPx()),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx(),
                                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 5.dp.toPx()))))
                    }) {
                    Box(Modifier.clearAndSetSemantics { }) { face(id) }
                    Box(Modifier.matchParentSize().pointerInput(id) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { at ->
                                val tops = latestOrder.mapNotNull { c -> topOf(c)?.let { c to it } }.toMap()
                                val heights = latestOrder.mapNotNull { c -> cells[c]?.let { c to it.size.height.toFloat() } }.toMap()
                                start = RowsDragStart(latestOrder, tops, heights)
                                grab.floatValue = at.y
                                fingerRoot.floatValue = boxRoot() + (tops[id] ?: 0f) + at.y
                                lifted = null; working = null; preview = latestOrder; dragId = id
                            },
                            onDrag = { change, amount -> change.consume(); fingerRoot.floatValue += amount.y; retarget() },
                            onDragEnd = { preview?.let { save(it) }; dragId = null; preview = null; start = null },
                            onDragCancel = { dragId = null; preview = null; start = null },
                        )
                    })
                }
            }
        }
    }
}

/** What a touch drag measured as it began. */
private class RowsDragStart(val base: List<String>, val tops: Map<String, Float>, val heights: Map<String, Float>)
