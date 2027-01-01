package app.wayfinder.keyboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.KeyboardCapslock
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SentimentSatisfied
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wayfinder.ThorButton
import app.wayfinder.ui.ButtonGlyph
import app.wayfinder.ui.CapsuleShape
import app.wayfinder.ui.DISABLED_ALPHA
import app.wayfinder.ui.GlassColors
import app.wayfinder.ui.Icon
import app.wayfinder.ui.LocalGlass
import app.wayfinder.ui.Text
import app.wayfinder.ui.UserText
import app.wayfinder.ui.accentFill
import app.wayfinder.ui.cardDrop
import app.wayfinder.ui.fillChip
import app.wayfinder.ui.fillSubtle
import app.wayfinder.ui.fillWell
import app.wayfinder.ui.glassSurface
import app.wayfinder.ui.iisuKeys
import app.wayfinder.ui.keyEdge
import app.wayfinder.ui.litRing

/*
 * iiSU fork: the one keyboard's parts (DESIGN.md, Keyboard): Wayfinder Keyboard (Text) and Keyboard & mouse (PC, Pads) draw
 * the same board, bar and keys.
 */

/** The board's sizes. A key keeps its size on any screen: the room left goes to the app above, or to the trackpad. */
internal object Board {
    val KEY = 44.dp
    val GAP = 5.dp
    val SIDE = 6.dp
    val TOP = 8.dp
    val BAR = 40.dp
    val UNDER_BAR = 7.dp
    /** The words that finish the one being typed, under the bar. */
    val WORDS = 36.dp
    val KEY_SHAPE = RoundedCornerShape(12.dp)
    /** How dark the app above the board gets. */
    const val DIM = 0.38f

    fun keys(rows: Int): Dp = KEY * rows + GAP * (rows - 1)
    fun height(rows: Int): Dp = TOP + BAR + UNDER_BAR + keys(rows) + SIDE
}

/** A board that ends below an app: round at the top, one line along that edge. */
@Composable
internal fun Modifier.boardSheet(g: GlassColors): Modifier {
    val shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    val end = with(LocalDensity.current) { 24.dp.toPx() }
    return clip(shape).border(1.dp, Brush.verticalGradient(listOf(g.keyEdge, Color.Transparent), endY = end), shape)
}

/** On light, iiSU's keys sit on a soft shadow, as its cards do. */
internal fun Modifier.keyDrop(g: GlassColors, shape: androidx.compose.ui.graphics.Shape): Modifier =
    if (g.iisuKeys && !g.dark) cardDrop(g, shape) else this

private val MODES = listOf(BarKey.TEXT to "Text", BarKey.PC to "PC", BarKey.PADS to "Pads")

/** The keyboard's three modes, [now] the one in use. [lit]: the controller's light is on it. [canType] false: no text box to
 *  type in, Text is greyed (its tap says why). */
@Composable
internal fun ModeCapsule(now: BarKey, lit: (BarKey) -> Boolean, canType: Boolean = true, onPick: (BarKey) -> Unit) {
    val g = LocalGlass.current
    Row(Modifier.fillMaxHeight().clip(CapsuleShape).background(g.fillWell).padding(3.dp)) {
        for ((k, word) in MODES) Mode(word, k == now, lit(k), dim = k == BarKey.TEXT && !canType) { onPick(k) }
    }
}

/** One word of a capsule ([ModeCapsule], the trackpad's modes). */
@Composable
internal fun Mode(word: String, chosen: Boolean, lit: Boolean, dim: Boolean, onClick: () -> Unit) {
    val g = LocalGlass.current
    val click by rememberUpdatedState(onClick)
    Box(
        Modifier.fillMaxHeight().clip(CapsuleShape).background(if (chosen) g.fillChip else Color.Transparent)
            .then(if (lit) Modifier.litRing(g, g.focusRing, CapsuleShape) else Modifier)
            .semantics { role = Role.Tab; selected = chosen }
            .pointerInput(Unit) { detectTapGestures { click() } }
            .padding(horizontal = 13.dp),
        contentAlignment = Alignment.Center,
    ) { Text(word, Modifier.alpha(if (dim) DISABLED_ALPHA else 1f), color = if (chosen) g.textPrimary else g.textSecondary, fontSize = 14.sp, maxLines = 1) }
}

/** A round button of the bar, [name] what it does (heard, not drawn). [on]: what it opens is open; [badge]: the controller's
 *  button for it. */
