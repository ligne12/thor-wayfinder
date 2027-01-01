package app.wayfinder.keyboard

import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** The word just typed, put right: the French layout with English in use too, as on the Thor. */
class WordFixTest {
    private fun list(l: String) = WordList.read(File("src/main/assets/ime/wl_$l.txt.gz").inputStream())
    private val fr = list("fr"); private val en = list("en")
    private fun fix(before: String, taps: List<KeyAim.Tap> = emptyList()) =
        WordFix.of(before, layoutById("fr_FR")!!, listOf(fr), listOf(en), taps)?.word

    @Test fun slipsArePutRight() {
        val got = listOf("bonjoir", "demian", "demai", "aler", "merco", "qye", "cimment", "beaucoiup", "maintenznt", "telephnoe", "ouii", "probleme", "vraimemt")
            .associateWith { fix(it) }
        assertEquals(mapOf("bonjoir" to "bonjour", "demian" to "demain", "demai" to "demain", "aler" to "aller", "merco" to "merci", "qye" to "que",
            "cimment" to "comment", "beaucoiup" to "beaucoup", "maintenznt" to "maintenant", "telephnoe" to "téléphone", "ouii" to "oui",
            "probleme" to "problème", "vraimemt" to "vraiment"), got)
    }

    @Test fun accentsAndApostrophesArePutBack() {
        val want = mapOf("deja" to "déjà", "tres" to "très", "ete" to "été", "etait" to "était", "ca" to "ça", "jai" to "j'ai", "cest" to "c'est",
            "aujourdhui" to "aujourd'hui", "lecole" to "l'école", "l'ecole" to "l'école", "ecran" to "écran", "meme" to "même")
        assertEquals(want, want.keys.associateWith { fix(it) })
    }

    @Test fun whatIsRightIsLeftAlone() {
        for (w in listOf("bonjour", "a", "ou", "la", "marche", "lune", "the", "layout", "screen", "box", "stp", "tjrs", "mdr", "svp", "droiddeck", "wayfinder", "bonj", "zelda"))
            assertEquals(w, null, fix(w))
    }

    @Test fun namesAddressesAndCodesAreLeftAlone() {
        for (t in listOf("je joue avec Bonjoir", "name@gmial", "www.bonjoir", "C:/bonjoir", "v2bonjoir", "BONJOIR", "bonJoir", "")) assertEquals(t, null, fix(t))
        assertEquals("Bonjour", fix("Bonjoir"))
        assertEquals("Bonjour", fix("Salut. Bonjoir"))
        assertEquals("École", fix("mon Ecole"))
    }

    @Test fun anAccentTypedIsMeant() { for (w in listOf("grondé", "calibré", "né")) assertEquals(w, null, fix(w)) }

    @Test fun whereTheFingerWasDecides() {
        // the finger on m, right next to l; in the middle of m, "mait" is too far from "lait"
        assertEquals("lait", fix("mait", "mait".map { KeyAim.Tap(it, if (it == 'm') -0.49f else 0f, 0f) }))
        assertEquals(null, fix("mait"))
    }

    // ── on the keyboard ──
    private val text = StringBuilder()
    private val kb = KeyboardController { object : KeySink {
        override fun commit(text: String) { this@WordFixTest.text.append(text) }
        override fun deleteBackward() { if (text.isNotEmpty()) text.setLength(text.length - 1) }
        override fun enter() {}
        override fun moveCursor(delta: Int) {}
        override fun autoCapitalize() = false
        override fun textBeforeCursor(n: Int) = text.takeLast(n).toString()
    } }
    private fun seen() = kb.textNow(Preview(text.toString(), ""))
    private fun type(s: String) = s.forEach { kb.press(if (it == ' ') KeySpec(KeyKind.SPACE) else KeySpec(KeyKind.CHAR, it.toString())); seen() }
    private fun typed(s: String): String { text.setLength(0); kb.reset(); seen(); type(s); return text.toString() }

    @Before fun french() {
        GlideData.setForTest(mapOf("fr" to fr, "en" to en)); kb.setLayouts(listOf("fr_FR", "en_US"), "fr_FR")
        kb.guessAllowed = true; kb.fixAllowed = true; kb.fixOn = { true }
    }
    @After fun drop() { GlideData.setForTest(emptyMap()); KeyboardSettings.kept.forEach { KeyboardSettings.keepWord(it, false) } }

    @Test fun spaceAndPunctuationPutTheWordRight() {
        assertEquals("bonjour demain, layout. ", typed("bonjoir demian, layout. "))
        kb.fixOn = { false }; assertEquals("bonjoir ", typed("bonjoir ")); kb.fixOn = { true }
        kb.fixAllowed = false; assertEquals("bonjoir ", typed("bonjoir "))
    }

    @Test fun theColourSaysWhatSpaceDoes() {
        typed("bonjoir")
        assertEquals(listOf("bonjoir", "bonjour"), kb.guesses.take(2)); assertEquals(true to 1, kb.guessTyped to kb.guessFix)
        typed("dem")
        assertEquals("demain", kb.guesses[0]); assertEquals(false to -1, kb.guessTyped to kb.guessFix)
    }

    @Test fun theWordAsTypedComesBackAndStays() {
        typed("bonjoir "); assertEquals(listOf("bonjoir"), kb.guesses)
        kb.tapGuess(0); seen(); assertEquals("bonjoir ", text.toString())
        assertEquals("bonjoir ", typed("bonjoir "))
        // another word picked instead of it: put right again from then on
        typed("bonjoir"); assertEquals("bonjour" to -1, kb.guesses[0] to kb.guessFix)
        kb.tapGuess(0); assertEquals("bonjour ", typed("bonjoir "))
    }

    @Test fun keptBeforeSpaceOrTypedAgain() {
        typed("bonjoir"); kb.tapGuess(0); type(" "); assertEquals("bonjoir ", text.toString())
        typed("demian "); repeat(7) { kb.press(KeySpec(KeyKind.BACKSPACE)); seen() }
        type("demian "); assertEquals("demian ", text.toString())
    }

    @Test fun nothingInAPasswordBox() {
        kb.composeAllowed = false
        assertEquals("bonjoir ", typed("bonjoir ")); assertEquals(emptyList<String>(), kb.guesses)
    }
}
