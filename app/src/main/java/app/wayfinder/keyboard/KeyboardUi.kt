package app.wayfinder.keyboard

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.KeyboardHide
import app.wayfinder.ui.Icon
import app.wayfinder.ui.Text
import app.wayfinder.ui.UserText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wayfinder.ThorButton
import app.wayfinder.ui.ButtonGlyph
import app.wayfinder.ui.LocalGlass
import app.wayfinder.ui.ScreenIcon
import app.wayfinder.ui.accentFill
import app.wayfinder.ui.enterFill
import app.wayfinder.ui.onEnter
import app.wayfinder.ui.glassBevel
import app.wayfinder.ui.keyRing
import app.wayfinder.ui.litRing
import app.wayfinder.ui.fillChip
import app.wayfinder.ui.fillWell
import app.wayfinder.ui.keyFill
import app.wayfinder.ui.pressVeil
import app.wayfinder.ui.surfaceOverlay
import app.wayfinder.ui.surfaceSolid
import app.wayfinder.ui.boardWords
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The field's text on either side of the cursor. */
data class Preview(val before: String, val after: String)

/**
 * The Thor Keyboard, shared by both hosts:
 *  - [overlay] = true: it is on another screen than the text field,
 *    so the top bar shows a live preview of what you're typing;
 *  - false: a normal keyboard at the bottom of the same screen.
 */
@Composable
fun ThorKeyboardPanel(
    kb: KeyboardController,
    overlay: Boolean,
    preview: Preview,
    modifier: Modifier = Modifier,
    /** The move button's words, [KeyboardWords.move]: "Move up" / "Move down" (build 18, KB2) — null = no other screen. */
    moveLabel: String?,
) = androidx.compose.runtime.CompositionLocalProvider(app.wayfinder.ui.LocalPadLook provides app.wayfinder.ButtonNames.handLook) {
    // dev build 15 (WP2): the badges name the buttons of the controller in hand (IME and overlay alike), as menuSwap
    // picks them
    val g = LocalGlass.current
    // 1.5-beta2: no dead space between keys, like other keyboards. The gaps and the board's margins belong to the keys' touch
    // areas: half a gap on each side, the whole margin at an edge ([KeyGeometry], review R4: the edges took no touch). Each key
    // draws its face that far in
    Column(
        modifier
            // The IME window has no blur behind it, so it gets a nearly opaque base, or the app's text shows through the keys.
            .background(if (overlay) g.surfaceOverlay else g.surfaceSolid)
            .padding(top = Board.TOP),
    ) {
        Box(Modifier.padding(horizontal = Board.SIDE + 2.dp)) { TopBar(kb, overlay, preview, moveLabel) }
        // 1.5-beta3 (step K): on the other screen the top bar keeps the preview (what is being composed drawn at
        // the cursor, underlined), so a composing layout's candidates get a row of their own under it, there while the
        // layout is in use (the keys don't jump when typing starts). In the keyboard window the top bar shows them.
        // 1.5-beta4 (Korean): no row for an engine with no candidates: its syllable shows in the preview at the cursor
        if (overlay && kb.candidatesRow())
            Box(Modifier.padding(horizontal = Board.SIDE).padding(top = Board.GAP).fillMaxWidth().height(Board.BAR)) {
                if (kb.isComposing()) CandidateRow(kb, Modifier.fillMaxSize())
            }
        if (overlay && kb.guessRow()) WordRow(kb, Modifier.padding(horizontal = Board.SIDE).padding(top = Board.UNDER_BAR).fillMaxWidth().height(Board.WORDS))
        if (kb.helpOpen) {
            // review fix (step L): on a plate while the keys are see-through (boardWords: its words are on the board)
            // step K: one more line while composing
            KeyboardControlsLegend(composing = kb.isComposing(), spaceConverts = kb.composer?.spaceConverts == true,
                candidates = kb.composer?.offersCandidates != false, clipPage = kb.xOnClip(), modifier = Modifier.fillMaxWidth().weight(1f)
                .padding(start = Board.TOP, end = Board.TOP, top = Board.UNDER_BAR, bottom = Board.SIDE).boardWords(g))
        } else androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            KeyRows(kb, maxWidth.value, maxHeight.value)
        }
    }
}

/** The board on another screen than the text field's: the keys at the bottom, at their own size; the app above stays in sight,
 *  dimmed, and a tap on it closes the keys. */
@Composable
internal fun ThorKeyboardSheet(kb: KeyboardController, preview: Preview, moveLabel: String?, onClose: () -> Unit) {
    val close by androidx.compose.runtime.rememberUpdatedState(onClose)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = Board.DIM)).pointerInput(Unit) { detectTapGestures { close() } })
        val more = if (kb.candidatesRow()) Board.GAP + Board.BAR else if (kb.guessRow()) Board.UNDER_BAR + Board.WORDS else 0.dp
        ThorKeyboardPanel(kb, overlay = true, preview = preview, moveLabel = moveLabel,
            // a tap between two buttons of the bar is not a tap on the app
            modifier = Modifier.fillMaxWidth().height(Board.height(if (kb.numberRowOn()) 5 else 4) + more)
                .pointerInput(Unit) { detectTapGestures { } }.boardSheet(LocalGlass.current))
    }
}

