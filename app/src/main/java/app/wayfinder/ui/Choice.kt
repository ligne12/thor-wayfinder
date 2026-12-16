package app.wayfinder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.ParentDataModifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

/*
 * iiSU fork: a setting's value, as iiSU shows it at the end of the setting's row, one of two ways by what there is to choose from:
 * a few short values are a pill that a press moves to the next one (◀ ▶ too, as its "Enable haptics"); more, or long ones, are a
 * field whose press opens the list over it (its "Theme Style"). Measured on the Thor, iiSU 0.0.7.5.
 */

/** Pure (ChoiceRulesTest). */
internal object ChoiceRules {
    private const val PILL_COUNT = 3
    private const val PILL_CHARS = 14
    fun pill(options: List<String>): Boolean = options.size <= PILL_COUNT && options.all { it.length <= PILL_CHARS }

    /** The value [dir] (-1 / +1) goes to; [round]: past the last, the first again (a press); null: none (an arrow at an end goes on). */
    fun next(at: Int, count: Int, dir: Int, round: Boolean): Int? = when {
        count < 2 -> null
        at !in 0 until count -> 0
        at + dir in 0 until count -> at + dir
        round -> Math.floorMod(at + dir, count)
        else -> null
    }

    /** A field fits beside its setting's name from this width on; under it, it takes a line of its own (iiSU's bottom screen). */
    const val BESIDE_DP = 480
    const val FIELD_DP = 252
}

/** True where a choice is a setting's ([Choice]); false in an editor (Game controls), where the options stay side by side. */
val LocalSettingsLook = compositionLocalOf { false }

/** The card a lone choice is the value of: the whole row has its focus look, and a tap anywhere on it acts ([SettingRow]). */
internal class ChoiceRow {
    var alone by mutableStateOf(false)
    var act: (() -> Unit)? = null
}
internal val LocalChoiceRow = compositionLocalOf<ChoiceRow?> { null }

/** Marks a choice that can sit beside its setting's name. [wide]: alone in its row, it has the row's whole width (its value at the end):
 *  the D-pad's search skipped a small pill under a full row for the wider field below it. */
internal class ChoiceSpot(val field: Boolean) : ParentDataModifier {
    var wide = false
    override fun Density.modifyParentData(parentData: Any?): Any = this@ChoiceSpot
}

