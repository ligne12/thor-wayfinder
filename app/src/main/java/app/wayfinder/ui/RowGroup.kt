package app.wayfinder.ui

import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measured
import androidx.compose.ui.layout.ParentDataModifier
import androidx.compose.ui.layout.VerticalAlignmentLine
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/*
 * iiSU fork: iiSU's settings list. Rows that follow each other are one card with a hairline between them; a title, a chart or a
 * notice between two rows ends the card. A page writes its rows as before ([GlassListRow], [GlassSwitchRow], a setting card):
 * [RowsColumn] joins them, and anywhere else (a popup, a grid) each stays a card of its own.
 */

/** A row's place in its card, set by the [RowsColumn] it sits in directly; elsewhere it keeps its own card. [inList]: a list that
 *  scrolls lays its rows out one by one, so it says each one's place and the row draws its own slice of the card. */
class RowSlot(internal val inList: RowGroups.Place? = null) : ParentDataModifier {
    internal var place by mutableStateOf(inList)
    // a width asked of a Row (weight) stays: there it is no row of a list
    override fun Density.modifyParentData(parentData: Any?): Any = parentData ?: this@RowSlot

    /** The row's outline now: round only where its card is. */
    fun shape(radius: Dp): Shape = object : Shape {
        override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
            val top = if (place?.first != false) radius else 0.dp
            val bottom = if (place?.last != false) radius else 0.dp
            return RoundedCornerShape(top, top, bottom, bottom).createOutline(size, layoutDirection, density)
        }
    }
}

/** A row's face: its hairline in a joined card (the column draws the card), else a card of its own. */
internal fun Modifier.rowSurface(g: GlassColors, slot: RowSlot, radius: Dp): Modifier = drawWithCache {
    val place = slot.place
    val own = if (place == null) card(g, RoundedCornerShape(radius), size) else null
    val line = 1.dp.toPx()
    // a slice: the card goes on past the row where another follows, and only the row's height of it shows
    val more = 2 * radius.toPx(); val around = 12.dp.toPx()
    val over = if (slot.inList?.first == false) more else 0f; val under = if (slot.inList?.last == false) more else 0f
    val slice = if (slot.inList != null) card(g, RoundedCornerShape(radius), Size(size.width, over + size.height + under), flat = true) else null
    onDrawBehind {
        if (slice != null) clipRect(-around, if (over > 0f) 0f else -around, size.width + around, size.height + if (under > 0f) 0f else around) { translate(0f, -over) { slice() } }
        if (own != null) own()
        else if (place?.first == false) drawRect(g.line, Offset.Zero, Size(size.width, line))
    }
}

/** The focus look of a whole row in its card while [on]: for a row whose focus is in its value ([Choice]). */
internal fun Modifier.rowTint(g: GlassColors, slot: RowSlot, radius: Dp, on: () -> Boolean): Modifier = drawBehind {
    if (on()) drawOutline(slot.shape(radius).createOutline(size, layoutDirection, this), focusTint(g.dark))
}

/** iiSU fork: the hairline before a part of a card, its first but ([RowGroups.Place]). */
internal fun Modifier.partLine(g: GlassColors, place: RowGroups.Place?): Modifier =
    if (place?.first != false) this else drawWithContent { drawContent(); drawRect(g.line, size = Size(1.dp.toPx(), size.height)) }

/** Tiles side by side in one card ([IisuToggleTile]'s place), its corners [radius]. */
@Composable
fun IisuTileRow(count: Int, modifier: Modifier = Modifier, radius: Dp = Radii.Card, tile: @Composable RowScope.(i: Int, place: RowGroups.Place) -> Unit) {
    Row(modifier.fillMaxWidth().glassSurface(LocalGlass.current, RoundedCornerShape(radius))) {
        repeat(count) { i -> tile(i, RowGroups.Place(first = i == 0, last = i == count - 1)) }
    }
}

