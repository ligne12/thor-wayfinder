package app.wayfinder

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.DevicesOther
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.wayfinder.ui.GaugeRules
import app.wayfinder.ui.GlassSheet
import app.wayfinder.ui.IisuRoundButton
import app.wayfinder.ui.LevelGauge
import app.wayfinder.ui.LocalGlass
import app.wayfinder.ui.ModalHeader
import app.wayfinder.ui.Text
import app.wayfinder.ui.focusId
import app.wayfinder.ui.helpKey
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/*
 * iiSU fork: the quick panel's brightness and volume as gauges (Thomas: the sliders of 1.5 were left 62 dp of a 250 dp card).
 * A card is one gauge, for both screens; its window ([GaugeSheet]: the arrow, a long press, A held) has one for both and one a
 * screen, with a button a step down and up; the volume bar's side panel has the same ([VolumeBar]). The pages' sliders (LevelControls.kt) are iiSU's settings sliders, unchanged.
 */

/** One level: for both screens, the top or the bottom one. [pos] null: not read yet. */
internal class Level(val name: String, val value: String?, val pos: Float?, val step: Float, val set: (Float) -> Unit)

/** Both screens' level first, then each screen's (none with a single screen). */
internal class LevelSet(val title: String, val icon: ImageVector, val both: Level, val each: List<Level>)

internal object GaugeWords {
    const val MORE = "Top and bottom"
    /** The screens' own levels, said on the card only when they differ: "Top 80 · Bottom 40". */
    fun apart(top: String?, bottom: String?): String? =
        if (top == null || bottom == null || top == bottom) null else "Top ${bare(top)} · Bottom ${bare(bottom)}"
    private fun bare(v: String) = v.removeSuffix(" %").lowercase()
}

@Composable
internal fun brightnessLevels(): LevelSet {
    val ctx = LocalContext.current
    val ids = remember { listOfNotNull(0, Screens.now(ctx).second) }
    var levels by remember { mutableStateOf(ids.mapNotNull { d -> ScreenLevels.known(d)?.let { d to it } }.toMap()) }
    LaunchedEffect(Unit) { ScreenLevels.readAsync(ctx, ids) { levels = it } }
    val changed = ScreenLevels.changes.intValue
    LaunchedEffect(changed) { if (changed > 0) levels = levels + ids.mapNotNull { d -> ScreenLevels.known(d)?.let { d to it } } }
    val both = if (levels.size == ids.size) ScreenLevels.bothPos(levels) else null
    val step = ScreenLevels.STEP_PCT / 100f
    return LevelSet("Brightness", Icons.Rounded.LightMode,
        Level("Both screens", both?.let { "${(ScreenLevels.snap(it) * 100).roundToInt()} %" }, both, step) { p ->
            levels = ScreenLevels.shiftBoth(ctx, levels, p - ScreenLevels.bothPos(levels)) },
        if (ids.size < 2) emptyList() else ids.map { d ->
            Level(screen(d == 0), levels[d]?.let { "${ScreenLevels.percent(it)} %" }, levels[d]?.let { ScreenLevels.toSlider(it) }, step) { p ->
                val v = ScreenLevels.fromSlider(p); levels = levels + (d to v); ScreenLevels.setAsync(ctx, d, v) }
        })
}

@Composable
internal fun volumeLevels(): LevelSet {
    var at by remember { mutableStateOf(LinkedVolume.top() to LinkedVolume.bottom()) }
    val changed = LinkedVolume.changes.intValue
    LaunchedEffect(changed) { at = LinkedVolume.top() to LinkedVolume.bottom() }
    // a change can come without a broadcast
    LaunchedEffect(Unit) { while (true) { delay(2000); at = LinkedVolume.top() to LinkedVolume.bottom() } }
    val (top, bottom) = at
    val max = 15; val step = 1f / max
    return LevelSet("Volume", if (top == 0 && bottom == 0) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
        Level("Both screens", volumeText(top), top * step, step) { p ->
            val t = (p * max).roundToInt(); LinkedVolume.setBoth(t); at = t to (t + LinkedVolume.offset).coerceIn(0, max) },
        listOf(
            Level(screen(true), volumeText(top), top * step, step) { p -> val t = (p * max).roundToInt(); LinkedVolume.setTopOnly(t); at = at.copy(first = t) },
            Level(screen(false), volumeText(bottom), bottom * step, step) { p -> val b = (p * max).roundToInt(); LinkedVolume.setBottomOnly(b); at = at.copy(second = b) }))
}

private fun screen(top: Boolean) = if (top) "Top screen" else "Bottom screen"