@Composable
fun Choice(options: List<String>, selected: Int, modifier: Modifier = Modifier, label: String? = null, enabled: Boolean = true,
           focusRequester: FocusRequester? = null, hints: List<String>? = null, onSelect: (Int) -> Unit) {
    val g = LocalGlass.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val pill = hints == null && ChoiceRules.pill(options)          // a line under each value: they are read in the list
    var open by remember { mutableStateOf(false) }
    val own = remember { FocusRequester() }
    val req = focusRequester ?: own
    OfferEntry(req)
    val mem = LocalFocusMemory.current
    val gate = remember { ReleaseGate() }
    val value = options.getOrNull(selected) ?: "Not set"
    val go by rememberUpdatedState { dir: Int, round: Boolean ->
        ChoiceRules.next(selected, options.size, dir, round)?.also { Haptics.play(ctx, if (round) Haptics.Feel.MEDIUM else Haptics.Feel.LIGHT); onSelect(it) } != null
    }
    val press by rememberUpdatedState { if (enabled) { if (pill) go(1, true) else { Haptics.play(ctx, Haptics.Feel.MEDIUM); open = true } } }
    val row = LocalChoiceRow.current?.takeIf { label == null }
    if (row != null) row.act = { mem?.last = req; press() }
    val place = remember { arrayOf(Rect.Zero) }
    val roles = LocalFocusRole.current
    val spot = remember(pill) { ChoiceSpot(field = !pill) }
    Row((if (label == null) spot else Modifier).then(modifier)
        .focusRequester(req)
        .focusIndicator(RoundedCornerShape(12.dp), tint = row?.alone != true)
        .onFocusChanged {
            FocusTruth.report(req, it.hasFocus)
            if (it.isFocused) { mem?.last = req; roles?.set(req, if (pill) FocusRole.VALUE else FocusRole.LIST) }
            else { gate.armed = false; roles?.clear(req) }
        }
        .onKeyEvent { e ->
            val dir = if (!pill || !enabled) 0 else when (e.key) { Key.DirectionLeft -> -1; Key.DirectionRight -> 1; else -> 0 }
            if (dir != 0) e.type == KeyEventType.KeyDown && go(dir, false) else gate.onKey(e) { press() }
        }
        .focusProperties { canFocus = enabled }
        .focusable()
        .pointerInput(Unit) { detectTapGestures { mem?.last = req; press() } }
        .semantics(mergeDescendants = true) {
            if (label != null) contentDescription = tr(label)
            stateDescription = tr(value); onClick { press(); true }
        }
        .then(if (label != null) Modifier.fillMaxWidth().padding(start = 2.dp) else Modifier.layout { m, c ->
            val p = m.measure(if (spot.wide) Constraints.fixedWidth(if (pill) m.maxIntrinsicWidth(Constraints.Infinity).coerceAtMost(c.maxWidth / 2) else ChoiceRules.FIELD_DP.dp.roundToPx()) else c)
            val w = if (spot.wide) c.maxWidth else p.width
            layout(w, p.height) { p.place(w - p.width, 0) }
        }),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (label != null) GlyphText(label, Modifier.weight(1f), color = g.textPrimary, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (pill) Box(Modifier.widthIn(min = 58.dp).height(30.dp).background(g.pill, CapsuleShape).padding(horizontal = 13.dp), contentAlignment = Alignment.Center) {
            GlyphText(value, color = inkOn(g.pill.toArgb()), style = MaterialTheme.typography.labelLarge, maxLines = 1)
        } else FieldFace(value, (if (label != null) Modifier.width(ChoiceRules.FIELD_DP.dp) else Modifier.fillMaxWidth()).onGloballyPositioned { place[0] = it.boundsInRoot() })
    }
    if (open) {
        val at = remember { FocusRequester() }
        GlassSheet({ open = false }, first = at, contentPadding = 0.dp, returnTo = req, over = place[0]) {
            ChoiceList(options, selected, at, hints) { open = false; if (it != selected) onSelect(it) }
        }
    }
}

/** A row whose value is picked from a list over it: where the name leaves a field no room (a narrow column). [value]: shorter words for
 *  the one in force; [hints]: a line under each. */
@Composable
fun PickRow(name: String, options: List<String>, selected: Int, modifier: Modifier = Modifier, icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
            hints: List<String>? = null, value: String? = options.getOrNull(selected), onSelect: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val req = remember { FocusRequester() }
    val place = remember { arrayOf(Rect.Zero) }
    GlassListRow(name, modifier.focusRequester(req).onGloballyPositioned { place[0] = it.boundsInRoot() }, value = value, icon = icon, end = RowEnd.CHEVRON) { open = true }
    if (open) {
        val at = remember { FocusRequester() }
        GlassSheet({ open = false }, first = at, contentPadding = 0.dp, returnTo = req, over = place[0]) {
            ChoiceList(options, selected, at, hints) { open = false; if (it != selected) onSelect(it) }
        }
    }
}

/** A level as iiSU's settings show one: its picture and name, its value at the end, the slider on the row's whole width; the row ([slot]
 *  of its card) has the focus look. [mark]: its help. */
@Composable
internal fun SliderSetting(slot: RowSlot, icon: androidx.compose.ui.graphics.vector.ImageVector?, name: String, value: String, pos: Float?, step: Float, set: (Float) -> Unit,
                           mark: @Composable (focused: Boolean) -> Unit = {}) {
    val g = LocalGlass.current
    var focused by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().onFocusChanged { focused = it.hasFocus }.rowTint(g, slot, Radii.Card) { focused && !InputMode.lastWasTouch }
        .padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (icon != null) Icon(icon, null, tint = g.icon, modifier = Modifier.size(22.dp))
            GlyphText(name, Modifier.weight(1f), color = g.textPrimary, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            GlyphText(value, color = g.textPrimary, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
            mark(focused)
        }
        GlassSlider(pos ?: 0f, Modifier.semantics { contentDescription = "$name: $value" }, step = step, height = 46.dp, bare = true, onChange = set)
    }
}

/** iiSU's field with its value and its mark; what it sits in takes the press. */
@Composable
internal fun FieldFace(value: String, modifier: Modifier) {
    val g = LocalGlass.current
    Row(modifier.height(40.dp).fieldSurface(g).padding(horizontal = 15.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GlyphText(value, Modifier.weight(1f), color = g.textPrimary, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        FieldChevron()
    }
}

/** iiSU's field: a thin outline on dark, a white face with a soft shadow on light. */
internal fun Modifier.fieldSurface(g: GlassColors): Modifier =
    if (g.dark) background(Color.White.copy(alpha = 0.02f), CapsuleShape).border(1.dp, Color(0xFF6A6C6D), CapsuleShape)
    else glassSurface(g, CapsuleShape, well = Color.White)

/** The values one under the other, the one in force checked; the focus opens on it ([first]). [hints]: a line under each. */
@Composable
fun ChoiceList(options: List<String>, selected: Int, first: FocusRequester, hints: List<String>? = null, onPick: (Int) -> Unit) {
    val g = LocalGlass.current
    Column(Modifier.fillMaxWidth().padding(6.dp).verticalScroll(rememberScrollState())) {
        options.forEachIndexed { i, o ->
            FocusableGlass({ onPick(i) }, Modifier.fillMaxWidth(), radius = 14.dp, bare = true, role = FocusRole.PICK,
                focusRequester = if (i == selected || selected !in options.indices && i == 0) first else null) {
                Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        GlyphText(o, color = g.textPrimary, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        hints?.getOrNull(i)?.takeIf { it.isNotBlank() }?.let { Caption(it) }
                    }
                    if (i == selected) Icon(Icons.Rounded.Check, null, tint = g.textPrimary, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

/** The face of [ChoiceList] over its field: lighter than a card, in a white line. */
internal fun Modifier.listSurface(g: GlassColors): Modifier = RoundedCornerShape(21.dp).let { s ->
    background(androidx.compose.ui.graphics.Brush.verticalGradient(if (g.dark) listOf(Color(0xFF494B50), Color(0xFF3D3F44)) else listOf(Color.White, Color(0xFFF3F7F9))), s)
        .border(1.8.dp, if (g.dark) Color.White else g.icon, s) }

/** [content] over the window where [over] is, as wide as it, moved up when it would pass the foot. */
@Composable
internal fun OverField(over: Rect, content: @Composable () -> Unit) {
    Layout(content, Modifier.fillMaxSize()) { ms, c ->
        val edge = 12.dp.roundToPx()
        val w = over.width.toInt().coerceIn(0, c.maxWidth)
        val p = ms.first().measure(Constraints(w, w, 0, (c.maxHeight - 2 * edge).coerceAtLeast(0)))
        layout(c.maxWidth, c.maxHeight) {
            p.place(over.left.toInt().coerceIn(0, (c.maxWidth - w).coerceAtLeast(0)), over.top.toInt().coerceAtMost(c.maxHeight - edge - p.height).coerceAtLeast(edge))
        }
    }
}

/**
 * A setting's row: [head] (its icon, its name, its line), then its body. A body that begins with a choice has it at the row's end,
 * beside the name (a field only where there is room, [ChoiceRules.BESIDE_DP]); the rest goes under, [gap] apart.
 */
@Composable
internal fun SettingRow(row: ChoiceRow, modifier: Modifier = Modifier, head: @Composable () -> Unit, body: @Composable () -> Unit) {
    Layout({ head(); body() }, modifier) { ms, c ->
        val gap = 8.dp.roundToPx(); val side = 14.dp.roundToPx()
        val width = c.maxWidth
        val rest = ms.drop(1)
        val spot = (rest.firstOrNull()?.parentData as? ChoiceSpot)?.takeIf { !it.field || width >= ChoiceRules.BESIDE_DP.dp.roundToPx() }
        row.alone = rest.size == 1 && rest[0].parentData is ChoiceSpot
        spot?.wide = false
        val w = if (spot == null) 0 else side + if (spot.field) ChoiceRules.FIELD_DP.dp.roundToPx() else rest[0].maxIntrinsicWidth(Constraints.Infinity).coerceAtMost(width / 2)
        spot?.wide = row.alone
        val end = if (spot == null) null else rest[0].measure(Constraints.fixedWidth(if (row.alone) width else w - side))
        val top = ms[0].measure(Constraints(0, (width - w).coerceAtLeast(0)))
        val under = (if (end != null) rest.drop(1) else rest).map { it.measure(Constraints(0, width)) }.filter { it.height > 0 }
        val first = maxOf(top.height, end?.height ?: 0)
        layout(width, first + under.sumOf { it.height + gap }) {
            top.place(0, (first - top.height) / 2, 1f)          // over a wide choice: its "?" takes its own touches
            end?.place(width - end.width, (first - end.height) / 2)
            var y = first
            for (p in under) { y += gap; p.place(0, y); y += p.height }
        }
    }
}
