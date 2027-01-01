package app.wayfinder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * iiSU fork: the bricks of iiSU's panels — its settings' look — shared by the volume bar, the notification center and
 * the control center.
 */

/** iiSU's page, behind its cards: darker than them in both themes — that sets a card apart, its line only finishes it. */
fun menuPage(g: GlassColors): Color = g.base

/** iiSU's card, where it floats on its own (the volume bar, a cue, the frame rate counter). */
fun menuCard(g: GlassColors): Color = g.surfaceModal

/** iiSU's sheet with tiles on it (the power menu): between the page and the cards. */
fun menuSheet(g: GlassColors): Color = Color(if (g.dark) 0xFF302F33 else 0xFFEBEDF0)

/** iiSU fork: how a toggle tile lays its content out — from its height, then whether it carries a value. */
enum class TileLayout { INLINE, TWO_LINES, NAME_VALUE, LARGE }

/** Under 48 dp the icon and the name sit side by side (no room for a value); under 72 dp a value takes the second line. */
internal fun tileLayout(heightDp: Float, hasValue: Boolean): TileLayout = when {
    heightDp < 48f -> TileLayout.INLINE
    heightDp < 72f -> if (hasValue) TileLayout.NAME_VALUE else TileLayout.TWO_LINES
    else -> TileLayout.LARGE
}

/**
 * A toggle tile, as the sound panel's ringer modes: an icon over its name in a 16 dp tile; on, it is filled with the
 * selection gradient (no tick mark). Focusable, with iiSU's focus band. [iconContent] draws the icon instead (an app's
 * own icon), in the tile's ink; [disabled] only fades the content — the action still runs and says why it can't.
 * Below 48 dp the icon and the name sit side by side. One explicit focus target, as [FocusableGlass]: it holds the focus in
 * touch mode too, reports it ([FocusTruth]) and is the window's last focused control ([LocalFocusMemory]) — a closed popup
 * gives the focus back to the tile that opened it.
 * iiSU fork: [onLongClick] — a finger held (Android's long-press delay) or A held [ReleaseGate.LONG_MS] runs it instead of
 * [onClick]; null, the tile acts on any release as before. No [icon] and no [iconContent]: the name alone.
 * iiSU fork: X opens the same at once ([OptionsKey]).
 */