/** A level's card: its gauge for both screens, filling the cell; [each], the two screens' gauges under it (a cell two rows high). */
@Composable
internal fun ColumnScope.LevelGauges(levels: LevelSet, each: Boolean) {
    var sheet by remember { mutableStateOf(false) }
    val card = remember { FocusRequester() }
    val both = levels.both
    LevelGauge(both.pos, "${levels.title}: ${both.value ?: "…"}", Modifier.weight(1f).fillMaxWidth(), both.step, focusRequester = card,
        onMore = { sheet = true }, moreLabel = GaugeWords.MORE, onChange = both.set) { ink ->
        GaugeFace {
            Icon(levels.icon, null, tint = ink, modifier = Modifier.size(22.dp))
            GaugeText(both.value ?: "…", ink)
            GaugeText(GaugeWords.apart(levels.each.getOrNull(0)?.value, levels.each.getOrNull(1)?.value)?.takeUnless { each }.orEmpty(),
                ink.copy(alpha = 0.8f), Modifier.weight(1f), small = true)
            Icon(Icons.Rounded.ExpandMore, null, tint = ink, modifier = Modifier.size(22.dp))
        }
    }
    if (each) for (l in levels.each) LevelGauge(l.pos, "${levels.title}, ${l.name}: ${l.value ?: "…"}", Modifier.weight(1f).fillMaxWidth(),
        l.step, onChange = l.set) { ink -> NamedFace(l, ink) }
    if (sheet) GaugeSheet(levels, card) { sheet = false }
}

/** iiSU fork: a level in the app's settings, as iiSU's "UI effects volume": both screens' slider under its name, then each screen's
 *  in one row that opens the precise window ([GaugeSheet]). [card]: where a link to it lands; [line]: its help. */
@Composable
internal fun LevelRows(levels: LevelSet, card: NavCard, line: String) {
    var sheet by remember { mutableStateOf(false) }
    val more = remember { FocusRequester() }
    val both = levels.both
    val slot = remember { app.wayfinder.ui.RowSlot() }
    app.wayfinder.ui.GlassPanel(Modifier.fillMaxWidth().helpKey(card.id, card.title, line).focusId(card.id).focusGroup(), radius = app.wayfinder.ui.Radii.Card,
        slot = slot) {
        app.wayfinder.ui.SliderSetting(slot, levels.icon, if (levels.each.isEmpty()) levels.title else both.name, both.value ?: "…", both.pos, both.step, both.set) { focused ->
            app.wayfinder.ui.HelpMark(card.id, card.title, line, focused = focused, returnId = card.id) }
    }
    if (levels.each.isNotEmpty()) app.wayfinder.ui.GlassListRow("Each screen", Modifier.focusRequester(more), icon = Icons.Rounded.DevicesOther,
        value = "Top ${levels.each[0].value ?: "…"} · Bottom ${levels.each[1].value ?: "…"}", end = app.wayfinder.ui.RowEnd.CHEVRON) { sheet = true }
    if (sheet) GaugeSheet(levels, more) { sheet = false }
}

/** The precise window: both screens, then each, a step down and up at their ends. */
@Composable
private fun GaugeSheet(levels: LevelSet, back: FocusRequester, close: () -> Unit) {
    GlassSheet(onDismiss = close, modifier = Modifier.fillMaxWidth(0.86f), returnTo = back) {
        ModalHeader(levels.title, onClose = close, leading = { Icon(levels.icon, null, tint = LocalGlass.current.icon, modifier = Modifier.size(22.dp)) })
        GaugeLine(levels.both, 56.dp)
        for (l in levels.each) GaugeLine(l, 48.dp)
    }
}

@Composable
internal fun GaugeLine(l: Level, height: Dp) {
    val move = { dir: Int -> l.pos?.let { l.set(GaugeRules.stepped(it, l.step, dir)) }; Unit }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        IisuRoundButton(Icons.Rounded.Remove, "${l.name}: lower", { move(-1) }, size = 40.dp)
        LevelGauge(l.pos, "${l.name}: ${l.value ?: "…"}", Modifier.weight(1f).height(height), l.step, onChange = l.set) { ink -> NamedFace(l, ink) }
        IisuRoundButton(Icons.Rounded.Add, "${l.name}: higher", { move(+1) }, size = 40.dp)
    }
}

/** A gauge's line: what it is for on the left, its value on the right. */
@Composable
private fun BoxScope.NamedFace(l: Level, ink: Color) = GaugeFace {
    GaugeText(l.name, ink, Modifier.weight(1f))
    GaugeText(l.value ?: "…", ink)
}

@Composable
private fun BoxScope.GaugeFace(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) =
    Row(Modifier.matchParentSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)

@Composable
private fun GaugeText(text: String, ink: Color, modifier: Modifier = Modifier, small: Boolean = false) =
    Text(text, color = ink, style = if (small) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge, maxLines = 1,
        overflow = TextOverflow.Ellipsis, modifier = modifier)
