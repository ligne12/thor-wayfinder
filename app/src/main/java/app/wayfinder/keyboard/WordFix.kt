package app.wayfinder.keyboard

import java.util.Locale
import kotlin.math.ln

/** [typed] at the end of the text became, or will become, [word] ([WordFix]). */
data class FixedWord(val typed: String, val word: String)

/**
 * iiSU fork (DESIGN.md, Keyboard): the word just typed, put right when a space or a punctuation mark ends it: a letter hit
 * beside the one meant, one missing, one too many, two swapped; its accents and apostrophes put back. From the lists swipe
 * typing reads. A word one of the languages in use knows is left alone (but for its accents: "ca" is "ça"); so are
 * abbreviations ("tjrs"), names (a capital inside a sentence), addresses, and the words the user kept. Pure (WordFixTest).
 */
internal object WordFix {
    /** What ends a word: the correction goes in before it. */
    const val ENDS = " .,!?;:…)»\""
    private const val JOINS = "'’-"
    private const val OPENS = "([{«“\"'’-—"
    private const val VOWELS = "aeiouyаеёиоуыэюяіїєαεηιουω"

    /** What each slip costs, next to ln(how rare the word is). A letter hit beside the one meant costs its distance, [BESIDE]
     *  at most, [FAR] when it isn't a neighbour. */
    private const val BESIDE = 4.5f
    private const val FAR = 8f
    private const val MISSING = 6f
    private const val EXTRA = 7f
    private const val DOUBLED = 3f
    private const val SWAPPED = 5f
    private const val JOIN = 1.5f
    private const val ACCENT = 0.3f
    private const val WRONG_ACCENT = 3f
    /** "opte" and "opté", "sante" and "santé": an accent on the last letter makes another word more often than one inside. */
    private const val LAST_ACCENT = 3f
    /** No vowel typed ("stp", "tjrs"): an abbreviation, unless the finger was nearly on the other letter. */
    private const val NEARLY = 2.5f
    /** A word is put right when the slips and the rarity stay under this: less for a short word, close to many others. */
    private fun limit(letters: Int) = when { letters <= 2 -> 8f; letters == 3 -> 8.5f; letters == 4 -> 11.5f; letters == 5 -> 13f; else -> 13.5f }
    /** A plain word that exists ("ca", "jai" in subtitles) is another one's mistake when that one is this many times more used. */
    private const val ACCENT_RATIO = 8
    private const val JOIN_RATIO = 30

    /** The correction of the word at the end of [before]; null = none. [lists]: the layout's; [others]: the other languages in
     *  use; [taps]: where the finger was for the last letters ([KeyAim.Tap]). */
    fun of(before: String, layout: KbLayout, lists: List<WordList>, others: List<WordList>, taps: List<KeyAim.Tap>): FixedWord? {
        val typed = WordGuess.typed(before)
        if (typed.isEmpty()) return null
        val ahead = before.dropLast(typed.length)
        if (ahead.lastOrNull()?.let { !it.isWhitespace() && it !in OPENS } == true) return null       // "name@gmai", "v2b"
        if (typed.drop(1).any { it.isUpperCase() }) return null                                      // "PC", "iiSU"
        val name = typed[0].isUpperCase() && ahead.trimEnd().let { it.isNotEmpty() && !KeyboardRules.sentenceEnd(it) && '\n' !in ahead.takeLastWhile { c -> c.isWhitespace() } }
        val word = find(typed, layout, lists, others, taps, name) ?: run {
            // "d'ecole", "dis-mou": the lists have few words with what comes before them
            val cut = typed.indexOfLast { it in JOINS } + 1
            if (cut !in 1 until typed.length) null
            else find(typed.substring(cut), layout, lists, others, taps, name)?.let { typed.substring(0, cut) + it }
        }
        return word?.takeIf { it != typed }?.let { FixedWord(typed, it) }
    }

    private fun find(typed: String, layout: KbLayout, lists: List<WordList>, others: List<WordList>, taps: List<KeyAim.Tap>, name: Boolean): String? {
        val locale: Locale = layout.locale
        val t = typed.lowercase(locale).replace('’', '\'')
        val known = (lists + others).mapNotNull { l -> l.rankOf(t).takeIf { it >= 0 } }.minOrNull()
        val accentsOnly = known != null || name || t.length == 1
        val most = if (t.none { WordList.plain(it) in VOWELS }) NEARLY else Float.MAX_VALUE
        val slips = Slips(t, layout, taps.takeLast(t.length).takeIf { s -> s.size == t.length && s.indices.all { s[it].letter.lowercaseChar() == typed[it].lowercaseChar() } })
        var best: String? = null
        var least = if (accentsOnly) Float.MAX_VALUE else limit(t.length)
        for (l in lists) for (r in 0 until l.size) {
            val rare = ln(r + 2.7f)
            if (rare >= least) break                                                                 // the list goes from common to rare
            if (l.isOffensive(r)) continue
            if (accentsOnly) {
                val ratio = slips.same(l, r)
                if (ratio == 0 || (known != null && known + 1 <= ratio * (r + 1))) continue
                best = l.word(r); least = rare
            } else {
                val slip = slips.cost(l, r, minOf(most, least - rare))
                val cost = slip + rare
                if (slip <= most && cost < least) { least = cost; best = l.word(r) }
            }
        }
        return best?.takeIf { it != t }?.let { KeyboardRules.cased(it, KeyboardRules.glideCase(typed[0].isUpperCase(), locked = false), locale) }
    }

