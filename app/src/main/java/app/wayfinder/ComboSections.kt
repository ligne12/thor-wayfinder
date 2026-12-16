package app.wayfinder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.wayfinder.ui.Icon
import app.wayfinder.ui.LocalGlass
import app.wayfinder.ui.Text
import app.wayfinder.ui.TriggerGlyphs

/**
 * iiSU fork: combos as both screens list them: by the button they start with, each with all its keys drawn. Pure (ComboSectionsTest).
 */
internal object ComboSections {
    class Section(val button: ThorButton, val combos: List<Binding>) {
        fun title(look: PadLook): String = "${Say.btn(button, look)} button"
        /** [button] held with a second one; [presses]: [button] on its own (tapped, twice, held). */
        val chords get() = combos.filter { it.trigger.isChord }
        val presses get() = combos.filter { !it.trigger.isChord }
    }

    /** In the order given, the buttons that are held with another first. */
    fun of(all: List<Binding>): List<Section> = all.groupBy { it.trigger.modifier ?: it.trigger.button }
        .map { (k, l) -> Section(k, l) }.sortedBy { if (it.chords.isEmpty()) 1 else 0 }

    /** A combo's row on the page (Search, a link and its own editor come back to it). */
    fun id(b: Binding): String = if (b.action == ThorAction.OPEN) "open:" + b.trigger else "combo:" + b.action.name

    /** Where the controller lands when the editor of [edited] (null: a new combo's) closes: on a row that wasn't there [before],
     *  else on its own, else the next one, else the one before; null: none left, the page's "add". */
    fun after(edited: String?, before: List<String>, now: List<String>): String? {
        now.firstOrNull { it !in before }?.let { return it }
        if (edited == null || edited in now) return edited
        val i = before.indexOf(edited)
        return before.drop(i + 1).firstOrNull { it in now } ?: before.take(i.coerceAtLeast(0)).lastOrNull { it in now }
    }
}

internal fun comboIcon(b: Binding): ImageVector = when {
    b.action != ThorAction.OPEN -> app.wayfinder.ui.actionIcon(b.action)
    b.arg == null || OpenTargets.isApp(b.arg) -> Icons.AutoMirrored.Rounded.OpenInNew
    b.arg.startsWith("pair:") -> Icons.Rounded.ViewAgenda
    else -> Icons.Rounded.Explore
}

@Composable
internal fun comboName(b: Binding): String = if (b.action == ThorAction.OPEN) OpenTargets.label(LocalContext.current, b.arg) else b.action.shortTitle

/** A combo's row: what it does, [note] under it (in [ink]), its keys at the end. */
@Composable
internal fun ComboFace(b: Binding, note: String? = null, ink: androidx.compose.ui.graphics.Color = LocalGlass.current.warn) {
    val g = LocalGlass.current
    Row(Modifier.fillMaxWidth().heightIn(min = 42.dp).padding(start = 16.dp, end = 14.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(comboIcon(b), null, tint = g.icon, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f)) {
            Text(comboName(b), color = g.textPrimary, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (note != null) Text(note, color = ink, style = MaterialTheme.typography.bodySmall)
        }
        TriggerGlyphs(b.trigger, 26.dp, tap = true)
    }
}