/** 1.5-beta2 (no dead space, review R3 / R4): the key rows filling [width] x [height] dp, every touch area against its
 *  neighbours and the board's edges ([KeyGeometry]), each face inset by its share of the old gaps and margins. A function of
 *  its own: one more lambda level in the panel risks the Compose compiler's StackOverflow (see [KeyboardControlsLegend]). */
@Composable
private fun KeyRows(kb: KeyboardController, width: Float, height: Float) {
    // fix round b4i (review): the keys run left to right whatever the system's language, as every keyboard's do (an
    // Arabic or Hebrew system mirrored the rows: q drawn on the right, while swipe's board ([KeyGeometry.glideBoard]) and
    // the controller's ←/→ count from the left). A held key's options still run the system's way ([KeyCap]'s optionsRtl:
    // the top bar's row is not mirrored back)
    val optionsRtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
        KeyGrid(kb, width, height, optionsRtl)
    }
}

/** [KeyRows]' grid, left to right. A function of its own (the Compose compiler's StackOverflow on nested lambdas). */
@Composable
private fun KeyGrid(kb: KeyboardController, width: Float, height: Float, optionsRtl: Boolean) {
    val half = Board.GAP / 2
    val rows = kb.rows()
    // 1.5.1 (kb, GitHub #160): the clipboard page keeps a row's room for each text not copied yet, above its bottom row, so its
    // rows keep a steady height ([ClipRows.spare]); with nothing copied that room says so
    val spare = ClipRows.spare(kb.page == Page.CLIPBOARD, rows.size)
    val all = KeyGeometry.heights(rows.size + spare, height)
    val heights = all.take(rows.size - 1) + all.last()
    // 1.5-beta4 (batch 7, swipe typing): the glide layer over the keys ([glideInput]); its trail is drawn over them
    val trail = remember { GlideTrail() }
    val board = remember(kb.page, kb.layout.id, kb.numberRowShown(), width, height) {
        if (kb.page == Page.LETTERS) KeyGeometry.glideBoard(rows, kb.numberRowShown(), kb.layout.rows.flatten(), width, height) else null }
    Column(Modifier.fillMaxSize().glideInput(kb, trail, LocalGlass.current.accent)) {
        rows.forEachIndexed { r, row ->
            if (spare > 0 && r == rows.lastIndex) ClipSpare(empty = rows.size == 1,
                Modifier.fillMaxWidth().weight(all.subList(rows.size - 1, all.lastIndex).sum().coerceAtLeast(0.01f)))
            val widths = KeyGeometry.widths(row, width)
            Row(Modifier.fillMaxWidth().weight(heights[r].coerceAtLeast(0.01f))) {
                row.forEachIndexed { c, key ->
                    val face = PaddingValues(start = if (c == 0) Board.SIDE else half, top = if (r == 0) Board.UNDER_BAR else half,
                        end = if (c == row.lastIndex) Board.SIDE else half, bottom = if (r == rows.lastIndex) Board.SIDE else half)
                    KeyCap(kb, key, r, c, board, focused = kb.focus == r to c, face = face, optionsRtl = optionsRtl,
                        modifier = Modifier.weight(widths[c].coerceAtLeast(0.01f)).fillMaxHeight())
                }
            }
        }
    }
}

/** 1.5.1 (kb, GitHub #160): the clipboard page's room for the texts not copied yet; [empty] (nothing copied): it says so. A
 *  function of its own (the Compose compiler's StackOverflow on nested lambdas). */
@Composable
private fun ClipSpare(empty: Boolean, modifier: Modifier) {
    Box(modifier.padding(horizontal = Board.SIDE), contentAlignment = Alignment.Center) {
        if (empty) Text(KeyboardWords.CLIP_EMPTY, color = LocalGlass.current.textTertiary, fontSize = 16.sp, maxLines = 2)
    }
}

/** 1.5.1 (kb): the clipboard page's spare rows, pure (KeyboardQolTest): on that page ([clipPage]) with [rows] rows (the texts
 *  and the bottom row), a row's room for each text short of [ClipHistory.MAX]. */
internal object ClipRows {
    fun spare(clipPage: Boolean, rows: Int): Int = if (!clipPage) 0 else (ClipHistory.MAX - (rows - 1)).coerceAtLeast(0)
}

/** 1.5-beta4 (batch 7, swipe typing, GitHub D#123; G3): the finger's path while it glides, for its
 *  trail (Compose state: a new point redraws). */
internal class GlideTrail {
    val points = ArrayList<androidx.compose.ui.geometry.Offset>()
    var version by mutableIntStateOf(0)
        private set
    fun add(p: androidx.compose.ui.geometry.Offset) { points += p; if (points.size > TRAIL_POINTS) points.removeAt(0); version++ }
    fun clear() { if (points.isNotEmpty()) { points.clear(); version++ } }
}

/** G3: the trail's last points (the older ones fade, then go). */
private const val TRAIL_POINTS = 64

/** G3: a glide over the key rows, read in the Initial pass so the keys see each event after it. A finger that went down on a
 *  letter and slides across keys before the long-press time ([KeyboardRules.glideStarts]) glides: from then on its events
 *  are consumed (the key it started on types nothing: a consumed event cancels its press), its path is kept and drawn in the
 *  accent, and at the lift the path is decoded ([KeyboardController.glideEnd]). Anything else is left to the keys as before:
 *  a tap, a hold and its sideways slide (the accents), Space and Backspace, a start on a digit or the bottom row. */
