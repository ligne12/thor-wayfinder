package app.wayfinder.keyboard

import java.util.Locale

/**
 * iiSU fork (DESIGN.md, Keyboard): what the word being typed could be, from the lists swipe typing reads ([WordList]). A plain
 * letter stands for its accented ones too ("ete": été). Nothing typed is kept or learned. Pure (WordGuessTest).
 */
internal object WordGuess {
    const val MAX = 3
    private const val JOINS = "'’-"
    /** The lists come from subtitles, mistakes included ("déja"): the same letters this many times rarer than a form that has
     *  its accents is one. (Not when the common form is plain: "né" stays beside "ne".) */
    private const val MISTAKE = 30

    /** The word being typed, at the end of [before]; "" = none. */
    fun typed(before: String): String = before.takeLastWhile { it.isLetter() || it in JOINS }.trimStart { it in JOINS }

    /** The words that finish [typed], the most used first, with its capitals; [MAX] at most. */
    fun words(typed: String, lists: List<WordList>, locale: Locale): List<String> {
        if (typed.isEmpty()) return emptyList()
        // "l'eco", "là-b": few words are in the lists with what comes before them, so the end alone is looked up too
        val cut = typed.indexOfLast { it in JOINS } + 1
        val end = if (cut in 1 until typed.length) find(typed.substring(cut), lists, locale).map { typed.substring(0, cut) + it } else emptyList()
        return (find(typed, lists, locale) + end).filter { it != typed }.distinct().take(MAX)
    }

    private fun find(typed: String, lists: List<WordList>, locale: Locale): List<String> {
        val start = typed.lowercase(locale).replace('’', '\'')
        val form = KeyboardRules.glideCase(typed[0].isUpperCase(), locked = typed.count { it.isUpperCase() } > 1 && typed.none { it.isLowerCase() })
        return lists.flatMap { l ->
            val common = HashMap<String, Int>()
            l.startingWith(start).filter { r ->
                val w = l.word(r)
                val plain = w.map { WordList.plain(it) }.joinToString("")
                val best = common.getOrPut(plain) { r }
                !l.isOffensive(r) && !w.endsWith('\'') && (l.word(best) == plain || r + 1 <= MISTAKE * (best + 1))
            }.take(MAX + 1).map { it to l.word(it) }.toList()          // one more: [typed] itself is taken out
        }.sortedBy { it.first }.map { KeyboardRules.cased(it.second, form, locale) }
    }
}