@Composable
internal fun RoundKey(name: String, onClick: () -> Unit, lit: Boolean, on: Boolean = false, dim: Boolean = false, badge: ThorButton? = null,
                      mark: @Composable (Color) -> Unit) {
    val g = LocalGlass.current
    val click by rememberUpdatedState(onClick)
    val said = app.wayfinder.ui.tr(name)
    Box(Modifier.size(Board.BAR).semantics { contentDescription = said; role = Role.Button; selected = on }
        .pointerInput(Unit) { detectTapGestures { click() } }) {
        Box(
            Modifier.fillMaxSize()
                .then(if (on) Modifier.clip(CircleShape).background(g.accentFill())
                    else if (g.iisuKeys) Modifier.glassSurface(g, CircleShape) else Modifier.clip(CircleShape).background(g.fillSubtle))
                .then(if (lit) Modifier.litRing(g, g.focusRing, CircleShape) else Modifier)
                .alpha(if (dim) DISABLED_ALPHA else 1f),
            contentAlignment = Alignment.Center,
        ) { mark(if (on) g.onAccent else g.textSecondary) }
        if (badge != null) Box(Modifier.align(Alignment.BottomEnd).offset(2.dp, 2.dp)) { ButtonGlyph(badge, size = 16.dp) }
    }
}

/** What is drawn on a key: [label] on a letter, a picture or a word on the others. [locked]: caps lock; [space]: the language's name. */
@Composable
internal fun KeyMark(key: KeySpec, label: String, color: Color, space: String, enter: EnterAction = EnterAction.NEWLINE, locked: Boolean = false) {
    when (key.kind) {
        KeyKind.CHAR -> UserText(label, color = color, fontSize = 20.sp, maxLines = 1)
        KeyKind.EMOJI_TAB -> UserText(key.text, color = LocalGlass.current.textPrimary, fontSize = 20.sp, maxLines = 1)
        KeyKind.SPACE -> UserText(space.substringBefore(" ("), color = LocalGlass.current.textTertiary, fontSize = 14.sp, maxLines = 1)
        KeyKind.TO_SYMBOLS -> Text("?123", color = color, fontSize = 15.sp, maxLines = 1)
        KeyKind.TO_SYMBOLS_2 -> Text("=\\<", color = color, fontSize = 15.sp, maxLines = 1)
        KeyKind.TO_LETTERS -> Text("ABC", color = color, fontSize = 15.sp, maxLines = 1)
        // 1.5.1 (kb, GitHub #160): a copied text (never translated: UserText), from the left
        KeyKind.CLIP_ITEM -> UserText(ClipHistory.preview(key.text, max = 90), Modifier.fillMaxWidth().padding(horizontal = 14.dp), color = color, fontSize = 16.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        KeyKind.EMOJI_NEXT -> Text("$label ›", color = color, fontSize = 15.sp, maxLines = 1)
        else -> keyIcon(key.kind, enter, locked)?.let { (icon, name) -> Icon(icon, name, tint = color, modifier = Modifier.size(20.dp)) }
    }
}

private fun keyIcon(kind: KeyKind, enter: EnterAction, locked: Boolean): Pair<ImageVector, String>? = when (kind) {
    KeyKind.SHIFT -> (if (locked) Icons.Rounded.KeyboardCapslock else SHIFT_ICON) to "Shift"
    KeyKind.BACKSPACE -> Icons.AutoMirrored.Rounded.Backspace to "Delete"
    KeyKind.GLOBE -> Icons.Rounded.Language to "Language"
    KeyKind.TO_EMOJI -> Icons.Rounded.SentimentSatisfied to "Emoji"
    KeyKind.CLIPBOARD -> Icons.Rounded.ContentPaste to "Clipboard"
    KeyKind.CLIP_DELETE -> Icons.Rounded.Close to "Delete"
    KeyKind.ENTER -> when (enter) {
        EnterAction.SEARCH -> Icons.Rounded.Search
        EnterAction.SEND -> Icons.AutoMirrored.Rounded.Send
        EnterAction.GO, EnterAction.NEXT -> Icons.AutoMirrored.Rounded.ArrowForward
        EnterAction.DONE -> Icons.Rounded.Check
        EnterAction.NEWLINE -> Icons.AutoMirrored.Rounded.KeyboardReturn
    } to "Enter"
    else -> null
}

/** The filled arrow phones draw on Shift (Material's own arrows are thin lines). */
private val SHIFT_ICON: ImageVector by lazy {
    ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(PathParser().parsePathString("M12 3.5L3.5 12H8v7.5h8V12h4.5z").toNodes(), fill = SolidColor(Color.Black)).build()
}

/** The tab of the emoji [group] that is open. */
internal fun KeySpec.opens(group: Int): Boolean = kind == KeyKind.EMOJI_TAB && text == EMOJI_GROUPS[group].first

/** Drawn darker than a letter's key. */
internal val KeyKind.functional: Boolean get() = this != KeyKind.CHAR && this != KeyKind.SPACE && this != KeyKind.CLIP_ITEM