private fun Modifier.glideInput(kb: KeyboardController, trail: GlideTrail, color: Color): Modifier =
    pointerInput(kb) { glideGestures(kb, trail) }
        .drawWithContent { drawContent(); drawTrail(trail, color, 6.dp.toPx()) }

/** G3: [glideInput]'s gesture. A function of its own (the Compose compiler's StackOverflow on nested lambdas). */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.glideGestures(kb: KeyboardController, trail: GlideTrail) {
    val initial = androidx.compose.ui.input.pointer.PointerEventPass.Initial
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = initial)
        if (!kb.canGlide()) return@awaitEachGesture
        val d = density
        val board = KeyGeometry.glideBoard(kb.rows(), kb.numberRowShown(), kb.layout.rows.flatten(), size.width / d, size.height / d)
        val start = board.keyAt(down.position.x / d, down.position.y / d)
        if (start < 0) return@awaitEachGesture
        val path = ArrayList<androidx.compose.ui.geometry.Offset>()
        path += down.position
        val longMs = viewConfiguration.longPressTimeoutMillis
        var gliding = false
        try {
            while (true) {
                val ev = awaitPointerEvent(initial)
                val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                path += c.position
                if (!gliding) {
                    if (!c.pressed) break                                       // a tap: the key's own
                    val held = c.uptimeMillis - down.uptimeMillis
                    val left = board.keyAt(c.position.x / d, c.position.y / d) != start
                    if (!KeyboardRules.glideStarts((c.position - down.position).getDistance() / d, board.keyW, held, longMs, left)) {
                        if (held >= longMs) break                               // a hold: the key's own (its accents)
                        continue
                    }
                    gliding = true
                    kb.glideBegin()
                    for (p in path) trail.add(p)
                } else trail.add(c.position)
                c.consume()
                if (!c.pressed) {
                    kb.glideEnd(FloatArray(path.size * 2) { i -> (if (i % 2 == 0) path[i / 2].x else path[i / 2].y) / d }, board)
                    break
                }
            }
        } finally { trail.clear() }
    }
}

/** G3: the trail, 6 dp, its older part fainter. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTrail(trail: GlideTrail, color: Color, width: Float) {
    if (trail.version < 0) return                                               // read: a new point redraws
    val p = trail.points
    for (i in 1 until p.size) drawLine(color.copy(alpha = 0.25f + 0.65f * i / p.size), p[i - 1], p[i], width,
        androidx.compose.ui.graphics.StrokeCap.Round)
}

/** 1.5-beta2 (no dead space, review R3 / R4): the touch areas along one line of keys (a row across, or the rows down), in dp.
 *  The faces share by [weights] what was theirs before: [length] less the [gap] between faces and the margins before the
 *  first face ([start]) and after the last one ([end]). Each touch area = its face, half a gap on each inner side and the
 *  whole margin on an edge side: they add up to [length], nothing on the board is outside a key. Pure (KeyboardTouchGapTest). */
internal object KeyGeometry {
    fun touch(weights: List<Float>, length: Float, gap: Float, start: Float, end: Float): List<Float> {
        val n = weights.size
        if (n == 0) return emptyList()
        val sum = weights.sum()
        if (sum <= 0f) return List(n) { length / n }
        val faces = (length - start - end - gap * (n - 1)).coerceAtLeast(0f)
        return weights.mapIndexed { i, w -> w / sum * faces + (if (i == 0) start else gap / 2) + (if (i == n - 1) end else gap / 2) }
    }

    /** The [rows] of keys down a board of [height] dp under its bar, and a [row]'s keys across [width] dp. */
    fun heights(rows: Int, height: Float) = touch(List(rows) { 1f }, height, gap = Board.GAP.value, start = Board.UNDER_BAR.value, end = Board.SIDE.value)
    fun widths(row: List<KeySpec>, width: Float) = touch(row.map { it.weight }, width, gap = Board.GAP.value, start = Board.SIDE.value, end = Board.SIDE.value)

    /** 1.5-beta4 (batch 7, swipe typing): the letters page's letter keys ([letters]: the layout's rows, flattened) on a board
     *  of [width] x [height] dp, laid out as [KeyRows] does, for the glide decoder. [rows] = [KeyboardController.rows] of the
     *  letters page. Pure (GlideDecoderTest). */
    fun glideBoard(rows: List<List<KeySpec>>, numberRow: Boolean, letters: List<String>, width: Float, height: Float): GlideBoard {
        val heights = heights(rows.size, height)
        val first = if (numberRow) 1 else 0
        val want = letters.toHashSet()
        val keys = ArrayList<String>(); val l = ArrayList<Float>(); val t = ArrayList<Float>(); val r = ArrayList<Float>(); val b = ArrayList<Float>()
        var y = 0f
        rows.forEachIndexed { ri, row ->
            val widths = widths(row, width)
            var x = 0f
            row.forEachIndexed { c, key ->
                if (ri in first..first + 2 && key.kind == KeyKind.CHAR && key.text in want) {
                    keys += key.text; l += x; t += y; r += x + widths[c]; b += y + heights[ri]
                }
                x += widths[c]
            }
            y += heights[ri]
        }
        return GlideBoard(keys, l.toFloatArray(), t.toFloatArray(), r.toFloatArray(), b.toFloatArray())
    }
}

