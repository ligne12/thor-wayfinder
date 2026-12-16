package app.wayfinder

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdsClick
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wayfinder.ui.CapsuleShape
import app.wayfinder.ui.FocusableGlass
import app.wayfinder.ui.GlassListRow
import app.wayfinder.ui.GlassSegmentedControl
import app.wayfinder.ui.GlassSwitchRow
import app.wayfinder.ui.Icon
import app.wayfinder.ui.IisuRoundButton
import app.wayfinder.ui.IisuTab
import app.wayfinder.ui.InputMode
import app.wayfinder.ui.LocalEntryFocus
import app.wayfinder.ui.LocalGlass
import app.wayfinder.ui.PickRow
import app.wayfinder.ui.Radii
import app.wayfinder.ui.RowEnd
import app.wayfinder.ui.SectionHeader
import app.wayfinder.ui.Text
import app.wayfinder.ui.glassSurface
import app.wayfinder.ui.helpKey
import app.wayfinder.ui.reportingFocusRequester

/*
 * iiSU fork: a game's page as iiSU's settings. Two pages under one capsule, as the quick panel's: Buttons (the drawing, and what
 * the selected part and this controller do, as rows beside it) and Settings (everything else about the game, one list).
 */

internal object GamePages {
    const val BUTTONS = 0
    const val SETTINGS = 1
    val NAMES = listOf("Buttons", "Settings")
}

/** The capsule of pages, the game ([onTitle]: another one; null: nothing to switch), the X. [behind]: out of reach under a popup. */
@Composable
internal fun GameHeader(page: Int, onPage: (Int) -> Unit, title: String, titleFocus: FocusRequester, onTitle: (() -> Unit)?, behind: Modifier, close: () -> Unit) {
    val g = LocalGlass.current
    CompositionLocalProvider(LocalEntryFocus provides null) {       // never the page's first focus
        Row(Modifier.fillMaxWidth().height(36.dp).padding(end = if (LocalRail.current != null) 3.dp else 0.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxHeight().glassSurface(g, CapsuleShape)) {
                GamePages.NAMES.forEachIndexed { i, n -> IisuTab(n, i == page, behind.width(82.dp).fillMaxHeight().semantics { selected = i == page }) { onPage(i) } }
            }
            val name: @Composable () -> Unit = {
                Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f, fill = false), color = g.textPrimary, style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (onTitle != null) Icon(Icons.Rounded.ExpandMore, null, tint = g.icon, modifier = Modifier.padding(start = 4.dp).size(20.dp))
                }
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (onTitle == null) name()
                else FocusableGlass(onTitle, behind.helpKey(GameKeys.Sheet.PAGE), radius = Radii.Control, focusRequester = titleFocus, bare = true) { name() }
            }
            IisuRoundButton(Icons.Rounded.Close, "Close", close, modifier = behind)
        }
    }
}

/** The selected part: what it does (its panel), whether it can fire fast and how it fires now, and a stick's or a trigger's own rows. */
internal class PartFacts(val title: String, val does: String, val turbo: Boolean, val fire: Fire, val more: List<Triple<String, String, () -> Unit>>)

@Composable
internal fun ColumnScope.PartRows(p: PartFacts, help: String?, row: Modifier, focus: FocusRequester, open: () -> Unit, onTurbo: (Boolean) -> Unit) {
    SectionHeader(p.title)
    GlassListRow("Does", row.reportingFocusRequester(focus).helpKey(help), value = p.does, icon = Icons.Rounded.Gamepad, end = RowEnd.CHEVRON, onClick = open)
    // another way to fire (Stays on, a second job) is the panel's: its row opens it, a switch would drop it without a word
    if (p.turbo) {
        if (p.fire == Fire.NORMAL || p.fire == Fire.TURBO) GlassSwitchRow("Turbo", p.fire == Fire.TURBO, onTurbo, row.fillMaxWidth().helpKey(help), icon = Icons.Rounded.Bolt)
        else GlassListRow("Press", row.helpKey(help), value = p.fire.word.replaceFirstChar { it.uppercase() }, icon = Icons.Rounded.Timer, end = RowEnd.CHEVRON, onClick = open)
    }
    for ((name, value, go) in p.more) GlassListRow(name, row.helpKey(help), value = value.ifEmpty { null }, icon = Icons.Rounded.Tune, end = RowEnd.CHEVRON, onClick = go)
}

/** A row of [ControllerRows] that opens something, the focus back on [focus] after. */
internal class OpenRow(val name: String, val value: String, val icon: ImageVector, val focus: FocusRequester, val help: String?, val go: () -> Unit)

/** This controller in this game. [tabs]: the controllers to choose from (one: no row); [face]: its face buttons' words, the one in force. */
@Composable
internal fun ColumnScope.ControllerRows(tabs: List<TabPad>, shown: String?, marks: List<String>, onTab: (String?) -> Unit, face: Pair<List<String>, Int>, onFace: (Int) -> Unit,
                                        rows: List<OpenRow>, onPick: () -> Unit) {
    SectionHeader("Controller")
    if (tabs.size > 1) PickRow("Controller", tabs.map { it.name + if (it.away) " · away" else "" }, tabs.indexOfFirst { it.key == shown }, Modifier.helpKey(GameKeys.Sheet.TABS), Icons.Rounded.SportsEsports, marks) { onTab(tabs[it].key) }
    // (its "?" for a touch leaves the name no room in this column)
    SettingCard("Layout", "", help = GameKeys.Sheet.FACE.takeIf { !InputMode.lastWasTouch }) { GlassSegmentedControl(face.first, face.second, Modifier.fillMaxWidth(), onSelect = onFace) }
    for (r in rows) GlassListRow(r.name, Modifier.reportingFocusRequester(r.focus).helpKey(r.help), value = r.value.ifEmpty { null }, icon = r.icon, end = RowEnd.CHEVRON, onClick = r.go)
    GlassListRow("Find a button", Modifier.helpKey(GameKeys.Sheet.PAGE), icon = Icons.Rounded.TouchApp, onClick = onPick)
}

/** Back up at the first row, the section's name over it is whole again. */
@Composable
internal fun SnapToTop(scroll: ScrollState) {
    val name = with(LocalDensity.current) { 34.dp.roundToPx() }
    LaunchedEffect(scroll) {
        var from = scroll.value
        snapshotFlow { scroll.isScrollInProgress }.collect { busy ->
            if (busy) return@collect
            val up = scroll.value < from
            from = scroll.value
            if (up && scroll.value in 1..name) scroll.animateScrollTo(0)
        }
    }
}

internal object GameRowIcons { val GYRO = Icons.Rounded.ScreenRotation; val CHORDS = Icons.Rounded.Link; val CHANGES = Icons.Rounded.History; val OWN = Icons.Rounded.AdsClick }