    /** How far the words are from the letters typed, [t]. */
    private class Slips(private val t: String, layout: KbLayout, taps: List<KeyAim.Tap>?) {
        private val keys = KeyAim.keys(layout)
        private val on = IntArray(t.length) { keys[t[it]] ?: -1 }
        /** [i]th letter typed → what each key costs in its place. */
        private val beside: Array<FloatArray>
        private var above = FloatArray(0); private var row = FloatArray(0); private var older = FloatArray(0)

        init {
            // the keys' middles, in key sizes: the third row starts one key and a half in (Shift), as KeyGeometry draws it
            val x = ArrayList<Float>(); val y = ArrayList<Float>()
            layout.rows.forEachIndexed { r, keys ->
                val side = if (r == 2) 1.5f else 0f
                val w = 10f / (keys.size + 2 * side)
                keys.indices.forEach { x += (side + it + 0.5f) * w; y += r.toFloat() }
            }
            beside = Array(t.length) { i ->
                val k = on[i]
                val dx = taps?.get(i)?.dx ?: 0f; val dy = taps?.get(i)?.dy ?: 0f
                // how much further the finger was from that key than from the one it typed
                FloatArray(x.size) { c ->
                    if (k < 0) FAR else {
                        val ax = x[k] - x[c]; val ay = y[k] - y[c]
                        val further = (ax + dx) * (ax + dx) + (ay + dy) * (ay + dy) - dx * dx - dy * dy
                        (further / (2 * KeyAim.SPREAD * KeyAim.SPREAD)).coerceIn(0f, if (ax * ax + ay * ay < 2.6f) BESIDE else FAR)
                    }
                }
            }
        }

        /** Word [r] is [t] with accents, apostrophes or hyphens put in: how many times more used it must be than [t]; 0 = it isn't. */
        fun same(l: WordList, r: Int): Int {
            var i = 0; var joins = false
            for (k in 0 until l.length(r)) {
                val c = l.at(r, k)
                if (i < t.length && (c == t[i] || WordList.plain(c) == t[i])) i++ else if (c in JOINS) joins = true else return 0
            }
            return if (i < t.length || t.isEmpty()) 0 else if (joins) JOIN_RATIO else ACCENT_RATIO
        }

        private fun swap(i: Int, c: Char): Float = when {
            c == t[i] -> 0f
            WordList.plain(c) == t[i] -> if (i == t.lastIndex) LAST_ACCENT else ACCENT
            // an accent typed is meant: another one may take its place, a plain letter doesn't
            WordList.plain(c) == WordList.plain(t[i]) -> if (WordList.plain(c) == c) FAR else WRONG_ACCENT
            else -> keys[c]?.let { beside[i][it] } ?: FAR
        }

        /** The slips from word [r] to [t]; anything over [most] is as good as [Float.MAX_VALUE]. */
        fun cost(l: WordList, r: Int, most: Float): Float {
            val n = l.length(r); val m = t.length
            var joins = 0
            for (k in 0 until n) if (l.at(r, k) in JOINS) joins++
            if (n - joins > m + 1 || n < m - 1) return Float.MAX_VALUE
            if (row.size < m + 1) { row = FloatArray(m + 1); above = FloatArray(m + 1); older = FloatArray(m + 1) }
            // above[i]: the word's first letters against the first i typed
            above[0] = 0f
            for (i in 1..m) above[i] = above[i - 1] + extra(i - 1)
            for (k in 1..n) {
                val c = l.at(r, k - 1)
                val skip = if (c in JOINS) JOIN else if (k > 1 && l.at(r, k - 2) == c) DOUBLED else MISSING
                row[0] = above[0] + skip
                var low = row[0]
                for (i in 1..m) {
                    var v = minOf(above[i - 1] + swap(i - 1, c), above[i] + skip, row[i - 1] + extra(i - 1))
                    if (k > 1 && i > 1 && c == t[i - 2] && l.at(r, k - 2) == t[i - 1] && c != t[i - 1]) v = minOf(v, older[i - 2] + SWAPPED)
                    row[i] = v
                    if (v < low) low = v
                }
                if (low > most) return Float.MAX_VALUE
                val o = older; older = above; above = row; row = o
            }
            return above[m]
        }

        /** Letter [i] typed for nothing. First or last, only a doubled one: "bonj" is a word not finished, not "bon"; "jsuis" and
         *  "kde" are typed on purpose. */
        private fun extra(i: Int): Float = if (i > 0 && t[i] == t[i - 1]) DOUBLED else if (i == 0 || i == t.lastIndex) FAR * 2 else EXTRA
    }
}