@Composable
private fun TopBar(kb: KeyboardController, overlay: Boolean, preview: Preview, moveLabel: String?) {
    Row(Modifier.fillMaxWidth().height(Board.BAR), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        // a held key's options: the whole bar while they are open
        val popup = kb.popup
        if (popup == null) Bar(kb, overlay, preview, moveLabel)
        else HeldOptions(kb, popup.second)
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Bar(kb: KeyboardController, overlay: Boolean, preview: Preview, moveLabel: String?) {
    val g = LocalGlass.current
    val lit = kb.focusedBar()
    val room = Modifier.weight(1f).fillMaxHeight()
    // 1.5-beta4 (swipe typing, H14 iii): the glided word and the others it could be, until the next key: a tap on one puts it in
    // its place. In the keyboard window's empty slot; on the other screen in the words' row, or in place of the preview line
    val glided = kb.glidedWord != null && kb.glideAlts.isNotEmpty()
    if (overlay && glided && !kb.guessRow()) GlideRow(kb, room)
    else if (overlay) {
        // What you're typing on the other screen, right here. b3za (seeth rule): see-through keys keep the typed text on a
        // solid backing (the board's colour, full alpha), as the labels and the ring: the page behind showed through it
        Box(room.clip(app.wayfinder.ui.CapsuleShape).background(previewBacking(g)).padding(horizontal = 16.dp),
            contentAlignment = Alignment.CenterStart) { PreviewLine(preview, kb.composing) }
    }
    // b18n (N3-ui 1): the controller lights them too (Up from the top key row, KeyboardController.BAR) — A presses the lit one
    if (moveLabel != null) ModeCapsule(BarKey.TEXT, lit = { it == lit }) { kb.pressBar(it) }
    // step K: in the keyboard window, the candidates (first box: what is being composed) while composing. iiSU fork: after the
    // capsule, which stays where it is when words come and go
    if (!overlay) {
        if (glided) GlideRow(kb, room)
        else if (kb.isComposing()) CandidateRow(kb, room)
        else Row(room.horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically) { kb.guesses.indices.forEach { GuessBox(kb, it, Modifier.height(34.dp).widthIn(min = 36.dp)) } }
    }
    // 1.3.2 (GitHub #45): dim until something was copied
    RoundKey("Clipboard", { kb.pressBar(BarKey.CLIPBOARD) }, lit == BarKey.CLIPBOARD, on = kb.page == Page.CLIPBOARD,
        dim = ClipHistory.items.isEmpty() && kb.page != Page.CLIPBOARD) { BarIcon(Icons.Rounded.ContentPaste, it) }
    if (moveLabel != null) RoundKey(moveLabel, { kb.pressBar(BarKey.MOVE) }, lit == BarKey.MOVE) { ScreenIcon(moveLabel == KeyboardWords.MOVE_UP, size = 20.dp) }
    RoundKey("Close the keyboard", { kb.pressBar(BarKey.HIDE) }, lit == BarKey.HIDE,
        badge = if (kb.padActive) app.wayfinder.ButtonEngine.menuSwap(ThorButton.B) else null) { BarIcon(Icons.Rounded.KeyboardHide, it) }
}

@Composable
internal fun BarIcon(icon: ImageVector, tint: Color) = Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))

/** Accents for the held key — tap one (or ←/→ + A with the controller). Build 18 review (KB4): the row scrolls and the lit
 *  option is scrolled into sight. */
