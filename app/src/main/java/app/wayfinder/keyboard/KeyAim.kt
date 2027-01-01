package app.wayfinder.keyboard

import kotlin.math.abs
import kotlin.math.ln

/**
 * iiSU fork (DESIGN.md, Keyboard): the letter a finger meant, when it comes down near the edge of a key: the letters that
 * often follow what is typed reach a little further, the others a little less. Nothing shows. The middle of a key always
 * types its own letter, so any word can still be typed. Pure (KeyAimTest).
 */
internal object KeyAim {
    /** A finger's spread around the middle of the key it means, in key sizes (about 1.6 mm on the Thor's bottom screen). */
    const val SPREAD = 0.22f
    /** The middle of a key (half its width and height): its own letter, whatever is typed. */
    private const val OWN = 0.5f
    /** How far a key may reach, in half key sizes from its middle. */
    private const val REACH = 1.6f
    /** The share left to the letters the lists don't expect: names, other languages. */
    private const val ANY = 0.05f

    /** A letter that went in: where the finger was, from the middle of its key, in key sizes (0, 0: the controller). */
    class Tap(val letter: Char, val dx: Float, val dy: Float)

    /** How often each letter of [layout] (its rows, flattened) follows [typed] in [lists]; null = no word starts so. */
    fun next(typed: String, layout: KbLayout, lists: List<WordList>): FloatArray? {
        val start = typed.lowercase(layout.locale).replace('’', '\'')
        val keys = keys(layout)
        val out = FloatArray(layout.rows.sumOf { it.size })
        for (l in lists) for (r in l.startingWith(start)) if (l.length(r) > start.length) keys[l.at(r, start.length)]?.let { out[it] += 1f / (r + 3) }
        return out.takeIf { o -> o.any { it > 0f } }
    }

    /** Each letter's key (its place in the layout's rows, flattened); an accented letter with no key of its own is on its plain one. */
    fun keys(layout: KbLayout): Map<Char, Int> {
        val own = HashMap<Char, Int>()
        layout.rows.flatten().forEachIndexed { i, t -> t.singleOrNull()?.let { own.putIfAbsent(it, i) } }
        return object : AbstractMap<Char, Int>() {
            override val entries get() = own.entries
            override fun get(key: Char): Int? = own[key] ?: own[WordList.plain(key)]
        }
    }

    /** The key of [board] meant by a finger down at ([x], [y]) dp, with [next] ([next]'s answer for what is typed). -1: no letter there. */
    fun key(board: GlideBoard, x: Float, y: Float, next: FloatArray?): Int {
        val on = board.keyAt(x, y)
        if (on < 0 || next == null || next.size != board.keys.size) return on
        fun far(i: Int) = maxOf(abs(x / board.keyW - board.cx(i)), abs(y / board.keyH - board.cy(i))) * 2
        if (far(on) < OWN) return on
        val sum = next.sum()
        return board.keys.indices.filter { it == on || far(it) < REACH }.minByOrNull { i ->
            val dx = x / board.keyW - board.cx(i); val dy = y / board.keyH - board.cy(i)
            (dx * dx + dy * dy) / (2 * SPREAD * SPREAD) - ln((1 - ANY) * next[i] / sum + ANY / next.size)
        } ?: on
    }
}
