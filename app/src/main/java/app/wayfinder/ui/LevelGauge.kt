package app.wayfinder.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** iiSU fork: a gauge's arithmetic, pure (LevelGaugeTest). */
internal object GaugeRules {
    /** A drag of [dx] px on a gauge [width] px wide moves the level as far as the finger went, from where it was. */
    fun dragged(from: Float, dx: Float, width: Float): Float = (from + dx / width.coerceAtLeast(1f)).coerceIn(0f, 1f)
    fun stepped(from: Float, step: Float, dir: Int): Float = (from + dir * step).coerceIn(0f, 1f)
}

/** The right end of a gauge with more behind it: a tap there opens it (its arrow is drawn by the gauge's content). */
internal val GAUGE_MORE = 48.dp

/**
 * iiSU fork: a level as a gauge (Thomas's choice): the whole card is the control, filled from the left up to its value. No
 * thumb: the fill's edge is the value. [content] is drawn twice, in the theme's ink and dark over the fill.
 * Touch: a drag moves it by as much as the finger goes (a finger put down never makes a volume jump); [onMore] (null: none) on a
 * long press, or a tap on its right end. Controller: as [GlassSlider] — in the quick panel A first, then ←/→ —, A held: [onMore].
 * [value] null: not known yet, empty and inert. [vertical]: standing, filled from its foot; a tap above or under the level moves it a step.
 */
@Composable
fun LevelGauge(value: Float?, description: String, modifier: Modifier = Modifier, step: Float = 0.05f, radius: Dp = Radii.Card,
               focusRequester: FocusRequester? = null, onMore: (() -> Unit)? = null, moreLabel: String? = null, vertical: Boolean = false,
               onChange: (Float) -> Unit, content: @Composable BoxScope.(ink: Color) -> Unit) {
    val g = LocalGlass.current
    val shape = RoundedCornerShape(radius)
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val now by rememberUpdatedState(value)
    // felt as it moves: a tick at each of the level's steps, a firmer one at its ends
    val felt = remember { intArrayOf(Int.MIN_VALUE) }
    val change by rememberUpdatedState { v: Float ->
        val at = Math.round(v / step)
        if (at != felt[0]) { felt[0] = at; Haptics.play(ctx, if (v <= 0f || v >= 1f) Haptics.Feel.HEAVY else Haptics.Feel.LIGHT) }
        onChange(v)
    }
    val more by rememberUpdatedState(onMore?.let { f -> { Haptics.play(ctx, Haptics.Feel.HEAVY); f() } })
    val own = remember { FocusRequester() }
    val req = focusRequester ?: own
    OfferEntry(req)
    val mem = LocalFocusMemory.current
    // the quick panel's sliders wait for A (SliderAdjust.kt); A held opens [onMore], timed from the press (IisuToggleTile)
    val adjust = LocalSliderAdjust.current
    val me = remember { Any() }
    val adjusting = adjust?.isOn(me) == true
    val gate = remember { ReleaseGate() }
    val scope = rememberCoroutineScope()
    val hold = remember { arrayOfNulls<Job>(1) }
    if (adjust != null) {
        DisposableEffect(adjust) { onDispose { adjust.end(me); adjust.focus(me, false) } }
        BackLayer(enabled = adjusting, onBack = { adjust.end(me) })
    }
    // under the finger the fill follows it, between the level's own steps
    var drag by remember { mutableStateOf<Float?>(null) }
    val rest by animateFloatAsState(value ?: 0f, spring(stiffness = 900f), label = "gauge")
    val shown = drag ?: rest
    Box(modifier
        .focusRequester(req)
        .focusIndicator(shape, onFill = shown > 0.5f)   // on the mostly empty one the plain band: the dark one put its words out
        .onFocusChanged {
            FocusTruth.report(req, it.hasFocus)
            adjust?.focus(me, it.isFocused)
            if (it.isFocused) mem?.last = req else { adjust?.end(me); gate.armed = false; hold[0]?.cancel() }
        }
        .optionsKey(more)
        .onKeyEvent { e ->
            val v = now ?: return@onKeyEvent false
            if (more != null && ReleaseGate.isSelect(e)) {
                if (e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0) {
                    hold[0]?.cancel()
                    hold[0] = scope.launch { delay(ReleaseGate.LONG_MS); gate.held { adjust?.end(me); more?.invoke() } }
                } else if (e.type == KeyEventType.KeyUp) hold[0]?.cancel()
            }
            val k = when {
                e.key == Key.DirectionLeft -> SliderKeys.Key.LEFT
                e.key == Key.DirectionRight -> SliderKeys.Key.RIGHT
                ReleaseGate.isSelect(e) -> SliderKeys.Key.SELECT
                else -> SliderKeys.Key.OTHER
            }
            val left = k == SliderKeys.Key.LEFT
            when (SliderKeys.act(k, adjust != null, adjusting, atLimit = if (left) v <= 0.0005f else v >= 0.9995f, inRow = false)) {
                SliderKeys.Act.CHANGE -> (e.type == KeyEventType.KeyDown).also { if (it) change(GaugeRules.stepped(v, step, if (left) -1 else 1)) }
                SliderKeys.Act.START -> gate.onKey(e) { adjust?.start(me) }
                SliderKeys.Act.DONE -> gate.onKey(e) { adjust?.end(me) }
                SliderKeys.Act.PASS -> if (more != null && k == SliderKeys.Key.SELECT) gate.onKey(e) {} else false
            }
        }
        .glassSurface(g, shape)
        .then(if (adjusting) Modifier.border(2.dp, g.accent, shape) else Modifier)
        .focusable()
        .pointerInput(Unit) {
            detectTapGestures(onLongPress = { mem?.last = req; more?.invoke() }) {
                mem?.last = req
                val v = now
                if (!vertical) { if (it.x > size.width - GAUGE_MORE.toPx()) more?.invoke() }
                else if (v != null) change(GaugeRules.stepped(v, step, if (1f - it.y / size.height > v) 1 else -1))
            }
        }
        // along it only: a swipe across that starts on it stays the page's
        .pointerInput(vertical) {
            val start = { _: Offset -> drag = now }; val end = { drag = null }
            fun moved(c: PointerInputChange, by: Float, of: Int) {
                val from = drag ?: return
                c.consume()
                GaugeRules.dragged(from, by, of.toFloat()).let { drag = it; change(it) }
            }
            if (vertical) detectVerticalDragGestures(start, end, end) { c, dy -> moved(c, -dy, size.height) }
            else detectHorizontalDragGestures(start, end, end) { c, dx -> moved(c, dx, size.width) }
        }
        .semantics {
            contentDescription = description
            value?.let { progressBarRangeInfo = ProgressBarRangeInfo(it, 0f..1f) }
            setProgress { p -> (now != null).also { if (it) change(p.coerceIn(0f, 1f)) } }
            if (onMore != null) this.onLongClick(label = moreLabel) { more?.invoke(); true }
        },
    ) {
        Box(Modifier.matchParentSize().clearAndSetSemantics { }) { content(g.textPrimary) }
        Box(Modifier.matchParentSize().clip(shape).clearAndSetSemantics { }.drawWithContent {
            clipRect(top = if (vertical) size.height * (1f - shown) else 0f, right = if (vertical) size.width else size.width * shown) { drawRect(FILL); this@drawWithContent.drawContent() }
        }) { content(FILL_INK) }
    }
}

/** iiSU's slider colour, and an ink readable on it (12:1) in both themes. */
private val FILL = Color(IisuLook.SLIDER)
private val FILL_INK = Color(0xFF101318)