@Composable
private fun androidx.compose.foundation.layout.RowScope.HeldOptions(kb: KeyboardController, options: List<String>) {
    val gap = 6.dp
    val scroll = remember(options) { androidx.compose.foundation.ScrollState(0) }
    var viewW by remember { mutableIntStateOf(0) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.runtime.LaunchedEffect(options, kb.popupIndex, viewW) {
        if (viewW <= 0) return@LaunchedEffect
        val box = with(density) { Board.BAR.roundToPx() }
        val left = kb.popupIndex * (box + with(density) { gap.roundToPx() })
        val to = when {
            left < scroll.value -> left
            left + box > scroll.value + viewW -> left + box - viewW
            else -> return@LaunchedEffect
        }
        scroll.animateScrollTo(to)
    }
    Row(Modifier.weight(1f).onSizeChanged { viewW = it.width }.horizontalScroll(scroll), horizontalArrangement = Arrangement.spacedBy(gap)) {
        options.forEachIndexed { i, opt -> Option(kb, opt, opt, i == kb.popupIndex, Modifier.size(Board.BAR), 20) }
    }
    CloseOptions(kb)
}

@Composable
private fun Option(kb: KeyboardController, opt: String, shown: String, lit: Boolean, inner: Modifier, sp: Int) {
    val g = LocalGlass.current
    Box(
        Modifier.height(Board.BAR).clip(Board.KEY_SHAPE).background(if (lit) g.accentFill() else androidx.compose.ui.graphics.SolidColor(g.fillChip))
            .pointerInput(opt) { detectTapGestures { kb.choosePopup(opt) } }.then(inner),
        contentAlignment = Alignment.Center,
    ) { UserText(shown, color = if (lit) g.onAccent else g.textPrimary, fontSize = sp.sp, maxLines = 1) }
}

@Composable
private fun CloseOptions(kb: KeyboardController) =
    RoundKey("Close", { kb.choosePopup(null) }, lit = false) { BarIcon(Icons.Rounded.Close, it) }

/**
 * The overlay's preview of the field: its text around the cursor, or the placeholder. Build 18 (KB2): the placeholder
 * fits ("Types into the top screen" was cut to "Types into the top" beside the button badges) and a long text keeps its
 * end and the cursor in sight — the start is cut instead of the cursor.
 */
@Composable
private fun PreviewLine(preview: Preview, composing: String = "") {
    val g = LocalGlass.current
    if (preview.before.isEmpty() && preview.after.isEmpty() && composing.isEmpty()) {
        Text(KeyboardWords.TYPE_HERE, color = g.textTertiary, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        return
    }
    val shownAfter = if (preview.after.length > 24) preview.after.take(24) + "…" else preview.after
    // b3za (KBD-072): a "…" is drawn before the text when it is wider than its room (measured, not counted: a 34-letter rule
    // put the "…" inside the part clipped away, about 16 letters fit), so a cut start always shows
    var boxW by remember { mutableIntStateOf(0) }
    var textW by remember { mutableIntStateOf(0) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (PreviewRules.cut(textW, boxW)) UserText("…", color = g.textSecondary, fontSize = 17.sp, maxLines = 1, softWrap = false)
        // the text before the cursor ends at the cursor: wider than its room, it is cut on the left. Step K: what is being
        // composed (not in the field yet) is drawn at the cursor, underlined, as phones draw it in the field
        Box(Modifier.weight(1f, fill = false).clipToBounds().onSizeChanged { boxW = it.width }, contentAlignment = Alignment.CenterEnd) {
            UserText(composedLine(preview.before, composing, g.accent),
                Modifier.wrapContentWidth(Alignment.End, unbounded = true).onSizeChanged { textW = it.width },
                color = g.textPrimary, fontSize = 17.sp, maxLines = 1, softWrap = false)
        }
        Box(Modifier.padding(horizontal = 1.dp).size(2.dp, 20.dp).background(Color(app.wayfinder.ui.IisuLook.SLIDER)))
        UserText(shownAfter, Modifier.widthIn(max = 72.dp), color = g.textSecondary, fontSize = 17.sp, maxLines = 1,
            softWrap = false, overflow = TextOverflow.Ellipsis)
    }
}

/** b3za (seeth rule): the overlay's preview well: its usual fill, or with see-through keys the board's colour, opaque. */
internal fun previewBacking(g: app.wayfinder.ui.GlassColors): Color =
    if (g.surfaces.clear > 0f) g.surfaces.surfaceSolid.copy(alpha = 1f) else g.fillWell

/** b3za (KBD-072): the preview's text before the cursor, measured: wider ([textW]) than its box ([boxW]) = cut on the left. */
internal object PreviewRules {
    fun cut(textW: Int, boxW: Int): Boolean = boxW > 0 && textW > boxW
}

/** Step K: the text before the cursor, then what is being composed, underlined (in [mark]'s colour). */
private fun composedLine(before: String, composing: String, mark: Color): androidx.compose.ui.text.AnnotatedString =
    androidx.compose.ui.text.buildAnnotatedString {
        append(before)
        if (composing.isNotEmpty()) {
            pushStyle(androidx.compose.ui.text.SpanStyle(color = mark, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline))
            append(composing)
            pop()
        }
    }

/** 1.5-beta3 (step K): the candidates row while composing, as the long-press options row draws its boxes
 *  (the lit one in the accent and scrolled into sight, a tap puts one in). First box: what is being composed (put in as
 *  typed); then what it can become. With the number row on, 1 to 9 on the first nine (its keys pick them). The
 *  controller's ring is on the lit box while the row itself is lit (Up from the top key row, [KeyboardController.CANDS]). */
@Composable
private fun CandidateRow(kb: KeyboardController, modifier: Modifier) {
    val state = androidx.compose.foundation.lazy.rememberLazyListState()
    val cands = kb.cands
    val lit = kb.candIndex
    val ringed = kb.focus?.first == KeyboardController.CANDS
    val numbers = kb.numberRowShown()
    androidx.compose.runtime.LaunchedEffect(lit, cands) {
        val item = lit + 1                                             // item 0 is the composing box
        val info = state.layoutInfo
        val v = info.visibleItemsInfo.firstOrNull { it.index == item }
        val whole = v != null && v.offset >= info.viewportStartOffset && v.offset + v.size <= info.viewportEndOffset
        if (!whole) state.animateScrollToItem(item)
    }
    androidx.compose.foundation.lazy.LazyRow(modifier, state = state, horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        item { CandBox(kb, -1, kb.composing, lit == -1, ringed && lit == -1, null, typed = true) }
        items(cands.size) { i ->
            CandBox(kb, i, cands[i].text, lit == i, ringed && lit == i, if (numbers && i < 9) "${i + 1}" else null, typed = false)
        }
    }
}

/** One box of [CandidateRow]: [i] = its candidate (-1 = the composing box, [typed]: drawn underlined). A function of its own:
 *  one more lambda level in the row risks the Compose compiler's StackOverflow (see [KeyboardControlsLegend]). */
@Composable
private fun CandBox(kb: KeyboardController, i: Int, text: String, lit: Boolean, ring: Boolean, number: String?, typed: Boolean) {
    val g = LocalGlass.current
    val shape = Board.KEY_SHAPE
    Box(
        Modifier.height(34.dp).widthIn(min = 36.dp).clip(shape)
            .background(if (lit) g.accent else g.fillChip)
            .keyRing(g, shape, ring)
            .pointerInput(i, text) { detectTapGestures { kb.tapCand(i) } }
            .semantics { contentDescription = text }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        UserText(text, color = if (lit) g.onAccent else g.textPrimary, fontSize = 18.sp, maxLines = 1,
            textDecoration = if (typed) androidx.compose.ui.text.style.TextDecoration.Underline else null)
        if (number != null) Text(number, color = if (lit) g.onAccent else g.textTertiary, fontSize = 9.sp,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 2.dp))
    }
}

/** 1.5-beta4 (swipe typing, H14 iii): the glided word (lit) and the other words it could be, as the candidates row draws its
 *  boxes; a tap on another puts it in place of the glided word ([KeyboardController.tapGlideAlt]). */
@Composable
private fun GlideRow(kb: KeyboardController, modifier: Modifier) {
    Row(modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        GlideBox(kb, -1, kb.glidedWord.orEmpty())
        kb.glideAlts.forEachIndexed { i, w -> GlideBox(kb, i, w) }
    }
}

/** iiSU fork (DESIGN.md, Keyboard): the words that finish the one being typed, three places of one width; a glide's words
 *  take the row while they show. */
@Composable
private fun WordRow(kb: KeyboardController, modifier: Modifier) {
    if (kb.glidedWord != null && kb.glideAlts.isNotEmpty()) { GlideRow(kb, modifier); return }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(Board.GAP)) {
        for (i in 0 until WordGuess.MAX) if (i < kb.guesses.size) GuessBox(kb, i, Modifier.weight(1f).fillMaxHeight()) else Spacer(Modifier.weight(1f))
    }
}