/** A page's column: [gap] between its parts, none between rows ([RowSlot]), whose card it draws. */
@Composable
fun RowsColumn(modifier: Modifier = Modifier, gap: Dp = 10.dp, content: @Composable ColumnScope.() -> Unit) {
    val g = LocalGlass.current
    var cards by remember { mutableStateOf(emptyList<RowGroups.Card>()) }
    Layout({ RowsScope.content() }, modifier.drawWithCache {
        val draws = cards.map { it.top.toFloat() to card(g, RoundedCornerShape(Radii.Card), Size(size.width, (it.bottom - it.top).toFloat())) }
        onDrawBehind { for ((y, draw) in draws) translate(0f, y) { draw() } }
    }) { measurables, c ->
        val placeables = measurables.map { it.measure(c.copy(minWidth = 0, minHeight = 0)) }
        val plan = RowGroups.plan(placeables.map { it.height }, measurables.map { it.parentData is RowSlot }, gap.roundToPx())
        measurables.forEachIndexed { i, m -> (m.parentData as? RowSlot)?.place = plan.places[i] }
        cards = plan.cards
        val width = if (c.hasBoundedWidth) c.maxWidth else placeables.maxOfOrNull { it.width } ?: 0
        layout(width, plan.height.coerceAtLeast(c.minHeight)) {
            placeables.forEachIndexed { i, p ->
                p.place((measurables[i].parentData as? AlignX)?.to?.align(p.width, width, layoutDirection) ?: 0, plan.tops[i])
            }
        }
    }
}

private class AlignX(val to: Alignment.Horizontal) : ParentDataModifier {
    override fun Density.modifyParentData(parentData: Any?): Any = this@AlignX
}

/** A Column's scope for [RowsColumn]: alignments work, a weight means nothing in a page that scrolls. */
private object RowsScope : ColumnScope {
    override fun Modifier.weight(weight: Float, fill: Boolean): Modifier = this
    override fun Modifier.align(alignment: Alignment.Horizontal): Modifier = then(AlignX(alignment))
    override fun Modifier.alignBy(alignmentLine: VerticalAlignmentLine): Modifier = this
    override fun Modifier.alignBy(alignmentLineBlock: (Measured) -> Int): Modifier = this
}

/** Where a [RowsColumn] puts its parts, and the cards behind its rows. Pure (RowGroupsTest). */
object RowGroups {
    data class Place(val first: Boolean, val last: Boolean) {
        /** Side by side in a card whose corners are [radius]: round only at its ends. */
        fun shape(radius: Dp): Shape = (if (first) radius else 0.dp).let { l -> (if (last) radius else 0.dp).let { r -> RoundedCornerShape(l, r, r, l) } }
    }
    data class Card(val top: Int, val bottom: Int)
    data class Plan(val tops: List<Int>, val places: List<Place?>, val cards: List<Card>, val height: Int)

    /** [heights] from top to bottom, [rows] = which of them are rows. A part with no height takes no gap and ends no card. */
    fun plan(heights: List<Int>, rows: List<Boolean>, gap: Int): Plan {
        val shown = heights.indices.filter { heights[it] > 0 }
        fun joined(a: Int?, b: Int?) = a != null && b != null && rows[a] && rows[b]
        val tops = IntArray(heights.size)
        val places = arrayOfNulls<Place>(heights.size)
        val cards = ArrayList<Card>()
        var y = 0
        shown.forEachIndexed { n, i ->
            val before = shown.getOrNull(n - 1); val after = shown.getOrNull(n + 1)
            if (before != null && !joined(before, i)) y += gap
            tops[i] = y; y += heights[i]
            if (rows[i]) {
                val place = Place(first = !joined(before, i), last = !joined(i, after))
                places[i] = place
                if (place.first) cards += Card(tops[i], y) else cards[cards.lastIndex] = cards.last().copy(bottom = y)
            }
        }
        return Plan(tops.toList(), places.toList(), cards, y)
    }
}