@Composable
fun IisuToggleTile(icon: ImageVector?, label: String, on: Boolean, modifier: Modifier = Modifier, height: Dp = 72.dp,
                   description: String = label, value: String? = null, disabled: Boolean = false,
                   iconContent: (@Composable (tint: Color) -> Unit)? = null, focusRequester: FocusRequester? = null,
                   onLongClick: (() -> Unit)? = null, longClickLabel: String? = null, danger: Boolean = false, onClick: () -> Unit) {
    val g = LocalGlass.current
    val tile = RoundedCornerShape(Radii.Tile)
    val gate = remember { ReleaseGate() }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val click by rememberUpdatedState { Haptics.play(ctx, Haptics.Feel.MEDIUM); onClick() }   // the tap handler is installed once
    val long by rememberUpdatedState(onLongClick?.let { f -> { Haptics.play(ctx, Haptics.Feel.HEAVY); f() } })
    // A held: a timer from the press (not the key's repeats — whatever the controller sends for a held A)
    val scope = rememberCoroutineScope()
    val hold = remember { arrayOfNulls<Job>(1) }
    val own = remember { FocusRequester() }
    val req = focusRequester ?: own
    val reqNow by rememberUpdatedState(req)
    val mem = LocalFocusMemory.current
    val ink = if (on) g.onAccent else if (danger) g.dangerInk else g.textPrimary
    val hasGlyph = icon != null || iconContent != null
    val glyph: @Composable (Dp) -> Unit = { size ->
        if (iconContent != null) iconContent(ink) else if (icon != null) Icon(icon, null, tint = ink, modifier = Modifier.size(size))
    }
    val fade = Modifier.alpha(if (disabled) 0.5f else 1f).padding(horizontal = 4.dp)
    Box(modifier.height(height)
        .focusRequester(req)
        .focusIndicator(tile, onFill = on)
        .onFocusChanged {
            FocusTruth.report(req, it.hasFocus)
            if (it.isFocused) mem?.last = req else { gate.armed = false; hold[0]?.cancel() }
        }
        .optionsKey(long)
        .onKeyEvent { e ->
            if (long != null && ReleaseGate.isSelect(e)) {
                if (e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0) {
                    hold[0]?.cancel()
                    hold[0] = scope.launch { delay(ReleaseGate.LONG_MS); gate.held { long?.invoke() } }
                } else if (e.type == KeyEventType.KeyUp) hold[0]?.cancel()
            }
            gate.onKey(e) { click() }
        }
        .then(if (on) Modifier.clip(tile).background(Brush.linearGradient(g.accentStops), tile)
              else Modifier.glassSurface(g, tile))
        // not `clickable`: its focus is refused in touch mode (the quick panel opened with nothing focused)
        .focusable()
        .pointerInput(onLongClick != null) {
            detectTapGestures(onLongPress = if (onLongClick != null) { _ -> mem?.last = reqNow; long?.invoke() } else null) {
                mem?.last = reqNow; click()
            }
        }
        .semantics {
            contentDescription = description; onClick { click(); true }
            selected = on   // on / the chosen option: said, not only coloured
            // announced only with a label: a long press that does nothing isn't offered to TalkBack. `this.`: not the parameter
            if (onLongClick != null && longClickLabel != null) this.onLongClick(label = longClickLabel) { long?.invoke(); true }
        },
        contentAlignment = Alignment.Center) {
        when (tileLayout(height.value, value != null)) {
            TileLayout.INLINE -> Row(fade, verticalAlignment = Alignment.CenterVertically) {
                if (hasGlyph) { glyph(18.dp); Spacer(Modifier.width(6.dp)) }
                Text(label, color = ink, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            TileLayout.NAME_VALUE -> Column(fade, horizontalAlignment = Alignment.CenterHorizontally) {
                glyph(22.dp)
                Text(label, color = ink, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(value!!, color = if (on) g.onAccent else g.textSecondary, style = MaterialTheme.typography.labelSmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            // a low tile (the notification center's) takes a longer name on two smaller lines ("Do not disturb")
            TileLayout.TWO_LINES -> Column(fade, horizontalAlignment = Alignment.CenterHorizontally) {
                glyph(24.dp)
                Text(label, color = ink, style = MaterialTheme.typography.labelMedium, maxLines = 2,
                    overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, lineHeight = 13.sp)
            }
            TileLayout.LARGE -> Column(fade, horizontalAlignment = Alignment.CenterHorizontally) {
                glyph(24.dp)
                Text(label, color = ink, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * iiSU fork: iiSU's legend, what the controller's buttons do here: a half capsule on the screen's right edge, near the bottom
 * ([flush]), or a whole one inside a sheet. Only while a controller drives (a touch has the buttons themselves). Each key as the
 * hand's own badge.
 */
@Composable
fun IisuLegend(keys: List<Pair<app.wayfinder.ThorButton, String>>, modifier: Modifier = Modifier, flush: Boolean = true, height: Dp = 40.dp,
               /** Words before the keys, with their own marks ("◀▶ Change"). */
               lead: String? = null) {
    if (InputMode.lastWasTouch) return
    val g = LocalGlass.current
    val shape = if (flush) RoundedCornerShape(topStart = 22.dp, bottomStart = 22.dp) else CapsuleShape
    // [flush]: its right edge is off the screen, as iiSU's
    Row(modifier.then(if (flush) Modifier.offset(x = 3.dp) else Modifier).height(height).glassSurface(g, shape).padding(start = 18.dp, end = if (flush) 17.dp else 18.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        if (lead != null) GlyphText(lead, color = g.textPrimary, style = MaterialTheme.typography.labelLarge, maxLines = 1, translated = true)
        // keys that do one thing together ("L1 R1 Page") stand together: the ones before it have no word
        var held = ""
        for ((key, does) in keys) if (does.isEmpty()) held += app.wayfinder.Say.keyMenu(key) + " "
            else GlyphText("$held${app.wayfinder.Say.keyMenu(key)} ${tr(does)}".also { held = "" }, color = g.textPrimary,
            style = MaterialTheme.typography.labelLarge, maxLines = 1, translated = true)
    }
}

/** iiSU fork: the panel's focused control has options ([optionsKey]): its legend reads it; null elsewhere. */
val LocalOptionsHere = androidx.compose.runtime.compositionLocalOf<androidx.compose.runtime.MutableState<Boolean>?> { null }

/** iiSU fork: X opens what a long press does ([open]; null: nothing), without the wait; the legend says it while this has the focus. */
internal fun Modifier.optionsKey(open: (() -> Unit)?): Modifier = composed {
    val here = LocalOptionsHere.current
    val now by rememberUpdatedState(open)
    var focused by remember { androidx.compose.runtime.mutableStateOf(false) }
    if (here != null) androidx.compose.runtime.DisposableEffect(focused, open != null) {
        val mine = focused      // the state has moved on by the time this goes
        if (mine) here.value = open != null
        onDispose { if (mine) here.value = false }
    }
    onFocusChanged { focused = it.isFocused }.onKeyEvent { e ->
        (now != null && e.key == androidx.compose.ui.input.key.Key.ButtonX).also {
            if (it && e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0) now?.invoke()
        }
    }
}

/** iiSU fork: a section's title in a panel, as in iiSU's settings ([SectionHeader]): its words alone, over its block. */
@Composable
fun IisuSectionTitle(title: String, modifier: Modifier = Modifier, above: Dp = 2.dp, below: Dp = 7.dp) =
    Text(title, modifier.padding(start = 6.dp, top = above, bottom = below), color = LocalGlass.current.textSecondary, style = MaterialTheme.typography.labelLarge,
        maxLines = 1, lineHeight = 16.sp)

/** iiSU fork: a setting's value that a press changes, in iiSU's pill (its blue, or the user's selection colour). */
@Composable
fun ValuePill(text: String, modifier: Modifier = Modifier) {
    val fill = LocalGlass.current.pill
    Text(text, modifier.background(fill, CapsuleShape).padding(horizontal = 12.dp, vertical = 4.dp), color = inkOn(fill.toArgb()),
        style = MaterialTheme.typography.labelLarge, maxLines = 1)
}

/**
 * iiSU fork: one choice of a row that shares a capsule (the panel's page names): no surface of its own, the chosen one's word in
 * the selection gradient, as iiSU's chosen category. A or a tap takes it, a finger held runs [onLongClick]. [typed]: the user's
 * own words, never looked up.
 */
@Composable
fun IisuTab(name: String, chosen: Boolean, modifier: Modifier = Modifier, icon: ImageVector? = null, focusRequester: FocusRequester? = null,
            typed: Boolean = false, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    val g = LocalGlass.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val click by rememberUpdatedState { Haptics.play(ctx, Haptics.Feel.MEDIUM); onClick() }
    val long by rememberUpdatedState(onLongClick)
    val gate = remember { ReleaseGate() }
    val own = remember { FocusRequester() }
    val req = focusRequester ?: own
    val mem = LocalFocusMemory.current
    OfferEntry(req)
    val ink = if (chosen) Color.White else g.textSecondary
    Box(modifier.focusRequester(req).focusIndicator(if (icon == null) CapsuleShape else androidx.compose.ui.graphics.RectangleShape)
        .onFocusChanged { FocusTruth.report(req, it.hasFocus); if (it.isFocused) mem?.last = req else gate.armed = false }
        .onKeyEvent { gate.onKey(it) { click() } }
        .focusable()
        .pointerInput(onLongClick != null) {
            detectTapGestures(onLongPress = if (onLongClick == null) null else { _ -> mem?.last = req; Haptics.play(ctx, Haptics.Feel.MEDIUM); long?.invoke() }) { mem?.last = req; click() }
        },
        contentAlignment = if (icon == null) Alignment.Center else Alignment.CenterStart) {
        // the chosen one: the gradient runs through its icon and its word (they are its mask)
        Row(if (!chosen) Modifier else Modifier.graphicsLayer(compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen)
            .drawWithContent { drawContent(); drawRect(Brush.linearGradient(g.wordStops), blendMode = androidx.compose.ui.graphics.BlendMode.SrcIn) },
            verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) Icon(icon, null, tint = if (chosen) ink else g.icon, modifier = Modifier.padding(start = 13.dp, end = 7.dp).size(20.dp))
            val color = if (icon != null && !chosen) g.textPrimary else ink
            val style = if (icon == null) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleMedium
            if (typed) UserText(name, color = color, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
            else Text(name, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, style = style)
        }
    }
}

/** iiSU fork: the control center's round button — a circle of [size] with a 20 dp icon. Also a page's Back (part 6) and the
 *  Hub's Ko-fi. */
@Composable
fun IisuRoundButton(icon: ImageVector, description: String, onClick: () -> Unit, focusRequester: FocusRequester? = null,
                    size: androidx.compose.ui.unit.Dp = 36.dp, modifier: Modifier = Modifier) {
    FocusableGlass(onClick = onClick, modifier = modifier.size(size), radius = size / 2, focusRequester = focusRequester,
        contentAlignment = Alignment.Center) {
        androidx.compose.material3.Icon(icon, description, tint = LocalGlass.current.textSecondary, modifier = Modifier.size(20.dp))
    }
}