/** One word of [KeyboardController.guesses]: the one Space puts in is in colour; the controller's one, with the ring, while it
 *  is on the row. The word as typed is between quotes. */
@Composable
private fun GuessBox(kb: KeyboardController, i: Int, modifier: Modifier) {
    val g = LocalGlass.current
    val word = kb.guesses.getOrNull(i) ?: return
    val onRow = kb.focus?.first == KeyboardController.CANDS
    val lit = i == if (onRow) kb.guessIndex else kb.guessFix
    val shown = if (!kb.guessTyped || i > 0) word else if (kb.layout.locale.language == "fr") "« $word »" else "“$word”"
    Box(
        modifier.clip(Board.KEY_SHAPE).background(if (lit) g.accentFill() else androidx.compose.ui.graphics.SolidColor(g.fillWell))
            .then(if (lit && onRow) Modifier.litRing(g, g.focusRing, Board.KEY_SHAPE) else Modifier)
            .pointerInput(i) { detectTapGestures { kb.tapGuess(i) } }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { UserText(shown, color = if (lit) g.onAccent else g.textPrimary, fontSize = 17.sp, maxLines = 1) }
}

/** One box of [GlideRow]: [i] = its word in [KeyboardController.glideAlts] (-1 = the glided word, lit). A function of its
 *  own (the Compose compiler's StackOverflow on nested lambdas). */
@Composable
private fun GlideBox(kb: KeyboardController, i: Int, text: String) {
    val g = LocalGlass.current
    val shape = Board.KEY_SHAPE
    val lit = i < 0
    Box(
        Modifier.height(34.dp).widthIn(min = 36.dp).clip(shape)
            .background(if (lit) g.accentFill() else androidx.compose.ui.graphics.SolidColor(g.fillChip))
            .pointerInput(i, text) { detectTapGestures { kb.tapGlideAlt(i) } }
            .semantics { contentDescription = text }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { UserText(text, color = if (lit) g.onAccent else g.textPrimary, fontSize = 18.sp, maxLines = 1) }
}

@Composable
private fun KeyCap(kb: KeyboardController, key: KeySpec, row: Int, col: Int, board: GlideBoard?, focused: Boolean, face: PaddingValues,
                   optionsRtl: Boolean, modifier: Modifier) {
    val g = LocalGlass.current
    val view = LocalView.current
    var held by remember { mutableStateOf(false) }
    val meant by remember(row, col) { androidx.compose.runtime.derivedStateOf { (row to col) in kb.down } }
    val pressed = held || meant
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val lift by animateFloatAsState(if (pressed) 1f else 0f, label = "press")
    val shiftOn = key.kind == KeyKind.SHIFT && kb.shiftOn()                       // 1.5-beta2 (Q2): L2 held too
    val rtl = optionsRtl                                                    // fix round b4i: the options row's way
    val shape = Board.KEY_SHAPE
    val fill = if (key.kind == KeyKind.ENTER) g.enterFill else if (shiftOn) g.accentFill()
        else if (key.opens(kb.emojiGroup)) androidx.compose.ui.graphics.SolidColor(g.fillChip) else g.keyFill(key.kind.functional)
    val tap: () -> Unit = {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        kb.press(key)
    }
    // 1.5-beta2 (no dead space): the outer box is the touch area (the key's share of the gaps), the inner one the face
    Box(
        modifier
            .pointerInput(key, kb.page, kb.layoutIndex, row, col, rtl, board) {
                if (key.kind == KeyKind.BACKSPACE) {
                    // Hold to repeat.
                    awaitEachGesture {
                        awaitFirstDown()
                        held = true; tap()
                        // 1.5-beta2 (GitHub #129, review): a repeat only once the field has had the last one (repeatReady),
                        // at the field's speed: a slow field doesn't pile up deletes that go on after the key is let go
                        val repeat = scope.launch { delay(420); while (true) { if (kb.repeatReady()) kb.press(key); delay(55) } }
                        // finally: a page / layout change mid-hold cancels this gesture — the repeat
                        // kept deleting every 55 ms (review 2026-09-25)
                        try { waitForUpOrCancellation() } finally { repeat.cancel(); held = false }
                    }
                } else if (key.kind == KeyKind.SPACE) {
                    // 1.3 (Reddit): hold Space and slide = move the text cursor, like Gboard. A tap types a
                    // space; a long press without sliding still switches the language.
                    val step = 14.dp.toPx()
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        held = true
                        var moved = 0; var sliding = false; var longDone = false
                        val t0 = down.uptimeMillis
                        try {
                            while (true) {
                                val ev = awaitPointerEvent()
                                val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!c.pressed) break
                                val dx = c.position.x - down.position.x
                                if (!sliding && kotlin.math.abs(dx) > step) sliding = true
                                if (sliding) {
                                    val want = (dx / step).toInt()
                                    if (want != moved) { kb.slideCursor(want - moved); moved = want }
                                    c.consume()
                                } else if (!longDone && c.uptimeMillis - t0 > 500) {
                                    longDone = true
                                    if (kb.openPopup(key)) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) else kb.nextLayout()
                                }
                            }
                        } finally { held = false }
                        if (!sliding && !longDone) tap()
                    }
                } else if (key.kind == KeyKind.CHAR) {
                    // 1.5-beta2 (Q6, GitHub D#127): hold a key and let go = its first option (the top row's digit, else the
                    // hint drawn on it); slide sideways while holding to light another (the options run along the top bar).
                    // A tap types the key as before; held, a key with no options types nothing, as before. The options were
                    // picked by a second tap: a slide now (the bar's boxes still take a tap if the hold was cut short). The
                    // controller's hold A, then A, is unchanged (KeyboardController.controllerLongPress).
                    val step = 28.dp.toPx()
                    val at = board?.keys?.indexOf(key.text) ?: -1
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        // near an edge, the letter meant may be the next key's ([KeyAim])
                        val aim = if (at < 0) null else kb.aim(board!!, board.x(at, down.position.x / density), board.y(at, down.position.y / density))
                        val place = if (aim != null) aim.row to aim.col else row to col
                        kb.down += place
                        try {
                            var gone = false
                            val up = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                waitForUpOrCancellation().also { if (it == null) gone = true }
                            }
                            if (up != null) {
                                up.consume()
                                if (aim == null) tap() else { view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); kb.tap(aim) }
                                return@awaitEachGesture
                            }
                            if (gone || !kb.openPopup(aim?.key ?: key, place.first, place.second)) return@awaitEachGesture
                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            val count = kb.popup?.second?.size ?: 0
                            while (true) {
                                val ev = awaitPointerEvent()
                                val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!c.pressed) { c.consume(); kb.chooseLit(); break }
                                val want = KeyboardRules.slidePick(c.position.x - down.position.x, step, count, rtl)
                                if (want != kb.popupIndex) kb.movePopup(want - kb.popupIndex)
                                c.consume()
                            }
                        } finally { kb.down -= place }
                    }
                } else detectTapGestures(
                    onPress = { held = true; tryAwaitRelease(); held = false },
                    onLongPress = {
                        if (kb.openPopup(key, row, col)) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        else if (key.kind == KeyKind.SPACE) kb.nextLayout()
                    },
                    onTap = { tap() },
                )
            },
    ) { Box(
        Modifier
            .fillMaxSize()
            .padding(face)                         // its share of the old gaps and margins ([KeyRows])
            .graphicsLayer { val s = 1f + 0.06f * lift; scaleX = s; scaleY = s }
            .keyDrop(g, shape)
            .clip(shape)
            .background(fill, shape)
            .then(if (pressed) Modifier.background(g.pressVeil, shape) else Modifier)
            .glassBevel(g, shape)
            .keyRing(g, shape, focused),
        contentAlignment = Alignment.Center,
    ) {
        val fg = if (key.kind == KeyKind.ENTER) g.onEnter else if (shiftOn) g.onAccent else if (key.kind.functional) g.textSecondary else g.textPrimary
        // With the controller in use, each special key shows the button that does it.
        // 1.5.1 (kb, device pass 2026-12-13): a copied text lit, X deletes it: its × keeps X's badge, Backspace's goes (one X)
        val badge = if (kb.padActive) padButtonFor(key.kind, litRow = kb.focus?.first == row, xOnClip = key.kind == KeyKind.BACKSPACE && kb.xOnClip())
            ?.let { app.wayfinder.ButtonEngine.menuSwap(it) } else null
        // a word is as wide as its key: down a little, out of the badge's way
        val word = key.kind == KeyKind.TO_SYMBOLS || key.kind == KeyKind.TO_LETTERS
        Box(Modifier.padding(top = if (badge != null && word) 9.dp else 0.dp)) {
            KeyMark(key, if (key.kind == KeyKind.EMOJI_NEXT) EMOJI_GROUPS[(kb.emojiGroup + 1) % EMOJI_GROUPS.size].first else kb.display(key), fg,
                space = kb.layout.name, enter = kb.enterAction, locked = kb.shift == Shift.LOCKED)
        }
        // The hint: what a long-press offers first (the number row's mark, the language's own first accent).
        kb.hint(key, row, col)?.let { hint ->
            UserText(hint, color = g.textTertiary, fontSize = 11.sp, modifier = Modifier.align(Alignment.TopEnd).padding(top = 1.dp, end = 6.dp))
        }
        if (badge != null) Box(Modifier.align(Alignment.TopStart).padding(3.dp)) { ButtonGlyph(badge, size = 14.dp) }
    } }
}

