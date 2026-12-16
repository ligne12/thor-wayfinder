package app.wayfinder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import app.wayfinder.ui.ChoiceList
import app.wayfinder.ui.GlassListRow
import app.wayfinder.ui.GlassPanel
import app.wayfinder.ui.GlassSheet
import app.wayfinder.ui.LocalGlass
import app.wayfinder.ui.LocalSettingsLook
import app.wayfinder.ui.ModalHeader
import app.wayfinder.ui.Radii
import app.wayfinder.ui.RowEnd
import app.wayfinder.ui.RowsColumn
import app.wayfinder.ui.menuCard

/**
 * iiSU fork: a panel tile's options — what a long press on it opens, as iOS's control center does (Wi-Fi networks, a value
 * picked directly instead of pressing three times…). Built in [PanelShortcuts.tiles] beside the tile's short action, so
 * both read and write the same value.
 */
sealed class TileOptions {
    /** One of [choices]: a pick runs [onPick] (its index), then the window closes. [footer]: a link or a switch under them. */
    class Choices(val choices: List<Choice>, val onPick: (Int) -> Unit,
                  val footer: (@Composable () -> Unit)? = null) : TileOptions()
    /** Its own content (sliders, networks…), given its tile (its on / off switch is the tile's own action); the window stays open. */
    class Custom(val content: @Composable (PanelTile) -> Unit) : TileOptions()
}

class Choice(val label: String, val selected: Boolean)

/** The long press (and X) of panel tile [t]: its options (with a buzz), else its "why not" when [PanelTile.sayOnLong]; null: none. */
@Composable
fun tileLongPress(t: PanelTile, open: () -> Unit): (() -> Unit)? {
    val haptic = LocalHapticFeedback.current
    return when {
        t.options != null -> { { haptic.performHapticFeedback(HapticFeedbackType.LongPress); open() } }
        t.sayOnLong -> t.action
        else -> null
    }
}

/** A link at the foot of an options window ("Fan curve…"). */
@Composable
fun OptionLink(text: String, onClick: () -> Unit) = GlassListRow(text, end = RowEnd.CHEVRON, onClick = onClick)

/** [t]'s options window, its rows as iiSU's settings. B, a tap outside or a pick shut it. */
@Composable
fun TileOptionsSheet(t: PanelTile, onClose: () -> Unit) {
    val options = t.options ?: return
    val first = remember { FocusRequester() }
    // the cap first: after fillMaxWidth its exact width can't be narrowed (it spread over the whole top screen)
    GlassSheet(onDismiss = onClose, modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(0.9f),
        first = if (options is TileOptions.Choices) first else null, contentPadding = 0.dp, well = menuCard(LocalGlass.current)) {
        CompositionLocalProvider(LocalSettingsLook provides true) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Thomas: no Close button — B, a tap outside or a pick close it
                ModalHeader(t.label, onClose, closeVisible = false, modifier = Modifier.padding(start = 6.dp, top = 2.dp))
                when (options) {
                    // the one in force checked, the focus on it, as a field's list
                    is TileOptions.Choices -> {
                        GlassPanel(Modifier.weight(1f, fill = false), radius = Radii.Card) {
                            ChoiceList(options.choices.map { it.label }, options.choices.indexOfFirst { it.selected }, first) { options.onPick(it); onClose() }
                        }
                        options.footer?.invoke()
                    }
                    is TileOptions.Custom -> RowsColumn(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) { options.content(t) }
                }
            }
        }
    }
}
