package app.wayfinder

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wayfinder.ui.FocusRole
import app.wayfinder.ui.GlassScreen
import app.wayfinder.ui.Icon
import app.wayfinder.ui.IisuLegend
import app.wayfinder.ui.IisuRoundButton
import app.wayfinder.ui.LocalEntryFocus
import app.wayfinder.ui.LocalFocusFoot
import app.wayfinder.ui.LocalFocusRole
import app.wayfinder.ui.LocalGlass
import app.wayfinder.ui.LocalOptionsHere
import app.wayfinder.ui.LocalPageClose
import app.wayfinder.ui.LocalSettingsLook
import app.wayfinder.ui.Text
import app.wayfinder.ui.helpKey
import app.wayfinder.ui.tr
import app.wayfinder.ui.tuck

/*
 * iiSU fork: a page of the app as a page of iiSU's settings: its rows from the top of the screen, no header; a plain X at the top
 * right that goes back one step (to a finger; B for the controller), and what the buttons do here in iiSU's legend at the foot.
 */
internal object SettingsDims {
    /** iiSU's margins beside its rail (px on the Thor: 61 left, 75 right, 42 top); on the bottom screen the page has the width. */
    @Composable fun page(foot: Dp = FOOT, top: Dp = TOP): PaddingValues = (LocalRail.current != null).let { beside ->
        PaddingValues(start = if (beside) 26.dp else 20.dp, end = if (beside) 32.dp else 20.dp, top = top, bottom = foot) }
    val TOP: Dp = 18.dp
    /** With a header of round buttons ([ToolsHeader]): as high as the panel's. */
    val TOOLS_TOP: Dp = 8.dp
    /** Room for the last row to scroll clear of the legend. */
    val FOOT: Dp = 62.dp
    val LEGEND: Dp = 38.dp
}

/** [x]: what X does on a control that takes it ([app.wayfinder.ui.optionsKey]); [bareX] false: the page's own header has the X; [keys]: the
 *  legend, when the page has its own (its first words, its keys). */
@Composable
internal fun SettingsFrame(back: () -> Unit, x: String = "Options", bareX: Boolean = true, keys: Pair<String?, List<Pair<ThorButton, String>>>? = null, content: @Composable BoxScope.() -> Unit) {
    val here = remember { mutableStateOf(false) }
    val legend = remember { mutableStateOf(LegendNow()) }
    CompositionLocalProvider(LocalSettingsLook provides true, LocalFocusFoot provides SettingsDims.LEGEND, LocalOptionsHere provides here, LocalLegend provides legend) {
        GlassScreen {
            Box(Modifier.fillMaxSize()) {
                content()
                if (bareX) PageX(LocalPageClose.current ?: back, Modifier.align(Alignment.TopEnd))
                val foot = Modifier.align(Alignment.BottomEnd).padding(bottom = 10.dp)
                if (keys != null) IisuLegend(keys.second, foot, height = SettingsDims.LEGEND, lead = keys.first) else PageLegend(legend.value, x.takeIf { here.value }, foot)
            }
        }
    }
}

/** A page's name with its round buttons ([tools]), then the X, as the quick panel's top line. */
@Composable
internal fun ToolsHeader(title: String, back: () -> Unit, modifier: Modifier = Modifier, tools: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(start = 6.dp, end = if (LocalRail.current != null) 3.dp else 0.dp).tuck(7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(title, Modifier.weight(1f), color = LocalGlass.current.textPrimary, style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        // never the page's first focus
        CompositionLocalProvider(LocalEntryFocus provides null) { tools(); IisuRoundButton(Icons.Rounded.Close, "Close", back) }
    }
}

/** iiSU's X: the mark alone. Never a focus stop: the controller has B. */
@Composable
private fun PageX(close: () -> Unit, modifier: Modifier) {
    val now by rememberUpdatedState(close)
    Box(modifier.size(40.dp).pointerInput(Unit) { detectTapGestures { now() } }
        .semantics { role = Role.Button; contentDescription = tr("Close"); onClick { now(); true } }, contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.Close, null, tint = LocalGlass.current.textPrimary, modifier = Modifier.size(22.dp))
    }
}

/** What a page says of its keys while it is like this ([LocalLegend]): A where the focus says nothing ([a]), X ([x]), help on the whole page,
 *  what L1 and R1 go through ([pages]); [only]: these and no other. */
internal class LegendNow(val a: String? = null, val x: String? = null, val help: Boolean = false, val pages: String? = null, val only: List<Pair<ThorButton, String>>? = null)
internal val LocalLegend = compositionLocalOf<MutableState<LegendNow>?> { null }

@Composable
private fun PageLegend(now: LegendNow, x: String?, modifier: Modifier) {
    val state = LocalFocusRole.current
    val role = state?.role
    IisuLegend(now.only ?: listOfNotNull(
        (ThorButton.A to if (role == null && now.a != null) now.a else legendWord(role)).takeIf { role != FocusRole.SLIDER },
        (x ?: now.x)?.let { ThorButton.X to it },
        (ThorButton.Y to "Help").takeIf { now.help || (state?.help ?: 0) > 0 },
        (ThorButton.L1 to "").takeIf { now.pages != null }, now.pages?.let { ThorButton.R1 to it },
        ThorButton.B to "Back"), modifier, height = SettingsDims.LEGEND, lead = if (role == FocusRole.SLIDER && now.only == null) "◀▶ ${tr("Change")}" else null)
}

internal fun legendWord(role: FocusRole?): String = when (role) {
    FocusRole.OPTION, FocusRole.PICK -> "Choose"
    FocusRole.SWITCH -> "On / off"
    FocusRole.OPEN -> "Open"
    FocusRole.VALUE, FocusRole.LIST, FocusRole.SLIDER -> "Change"
    null -> "Select"
}

/** A row that undoes or deletes something: it asks twice. */
@Composable
internal fun ConfirmRow(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Rounded.RestartAlt, help: String? = null, onConfirm: () -> Unit) {
    val g = LocalGlass.current
    val sure = app.wayfinder.ui.rememberConfirmState()
    app.wayfinder.ui.FocusableGlass({ sure.press(onConfirm) }, Modifier.fillMaxWidth().helpKey(help).onFocusChanged { if (!it.isFocused) sure.cancel() },
        radius = app.wayfinder.ui.Radii.Card, slot = remember { app.wayfinder.ui.RowSlot() }) {
        Row(Modifier.fillMaxWidth().heightIn(min = app.wayfinder.ui.ROW_MIN).padding(start = 16.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, null, tint = g.danger, modifier = Modifier.size(22.dp))
            Text(if (sure.asked) "Press again to confirm" else title, color = g.danger, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