/** 1.5.1 (kb): [litRow] = the key's row is lit: the clipboard page's × shows X on that row only (X deletes the lit text).
 *  1.5.1 (kb, device pass 2026-12-13): [xOnClip] = X deletes the lit copied text now ([KeyboardController.xOnClip]): the
 *  Backspace key shows no X then (it showed two X badges); on the bottom row X is Backspace and its badge shows. */
private fun padButtonFor(kind: KeyKind, litRow: Boolean = false, xOnClip: Boolean = false): ThorButton? = when (kind) {
    KeyKind.CLIP_DELETE -> if (litRow) ThorButton.X else null
    KeyKind.BACKSPACE -> if (xOnClip) null else ThorButton.X
    KeyKind.SPACE -> ThorButton.Y
    KeyKind.SHIFT -> ThorButton.L2
    KeyKind.ENTER -> ThorButton.START
    KeyKind.GLOBE -> ThorButton.SELECT
    KeyKind.TO_SYMBOLS, KeyKind.TO_LETTERS -> ThorButton.R2
    else -> null
}

/** One legend line. (A concrete type on purpose: a list of nested generic pairs made the
 *  Kotlin compiler's type inference explode — builds hung for minutes.) */
private class LegendItem(val buttons: List<ThorButton>, val text: String)

private fun legend(composing: Boolean, spaceConverts: Boolean, candidates: Boolean = true, clipPage: Boolean = false): List<LegendItem> = listOf(
    LegendItem(listOf(ThorButton.L3), if (KeyboardSettings.dpadKeys) "Left stick: move the text cursor · click it: this help"
        else "Left stick: pick a key · click it: this help"),
    LegendItem(listOf(ThorButton.A), "Type the key · hold for accents"),
    LegendItem(listOf(ThorButton.LEFT, ThorButton.RIGHT), if (KeyboardSettings.dpadKeys) "D-pad: pick a key" else "D-pad: move the text cursor"),
    LegendItem(listOf(ThorButton.B), "Close the keyboard (Back too)"),
    LegendItem(listOf(ThorButton.X), if (clipPage) KeyboardWords.CLIP_DELETE else "Delete"),     // 1.5.1 (kb): the clipboard page's X
    LegendItem(listOf(ThorButton.Y), "Space"),
    LegendItem(listOf(ThorButton.L2), "Shift (hold for capitals, twice: caps lock)"),      // 1.5-beta2 (Q2)
    LegendItem(listOf(ThorButton.R2), "Symbols ↔ letters"),
    LegendItem(listOf(ThorButton.L1, ThorButton.R1), "Jump a word left / right"),
    LegendItem(listOf(ThorButton.START), "Enter"),
    LegendItem(listOf(ThorButton.SELECT), "Next language"),
) + (if (!composing) emptyList() else listOf(composingLine(spaceConverts, candidates)))

/** 1.5-beta3 (step K): the legend's line while composing. Japanese: Y converts and steps, Start puts the lit
 *  one in; Chinese: Y puts the lit one in. 1.5-beta4 (Korean, no candidates): X takes back one part of the syllable. */
private fun composingLine(spaceConverts: Boolean, candidates: Boolean = true): LegendItem =
    if (!candidates) LegendItem(listOf(ThorButton.X), "Delete one part of the syllable")
    else if (spaceConverts) LegendItem(listOf(ThorButton.L1, ThorButton.R1),
        "Choose a word (${app.wayfinder.Say.menu(ThorButton.Y)} too) · ${app.wayfinder.Say.menu(ThorButton.START)}: put it in")
    else LegendItem(listOf(ThorButton.L1, ThorButton.R1), "Choose a word · ${app.wayfinder.Say.menu(ThorButton.Y)}: put it in")

/**
 * Every controller control of the keyboard, with the real button glyphs. Shared with
 * the Hub. Kept flat on purpose: nested forEach → Row → forEach lambdas here sent the
 * Compose compiler's target inference into a StackOverflow (builds "hung" for minutes).
 */
@Composable
fun KeyboardControlsLegend(modifier: Modifier = Modifier, composing: Boolean = false, spaceConverts: Boolean = false,
                           candidates: Boolean = true, clipPage: Boolean = false) {
    val items = legend(composing, spaceConverts, candidates, clipPage)               // step K: one more line while composing; 1.5.1 (kb): X
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        LegendColumn(items.subList(0, 6), Modifier.weight(1f).fillMaxHeight())
        LegendColumn(items.subList(6, items.size), Modifier.weight(1f).fillMaxHeight())
    }
}

@Composable
private fun LegendColumn(items: List<LegendItem>, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.SpaceEvenly) {
        for (item in items) LegendLine(item)
    }
}

@Composable
private fun LegendLine(item: LegendItem) {
    val g = LocalGlass.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (b in item.buttons) ButtonGlyph(app.wayfinder.ButtonEngine.menuSwap(b), size = 24.dp)
        Text(item.text, color = g.textPrimary, fontSize = 14.sp, maxLines = 2)
    }
}
